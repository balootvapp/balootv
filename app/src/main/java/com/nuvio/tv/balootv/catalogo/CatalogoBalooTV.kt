package com.nuvio.tv.balootv.catalogo

import android.content.Context
import androidx.compose.runtime.snapshotFlow
import com.nuvio.tv.balootv.carteles.FichaCartel
import com.nuvio.tv.balootv.carteles.GenerosCartel
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ReglaFalta
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.textos.FrasesCatalogo
import com.nuvio.tv.balootv.ui.ReglaVisto
import com.nuvio.tv.balootv.ui.VistoEnCarteles
import com.nuvio.tv.data.remote.api.TraktApi
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.AddonResource
import com.nuvio.tv.domain.model.CatalogDescriptor
import com.nuvio.tv.domain.model.CatalogExtra
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.InsigniaPlataforma
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import dagger.hilt.EntryPoint
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

/** El título de una fila en el idioma de ahora, por su [Fila.id]: el que lleva puesto es del idioma con que se cargó. */
fun CatalogRow.tituloDeAhora(): String = Frases.catalogo.tituloDeFila(catalogId) ?: catalogName

/** Una fila de una pestaña y cómo seguirla ([CatalogoBalooTV.mas]); [siguiente] null si ya no hay más. */
data class FilaPestana(val fila: CatalogRow, val siguiente: Siguiente?)

/**
 * Cómo seguir una fila: la próxima página de TMDB (null si no hay más), lo ya pedido que aún no ha salido en ella y el idioma del
 * contenido con el que se cargó, para no alargarla con títulos de otro.
 */
class Siguiente internal constructor(
    internal val pagina: Int?,
    internal val reserva: List<Titulo>,
    internal val contenido: RegionContenido = RegionContenido.CASTELLANO,
)

/** De dónde salen, en un idioma del contenido, las filas que no son de `discover`, los carteles del anime y las búsquedas. */
class FuentesCatalogo(
    val masVisto: FuenteMasVisto = FuenteMasVisto.NINGUNA,
    val anime: FuenteAnime = FuenteAnime.NINGUNA,
    val carteles: CartelesAnime? = null,
    /** Con el que se busca, en su idioma; null, el del catálogo. */
    val tmdb: FuenteTmdb? = null,
    /** Solo en latino: los carteles de España que dicen otro nombre. */
    val latinos: CartelesLatinos? = null,
)

/**
 * Addon de catálogo de BalooTV, dentro de la app (como los servidores de NuvioTV): las filas de Películas, Series y
 * Anime y la búsqueda, desde TMDB, «Lo más visto» desde Trakt ([FuenteMasVisto]) y las de Anime desde
 * AniList ([FuenteAnime]), con TMDB y Trakt de respaldo.
 * Los títulos llevan id `tmdb:<id>`; la ficha ya sabe convertirlo a IMDb.
 *
 * Qué filas son, su idioma y su país los dice el [contenido]. Cada carga lo mira una vez, al empezar, y acaba con él aunque cambie a
 * mitad. Quien recarga al cambiar pasa el suyo (`conContenido`) y tira lo que llegue de otro.
 */
class CatalogoBalooTV(
    private val tmdb: FuenteTmdb,
    private val hoy: () -> LocalDate = LocalDate::now,
    /** Ajustes › Catálogo (sin tocar en las pruebas que no lo usan). */
    private val ajustes: () -> AjustesCatalogo = { AjustesCatalogo() },
    private val masVisto: FuenteMasVisto = FuenteMasVisto.NINGUNA,
    /** Las filas de Anime de AniList; sin ella (o si no llega), su respaldo de TMDB y Trakt. */
    anime: FuenteAnime = FuenteAnime.NINGUNA,
    /** Los carteles en castellano o en inglés del anime; sin ellos, el de TMDB (que en el anime suele ser el japonés). */
    carteles: CartelesAnime? = null,
    /** Lo visto ahora mismo, con las claves de [ReglaVisto.clave] (películas vistas y series terminadas). */
    private val vistos: () -> Set<String> = { emptySet() },
    /** Cómo se ve ahora el contenido. [masVisto], [anime] y [carteles] son los del castellano. */
    private val contenido: () -> RegionContenido = { RegionContenido.CASTELLANO },
    /** Espera a que [contenido] sea el guardado, al abrir la app. */
    private val esperarContenido: suspend () -> Unit = {},
    /** Las fuentes de las demás regiones; no se hacen hasta que hacen falta. */
    enOtras: (RegionContenido) -> FuentesCatalogo = { FuentesCatalogo() },
) {
    private val castellanas = FuentesCatalogo(masVisto, anime, carteles)
    private val latinas by lazy { enOtras(RegionContenido.LATINO) }
    private val inglesas by lazy { enOtras(RegionContenido.INGLES) }

    private fun fuentes(c: RegionContenido): FuentesCatalogo = when (c) {
        RegionContenido.LATINO -> latinas
        RegionContenido.INGLES -> inglesas
        else -> castellanas
    }

    /** Los carteles del anime en el idioma en que se ve ahora el contenido. */
    val carteles: CartelesAnime? get() = fuentes(contenido()).carteles

    /** Lo mirado de los carteles de España, si el contenido se ve en latino; si no, null. */
    val latinos: CartelesLatinos? get() = fuentes(contenido()).latinos

    private suspend fun contenidoAhora(): RegionContenido {
        esperarContenido()
        return contenido()
    }

    /** El addon ya hecho, con el catálogo de textos y el contenido con los que se hizo: solo se rehace si cambia alguno. */
    private var addonHecho: Triple<FrasesCatalogo, RegionContenido, Addon>? = null

    val addon: Addon
        get() {
            val frases = Frases.catalogo
            val c = contenido()
            addonHecho?.takeIf { it.first === frases && it.second == c }?.let { return it.third }
            return crearAddon(frases, c).also { addonHecho = Triple(frases, c, it) }
        }

    private fun crearAddon(frases: FrasesCatalogo, contenido: RegionContenido): Addon = Addon(
        id = ADDON_ID,
        name = "BalooTV",
        version = "1",
        description = when (contenido) {
            RegionContenido.LATINO -> frases.descripcionLatino
            RegionContenido.INGLES -> frases.descripcionEstadosUnidos
            else -> frases.descripcion
        },
        logo = null,
        baseUrl = BASE_URL,
        // Todas las filas se pueden pedir por id; ninguna sale en el Inicio, que es de ideas de Trakt (balootv.inicio).
        catalogs = ConfigCatalogo.filas(contenido).map { fila ->
            CatalogDescriptor(
                type = clase(fila.tipo),
                id = fila.id,
                name = fila.titulo,
                extra = listOf(CatalogExtra(name = "skip")),
                showInHome = false,
                hasExplicitShowInHome = true,
            )
        } + listOf(
            busqueda(BUSCAR_PELICULAS, ContentType.MOVIE, frases.peliculas),
            busqueda(BUSCAR_SERIES, ContentType.SERIES, frases.series),
        ),
        types = listOf(ContentType.MOVIE, ContentType.SERIES),
        resources = listOf(AddonResource(name = "catalog", types = emptyList(), idPrefixes = null)),
    )

    /**
     * Una pestaña entera ([Portada]): sus filas a la vez, sin repetidos hacia abajo en las de arriba y sin las vacías.
     * Con [plataformaId], las filas de TMDB se filtran por ella y «Lo más visto del mes» es lo que está en ella
     * ([FuenteMasVisto.enPlataforma]). Esa y las temáticas solo salen entonces si llegan a [MINIMO_PLATAFORMA] títulos.
     */
    suspend fun portada(
        portada: Portada, plataformaId: Int?, conAjustes: AjustesCatalogo? = null, conContenido: RegionContenido? = null,
    ): List<CatalogRow> = pestana(portada, plataformaId, conAjustes, conContenido).map { it.fila }

    /** Va preparando por detrás «Lo más visto del mes» por plataforma de una pestaña ([FuenteMasVisto.prepararPlataformas]). */
    suspend fun prepararMasVisto(portada: Portada, conAjustes: AjustesCatalogo? = null, conContenido: RegionContenido? = null): Job? {
        val c = conContenido ?: contenidoAhora()
        return ConfigCatalogo.filas(portada, hoy(), conAjustes ?: ajustes(), c).firstOrNull { it.masVisto && !it.sinPlataformas }
            ?.let { fuentes(c).masVisto.prepararPlataformas(it.tipo) }
    }

    /**
     * Como [portada], y con lo que hace falta para seguir cada fila ([mas]). Las filas de una lista cerrada (AniList, lo
     * más visto de Trakt) salen enteras; las de TMDB, con [POR_PAGINA] y lo demás para cuando el foco se acerque al final.
     */
    suspend fun pestana(
        portada: Portada, plataformaId: Int?, conAjustes: AjustesCatalogo? = null, conContenido: RegionContenido? = null,
    ): List<FilaPestana> = coroutineScope {
        val a = conAjustes ?: ajustes()
        val c = carga(conContenido ?: contenidoAhora(), plataformaId, a)
        val elegida = c.elegida
        // Una sola foto para toda la carga: si lo visto cambia a mitad, las filas no se contradicen.
        val fuera = fueraPorVisto(a)
        val leidos = async { c.fuentes.carteles?.cargar() }
        val pedidas = ConfigCatalogo.filas(portada, hoy(), a, c.contenido).map { f ->
            async { f to runCatching { titulos(f, 0, c, if (f.sinRepetir) CON_MARGEN else POR_PAGINA, fuera) }.getOrNull() }
        }.awaitAll()
        leidos.await()
        val porId = pedidas.associate { (f, p) -> f.id to p }
        val enteras = pedidas.filter { (_, p) -> p?.cerrada == true }.map { (f, _) -> f.id }.toSet()
        fun minimo(f: Fila) = if ((f.masVisto || f.tematica) && elegida != null && !f.sinPlataformas) MINIMO_PLATAFORMA else 1
        // La que se queda corta se vacía antes de quitar repetidos: si no, sus títulos faltaban también en Estrenos.
        val conMinimo = pedidas.map { (f, p) -> f to p?.titulos.orEmpty().let { t -> if (t.size >= minimo(f)) t else emptyList() } }
        ReglasPortada.sinRepetidos(conMinimo, POR_PAGINA, enteras)
            .filter { (f, t) -> t.size >= minimo(f) }
            .map { (f, t) ->
                val p = porId[f.id]
                val enFila = t.mapTo(HashSet()) { it.tmdbId }
                // Lo pedido que no ha cabido (o que ya sale arriba) se guarda: al seguir la fila sale primero, si no se repite.
                val reserva = p?.titulos.orEmpty().filter { it.tmdbId !in enFila }
                val siguiente = Siguiente(p?.siguiente, reserva, c.contenido).takeIf { it.pagina != null || it.reserva.isNotEmpty() }
                FilaPestana(fila(f, t, c, 1, siguiente != null), siguiente)
            }
    }

    /**
     * Más títulos de una fila de una pestaña, cuando el foco se acerca a su final: primero lo ya pedido que no cupo y, si
     * no basta, las páginas siguientes de TMDB, con los mismos filtros y sin lo que ya enseña la fila ni, si es de las que
     * no repiten, lo que enseñan las otras [otras] que tampoco repiten. Como mucho [TOPE_FILA] títulos por fila.
     * Con «Ocultar lo ya visto», tampoco lo visto; lo que la fila ya enseña se queda. Sigue en el idioma con el que se cargó.
     * Devuelve la fila alargada; null si TMDB falla y no ha llegado nada (se puede volver a pedir).
     */
    suspend fun mas(fila: FilaPestana, otras: List<CatalogRow>, plataformaId: Int?, conAjustes: AjustesCatalogo? = null): FilaPestana? {
        val sigue = fila.siguiente ?: return fila
        val f = ConfigCatalogo.fila(fila.fila.catalogId) ?: return fila.copy(siguiente = null)
        val a = conAjustes ?: ajustes()
        val c = carga(sigue.contenido, plataformaId, a)
        val ocupados = fila.fila.items.mapTo(HashSet()) { it.id }
        if (f.sinRepetir) {
            val tambien = ConfigCatalogo.filas(c.contenido).filter { it.sinRepetir }.map { it.id }.toSet()
            otras.filter { it.catalogId != f.id && it.catalogId in tambien && it.type == fila.fila.type }
                .forEach { o -> o.items.forEach { ocupados += it.id } }
        }
        val fuera = fueraPorVisto(a)
        val nuevos = ArrayList<Titulo>()
        fun anadir(titulos: List<Titulo>) = titulos.forEach { t -> if (!visto(t, fuera) && ocupados.add("tmdb:${t.tmdbId}")) nuevos += t }
        anadir(sigue.reserva)
        var pagina = sigue.pagina
        var pedidas = 0
        // Hasta tener una tanda; si los filtros lo quitan todo, unas páginas más, para no dejar el foco esperando al final.
        while (pagina != null && (nuevos.size < POR_TANDA && pedidas < PAGINAS_POR_TANDA || nuevos.isEmpty() && pedidas < PAGINAS_SIN_NADA)) {
            val r = paginaTmdb(f, pagina, c) ?: if (nuevos.isEmpty()) return null else break
            pedidas++
            anadir(r.titulos)
            pagina = if (r.hayMas) pagina + 1 else null
        }
        val caben = (TOPE_FILA - fila.fila.items.size).coerceAtLeast(0)
        val anadidos = nuevos.take(caben)
        if (Portada.ANIME in f.portadas) c.fuentes.carteles?.pedirLuego(anadidos)
        val llena = fila.fila.items.size + anadidos.size >= TOPE_FILA
        val siguiente = Siguiente(pagina, emptyList(), c.contenido).takeIf { pagina != null && !llena }
        val items = fila.fila.items + anadidos.map { vista(it, c.elegida.takeUnless { f.sinPlataformas }, c.fuentes.carteles) }
        return FilaPestana(fila.fila.copy(items = items, hasMore = siguiente != null), siguiente)
    }

    /** Los ids de las filas de [portada] que tocan hoy: si cambian (empieza o acaba una temporada), hay que volver a cargarla. */
    fun deHoy(portada: Portada, conAjustes: AjustesCatalogo, conContenido: RegionContenido? = null): List<String> =
        ConfigCatalogo.filas(portada, hoy(), conAjustes, conContenido ?: contenido()).map { it.id }

    /**
     * La fila de temporada de hoy para el Inicio: la de Películas, si no se ha apagado en Ajustes. null si hoy no hay
     * ninguna; vacía si TMDB no responde.
     */
    suspend fun deTemporada(conAjustes: AjustesCatalogo, conContenido: RegionContenido? = null): CatalogRow? {
        val c = carga(conContenido ?: contenidoAhora(), null, conAjustes)
        val f = ConfigCatalogo.filas(Portada.PELICULAS, hoy(), conAjustes, c.contenido).firstOrNull { it.temporada != null } ?: return null
        val r = titulos(f, 0, c, POR_PAGINA, fueraPorVisto(conAjustes))
        return fila(f, r.titulos.take(POR_PAGINA), c, 1, r.hayMas)
    }

    /** Lo que «Ocultar lo ya visto» quita ahora; con el ajuste apagado, nada. */
    private fun fueraPorVisto(ajustes: AjustesCatalogo): Set<String> = if (ajustes.ocultarVistos) vistos() else emptySet()

    private fun visto(t: Titulo, fuera: Set<String>) =
        fuera.isNotEmpty() && ReglaVisto.clave(t.tipo == TipoFila.PELICULA, "tmdb:${t.tmdbId}") in fuera

    /**
     * Espera a que en [filas] haya algo ya visto y a que lo visto lleve un momento quieto. Al arrancar, lo visto llega a
     * trozos (disco, Trakt o SIMKL) y unas filas cargadas antes se quedaron con títulos que «Ocultar lo ya visto» quita.
     * Falso si en [TOPE_VISTOS_MS] no ha llegado: lo que se vea más tarde ya no es del arranque.
     */
    @OptIn(FlowPreview::class)
    suspend fun esperarVistosEn(filas: List<CatalogRow>): Boolean = withTimeoutOrNull(TOPE_VISTOS_MS) {
        snapshotFlow { vistos() }.debounce(REPOSO_VISTOS_MS)
            .first { v -> filas.any { f -> f.items.any { ReglaVisto.contiene(v, it) } } }
    } != null

    /** Una página de una fila o de una búsqueda. Si TMDB no responde, la fila sale vacía y sin más páginas. */
    suspend fun fila(catalogId: String, tipo: String, skip: Int, extra: Map<String, String>, conAjustes: AjustesCatalogo? = null): CatalogRow {
        val ajustes = conAjustes ?: ajustes()
        if (catalogId == BUSCAR_PELICULAS || catalogId == BUSCAR_SERIES) return buscar(catalogId, skip, extra["search"].orEmpty())
        // Un id de una fila que ya no existe (las de antes de la 1.1.10) sale vacía, sin romper nada.
        val fila = ConfigCatalogo.fila(catalogId) ?: return vacia(catalogId, catalogId, tipo, skip)
        val pagina = skip / POR_PAGINA + 1
        val c = carga(contenidoAhora(), extra["plataforma"]?.toIntOrNull(), ajustes)
        val r = titulos(fila, pagina - 1, c, POR_PAGINA)
        c.fuentes.carteles?.cargar()
        return fila(fila, r.titulos, c, pagina, r.hayMas)
    }

    /** Con qué se hace una carga, de principio a fin. */
    private class Carga(val contenido: RegionContenido, val fuentes: FuentesCatalogo, val elegida: Plataforma?, val ajustes: AjustesCatalogo) {
        val region: RegionContenido get() = contenido
    }

    private fun carga(contenido: RegionContenido, plataformaId: Int?, ajustes: AjustesCatalogo) =
        Carga(contenido, fuentes(contenido), plataformaId?.let { ConfigCatalogo.plataforma(it, contenido) }, ajustes)

    /**
     * Lo que da una fuente para una fila: [siguiente] es la próxima página de TMDB (null si no hay más) y [cerrada], que
     * es una lista entera (AniList, Trakt) sin más páginas.
     */
    private class Pagina(val titulos: List<Titulo>, val hayMas: Boolean, val siguiente: Int? = null, val cerrada: Boolean = false)

    /**
     * Los [cuantos] títulos de la página [indice] (desde 0) de [fila]: en Anime, de AniList si llega; de Trakt si es «Lo
     * más visto»; si no, de las páginas de TMDB que hagan falta (20 por página). Fuera lo que no está en castellano y, en
     * Series, el anime. Y fuera lo visto ([vistos]): las de TMDB se rellenan con sus páginas siguientes.
     */
    private suspend fun titulos(
        fila: Fila, indice: Int, c: Carga, cuantos: Int, vistos: Set<String> = emptySet(),
    ): Pagina =
        sinVistos(fila, deFuente(fila, indice, c, cuantos), c, vistos).also { p ->
            // Los carteles del anime se buscan por detrás; esta vez sale lo ya sabido y, si no, el de siempre.
            if (Portada.ANIME in fila.portadas) c.fuentes.carteles?.pedirLuego(p.titulos)
        }

    /**
     * [p] sin lo que está en [vistos]. Si la fila sigue en TMDB, se piden páginas hasta tener los títulos que había (como
     * mucho [PAGINAS_SIN_NADA] más); las listas cerradas se quedan más cortas.
     */
    private suspend fun sinVistos(fila: Fila, p: Pagina, c: Carga, vistos: Set<String>): Pagina {
        val quedan = p.titulos.filterNot { visto(it, vistos) }
        if (quedan.size == p.titulos.size) return p
        val titulos = quedan.toMutableList()
        val ids = titulos.mapTo(HashSet()) { it.tmdbId }
        var pagina = p.siguiente
        var pedidas = 0
        while (pagina != null && titulos.size < p.titulos.size && pedidas < PAGINAS_SIN_NADA) {
            // Si TMDB falla aquí, la fila sale con lo que hay y se sigue por esa página al llegar a su final.
            val r = paginaTmdb(fila, pagina, c) ?: break
            pedidas++
            r.titulos.forEach { t -> if (!visto(t, vistos) && ids.add(t.tmdbId)) titulos += t }
            pagina = if (r.hayMas) pagina + 1 else null
        }
        return Pagina(titulos, if (p.cerrada) p.hayMas else pagina != null, pagina, p.cerrada)
    }

    private suspend fun deFuente(fila: Fila, indice: Int, c: Carga, cuantos: Int): Pagina {
        val masVisto = c.fuentes.masVisto
        val elegida = c.elegida
        val enAnime = Portada.ANIME in fila.portadas
        // Las listas cerradas (AniList, Trakt) salen enteras, hasta el tope; no tienen más páginas.
        fila.aniList?.let { lista ->
            if (indice > 0) return Pagina(emptyList(), false)
            c.fuentes.anime.lista(lista)?.takeIf { it.isNotEmpty() }?.let { return Pagina(it.take(TOPE_FILA), false, cerrada = true) }
        }
        if (fila.masVisto) {
            if (indice > 0) return Pagina(emptyList(), false)
            // Lo que ya está en una plataforma se puede ver en casa: «sin estreno digital» no quita nada.
            if (elegida != null && !fila.sinPlataformas) {
                return Pagina(masVisto.enPlataforma(fila.tipo, elegida.id).take(TOPE_FILA), false, cerrada = true)
            }
            if (enAnime) return Pagina(masVisto.animeDelMes().orEmpty().take(TOPE_FILA), false, cerrada = true)
            val digital = ConfigCatalogo.sinEstrenoDigital(fila, c.ajustes)
            val lista = masVisto.delMes(fila.tipo).orEmpty().filter { !digital || it.estrenoDigital == true }
            return Pagina(lista.take(TOPE_FILA), false, cerrada = true)
        }
        val porPagina = (cuantos + TMDB_POR_PAGINA - 1) / TMDB_POR_PAGINA
        val primera = indice * porPagina + 1
        return coroutineScope {
            // «De esta temporada» sin AniList pone delante lo más visto de anime de Trakt que se emite ahora.
            val deTrakt = if (fila.temporadaAnime) async { masVisto.animeDelMes() } else null
            val paginas = (primera until primera + porPagina).map { n -> async { paginaTmdb(fila, n, c) } }.awaitAll()
            val titulos = paginas.flatMap { it?.titulos.orEmpty() }.distinctBy { it.tmdbId }
            val resultado = if (deTrakt != null) ReglasPortada.temporadaAnime(deTrakt.await(), titulos, hoy()) else titulos
            val hayMas = paginas.last()?.hayMas ?: false
            Pagina(resultado.take(cuantos), hayMas, siguiente = if (hayMas) primera + porPagina else null)
        }
    }

    private class PaginaTmdb(val titulos: List<Titulo>, val hayMas: Boolean)

    /**
     * La página [n] de TMDB de una fila, ya filtrada: fuera lo que no está en castellano y, en Series, el anime. [hayMas]
     * mira la página sin filtrar (TMDB da 20 mientras tiene más). null si TMDB falla.
     */
    private suspend fun paginaTmdb(fila: Fila, n: Int, c: Carga): PaginaTmdb? {
        val enAnime = Portada.ANIME in fila.portadas
        val parametros = ConfigCatalogo.parametros(fila, c.elegida, n, hoy(), c.ajustes, c.contenido)
        val r = tmdb.descubrir(fila.tipo, parametros) ?: return null
        val propios = if (enAnime || fila.tipo != TipoFila.SERIE) r else r.filterNot(ReglasPortada::esAnime)
        val todos = when {
            c.region.vueltas.isNotEmpty() -> conLoQueFalta(c.region, propios, ReglaFalta::algo) { tmdb.descubrir(fila.tipo, parametros + ("language" to it)) }
            fila.sinPlataformas -> sinJapones(fila, parametros, propios)
            else -> propios
        }
        val salen = todos.filter(ReglasPortada::enCastellano)
        c.fuentes.latinos?.mirar(salen) { tmdb.descubrir(fila.tipo, parametros + ("language" to RegionContenido.ESPANA)) }
        return PaginaTmdb(salen, r.size >= TMDB_POR_PAGINA)
    }

    private fun fila(fila: Fila, titulos: List<Titulo>, c: Carga, pagina: Int, hayMas: Boolean) = CatalogRow(
        addonId = ADDON_ID,
        addonName = addon.name,
        addonBaseUrl = BASE_URL,
        catalogId = fila.id,
        // El de ahora. Quien lo pinte y pueda cambiar de idioma con la fila puesta, con [tituloDeAhora].
        catalogName = fila.titulo,
        type = clase(fila.tipo),
        // Con una plataforma elegida, su logo ya viene puesto; sin ella, lo busca cada cartel (LogosDePlataforma), poco a
        // poco y guardado, para no frenar la fila.
        items = titulos.map { vista(it, c.elegida.takeUnless { fila.sinPlataformas }, c.fuentes.carteles) },
        hasMore = hayMas,
        currentPage = pagina - 1,
        supportsSkip = true,
        skipStep = POR_PAGINA,
        nextSkip = pagina * POR_PAGINA,
    )

    /**
     * Anime sin traducción española: TMDB devuelve el título japonés. Se pide la misma página en inglés (una
     * consulta más, con la misma caché) y se usa ese título solo para los que vienen en japonés. En latino ya lo hace
     * [conLoQueFalta].
     */
    private suspend fun sinJapones(fila: Fila, parametros: Map<String, String>, titulos: List<Titulo>): List<Titulo> {
        if (titulos.none { TituloEspanol.esJapones(it.nombre) }) return titulos
        val enIngles = tmdb.descubrir(fila.tipo, parametros + ("language" to "en-US")).orEmpty().associate { it.tmdbId to it.nombre }
        return titulos.map { t -> t.copy(nombre = TituloEspanol.elegir(t.nombre, enIngles[t.tmdbId])) }
    }

    /**
     * Lo que encuentra TMDB para [texto] en películas o en series ([series]), lo conocido primero y solo con cartel;
     * null si TMDB falla (no es lo mismo que no encontrar nada: el buscador mantiene lo que ya enseñaba).
     */
    suspend fun buscarTitulos(series: Boolean, texto: String, conContenido: RegionContenido? = null): List<MetaPreview>? {
        val c = fuentes(conContenido ?: contenidoAhora())
        return buscar(if (series) TipoFila.SERIE else TipoFila.PELICULA, texto, 1, c)?.let(::encontrados)?.map { vista(it, null, c.carteles) }
    }

    private suspend fun buscar(tipo: TipoFila, texto: String, pagina: Int, c: FuentesCatalogo): List<Titulo>? {
        val suyo = c.tmdb ?: tmdb
        return suyo.buscar(tipo, texto, pagina)?.also { t -> c.latinos?.mirar(t, texto) { suyo.buscarEnEspana(tipo, texto, pagina) } }
    }

    // TMDB ordena por parecido del título; lo útil en la tele es lo conocido primero, y sin cartel no sirve.
    private fun encontrados(lista: List<Titulo>) = lista.filter { it.poster != null }.sortedByDescending { it.popularidad ?: 0.0 }

    private suspend fun buscar(catalogId: String, skip: Int, texto: String): CatalogRow {
        val tipo = if (catalogId == BUSCAR_SERIES) TipoFila.SERIE else TipoFila.PELICULA
        val pagina = skip / TMDB_POR_PAGINA + 1
        val c = fuentes(contenidoAhora())
        val encontrados = buscar(tipo, texto, pagina, c).orEmpty()
        val titulos = encontrados(encontrados)
        return CatalogRow(
            addonId = ADDON_ID,
            addonName = addon.name,
            addonBaseUrl = BASE_URL,
            catalogId = catalogId,
            catalogName = if (tipo == TipoFila.SERIE) Frases.catalogo.series else Frases.catalogo.peliculas,
            type = clase(tipo),
            items = titulos.map { vista(it, null, c.carteles) },
            hasMore = encontrados.size >= TMDB_POR_PAGINA,
            currentPage = pagina - 1,
            supportsSkip = true,
            skipStep = TMDB_POR_PAGINA,
            nextSkip = pagina * TMDB_POR_PAGINA,
            extraArgs = mapOf("search" to texto),
        )
    }

    private fun vacia(catalogId: String, nombre: String, tipo: String, skip: Int) = CatalogRow(
        addonId = ADDON_ID, addonName = addon.name, addonBaseUrl = BASE_URL, catalogId = catalogId,
        catalogName = nombre, type = ContentType.fromString(tipo), items = emptyList(), hasMore = false,
        nextSkip = skip,
    )

    private fun vista(t: Titulo, plataforma: Plataforma?, carteles: CartelesAnime?) = MetaPreview(
        id = "tmdb:${t.tmdbId}",
        type = clase(t.tipo),
        name = t.nombre,
        poster = (carteles?.ruta(t.tipo, t.tmdbId) ?: t.poster)?.let { "$IMAGENES/w342$it" },
        posterShape = PosterShape.POSTER,
        background = t.fondo?.let { "$IMAGENES/w1280$it" },
        logo = null,
        description = t.sinopsis,
        releaseInfo = t.fecha?.take(4),
        // La nota de TMDB no se muestra: la que se enseña es la de IMDb, al enfocar (NotaImdb).
        imdbRating = null,
        // Solo se marca la animación (género 16 de TMDB): con el idioma original basta para separar el anime. Es una marca que lee
        // `Resultados.esAnime`, no un texto que se enseñe: no cambia de idioma.
        genres = if (16 in t.generos) listOf("Animación") else emptyList(),
        language = t.idiomaOriginal,
        released = t.fecha,
        voteCount = t.votos,
        plataforma = plataforma?.let { InsigniaPlataforma(it.nombre, "$IMAGENES/w92${it.logo}") },
        ficha = FichaCartel(GenerosCartel.deIds(t.generos), t.fecha?.take(4)?.takeIf { it.length == 4 }, t.nota?.toFloat()?.takeIf { it > 0f }),
    )

    private fun busqueda(id: String, tipo: ContentType, nombre: String) = CatalogDescriptor(
        type = tipo,
        id = id,
        name = nombre,
        extra = listOf(CatalogExtra(name = "search", isRequired = true), CatalogExtra(name = "skip")),
    )

    private fun clase(tipo: TipoFila) = if (tipo == TipoFila.SERIE) ContentType.SERIES else ContentType.MOVIE

    companion object {
        const val BASE_URL = "balootv://catalogo"
        const val ADDON_ID = "balootv.catalogo"
        const val BUSCAR_PELICULAS = "buscar-peliculas"
        const val BUSCAR_SERIES = "buscar-series"
        /** Títulos que enseña cada fila. */
        const val POR_PAGINA = 40
        /** Lo que se pide a las filas de arriba para que, al quitar los repetidos, no se queden cortas. */
        const val CON_MARGEN = 60
        /** Lo que se le pide a Trakt de lo más visto del mes, de cada tipo. */
        const val MAS_VISTO_TRAKT = 60
        /** Con menos títulos, «Lo más visto del mes» y las filas temáticas de una plataforma no salen. */
        const val MINIMO_PLATAFORMA = 5
        /**
         * Tope de títulos de una fila de una pestaña, por seguridad: la fila solo compone lo que está en pantalla, pero
         * cada título guardado ocupa memoria y TMDB tiene cientos de páginas.
         */
        const val TOPE_FILA = 200
        /** Lo que se añade a una fila cada vez que el foco se acerca a su final (una página de TMDB). */
        const val POR_TANDA = 20
        /** Páginas de TMDB que se piden como mucho por tanda; si los filtros lo quitan todo, hasta [PAGINAS_SIN_NADA]. */
        private const val PAGINAS_POR_TANDA = 2
        private const val PAGINAS_SIN_NADA = 5
        /** Lo que tiene que llevar quieto lo visto para darlo por llegado. */
        const val REPOSO_VISTOS_MS = 1_000L
        /** Lo que se espera a lo visto tras cargar unas filas: pasado el arranque, lo que se vea después ya no las recarga. */
        const val TOPE_VISTOS_MS = 20_000L
        private const val TMDB_POR_PAGINA = 20
        const val IMAGENES = "https://image.tmdb.org/t/p"

        fun esPropio(baseUrl: String?): Boolean = baseUrl?.trimEnd('/') == BASE_URL
    }
}

/** Para los carteles de cualquier pantalla (Inicio, Mi lista, la cabecera): el cartel elegido del anime. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface CatalogoEntryPoint {
    fun catalogo(): CatalogoBalooTV
}

/**
 * El cartel de un título de cualquier pantalla: el elegido para el anime ([CartelesAnime]) si ya se sabe y el título
 * tiene id `tmdb:`; si no, [cartel].
 */
fun cartelElegido(carteles: CartelesAnime?, id: String, esSerie: Boolean, cartel: String?): String? {
    val tmdbId = id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull() ?: return cartel
    val ruta = carteles?.ruta(if (esSerie) TipoFila.SERIE else TipoFila.PELICULA, tmdbId) ?: return cartel
    return "${CatalogoBalooTV.IMAGENES}/w342$ruta"
}

@Module
@InstallIn(SingletonComponent::class)
object ModuloCatalogoBalooTV {
    @Provides
    @Singleton
    fun catalogo(
        @ApplicationContext context: Context,
        avanzado: com.nuvio.tv.balootv.ajustes.AlmacenAvanzado,
        trakt: TraktApi,
        auth: TraktAuthService,
        disponible: com.nuvio.tv.balootv.ficha.DisponibleEn,
    ): CatalogoBalooTV {
        val tmdb = ClienteTmdbCatalogo.deLaApp(context)
        // Las listas de Trakt son las mismas en cualquier idioma: lo que se pide hoy para uno vale para el otro.
        val delMes = UnaVezAlDia<Pair<TipoFila, Int>, List<Int?>>()
        val masVistosDelMes = UnaVezAlDia<TipoFila, List<Int>>()
        val animeDelMes = UnaVezAlDia<Unit, List<Int>>()
        // Las consultas por detrás del anime (cruce con AniList y carteles) van de una en una, todas en el mismo turno.
        val turno = Semaphore(1)
        val aAniList = pedirAniList()

        fun fuentes(region: RegionContenido, base: AniListAnime?): Pair<FuentesCatalogo, AniListAnime> {
            val suTmdb = tmdb.en(region)
            val hoy = { LocalDate.now(region.zona) }
            val porPlataforma = MasVistoPlataformas(
                deTrakt = { tipo, pagina ->
                    delMes.de(tipo to pagina, hoy()) {
                        auth.executePublicRequest {
                            trakt.getMostWatched(if (tipo == TipoFila.PELICULA) "movies" else "shows", "monthly", MasVistoPlataformas.POR_PAGINA, page = pagina)
                        }?.takeIf { it.isSuccessful }?.body()?.map { (it.movie?.ids ?: it.show?.ids)?.tmdb }
                    }
                },
                donde = { tipo, id -> disponible.en(region).proveedores("tmdb:$id", tipo == TipoFila.SERIE) },
                tmdb = suTmdb,
                fichero = File(context.filesDir, region.fichero("balootv_mas_visto_plataformas.json")),
                plataformas = ConfigCatalogo.plataformas(region),
                hoy = hoy,
            )
            val masVisto = MasVistoMes(
                deTrakt = { tipo ->
                    masVistosDelMes.de(tipo, hoy()) {
                        auth.executePublicRequest {
                            trakt.getMostWatched(if (tipo == TipoFila.PELICULA) "movies" else "shows", "monthly", CatalogoBalooTV.MAS_VISTO_TRAKT)
                        }?.takeIf { it.isSuccessful }?.body()?.mapNotNull { (it.movie?.ids ?: it.show?.ids)?.tmdb }
                    }
                },
                tmdb = suTmdb,
                fichero = File(context.filesDir, region.fichero("balootv_mas_visto.json")),
                deTraktAnime = {
                    animeDelMes.de(Unit, hoy()) {
                        auth.executePublicRequest {
                            trakt.getMostWatched("shows", "monthly", CatalogoBalooTV.MAS_VISTO_TRAKT, genres = "anime")
                        }?.takeIf { it.isSuccessful }?.body()?.mapNotNull { it.show?.ids?.tmdb }
                    }
                },
                porPlataforma = porPlataforma,
                hoy = hoy,
            )
            val carteles = CartelesAnime(suTmdb, context.filesDir, hoy, turno, contenido = region)
            val aniList = AniListAnime(
                pedir = aAniList,
                tmdb = suTmdb,
                carpeta = context.filesDir,
                hoy = hoy,
                busquedas = turno,
                alPreparar = carteles::pedirLuego,
                contenido = region,
                base = base,
            )
            val latinos = if (region == RegionContenido.LATINO) CartelesLatinos(suTmdb, File(context.filesDir, region.fichero(CartelesLatinos.FICHERO))) else null
            return FuentesCatalogo(masVisto, aniList, carteles, suTmdb, latinos) to aniList
        }

        val (castellanas, aniList) = fuentes(RegionContenido.CASTELLANO, null)
        return CatalogoBalooTV(
            tmdb, ajustes = avanzado::actuales, masVisto = castellanas.masVisto, anime = castellanas.anime, carteles = castellanas.carteles,
            vistos = { VistoEnCarteles.actual },
            contenido = { PreferenciasAparato.region },
            esperarContenido = PreferenciasAparato::esperarContenido,
            enOtras = { fuentes(it, aniList).first },
        )
    }

    /** El POST a AniList: sin clave ni cuenta, y con un User-Agent de la app sin nada del usuario. */
    private fun pedirAniList(): suspend (String) -> String? {
        val http = OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build()
        val json = "application/json".toMediaType()
        return { cuerpo ->
            withContext(Dispatchers.IO) {
                runCatching {
                    val peticion = Request.Builder().url(ConsultaAniList.URL)
                        .header("Accept", "application/json")
                        .header("User-Agent", "BalooTV")
                        .post(cuerpo.toRequestBody(json))
                        .build()
                    http.newCall(peticion).execute().use { r -> r.body?.string()?.takeIf { r.isSuccessful } }
                }.getOrNull()
            }
        }
    }
}

/**
 * Lo que da igual en qué idioma se pida, recordado en memoria lo que queda de día. El día lo dice quien pregunta, que es el mismo con el que
 * lo guarda (el de Madrid en castellano). Ni un fallo ni una lista vacía se recuerdan: se vuelve a pedir.
 */
internal class UnaVezAlDia<K : Any, V : Collection<*>> {
    private val sabido = ConcurrentHashMap<K, Pair<LocalDate, V>>()

    suspend fun de(clave: K, dia: LocalDate, pedir: suspend () -> V?): V? {
        sabido[clave]?.takeIf { it.first == dia }?.let { return it.second }
        return pedir()?.also { if (it.isNotEmpty()) sabido[clave] = dia to it }
    }
}
