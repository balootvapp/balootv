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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import com.nuvio.tv.balootv.ui.ficha.NavegacionFichas
import com.nuvio.tv.balootv.ui.componentes.ELEGIDO

enum class FiltroMiLista(val titulo: String) { TODO("Todo"), PELICULAS("Películas"), SERIES("Series"), ANIME("Anime") }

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
     * [claveCastellano] (true si es anime).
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
                if (titulos.isEmpty()) null else FilaLista(p.key, p.title.trim().ifEmpty { "Lista" }, titulos)
            },
        )
    }

    /** La lista «Recomendadas»: por nombre, sin mayúsculas ni espacios, y la primera en el orden de Trakt (como el móvil). */
    fun recomendadas(pestanas: List<LibraryListTab>): LibraryListTab? =
        pestanas.firstOrNull { it.type == LibraryListTab.Type.PERSONAL && it.title.trim().equals(RECOMENDADAS, ignoreCase = true) }

    /**
     * El id de TMDB con el que se busca el título en castellano (Trakt da el nombre en inglés); null si no lo tiene.
     * La clave es la de [nombres].
     */
    fun claveCastellano(e: LibraryEntry): String? {
        val tmdb = e.tmdbId ?: com.nuvio.tv.balootv.inicio.SinCuenta.tmdbDe(e.id) ?: return null
        return "${if (e.type == "movie") "movie" else "tv"}:$tmdb"
    }

    /** [e] con su título en castellano, si se conoce; un nombre de TMDB en japonés no sustituye al que había. */
    fun enCastellano(e: LibraryEntry, nombres: Map<String, String>): LibraryEntry {
        val nombre = claveCastellano(e)?.let(nombres::get)?.takeIf { it.isNotBlank() } ?: return e
        val elegido = com.nuvio.tv.balootv.catalogo.TituloEspanol.elegir(nombre, e.name.ifBlank { null })
        return if (elegido == e.name) e else e.copy(name = elegido)
    }

    /**
     * [e] con el cartel de TMDB cuando viene de SIMKL. Los carteles de SIMKL salen de otros servidores que los del
     * resto de la app y a quien su operador se los corta le salía Mi lista sin ninguno; el de SIMKL queda de reserva
     * mientras no llega la ficha de TMDB. [carteles] va por [claveCastellano].
     */
    fun conCartel(e: LibraryEntry, carteles: Map<String, String>): LibraryEntry {
        if (e.trackingProviderId != "simkl") return e
        val cartel = claveCastellano(e)?.let(carteles::get)?.takeIf { it.isNotBlank() } ?: return e
        return if (cartel == e.poster) e else e.copy(poster = cartel, rawPosterUrl = cartel)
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
        claveAnime(e)?.let(fichas::get)?.let { return it }
        if (e.mediaCategory.equals("anime", ignoreCase = true)) return true
        return e.type == "series" && e.genres.any { it.lowercase() in ANIMACION }
    }

    /**
     * Con qué se busca la ficha de TMDB para saber si es anime: el id de TMDB ([claveCastellano]) o, si solo hay el de
     * IMDb (lo apuntado desde una ficha de Cinemeta), `imdb:tv:tt…` o `imdb:movie:tt…`.
     */
    fun claveAnime(e: LibraryEntry): String? = claveCastellano(e) ?: (e.imdbId?.takeIf { it.startsWith("tt") }
        ?: com.nuvio.tv.balootv.inicio.SinCuenta.imdbDe(e.id))?.let { "imdb:${if (e.type == "movie") "movie" else "tv"}:$it" }

    /** El aviso cuando no hay nada que enseñar: del filtro elegido si lo hay, de la lista entera si no. */
    fun vacia(filtro: FiltroMiLista, conCuenta: Boolean): String = when (filtro) {
        FiltroMiLista.PELICULAS -> "No hay películas en tu lista."
        FiltroMiLista.SERIES -> "No hay series en tu lista."
        FiltroMiLista.ANIME -> "No hay anime en tu lista."
        FiltroMiLista.TODO ->
            if (conCuenta) "Tu lista está vacía. Añade títulos desde su ficha con «+»."
            else "Tu lista está vacía. Abre una película o una serie y pulsa «Mi lista» para guardarla aquí."
    }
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
    private val titulosTmdb: com.nuvio.tv.balootv.fuentes.ProveedorTitulosTmdb,
) : ViewModel() {
    private val filtro = MutableStateFlow(FiltroMiLista.TODO)
    private val seriesTerminadas = MutableStateFlow<Set<String>>(emptySet())

    /** El cartel abierto, para devolverle el foco al volver de la ficha. */
    val vuelta = VueltaFoco()

    private val visto = combine(progreso.observeWatchedMovieIds(), seriesTerminadas) { p, s -> Visto(p, s) }

    /** Títulos en castellano de TMDB por [MiLista.claveCastellano]; se van rellenando según llegan. */
    private val nombres = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Si cada título es anime según su ficha de TMDB, por [MiLista.claveAnime]. */
    private val fichasAnime = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    private val fichas = com.nuvio.tv.balootv.inicio.ClienteTmdbInicio.deLaApp(contexto)

    /** El cartel de TMDB por [MiLista.claveCastellano], de la misma ficha que da el nombre. */
    private val cartelesTmdb = MutableStateFlow<Map<String, String>>(emptyMap())

    private val entradas = combine(biblioteca.libraryItems, nombres, cartelesTmdb) { e, n, c ->
        e.map { MiLista.conCartel(MiLista.enCastellano(it, n), c) }
    }

    private val entradasConAnime = combine(entradas, fichasAnime) { e, a -> e to a }

    val estado: StateFlow<EstadoMiLista> = combine(entradasConAnime, biblioteca.listTabs, filtro, biblioteca.sourceMode, visto) { (e, a), p, f, modo, v ->
        val servicio = when (modo) {
            LibrarySourceMode.LOCAL -> null
            LibrarySourceMode.TRAKT -> "Trakt"
            LibrarySourceMode.SIMKL -> "SIMKL"
        }
        EstadoMiLista(MiLista.de(e, p, f, v, local = servicio == null, anime = a), f, servicio)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EstadoMiLista())

    init {
        // Los nombres en castellano, de la ficha de TMDB (en caché un día): Trakt los da en inglés.
        viewModelScope.launch {
            biblioteca.libraryItems.collectLatest { items ->
                val faltan = items.mapNotNull { MiLista.claveCastellano(it) }.distinct().filter { it !in fichasAnime.value }
                if (faltan.isEmpty()) return@collectLatest
                val leidas = coroutineScope {
                    faltan.map { clave ->
                        async {
                            val tipo = if (clave.startsWith("movie:")) com.nuvio.tv.balootv.inicio.Tipo.PELICULA else com.nuvio.tv.balootv.inicio.Tipo.SERIE
                            runCatching { fichas.ficha(tipo, clave.substringAfter(':').toInt()) }.getOrNull()?.let { clave to it }
                        }
                    }.awaitAll().filterNotNull()
                }
                val nuevos = leidas.mapNotNull { (clave, f) -> f.titulo.titulo.takeIf { it.isNotBlank() }?.let { clave to it } }.toMap()
                if (nuevos.isNotEmpty()) nombres.value = nombres.value + nuevos
                val carteles = leidas.mapNotNull { (clave, f) -> f.titulo.cartel?.takeIf { it.isNotBlank() }?.let { clave to it } }.toMap()
                if (carteles.isNotEmpty()) cartelesTmdb.value = cartelesTmdb.value + carteles
                if (leidas.isNotEmpty()) fichasAnime.value = fichasAnime.value + leidas.associate { (clave, f) -> clave to f.anime }
            }
        }
        // Lo que solo trae el id de IMDb: TMDB lo busca por él y dice si es anime con la misma regla.
        viewModelScope.launch {
            biblioteca.libraryItems.collectLatest { items ->
                val faltan = items.filter { MiLista.claveCastellano(it) == null }.mapNotNull { MiLista.claveAnime(it) }
                    .distinct().filter { it !in fichasAnime.value }
                if (faltan.isEmpty()) return@collectLatest
                val leidas = coroutineScope {
                    faltan.map { clave ->
                        async {
                            val serie = clave.startsWith("imdb:tv:")
                            val p = runCatching {
                                titulosTmdb.repositorio.peticion(clave.substringAfterLast(':'), esSerie = serie, anio = null, temporada = null, episodio = null)
                            }.getOrNull()
                            // Sin respuesta de TMDB no se apunta nada: se volverá a mirar.
                            p?.takeIf { it.titulos.original != null || it.titulos.en != null }?.let { clave to it.anime }
                        }
                    }.awaitAll().filterNotNull()
                }
                if (leidas.isNotEmpty()) fichasAnime.value = fichasAnime.value + leidas
            }
        }
        // Sin cuenta, los carteles guardados antes de la 1.1.4 eran los del addon (en inglés): se cambian por los de TMDB.
        viewModelScope.launch {
            biblioteca.sourceMode.first { it == LibrarySourceMode.LOCAL }
            carteles.ponerEnCastellano()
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
}

private val CAPSULA = RoundedCornerShape(13.dp)

/** Mi lista: barra, filtros, la fila Recomendadas, la rejilla de carteles y una fila por cada otra lista de Trakt. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MiListaScreen(onIr: (String) -> Unit, onAbrir: (MetaPreview) -> Unit, viewModel: MiListaViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsState()
    val abrirMenu = rememberMenuTitulo()
    val focoBarra = remember { FocusRequester() }
    RecordarAlSalir(viewModel.vuelta)
    LaunchedEffect(Unit) { if (!viewModel.vuelta.activa) runCatching { focoBarra.requestFocus() } }

    ConRitmo(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            BarraPestanas(Pestana.MI_LISTA, onIr, focoBarra)
            FiltrosMiLista(estado.filtro, estado.servicio, estado.filas.total, viewModel::filtrar)
            when {
                estado.filas.total == 0 -> Aviso(MiLista.vacia(estado.filtro, estado.conCuenta))
                // Como las filas del Inicio: la enfocada sube con su título y la de encima desaparece entera (antes, al
                // bajar por la rejilla, Recomendadas quedaba cortada bajo los filtros).
                else -> {
                    val normal = LocalBringIntoViewSpec.current
                    val tamano = tamanoDeCarteles()
                    val columnas = tamano.columnas
                    val filasLista = remember(estado.filas.lista, columnas) { estado.filas.lista.chunked(columnas) }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberFilasArriba()) {
                        LazyColumn(contentPadding = PaddingValues(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            if (estado.filas.recomendadas.isNotEmpty()) item(key = FILA_RECOMENDADAS) {
                                val vistas = remember(estado.filas.recomendadas) { estado.filas.recomendadas.map { it.comoVista() } }
                                FilaNormal(normal) {
                                    FilaCarteles(
                                        "Recomendadas", vistas, onFoco = {},
                                        onClick = { viewModel.vuelta.abrir(FILA_RECOMENDADAS, it.id); onAbrir(it) },
                                        vuelta = viewModel.vuelta, claveVuelta = FILA_RECOMENDADAS,
                                        onMantener = { abrirMenu(ObjetivoAccion.de(it)) }, conTitulos = true, marcaLista = false,
                                    )
                                }
                            }
                            itemsIndexed(filasLista, key = { _, fila -> fila.joinToString { "${it.type}:${it.id}" } }) { i, fila ->
                                val titulo = "Mi lista".takeIf { i == 0 && (estado.filas.recomendadas.isNotEmpty() || estado.filas.listas.isNotEmpty()) }
                                FilaRejilla(titulo, fila, columnas) { e ->
                                    val item = remember(e) { e.comoVista() }
                                    // Con hueco entre el cartel y el nombre: el cartel crece con el foco y lo tapaba.
                                    Column(Modifier.width(tamano.ancho), verticalArrangement = Arrangement.spacedBy(tamano.huecoNombre)) {
                                        Cartel(
                                            item, onFoco = {}, onClick = {
                                                viewModel.vuelta.abrir(FILA_LISTA, it.id)
                                                NavegacionFichas.actual.abrir(it)
                                                onAbrir(it)
                                            },
                                            modifier = Modifier.devolverFoco(viewModel.vuelta.en(FILA_LISTA) == item.id, viewModel.vuelta::cumplida, viewModel.vuelta::alPonerse),
                                            onMantener = { abrirMenu(ObjetivoAccion.de(it)) },
                                            marcaLista = false,
                                        )
                                        Text(e.name, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            items(estado.filas.listas, key = { it.clave }) { fila ->
                                val vistas = remember(fila.titulos) { fila.titulos.map { it.comoVista() } }
                                val id = FILA_LISTA_PERSONAL + fila.clave
                                FilaNormal(normal) {
                                    FilaCarteles(
                                        fila.nombre, vistas, onFoco = {},
                                        onClick = { viewModel.vuelta.abrir(id, it.id); onAbrir(it) },
                                        vuelta = viewModel.vuelta, claveVuelta = id,
                                        onMantener = { abrirMenu(ObjetivoAccion.de(it)) }, conTitulos = true, marcaLista = false,
                                    )
                                }
                            }
                            huecoFinal()
                        }
                    }
                }
            }
        }
    }
}

/** Los filtros, y a la derecha de quién es la lista y cuántos títulos tiene. */
@Composable
internal fun FiltrosMiLista(filtro: FiltroMiLista, servicio: String?, total: Int, onFiltrar: (FiltroMiLista) -> Unit) = ConLetraElegida {
    Row(Modifier.fillMaxWidth().padding(horizontal = 50.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        FiltroMiLista.entries.forEach { f ->
            val activo = f == filtro
            Surface(
                onClick = { onFiltrar(f) },
                shape = ClickableSurfaceDefaults.shape(CAPSULA),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (activo) ELEGIDO else Color.White.copy(alpha = 0.08f),
                    contentColor = Color.White,
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            ) {
                Text(f.titulo, Modifier.padding(horizontal = 11.dp, vertical = 5.5.dp), fontSize = EscalaTv.PIE_2,
                    fontWeight = if (activo) FontWeight.Bold else FontWeight.SemiBold)
            }
        }
        Box(Modifier.weight(1f))
        Text(if (servicio != null) "Tu lista de ${servicio} · ${total} títulos" else "Guardada en este dispositivo · ${total} títulos",
            fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f))
    }
}

@Composable
private fun Aviso(texto: String) = ConLetraElegida {
    Text(texto, Modifier.fillMaxWidth().padding(top = 80.dp), color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center)
}

private fun LibraryEntry.comoVista() = MetaPreview(
    id = id, type = ContentType.fromString(type), rawType = type, name = name, poster = poster,
    posterShape = posterShape, background = background, logo = logo, description = description,
    releaseInfo = releaseInfo, imdbRating = null, genres = genres,
    ficha = FichaCartel(GenerosCartel.deNombres(genres), releaseInfo?.take(4)?.takeIf { a -> a.length == 4 && a.all(Char::isDigit) }),
)

private const val FILA_LISTA = "lista"
private const val FILA_RECOMENDADAS = "recomendadas"
private const val FILA_LISTA_PERSONAL = "lista-personal:"
