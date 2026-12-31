package com.nuvio.tv.balootv.historial

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.catalogo.TituloEspanol
import com.nuvio.tv.balootv.cuenta.FichaDeLista
import com.nuvio.tv.balootv.cuenta.NombresDeLista
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.ClienteTmdbInicio
import com.nuvio.tv.balootv.inicio.FiltroIdeas
import com.nuvio.tv.balootv.inicio.Tipo
import com.nuvio.tv.balootv.inicio.Titulo
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.domain.repository.LibraryRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EstadoHistorial {
    data object SinTrakt : EstadoHistorial

    /** La primera descarga: aún no hay nada guardado. */
    data object Cargando : EstadoHistorial

    /** Los meses con el filtro y la búsqueda (sin ninguno si nada coincide). [aviso]: por qué no se ha podido poner al día. */
    data class Datos(val meses: List<MesHistorial>, val aviso: Escrito? = null) : EstadoHistorial

    /** Trakt no tiene nada visto. */
    data object Vacio : EstadoHistorial

    /** No hay nada guardado y la descarga ha fallado. */
    data class Error(val escrito: Escrito) : EstadoHistorial
}

/** Lo que el menú sabe de Mi lista: null mientras no contesta la cuenta. */
data class EnMiLista(val clave: String, val esta: Boolean?)

@HiltViewModel
class HistorialViewModel @Inject constructor(
    @ApplicationContext contexto: Context,
    private val repositorio: RepositorioHistorial,
    private val biblioteca: LibraryRepository,
    cambioDeContenido: CambioDeContenido,
) : ViewModel() {
    private val _filtro = MutableStateFlow(FiltroIdeas.Todo)
    val filtro: StateFlow<FiltroIdeas> = _filtro.asStateFlow()
    private val _busqueda = MutableStateFlow("")
    val busqueda: StateFlow<String> = _busqueda.asStateFlow()

    /** Las filas desplegadas, para que sigan así al volver de una ficha. */
    private val _abiertas = MutableStateFlow(emptySet<String>())
    val abiertas: StateFlow<Set<String>> = _abiertas.asStateFlow()

    /** La línea abierta, para devolverle el foco al volver de la ficha, y para dárselo a otra al quitar la suya. */
    val vuelta = VueltaFoco()

    /** Lo que ya no se enseña, aunque Trakt aún no haya contestado. */
    private val quitadas = MutableStateFlow(emptySet<Long>())

    /** null mientras no acaba la primera petición. */
    private val resultado = MutableStateFlow<Resultado?>(null)
    private var actualizando: Job? = null
    private var yaEntrada = false

    private val _enLaTele = MutableStateFlow(emptyMap<Long, EpisodioVisto>())

    /** El episodio de cada vez como lo numera la tele, si es otro. */
    val enLaTele: StateFlow<Map<Long, EpisodioVisto>> = _enLaTele.asStateFlow()
    private val preguntados = HashSet<Long>()

    private class DeTmdb(val region: RegionContenido, val fichas: Map<String, FichaDeLista>)

    /** null hasta leer lo guardado: hasta entonces no se enseña nada, para no enseñarlo antes en inglés. */
    private val deTmdb = MutableStateFlow<DeTmdb?>(null)

    private val entradas = combine(repositorio.guardado, deTmdb.filterNotNull()) { g, t ->
        if (g == null) return@combine null
        // Una vez por título, y no por cada vez que se vio.
        val titulos = HashMap<String, Titulo>()
        g.entradas.map { e -> e.copy(titulo = titulos.getOrPut(e.titulo.clave) { enSuIdioma(e.titulo, t.fichas[e.titulo.clave]) }) }
    }.flowOn(Dispatchers.Default)

    val estado: StateFlow<EstadoHistorial> = combine(
        repositorio.vinculada, entradas, combine(_filtro, _busqueda) { f, b -> f to b }, quitadas, combine(resultado, deTmdb.filterNotNull()) { r, t -> r to t.region },
    ) { vinculada, todas, (filtro, busqueda), fuera, (ultimo, region) ->
        val quedan = todas?.filterNot { it.id in fuera }
        when {
            !vinculada -> EstadoHistorial.SinTrakt
            quedan.isNullOrEmpty() && ultimo == null -> EstadoHistorial.Cargando
            quedan == null -> EstadoHistorial.Error(aviso(ultimo?.fallo, hayGuardado = false))
            quedan.isEmpty() -> EstadoHistorial.Vacio
            else -> EstadoHistorial.Datos(Historial.agrupar(quedan, filtro, busqueda, region.zona), ultimo?.fallo?.let { aviso(it, hayGuardado = true) })
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoHistorial.Cargando)

    private val _enMiLista = MutableStateFlow<EnMiLista?>(null)
    val enMiLista: StateFlow<EnMiLista?> = _enMiLista.asStateFlow()
    private var mirandoLista: Job? = null

    init {
        // Lo que Trakt no ha querido quitar vuelve a verse, también si lo dice más tarde. Lo cuenta [AvisosHistorial].
        viewModelScope.launch { repositorio.rechazadas.collect { ids -> quitadas.update { it - ids } } }
        viewModelScope.launch { repositorio.vinculada.filter { it }.collect { reintentar() } }
        val cliente = ClienteTmdbInicio.deLaApp(contexto)
        viewModelScope.launch {
            cambioDeContenido.region.collectLatest { region ->
                // Aparte de los de Mi lista: aquí hay muchos más y casi nunca cambian, así que se guardan más tiempo.
                val guardados = NombresDeLista(File(contexto.filesDir, region.fichero(NOMBRES)), dias = 60, diasGuardado = 365)
                deTmdb.value = DeTmdb(region, guardados.leer())
                repositorio.guardado.filterNotNull().map { g -> porPedir(g) }.distinctUntilChanged()
                    .collectLatest { titulos -> pedir(titulos, region, cliente.en(region), guardados) }
            }
        }
    }

    fun elegir(f: FiltroIdeas) { _filtro.value = f }
    fun buscar(texto: String) { _busqueda.value = texto }
    fun desplegar(clave: String) = _abiertas.update { if (clave in it) it - clave else it + clave }

    /** Cada vez que se abre la pantalla. Al volver de una ficha puede haber algo nuevo visto; la primera vez ya lo pide [init]. */
    fun alEntrar() {
        if (yaEntrada) viewModelScope.launch { if (repositorio.vinculada.first()) actualizar() }
        yaEntrada = true
    }

    /** Sin nada guardado, el fallo de antes se quita y se ve que se está descargando. */
    fun reintentar() {
        if (repositorio.guardado.value == null) resultado.value = null
        actualizar()
    }

    private fun actualizar() {
        if (actualizando?.isActive == true) return
        actualizando = viewModelScope.launch {
            resultado.value = try {
                repositorio.actualizar()
                Resultado(null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Resultado(e)
            }
        }
    }

    /** «Marcar como no visto» de esas veces: salen al momento y, sin conexión, Trakt lo sabe después. Si dice que no, vuelven y se avisa ([AvisosHistorial]). */
    fun quitar(ids: List<Long>) {
        quitadas.update { it + ids }
        // Aunque se salga de la pantalla a mitad.
        viewModelScope.launch(NonCancellable) {
            try {
                repositorio.quitar(ids)
            } catch (e: Exception) {
                quitadas.update { it - ids.toSet() }
            }
        }
    }

    /** Pregunta por la numeración de la tele de los episodios que se están pintando, una sola vez cada uno. */
    fun numerar(entradas: List<EntradaHistorial>) {
        val nuevas = entradas.filter { it.episodio != null && preguntados.add(it.id) }
        if (nuevas.isEmpty()) return
        viewModelScope.launch {
            for (e in nuevas) repositorio.enLaTele(e)?.let { suyo -> _enLaTele.update { it + (e.id to suyo) } }
        }
    }

    /** Pregunta si [id] está en Mi lista. El menú no lo espera: la opción aparece al saberse. */
    fun mirarMiLista(id: String, tipo: String) {
        mirandoLista?.cancel()
        _enMiLista.value = EnMiLista(id, null)
        mirandoLista = viewModelScope.launch {
            val esta = try {
                biblioteca.isInLibrary(id, tipo).first() || biblioteca.isInWatchlist(id, tipo).first()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            _enMiLista.value = EnMiLista(id, esta)
        }
    }

    private fun aviso(fallo: Throwable?, hayGuardado: Boolean): Escrito {
        val f = fallo as? FalloHistorial
        return if (f?.sinRed == true) Escrito { if (hayGuardado) Frases.historial.sinConexion else Frases.historial.sinRed }
        else Escrito { Frases.historial.noContesta(f?.codigo) }
    }

    /** Las fichas de TMDB por tandas, lo último visto primero. Cada tanda se enseña y se guarda al llegar. */
    private suspend fun pedir(titulos: List<Titulo>, region: RegionContenido, cliente: ClienteTmdbInicio, guardados: NombresDeLista) {
        val faltan = titulos.filter { guardados.toca(deTmdb.value?.fichas?.get(it.clave)) }
        for (tanda in faltan.chunked(TANDA)) {
            val leidas = coroutineScope {
                tanda.map { t -> async { cliente.ficha(t.tipo, t.ids.tmdb!!)?.let { t.clave to FichaDeLista.de(it, System.currentTimeMillis()) } } }
                    .awaitAll().filterNotNull().toMap()
            }
            if (leidas.isEmpty()) continue
            val juntas = guardados.juntar(deTmdb.value?.fichas.orEmpty(), leidas)
            deTmdb.value = DeTmdb(region, juntas)
            guardados.guardar(juntas)
        }
    }

    private class Resultado(val fallo: Throwable?)

    companion object {
        private const val TANDA = 20
        internal const val NOMBRES = "nombres_historial.json"

        /** Los títulos con ficha en TMDB, lo último visto primero. */
        internal fun porPedir(g: HistorialGuardado): List<Titulo> =
            g.veces.sortedByDescending { it.vistoEn }.map { it.titulo }.distinct().mapNotNull(g.titulos::get).filter { it.ids.tmdb != null }

        /** [t] con el nombre y el cartel de su ficha; un nombre en japonés no sustituye al que había. */
        internal fun enSuIdioma(t: Titulo, ficha: FichaDeLista?): Titulo {
            if (ficha == null) return t
            val nombre = ficha.nombre?.let { TituloEspanol.elegir(it, t.titulo.ifBlank { null }) } ?: t.titulo
            return t.copy(titulo = nombre, cartel = ficha.cartel ?: t.cartel)
        }

        /** El tipo con el que lo conoce el resto de la app. */
        fun tipoDe(t: Titulo): String = if (t.tipo == Tipo.PELICULA) "movie" else "series"
    }
}
