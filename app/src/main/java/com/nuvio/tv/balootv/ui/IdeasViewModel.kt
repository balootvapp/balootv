package com.nuvio.tv.balootv.ui

import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ajustes.AjustesAvanzados
import com.nuvio.tv.balootv.catalogo.CatalogoBalooTV
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.EnCurso
import com.nuvio.tv.balootv.inicio.FilaDeTemporada
import com.nuvio.tv.balootv.inicio.FilaInicio
import com.nuvio.tv.balootv.inicio.Ideas
import com.nuvio.tv.balootv.inicio.FilasInicio
import com.nuvio.tv.balootv.inicio.InicioGuardado
import com.nuvio.tv.balootv.inicio.RepositorioInicio
import com.nuvio.tv.balootv.inicio.SeriesSinSeguir
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.acciones.DondeVisto
import com.nuvio.tv.balootv.ui.acciones.FilaDeIds
import com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar
import com.nuvio.tv.balootv.ui.acciones.QuitarVisto
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

/**
 * Las filas de ideas del Inicio (Parte 1 del diseño del móvil): lo guardado del día cruzado con lo que ahora está en Seguir
 * viendo, que no se enseña como idea. Mi lista no quita nada. En Navidad y en Halloween, también su fila de Películas.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val repositorio: RepositorioInicio,
    private val catalogo: CatalogoBalooTV,
    private val avanzado: AjustesAvanzados,
    cambioDeContenido: CambioDeContenido,
    private val sinSeguir: SeriesSinSeguir,
) : ViewModel() {

    /** El idioma del contenido con el que ya se puede cargar. Todo lo del Inicio cuelga de él. */
    private val contenido: Flow<RegionContenido> = cambioDeContenido.region

    private val enCurso = MutableStateFlow<List<EnCurso>>(emptyList())

    /** En qué idiomas del contenido ha acabado ya la primera carga. */
    private val _listas = MutableStateFlow(emptySet<RegionContenido>())
    /**
     * Si ya se sabe qué filas hay (lo guardado, o la primera vez, lo pedido a Trakt). Al cambiar de cuenta lo guardado
     * se vacía mientras se rehace: hasta que acabe no se sabe, y el Inicio no debe enseñar «Volver a intentarlo».
     */
    val listas: StateFlow<Boolean> by lazy {
        // Las filas se calculan en otro hilo: hasta que no son las de lo guardado ahora, tampoco se sabe.
        contenido.flatMapLatest { idioma ->
            combine(_listas, repositorio.ocupado(idioma), repositorio.guardado(idioma), calculo) { l, ocupado, g, c ->
                Ideas.seSabe(idioma in l, ocupado, g != null) && c.contenido == idioma && c.guardado === g
            }
        }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    }

    private var deTemporadaEn: RegionContenido? = null
    private val temporada = FilaDeTemporada { a ->
        val idioma = deTemporadaEn
        withContext(Dispatchers.Default) { catalogo.deTemporada(a, idioma) }
    }
    private val enFilas = MutableStateFlow(false)

    /** Si el foco está en una fila de carteles del Inicio. */
    fun enFilas(si: Boolean) {
        enFilas.value = si
        if (si) haBajado = true
    }

    /** Si el foco ha bajado alguna vez a las filas: desde entonces, lo visto se quita solo en la siguiente carga. */
    private var haBajado = false

    /** El día y el intento con que se pide la fila de temporada: al volver al Inicio, solo si ha cambiado el día o no está. */
    private val vuelta = MutableStateFlow(LocalDate.now() to 0)

    /** Las [filas] que salen de lo [guardado] en un idioma del [contenido]. */
    private class Calculo(val contenido: RegionContenido?, val guardado: InicioGuardado?, val filas: List<FilaInicio>)

    /**
     * Lo guardado y las filas que salen de ello. También al cambiar el día: sin red, lo de ayer seguiría diciendo «Hoy». Con otro
     * idioma del contenido, lo suyo; y con otro de la aplicación, los mismos datos con los títulos de fila y los días en él.
     */
    private val calculo: StateFlow<Calculo> =
        contenido.flatMapLatest { idioma ->
            combine(repositorio.guardado(idioma), enCurso, vuelta.map { it.first }.distinctUntilChanged(), snapshotFlow { Frases.idioma }, sinSeguir.numeros) { g, c, _, _, s ->
                Calculo(idioma, g, if (g == null) emptyList() else FilasInicio.de(g, c, LocalDate.now(idioma.zona), s))
            }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Calculo(null, null, emptyList()))

    /** Lo marcado como visto con el Inicio en pantalla: no se rehace nada, solo se dejan de pintar sus carteles. */
    private val recienVistas = MutableStateFlow(RecienVistas())
    private var porQuitar = RecienVistas()
    private var ocultarVistos = false

    val filas: StateFlow<List<FilaInicio>> =
        combine(calculo, temporada.aLaVista(enFilas), recienVistas) { c, t, v -> v.quitar(FilasInicio.conTemporada(c.filas, t)) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Se ha marcado [id] como visto desde el menú, con el foco en la fila [fila]. Dice a dónde tiene que ir el foco antes de quitar
     * su cartel con [quitarVisto]. De las filas de ideas se quita siempre; de la de temporada, como en Películas.
     */
    fun alMarcarVisto(id: String, esSerie: Boolean, terminada: Boolean, fila: String?): FocoTrasQuitar {
        val antes = filas.value
        val suyos = QuitarVisto.ids(antes.flatMap { it.items }, id)
        parejas[id] = suyos
        val tambienTemporada = QuitarVisto.seQuita(DondeVisto.PESTANA, esSerie, terminada, ocultarVistos)
        porQuitar = RecienVistas(porQuitar.deIdeas + suyos, if (tambienTemporada) porQuitar.deTemporada + suyos else porQuitar.deTemporada)
        fun ids(l: List<FilaInicio>) = l.map { f -> FilaDeIds(f.clave, f.items.map { it.id }) }
        return QuitarVisto.destino(ids(antes), ids((recienVistas.value + porQuitar).quitar(antes)), fila, id)
    }

    /** Se va a dejar de seguir la serie [id], con el foco en [fila]: a dónde va el foco antes de que se vaya su cartel de las dos filas de estrenos. */
    fun alDejarDeSeguir(id: String, fila: String?): FocoTrasQuitar {
        val antes = filas.value
        val suyos = QuitarVisto.ids(antes.flatMap { it.items }, id)
        val despues = antes.map { if (FilasInicio.esDeEstrenos(it.clave)) it.copy(items = QuitarVisto.sin(it.items, suyos)) else it }
        fun ids(l: List<FilaInicio>) = l.map { f -> FilaDeIds(f.clave, f.items.map { it.id }) }
        return QuitarVisto.destino(ids(antes), ids(despues), fila, id)
    }

    /** Si queda algo por quitar: no, si la marca se ha deshecho antes de que el foco pasara. */
    val quedaPorQuitar: Boolean get() = porQuitar.deIdeas.isNotEmpty() || porQuitar.deTemporada.isNotEmpty()

    fun quitarVisto() {
        recienVistas.update { it + porQuitar }
        porQuitar = RecienVistas()
    }

    /** El servicio no ha aceptado la marca, o se ha marcado como no visto: su cartel vuelve a su sitio. */
    fun devolverVisto(id: String) {
        val suyos = parejas.remove(id) ?: setOf(id)
        porQuitar = porQuitar - suyos
        recienVistas.update { it - suyos }
    }

    /** Con qué ids se quitó cada título: sus carteles ya no están en las filas para mirarlo. */
    private val parejas = HashMap<String, Set<String>>()

    init {
        refrescar()
        viewModelScope.launch {
            // Las ideas se han rehecho (otro día, otra cuenta): lo quitado a mano de las de antes no se arrastra a estas. Al
            // cambiar el idioma del contenido sí, que son los mismos títulos.
            contenido.collectLatest { idioma ->
                var anterior: InicioGuardado? = null
                repositorio.guardado(idioma).collect { g ->
                    if (anterior != null && g !== anterior) {
                        parejas.clear()
                        recienVistas.update { it.copy(deIdeas = emptySet()) }
                    }
                    anterior = g
                }
            }
        }
        // Con otro idioma del contenido: lo guardado en él o, si no hay o es de otro día, se pide.
        viewModelScope.launch {
            contenido.drop(1).collectLatest {
                temporada.vaciar()
                asegurar()
                // Se cambia desde Ajustes, sin nadie mirando el Inicio: se recalcula ya, para que al volver no asome lo de antes.
                withTimeoutOrNull(RECALCULO_MS) {
                    launch { listas.collect() }
                    filas.collect()
                }
            }
        }
        // Con otro idioma de la aplicación, igual: los títulos de las filas y los días, ya escritos en él al volver.
        viewModelScope.launch {
            snapshotFlow { Frases.idioma }.drop(1).collectLatest { withTimeoutOrNull(RECALCULO_MS) { filas.collect() } }
        }
        viewModelScope.launch {
            // Cuando las ideas ya están puestas y ha pasado el arranque: no compite con él ni lo alarga.
            contenido.flatMapLatest { repositorio.guardado(it) }.first { it != null }
            delay(ESPERA_TEMPORADA_MS)
            contenido.flatMapLatest { idioma ->
                val ajustes = avanzado.leidosDe(idioma).distinctUntilChangedBy { Triple(it.sinEstrenoDigital, it.ocultarVistos, it.de(Portada.PELICULAS)) }
                combine(ajustes, vuelta) { a, _ -> idioma to a }
            }.collectLatest { (idioma, a) ->
                if (idioma != deTemporadaEn) {
                    // Otra vez, por si la que se estaba pidiendo llegó después de vaciar.
                    temporada.vaciar()
                    deTemporadaEn = idioma
                }
                ocultarVistos = a.ocultarVistos
                temporada.poner(a)
                // La fila recién pedida ya viene sin lo visto, o con ello si el ajuste se ha apagado.
                recienVistas.update { it.copy(deTemporada = emptySet()) }
                // Si se pidió antes de que llegara lo visto, otra vez: una sola y con el foco aún arriba.
                val puesta = temporada.ultima
                if (a.ocultarVistos && puesta != null && !haBajado) {
                    if (catalogo.esperarVistosEn(listOf(puesta)) && !haBajado) temporada.poner(a)
                }
            }
        }
    }

    /** Al volver al Inicio: si lo guardado es de otro día, se rehace. */
    fun refrescar() {
        val hoy = LocalDate.now()
        vuelta.update { (dia, n) -> hoy to if (dia != hoy || temporada.fila.value == null) n + 1 else n }
        asegurar()
    }

    private fun asegurar() {
        viewModelScope.launch {
            val idioma = contenido.first()
            repositorio.asegurar(idioma)
            _listas.update { it + idioma }
            // Lo que se deja de seguir en otra pantalla con la misma cuenta. Sin esperar: con las filas ya puestas.
            sinSeguir.repasarAparte()
        }
    }

    fun seguirViendo(items: List<EnCurso>) {
        enCurso.value = items
    }

    /**
     * Lo recién visto: [deIdeas] sale de las filas de ideas y [deTemporada], de la fila de temporada. De «Temporada nueva disponible»
     * y «Episodios de esta semana» no sale nada. Por id y por id de IMDb.
     */
    internal data class RecienVistas(val deIdeas: Set<String> = emptySet(), val deTemporada: Set<String> = emptySet()) {
        operator fun plus(o: RecienVistas) = RecienVistas(deIdeas + o.deIdeas, deTemporada + o.deTemporada)
        operator fun minus(ids: Set<String>) = if (ids.none { it in deIdeas || it in deTemporada }) this else RecienVistas(deIdeas - ids, deTemporada - ids)

        /** [filas] sin lo visto; una fila que se queda sin nada no sale. */
        fun quitar(filas: List<FilaInicio>): List<FilaInicio> {
            if (deIdeas.isEmpty() && deTemporada.isEmpty()) return filas
            return filas.mapNotNull { f ->
                val vistas = when (FilasInicio.donde(f.clave)) { DondeVisto.IDEAS -> deIdeas; DondeVisto.PESTANA -> deTemporada; DondeVisto.NUNCA -> emptySet() }
                val items = QuitarVisto.sin(f.items, vistas)
                if (items === f.items) f else if (items.isEmpty()) null else f.copy(items = items)
            }
        }
    }

    private companion object {
        const val ESPERA_TEMPORADA_MS = 1_000L
        const val RECALCULO_MS = 2_000L
    }
}
