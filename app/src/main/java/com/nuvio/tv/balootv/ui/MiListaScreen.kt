package com.nuvio.tv.balootv.ui

import com.nuvio.tv.balootv.carteles.FichaCartel
import com.nuvio.tv.balootv.carteles.GenerosCartel
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.cuenta.FichaDeLista
import com.nuvio.tv.balootv.cuenta.NombresDeLista
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.ClienteTmdbInicio
import com.nuvio.tv.balootv.inicio.Tipo
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.acciones.ObjetivoAccion
import com.nuvio.tv.balootv.ui.acciones.rememberMenuTitulo
import com.nuvio.tv.balootv.ui.componentes.Cartel
import com.nuvio.tv.balootv.ui.componentes.FilaCarteles
import com.nuvio.tv.balootv.ui.componentes.FilaNormal
import com.nuvio.tv.balootv.ui.componentes.FilaRejilla
import com.nuvio.tv.balootv.ui.componentes.huecoFinal
import com.nuvio.tv.balootv.ui.componentes.rememberFilasArriba
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import com.nuvio.tv.ui.screens.home.isFullyWatchedAgainstAiredList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import javax.inject.Inject
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import com.nuvio.tv.balootv.ui.ficha.NavegacionFichas
import com.nuvio.tv.balootv.ui.componentes.ELEGIDO

enum class FiltroMiLista {
    TODO, PELICULAS, SERIES, ANIME;

    val titulo: String get() = Frases.miLista.filtro(this)
}

/** Una lista personal de Trakt o SIMKL con su nombre, ya filtrada. [clave]: la de su pestaña. */
data class FilaLista(val clave: String, val nombre: String, val titulos: List<LibraryEntry>)

/**
 * Las filas de Mi lista: lo que te han recomendado, lo que has apuntado tú y, debajo, tus otras listas de Trakt o SIMKL (una
 * fila por lista, sin las vacías).
 */
data class FilasMiLista(
    val recomendadas: List<LibraryEntry> = emptyList(),
    val lista: List<LibraryEntry> = emptyList(),
    val listas: List<FilaLista> = emptyList(),
) {
    /** Títulos distintos: uno que está en varias listas sale en todas, pero se cuenta una vez. */
    val total: Int get() = (recomendadas + lista + listas.flatMap { it.titulos }).distinctBy { it.type to it.id }.size
}

/** Lo que no sale en Recomendadas, por cualquiera de sus ids (`tt…`, `tmdb:…`, `trakt:…`): películas vistas y series terminadas. */
data class Visto(val peliculas: Set<String> = emptySet(), val series: Set<String> = emptySet())

/**
 * Mi lista: arriba la lista personal «Recomendadas» de Trakt, que llena el móvil (sin el «quién»: contrato con
 * el móvil), por cuándo entró en ella y sin lo ya visto; debajo, la lista de seguimiento sin lo que esté
 * en Recomendadas, lo último añadido primero; y al final, una fila por cada otra lista personal.
 */
object MiLista {
    private val ANIMACION = setOf("animación", "animation", "anime")
    private const val RECOMENDADAS = "Recomendadas"

    /**
     * [local]: sin cuenta conectada, la biblioteca es la guardada en la tele, que no tiene listas: entra entera,
     * lo último añadido primero. Con Trakt, como siempre. [anime]: lo que dice la ficha de TMDB de cada título, por
     * [claveFicha] (true si es anime).
     */
    fun de(
        entradas: List<LibraryEntry>, pestanas: List<LibraryListTab>, filtro: FiltroMiLista, visto: Visto = Visto(),
        local: Boolean = false, anime: Map<String, Boolean> = emptyMap(),
    ): FilasMiLista {
        if (local) return FilasMiLista(lista = entradas.filter { pasa(it, filtro, anime) }.sortedByDescending { it.listedAt })
        val seguimiento = pestanas.firstOrNull { it.type == LibraryListTab.Type.WATCHLIST }?.key ?: return FilasMiLista()
        val recomendadas = recomendadas(pestanas)?.key
        val filtradas = entradas.filter { pasa(it, filtro, anime) }
        return FilasMiLista(
            recomendadas = if (recomendadas == null) emptyList() else filtradas
                .filter { recomendadas in it.listKeys && !yaVisto(it, visto) }
                .sortedByDescending { it.fechaEnLista[recomendadas] ?: it.listedAt },
            lista = filtradas
                .filter { seguimiento in it.listKeys && (recomendadas == null || recomendadas !in it.listKeys) }
                .sortedByDescending { it.fechaEnLista[seguimiento] ?: it.listedAt },
            // Las demás listas personales, en el orden de Trakt; cada una por cuándo entró cada título en ella. Un
            // título puede estar en varias (y en la de seguimiento): sale en todas.
            listas = pestanas.filter { it.type == LibraryListTab.Type.PERSONAL && it.key != recomendadas }.mapNotNull { p ->
                val titulos = filtradas.filter { p.key in it.listKeys }.sortedByDescending { it.fechaEnLista[p.key] ?: it.listedAt }
                if (titulos.isEmpty()) null else FilaLista(p.key, p.title.trim().ifEmpty { Frases.miLista.listaSinNombre }, titulos)
            },
        )
    }

    /** La lista «Recomendadas»: por nombre, sin mayúsculas ni espacios, y la primera en el orden de Trakt (como el móvil). */
    fun recomendadas(pestanas: List<LibraryListTab>): LibraryListTab? =
        pestanas.firstOrNull { it.type == LibraryListTab.Type.PERSONAL && it.title.trim().equals(RECOMENDADAS, ignoreCase = true) }

    /**
     * El título por su id de TMDB, `movie:603` o `tv:1396`; null si no lo tiene.
     */
    fun claveCastellano(e: LibraryEntry): String? {
        val tmdb = e.tmdbId ?: com.nuvio.tv.balootv.inicio.SinCuenta.tmdbDe(e.id) ?: return null
        return "${if (e.type == "movie") "movie" else "tv"}:$tmdb"
    }

    /** [e] con su título en el idioma del contenido, si se conoce ([nombres] va por [claveFicha]); un nombre de TMDB en japonés no sustituye al que había. */
    fun enCastellano(e: LibraryEntry, nombres: Map<String, String>): LibraryEntry {
        val nombre = claveFicha(e)?.let(nombres::get)?.takeIf { it.isNotBlank() } ?: return e
        val elegido = com.nuvio.tv.balootv.catalogo.TituloEspanol.elegir(nombre, e.name.ifBlank { null })
        return if (elegido == e.name) e else e.copy(name = elegido)
    }

    /**
     * [e] con el cartel de TMDB cuando viene de SIMKL. Los carteles de SIMKL salen de otros servidores que los del
     * resto de la app y a quien su operador se los corta le salía Mi lista sin ninguno; el de SIMKL queda de reserva
     * mientras no llega la ficha de TMDB. [todos]: venga de donde venga, que es lo que toca con el contenido en latino.
     * [carteles] va por [claveFicha].
     */
    fun conCartel(e: LibraryEntry, carteles: Map<String, String>, todos: Boolean = false): LibraryEntry {
        if (!todos && e.trackingProviderId != "simkl") return e
        val cartel = claveFicha(e)?.let(carteles::get)?.takeIf { it.isNotBlank() } ?: return e
        // El mismo, quizá a otro tamaño: se queda el que hay.
        return if (cartel.substringAfterLast('/') == e.poster?.substringAfterLast('/')) e else e.copy(poster = cartel, rawPosterUrl = cartel)
    }

    /** Los ids con los que Trakt puede nombrar el título. */
    fun claves(e: LibraryEntry): Set<String> = setOfNotNull(e.id, e.imdbId, e.tmdbId?.let { "tmdb:$it" }, e.traktId?.let { "trakt:$it" })

    private fun yaVisto(e: LibraryEntry, visto: Visto): Boolean {
        val vistos = if (e.type == "movie") visto.peliculas else visto.series
        return claves(e).any(vistos::contains)
    }

    /**
     * Como las pestañas: una serie de anime sale en Anime y no en Series; una película de anime, en Anime y también en
     * Películas (la pestaña Películas no las quita).
     */
    private fun pasa(e: LibraryEntry, filtro: FiltroMiLista, fichas: Map<String, Boolean>): Boolean {
        val anime = esAnime(e, fichas)
        return when (filtro) {
            FiltroMiLista.TODO -> true
            FiltroMiLista.PELICULAS -> e.type == "movie"
            FiltroMiLista.SERIES -> e.type == "series" && !anime
            FiltroMiLista.ANIME -> anime
        }
    }

    /**
     * Anime con la regla de la pestaña Anime (animación japonesa según TMDB), venga de donde venga el título. Sin la
     * ficha de TMDB aún, lo que diga SIMKL (que trae el anime aparte) y, si no, una serie con género de animación.
     */
    fun esAnime(e: LibraryEntry, fichas: Map<String, Boolean> = emptyMap()): Boolean {
        claveFicha(e)?.let(fichas::get)?.let { return it }
        if (e.mediaCategory.equals("anime", ignoreCase = true)) return true
        return e.type == "series" && e.genres.any { it.lowercase() in ANIMACION }
    }

    /**
     * Con qué se busca la ficha de TMDB, que da el nombre, el cartel y si es anime: el id de TMDB ([claveCastellano]) o, si solo hay el de
     * IMDb (lo apuntado desde una ficha de Cinemeta), `imdb:tv:tt…` o `imdb:movie:tt…`.
     */
    fun claveFicha(e: LibraryEntry): String? = claveCastellano(e) ?: (e.imdbId?.takeIf { it.startsWith("tt") }
        ?: com.nuvio.tv.balootv.inicio.SinCuenta.imdbDe(e.id))?.let { "imdb:${if (e.type == "movie") "movie" else "tv"}:$it" }

    /** Las claves de [entradas] ([claveFicha]) con un título de cada una, lo último añadido primero: es como se enseña. */
    fun porPedir(entradas: List<LibraryEntry>): List<Pair<String, LibraryEntry>> = entradas
        .sortedByDescending { it.fechaEnLista.values.maxOrNull() ?: it.listedAt }
        .mapNotNull { e -> claveFicha(e)?.let { it to e } }.distinctBy { it.first }

    /** El aviso cuando no hay nada que enseñar: del filtro elegido si lo hay, de la lista entera si no. */
    fun vacia(filtro: FiltroMiLista, conCuenta: Boolean): String = Frases.miLista.vacia(filtro, conCuenta)
}

/** [servicio]: el nombre del servicio vinculado del que sale la lista (Trakt o SIMKL); null sin cuenta, guardada en la tele. */
data class EstadoMiLista(val filas: FilasMiLista = FilasMiLista(), val filtro: FiltroMiLista = FiltroMiLista.TODO, val servicio: String? = "Trakt") {
    val conCuenta: Boolean get() = servicio != null
}

@HiltViewModel
class MiListaViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext contexto: android.content.Context,
    biblioteca: LibraryRepository,
    private val progreso: WatchProgressRepository,
    private val carteles: com.nuvio.tv.balootv.cuenta.CartelesGuardados,
    private val tmdb: com.nuvio.tv.core.tmdb.TmdbService,
    cambioDeContenido: com.nuvio.tv.balootv.fuentes.CambioDeContenido,
) : ViewModel() {
    private val filtro = MutableStateFlow(FiltroMiLista.TODO)
    private val seriesTerminadas = MutableStateFlow<Set<String>>(emptySet())

    /** El cartel abierto, para devolverle el foco al volver de la ficha. */
    val vuelta = VueltaFoco()

    private val visto = combine(progreso.observeWatchedMovieIds(), seriesTerminadas) { p, s -> Visto(p, s) }

    /** Lo que dice TMDB en el idioma del contenido, por [MiLista.claveFicha]; se va rellenando según llega y al cambiar de idioma se empieza de cero. */
    private class DeTmdb(val region: RegionContenido, val fichas: Map<String, FichaDeLista>) {
        val nombres = fichas.mapNotNull { (clave, f) -> f.nombre?.let { clave to it } }.toMap()
        val carteles = fichas.mapNotNull { (clave, f) -> f.cartel?.let { clave to it } }.toMap()
        val anime = fichas.mapValues { it.value.anime }
    }

    /** null hasta leer lo guardado, que es un momento: hasta entonces la lista no sale, para no enseñarla antes en inglés. */
    private val deTmdb = MutableStateFlow<DeTmdb?>(null)
    private val fichas = ClienteTmdbInicio.deLaApp(contexto)

    private val entradasConAnime = combine(biblioteca.libraryItems, deTmdb.filterNotNull()) { e, t ->
        val todos = t.region.enClave.isNotEmpty()
        e.map { MiLista.conCartel(MiLista.enCastellano(it, t.nombres), t.carteles, todos) } to t.anime
    }

    val estado: StateFlow<EstadoMiLista> = combine(entradasConAnime, biblioteca.listTabs, filtro, biblioteca.sourceMode, visto) { (e, a), p, f, modo, v ->
        val servicio = when (modo) {
            LibrarySourceMode.LOCAL -> null
            LibrarySourceMode.TRAKT -> "Trakt"
            LibrarySourceMode.SIMKL -> "SIMKL"
        }
        EstadoMiLista(MiLista.de(e, p, f, v, local = servicio == null, anime = a), f, servicio)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoMiLista())

    init {
        // Los nombres en el idioma del contenido, de la ficha de TMDB: Trakt y SIMKL los dan en inglés. Primero los guardados, y se
        // pide lo que falte. Al cambiar de idioma se empieza otra vez, y lo que venía de camino se tira.
        viewModelScope.launch {
            cambioDeContenido.region.collectLatest { region ->
                val guardados = NombresDeLista(File(contexto.filesDir, region.fichero(NombresDeLista.FICHERO)))
                val fichas = fichas.en(region)
                deTmdb.value = DeTmdb(region, guardados.leer())
                biblioteca.libraryItems.collectLatest { items ->
                    fun faltan() = MiLista.porPedir(items).filter { (clave, _) -> guardados.toca(deTmdb.value?.fichas?.get(clave)) }
                    pedir(faltan(), region, fichas, guardados)
                    // Lo que no ha contestado, una vez más dentro de un poco. Lo que ya tiene nombre espera a otro día.
                    if (faltan().none { (clave, _) -> sinFicha(clave) }) return@collectLatest
                    delay(REINTENTO_MS)
                    pedir(faltan().filter { (clave, _) -> sinFicha(clave) }, region, fichas, guardados)
                }
            }
        }
        // Sin cuenta, lo guardado se pone en el idioma del contenido. Y los carteles de antes de la 1.1.4, que eran los del addon
        // (en inglés), se cambian por los de TMDB.
        viewModelScope.launch {
            cambioDeContenido.region.collectLatest { contenido ->
                biblioteca.sourceMode.first { it == LibrarySourceMode.LOCAL }
                carteles.ponerAlDia(contenido)
            }
        }
        // Series recomendadas terminadas: solo se pregunta a Trakt por los episodios emitidos de las que ya tienen algo
        // visto (una petición por serie, en caché), que en Recomendadas son pocas.
        viewModelScope.launch {
            combine(biblioteca.libraryItems, biblioteca.listTabs) { e, p ->
                val clave = MiLista.recomendadas(p)?.key ?: return@combine emptyList()
                e.filter { it.type == "series" && clave in it.listKeys }
            }.distinctUntilChanged().collectLatest { series ->
                if (series.isEmpty()) return@collectLatest
                val vistos = runCatching { progreso.getWatchedShowEpisodes() }.getOrDefault(emptyMap())
                val terminadas = coroutineScope {
                    series.map { serie ->
                        async {
                            val suyos = MiLista.claves(serie).firstNotNullOfOrNull(vistos::get) ?: return@async null
                            val emitidos = withTimeoutOrNull(15_000) { progreso.getAiredEpisodeOrder(serie.id).first { it.isNotEmpty() } }
                            serie.takeIf { emitidos != null && isFullyWatchedAgainstAiredList(emitidos.toSet(), suyos) }
                        }
                    }.awaitAll().filterNotNull()
                }
                seriesTerminadas.value = terminadas.flatMap(MiLista::claves).toSet()
            }
        }
    }

    fun filtrar(f: FiltroMiLista) { filtro.value = f }

    private fun sinFicha(clave: String) = (deTmdb.value?.fichas?.get(clave)?.cuando ?: 0L) == 0L

    /**
     * Pide las fichas de [titulos] por tandas, en su orden. Cada tanda se enseña y se guarda al llegar, así que ni espera a la
     * lista entera ni se pierde si se sale a mitad; de una en una, la pantalla se repintaría con cada título.
     */
    private suspend fun pedir(titulos: List<Pair<String, LibraryEntry>>, region: RegionContenido, fichas: ClienteTmdbInicio, guardados: NombresDeLista) {
        for (tanda in titulos.chunked(TANDA)) {
            val leidas = coroutineScope {
                tanda.map { (clave, e) -> async { ficha(clave, e, fichas)?.let { clave to it } } }.awaitAll().filterNotNull().toMap()
            }
            if (leidas.isEmpty()) continue
            val juntas = guardados.juntar(deTmdb.value?.fichas.orEmpty(), leidas)
            deTmdb.value = DeTmdb(region, juntas)
            if (leidas.values.any { it.cuando != 0L }) guardados.guardar(juntas)
        }
    }

    /** La ficha de [e]. Si solo trae el id de IMDb, antes se le pregunta a TMDB cuál es el suyo; el título no cambia de id. */
    private suspend fun ficha(clave: String, e: LibraryEntry, fichas: ClienteTmdbInicio): FichaDeLista? = runCatching {
        val id = if (clave.startsWith("imdb:")) tmdb.ensureTmdbId(clave.substringAfterLast(':'), e.type) else clave.substringAfter(':')
        fichas.ficha(if (e.type == "movie") Tipo.PELICULA else Tipo.SERIE, id?.toIntOrNull() ?: return@runCatching null)
    }.getOrNull()?.let { FichaDeLista.de(it, System.currentTimeMillis()) }

    private companion object {
        const val TANDA = 20
        const val REINTENTO_MS = 5_000L
    }
}

private val CAPSULA = RoundedCornerShape(13.dp)

/** Mi lista: barra, filtros, la fila Recomendadas, la rejilla de carteles y una fila por cada otra lista de Trakt. */
@Composable
fun MiListaScreen(onIr: (String) -> Unit, onAbrir: (MetaPreview) -> Unit, onHistorial: () -> Unit, viewModel: MiListaViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsState()
    val abrirMenu = rememberMenuTitulo()
    val focoBarra = remember { FocusRequester() }
    RecordarAlSalir(viewModel.vuelta)
    LaunchedEffect(Unit) { if (!viewModel.vuelta.activa) runCatching { focoBarra.requestFocus() } }

    ConRitmo(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BarraPestanas(Pestana.MI_LISTA, onIr, focoBarra)
            FiltrosMiLista(
                estado.filtro, estado.servicio, estado.filas.total, viewModel::filtrar,
                // Solo Trakt guarda cada vez que se vio algo, con su fecha.
                onHistorial = { viewModel.vuelta.abrir(FILA_HISTORIAL, FILA_HISTORIAL); onHistorial() }.takeIf { estado.servicio == "Trakt" }, vuelta = viewModel.vuelta,
            )
            when {
                estado.filas.total == 0 -> Aviso(MiLista.vacia(estado.filtro, estado.conCuenta))
                else -> RejillaMiLista(estado.filas, viewModel.vuelta, onAbrir, abrirMenu)
            }
        }
    }
}

/**
 * Los carteles de Mi lista. Como las filas del Inicio: la enfocada sube con su título y la de encima desaparece entera (antes, al
 * bajar por la rejilla, Recomendadas quedaba cortada bajo los filtros).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun RejillaMiLista(filas: FilasMiLista, vuelta: VueltaFoco, onAbrir: (MetaPreview) -> Unit, abrirMenu: (ObjetivoAccion) -> Unit) {
    val normal = LocalBringIntoViewSpec.current
    val tamano = tamanoDeCarteles()
    val columnas = tamano.columnas
    val filasLista = remember(filas.lista, columnas) { filas.lista.chunked(columnas) }
    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberFilasArriba()) {
        LazyColumn(contentPadding = PaddingValues(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (filas.recomendadas.isNotEmpty()) item(key = FILA_RECOMENDADAS) {
                val vistas = remember(filas.recomendadas) { filas.recomendadas.map { it.comoVista() } }
                FilaNormal(normal) {
                    FilaCarteles(
                        Frases.miLista.recomendadas, vistas, onFoco = {},
                        onClick = { vuelta.abrir(FILA_RECOMENDADAS, it.id); onAbrir(it) },
                        vuelta = vuelta, claveVuelta = FILA_RECOMENDADAS,
                        onMantener = { abrirMenu(ObjetivoAccion.de(it)) }, conTitulos = true, marcaLista = false,
                    )
                }
            }
            // La clave es el puesto y no sus títulos: con el filtro puesto, un título entra o sale al llegar su ficha de TMDB, y la fila
            // enfocada se quitaba y se perdía el foco.
            itemsIndexed(filasLista, key = { i, _ -> "$FILA_LISTA:$i" }) { i, fila ->
                val titulo = Frases.miLista.miLista.takeIf { i == 0 && (filas.recomendadas.isNotEmpty() || filas.listas.isNotEmpty()) }
                FilaRejilla(titulo, fila, columnas) { e ->
                    val item = remember(e) { e.comoVista() }
                    // Con hueco entre el cartel y el nombre: el cartel crece con el foco y lo tapaba.
                    Column(Modifier.width(tamano.ancho), verticalArrangement = Arrangement.spacedBy(tamano.huecoNombre)) {
                        Cartel(
                            item, onFoco = {}, onClick = {
                                vuelta.abrir(FILA_LISTA, it.id)
                                NavegacionFichas.actual.abrir(it)
                                onAbrir(it)
                            },
                            modifier = Modifier.devolverFoco(vuelta.en(FILA_LISTA) == item.id, vuelta::cumplida, vuelta::alPonerse),
                            onMantener = { abrirMenu(ObjetivoAccion.de(it)) },
                            marcaLista = false,
                        )
                        Text(e.name, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            items(filas.listas, key = { it.clave }) { fila ->
                val vistas = remember(fila.titulos) { fila.titulos.map { it.comoVista() } }
                val id = FILA_LISTA_PERSONAL + fila.clave
                FilaNormal(normal) {
                    FilaCarteles(
                        fila.nombre, vistas, onFoco = {},
                        onClick = { vuelta.abrir(id, it.id); onAbrir(it) },
                        vuelta = vuelta, claveVuelta = id,
                        onMantener = { abrirMenu(ObjetivoAccion.de(it)) }, conTitulos = true, marcaLista = false,
                    )
                }
            }
            huecoFinal()
        }
    }
}

/** Los filtros, la entrada al Historial y, a la derecha, de quién es la lista y cuántos títulos tiene. */
@Composable
internal fun FiltrosMiLista(
    filtro: FiltroMiLista, servicio: String?, total: Int, onFiltrar: (FiltroMiLista) -> Unit, onHistorial: (() -> Unit)? = null, vuelta: VueltaFoco? = null,
) = ConLetraElegida {
    Row(Modifier.fillMaxWidth().padding(horizontal = 50.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FiltroMiLista.entries.forEach { f ->
            PildoraFiltro(f.titulo, f == filtro) { onFiltrar(f) }
        }
        if (onHistorial != null) {
            // No es un filtro: abre otra pantalla.
            Box(Modifier.padding(horizontal = 4.dp).width(0.5.dp).height(14.dp.conLetra()).background(Color.White.copy(alpha = 0.2f)))
            val vuelve = if (vuelta == null) Modifier else Modifier.devolverFoco(vuelta.en(FILA_HISTORIAL) != null, vuelta::cumplida, vuelta::alPonerse)
            PildoraFiltro(Frases.historial.historial, false, vuelve, onHistorial)
        }
        Box(Modifier.weight(1f))
        Text(if (servicio != null) Frases.miLista.tuListaDe(servicio, total) else Frases.miLista.guardadaAqui(total),
            fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f))
    }
}

/** Una píldora de una fila de filtros; [activa], la puesta. */
@Composable
internal fun PildoraFiltro(texto: String, activa: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(CAPSULA),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (activa) ELEGIDO else Color.White.copy(alpha = 0.08f),
            contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Text(texto, Modifier.padding(horizontal = 11.dp, vertical = 5.5.dp), fontSize = EscalaTv.PIE_2,
            fontWeight = if (activa) FontWeight.Bold else FontWeight.SemiBold)
    }
}

@Composable
internal fun Aviso(texto: String) = ConLetraElegida {
    Text(texto, Modifier.fillMaxWidth().padding(top = 80.dp), color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center)
}

private fun LibraryEntry.comoVista() = MetaPreview(
    id = id, type = ContentType.fromString(type), rawType = type, name = name, poster = poster,
    posterShape = posterShape, background = background, logo = logo, description = description,
    releaseInfo = releaseInfo, imdbRating = null, genres = genres,
    ficha = FichaCartel(GenerosCartel.deNombres(genres), releaseInfo?.take(4)?.takeIf { a -> a.length == 4 && a.all(Char::isDigit) }),
)

private const val FILA_LISTA = "lista"
private const val FILA_HISTORIAL = "historial"
private const val FILA_RECOMENDADAS = "recomendadas"
private const val FILA_LISTA_PERSONAL = "lista-personal:"
