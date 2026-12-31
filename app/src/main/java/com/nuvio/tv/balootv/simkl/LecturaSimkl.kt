package com.nuvio.tv.balootv.simkl

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import java.time.Instant

/** Los ids de un título en SIMKL que sirven a BalooTV. SIMKL los da como texto («tmdb»: "603"). */
data class IdsSimkl(val simkl: Long? = null, val tmdb: Long? = null, val imdb: String? = null) {
    /** Los ids del catálogo de BalooTV con los que puede estar guardado en la tele, el preferido primero. */
    val candidatos: List<String> get() = listOfNotNull(tmdb?.let { "tmdb:$it" }, imdb)
    val contentId: String? get() = candidatos.firstOrNull()
}

/** `movie`, `show` o `anime`, como en SIMKL. */
enum class TipoSimkl(val clave: String, val rutaFicha: String, val rutaLista: String) {
    PELICULA("movie", "movies", "movies"), SERIE("show", "tv", "shows"), ANIME("anime", "anime", "anime");

    val esPelicula: Boolean get() = this == PELICULA
    val contentType: String get() = if (esPelicula) "movie" else "series"
}

/** Un punto guardado en SIMKL (`/sync/playback`): por dónde iba algo que se dejó a medias. */
data class PuntoSimkl(
    val id: Long,
    val tipo: TipoSimkl,
    val titulo: String,
    val ids: IdsSimkl,
    val temporada: Int?,
    val episodio: Int?,
    val porcentaje: Float,
    val pausadoEn: Long,
)

/** Algo marcado como visto en SIMKL: una película o un episodio. */
data class VistoSimkl(val tipo: TipoSimkl, val titulo: String, val ids: IdsSimkl, val temporada: Int?, val episodio: Int?, val cuando: Long)

/**
 * Un título de la lista de pendientes (`plantowatch`) o de una lista personal. [poster]: la ruta de SIMKL. [visto]:
 * tiene algo visto (una película con fecha de visto o una serie con episodios vistos que se pasó a pendientes);
 * sacarlo de la biblioteca de SIMKL borraría eso.
 */
data class PendienteSimkl(
    val tipo: TipoSimkl,
    val titulo: String,
    val anio: Int?,
    val ids: IdsSimkl,
    val poster: String?,
    val anadido: Long,
    val visto: Boolean = false,
    /** Una película de la lista de anime. En SIMKL se sigue tocando como [TipoSimkl.ANIME]. */
    val peliculaDeAnime: Boolean = false,
) {
    /** Si en la tele y en TMDB es una película. */
    val esPelicula: Boolean get() = tipo.esPelicula || peliculaDeAnime

    /**
     * El cartel, por el proxy de imágenes que recomienda SIMKL (docs «Images»). Lo añadido desde la tele trae ya la
     * dirección entera del cartel de su ficha y se usa tal cual (sin esto salía sin cartel hasta la siguiente consulta).
     */
    val urlPoster: String? get() = poster?.takeIf { it.isNotBlank() }
        ?.let { if (it.startsWith("http")) it else "https://wsrv.nl/?url=https://simkl.in/posters/${it}_m.webp&q=90" }
}

/**
 * Un título de la biblioteca de SIMKL visto desde la subida: [claves] son sus ids con el formato de la tele
 * (`tt…`, `tmdb:…`, `mal:…`, `anilist:…`, `kitsu:…`), [estado] su lista (`watching`, `completed`, `plantowatch`, `hold`,
 * `dropped`) y [episodios] los vistos (temporada, número), si se pidieron.
 */
data class TituloSimkl(
    val tipo: TipoSimkl,
    val claves: Set<String>,
    val estado: String?,
    val episodios: Set<Pair<Int, Int>>,
)

/** Una serie o un anime de la biblioteca de SIMKL con la lista en la que está ([estado]: `watching`, `hold`…). */
data class SerieEnLista(val tipo: TipoSimkl, val ids: IdsSimkl, val estado: String?)

/** Una lista personal de SIMKL (solo PRO y VIP), con sus títulos en su orden. Solo se lee. */
data class ListaSimkl(val id: Long, val nombre: String, val titulos: List<PendienteSimkl>)

/** Lee las respuestas de SIMKL. Todo lo que no entiende lo salta, sin fallar. */
object LecturaSimkl {

    fun fecha(iso: String?): Long? = iso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }

    fun ids(j: JsonObject?): IdsSimkl {
        val i = j?.get("ids")?.takeIf { it.isJsonObject }?.asJsonObject ?: return IdsSimkl()
        return IdsSimkl(
            simkl = i.numero("simkl") ?: i.numero("simkl_id"),
            tmdb = i.numero("tmdb"),
            imdb = i.texto("imdb")?.takeIf { it.startsWith("tt") },
        )
    }

    /** `/sync/playback`: una lista de puntos. */
    fun puntos(cuerpo: String): List<PuntoSimkl> = lista(cuerpo).mapNotNull { e ->
        val j = e.objeto() ?: return@mapNotNull null
        val id = j.numero("id") ?: return@mapNotNull null
        val (tipo, medio) = medio(j) ?: return@mapNotNull null
        val ep = j.get("episode")?.objeto()
        if (!tipo.esPelicula && ep == null) return@mapNotNull null
        // En el anime, season/number son los de AniDB (cada temporada es un título); los de TVDB se parecen a los de TMDB.
        val temporada = ep?.let { it.numero("tvdb_season") ?: it.numero("season") }?.toInt()
        val numero = ep?.let { it.numero("tvdb_number") ?: it.numero("number") }?.toInt()
        PuntoSimkl(
            id = id,
            tipo = tipo,
            titulo = medio.texto("title").orEmpty(),
            ids = ids(medio),
            temporada = temporada,
            episodio = numero,
            porcentaje = j.get("progress")?.takeIf { it.isJsonPrimitive }?.asFloat ?: return@mapNotNull null,
            pausadoEn = fecha(j.texto("paused_at")) ?: return@mapNotNull null,
        )
    }

    /**
     * `/sync/all-items` con episodios (`extended=full…&episode_watched_at=yes`): las películas vistas y los
     * episodios vistos de cada serie, con su fecha. Sin fecha de episodio, la de la serie.
     */
    fun vistos(cuerpo: String): List<VistoSimkl> = buildList {
        for ((tipo, fila, medio) in filas(cuerpo)) {
            val titulo = medio.texto("title").orEmpty()
            val ids = ids(medio)
            val ultima = fecha(fila.texto("last_watched_at"))
            if (tipo.esPelicula) {
                if (fila.texto("status") == "completed" && ultima != null) add(VistoSimkl(tipo, titulo, ids, null, null, ultima))
                continue
            }
            for (t in fila.get("seasons")?.lista().orEmpty()) {
                val temporada = t.objeto() ?: continue
                val nt = temporada.numero("number")?.toInt()
                for (e in temporada.get("episodes")?.lista().orEmpty()) {
                    val ep = e.objeto() ?: continue
                    val tvdb = ep.get("tvdb")?.objeto()
                    val s = tvdb?.numero("season")?.toInt() ?: nt
                    val n = (tvdb?.numero("episode") ?: tvdb?.numero("number") ?: ep.numero("number"))?.toInt() ?: continue
                    val cuando = fecha(ep.texto("watched_at")) ?: ultima ?: continue
                    add(VistoSimkl(tipo, titulo, ids, s ?: 1, n, cuando))
                }
            }
        }
    }

    /** `/sync/all-items`: en qué lista está cada serie y cada anime (las películas no cuentan para «Seguir viendo»). */
    fun seriesEnLista(cuerpo: String): List<SerieEnLista> = filas(cuerpo)
        .filterNot { it.tipo.esPelicula }
        .map { (tipo, fila, medio) -> SerieEnLista(tipo, ids(medio), fila.texto("status")) }

    /** Los títulos de `/sync/all-items/{tipo}/plantowatch` (o de cualquier respuesta, filtrados por estado). */
    fun pendientes(cuerpo: String): List<PendienteSimkl> = filas(cuerpo)
        .filter { (_, fila, _) -> fila.texto("status") == null || fila.texto("status") == "plantowatch" }
        .map { (tipo, fila, medio) ->
            PendienteSimkl(
                tipo = tipo,
                titulo = medio.texto("title").orEmpty(),
                anio = medio.numero("year")?.toInt(),
                ids = ids(medio),
                poster = medio.texto("poster"),
                anadido = fecha(fila.texto("added_to_watchlist_at")) ?: 0L,
                visto = (fila.numero("watched_episodes_count") ?: 0L) > 0 || fecha(fila.texto("last_watched_at")) != null,
                peliculaDeAnime = tipo == TipoSimkl.ANIME && fila.esDePelicula(),
            )
        }

    /**
     * `POST /sync/watched` con un título: si SIMKL ya lo tiene en vistas, viendo o en pausa, o con fecha de visto (lo
     * mismo que mira el móvil, comprobado allí con la API). Lo que no se entiende cuenta como que no.
     */
    fun yaVisto(cuerpo: String): Boolean {
        val j = lista(cuerpo).firstOrNull()?.objeto() ?: return false
        val encontrado = j.get("result")?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive?.takeIf { it.isBoolean }?.asBoolean
        if (encontrado != true) return false
        return j.texto("list") in setOf("completed", "watching", "hold") || fecha(j.texto("last_watched_at")) != null
    }

    /**
     * La respuesta de `/sync/add-to-list` con una serie: si SIMKL la guardó como anime. El anime vuelve dentro de
     * `added.shows` con `anime_type` (`tv`, `movie`, `ova`…) o en `added.anime`; una serie normal trae `anime_type: null`.
     */
    fun anadidoComoAnime(cuerpo: String): Boolean {
        val anadido = ClienteSimkl.objeto(cuerpo)?.get("added")?.objeto() ?: return false
        if (anadido.get("anime")?.lista().orEmpty().isNotEmpty()) return true
        return anadido.get("shows")?.lista().orEmpty().any { e ->
            e.objeto()?.get("anime_type")?.takeIf { it.isJsonPrimitive }?.asString?.isNotBlank() == true
        }
    }

    /** Lo que se guarda en disco si SIMKL no dice cómo se llama una lista; se enseña `listaSinNombre`, en el idioma de ahora. */
    const val SIN_NOMBRE = "Lista"

    /** `/lists/user/{id}`: id y nombre de cada lista; vacío si la cuenta no es PRO ni VIP (`200 premium_only`). */
    fun listas(cuerpo: String): List<Pair<Long, String>> {
        val j = ClienteSimkl.objeto(cuerpo) ?: return emptyList()
        if (j.has("error")) return emptyList()
        return j.get("lists")?.lista().orEmpty().mapNotNull { e ->
            val l = e.objeto() ?: return@mapNotNull null
            val id = l.numero("id") ?: return@mapNotNull null
            id to l.texto("name").orEmpty().trim().ifEmpty { SIN_NOMBRE }
        }
    }

    /** `/lists/{id}`: los títulos de la lista, en su orden; vacío con `premium_only`. */
    fun elementosLista(cuerpo: String): List<PendienteSimkl> {
        val j = ClienteSimkl.objeto(cuerpo) ?: return emptyList()
        if (j.has("error")) return emptyList()
        return j.get("items")?.lista().orEmpty().mapNotNull { e ->
            val i = e.objeto() ?: return@mapNotNull null
            val tipo = when (i.texto("type")) {
                "movie", "movies" -> TipoSimkl.PELICULA
                "anime" -> TipoSimkl.ANIME
                "tv", "show", "shows" -> TipoSimkl.SERIE
                else -> return@mapNotNull null
            }
            PendienteSimkl(tipo, i.texto("title").orEmpty(), i.numero("year")?.toInt(), ids(i), i.texto("poster"), 0L, peliculaDeAnime = tipo == TipoSimkl.ANIME && i.esDePelicula())
        }
    }

    /**
     * `/sync/all-items`: cada título de la biblioteca de SIMKL, en la lista que esté, con todos sus ids y, si se pidieron
     * (`extended=full`), los episodios vistos. Lo usa la subida para saber qué tiene ya SIMKL.
     */
    fun titulos(cuerpo: String): List<TituloSimkl> = filas(cuerpo).map { (tipo, fila, medio) ->
        val i = medio.get("ids")?.objeto()
        val claves = buildSet {
            i?.texto("imdb")?.takeIf { it.startsWith("tt") }?.let(::add)
            for ((campo, prefijo) in listOf("tmdb" to "tmdb:", "mal" to "mal:", "anilist" to "anilist:", "kitsu" to "kitsu:")) {
                i?.numero(campo)?.let { add("$prefijo$it") }
            }
        }
        val episodios = buildSet {
            for (t in fila.get("seasons")?.lista().orEmpty()) {
                val temporada = t.objeto() ?: continue
                val nt = temporada.numero("number")?.toInt() ?: 1
                for (e in temporada.get("episodes")?.lista().orEmpty()) e.objeto()?.numero("number")?.toInt()?.let { add(nt to it) }
            }
        }
        TituloSimkl(tipo = tipo, claves = claves, estado = fila.texto("status"), episodios = episodios)
    }

    private data class Fila(val tipo: TipoSimkl, val fila: JsonObject, val medio: JsonObject)

    private fun filas(cuerpo: String): List<Fila> {
        val j = ClienteSimkl.objeto(cuerpo) ?: return emptyList()
        return listOf("movies" to TipoSimkl.PELICULA, "shows" to TipoSimkl.SERIE, "anime" to TipoSimkl.ANIME).flatMap { (clave, tipo) ->
            j.get(clave)?.lista().orEmpty().mapNotNull { e ->
                val fila = e.objeto() ?: return@mapNotNull null
                val medio = (fila.get("movie") ?: fila.get("show") ?: fila.get("anime"))?.objeto() ?: return@mapNotNull null
                Fila(tipo, fila, medio)
            }
        }
    }

    private fun medio(j: JsonObject): Pair<TipoSimkl, JsonObject>? {
        j.get("movie")?.objeto()?.let { return TipoSimkl.PELICULA to it }
        j.get("anime")?.objeto()?.let { return TipoSimkl.ANIME to it }
        j.get("show")?.objeto()?.let { return TipoSimkl.SERIE to it }
        return null
    }

    private fun lista(cuerpo: String): JsonArray =
        runCatching { JsonParser.parseString(cuerpo) }.getOrNull()?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()

    /** `anime_type`: `tv`, `movie`, `ova`… */
    private fun JsonObject.esDePelicula() = texto("anime_type").equals("movie", ignoreCase = true)

    private fun JsonElement.objeto(): JsonObject? = takeIf { it.isJsonObject }?.asJsonObject
    private fun JsonElement.lista(): List<JsonElement> = takeIf { it.isJsonArray }?.asJsonArray?.toList().orEmpty()
    internal fun JsonObject.numero(clave: String): Long? =
        get(clave)?.takeIf { it.isJsonPrimitive }?.asString?.trim()?.toLongOrNull()
}

/**
 * Lo que ha cambiado en SIMKL desde la última vez (`/sync/activities`, docs «Sync»): si el `all` de arriba es igual,
 * nada; si no, qué hay que pedir.
 */
data class CambiosSimkl(
    val nada: Boolean,
    val puntos: Boolean,
    val vistos: Boolean,
    /** Los tipos (`movies`, `shows`, `anime`) cuya lista de pendientes ha cambiado. */
    val pendientes: Set<TipoSimkl>,
    val listas: Boolean,
    /** Se ha sacado de la biblioteca alguna serie o algún anime. */
    val seriesQuitadas: Boolean = false,
) {
    companion object {
        private val TIPOS = listOf("movies" to TipoSimkl.PELICULA, "tv_shows" to TipoSimkl.SERIE, "anime" to TipoSimkl.ANIME)
        private val VISTOS = listOf("watching", "completed", "hold", "dropped")

        fun entre(vieja: JsonObject?, nueva: JsonObject): CambiosSimkl {
            if (vieja != null && vieja.texto("all") != null && vieja.texto("all") == nueva.texto("all")) {
                return CambiosSimkl(true, false, false, emptySet(), false)
            }
            fun cambio(tipo: String, campo: String): Boolean {
                if (vieja == null) return true
                val a = vieja.get(tipo)?.takeIf { it.isJsonObject }?.asJsonObject?.get(campo)
                val b = nueva.get(tipo)?.takeIf { it.isJsonObject }?.asJsonObject?.get(campo)
                return a != b
            }
            val listasVieja = vieja?.get("custom_lists")
            return CambiosSimkl(
                nada = false,
                puntos = TIPOS.any { (t, _) -> cambio(t, "playback") },
                vistos = TIPOS.any { (t, _) -> VISTOS.any { cambio(t, it) } },
                pendientes = TIPOS.filter { (t, _) -> cambio(t, "plantowatch") || cambio(t, "removed_from_list") }.mapTo(linkedSetOf()) { it.second },
                listas = vieja == null || listasVieja != nueva.get("custom_lists"),
                seriesQuitadas = TIPOS.any { (t, tipo) -> !tipo.esPelicula && cambio(t, "removed_from_list") },
            )
        }
    }
}

/**
 * Une los puntos de SIMKL con «Seguir viendo» de la tele. Por cada punto:
 * - si la tele tiene el mismo título (mismo id del catálogo y mismo episodio) guardado después, manda la tele;
 * - si SIMKL es más reciente, se queda el porcentaje de SIMKL sobre la duración que ya conoce la tele;
 * - sin duración conocida (o sin nada en la tele) se guarda solo el porcentaje y el reproductor lo convierte en
 *   posición al saber la duración.
 * Devuelve solo lo que hay que escribir; lo demás de la tele no se toca.
 */
object UnirPuntos {
    /** Diferencia de reloj que se tolera: el «pausado» de SIMKL llega unos segundos después que lo guardado en la tele. */
    const val MARGEN_MS = 60_000L

    fun unir(locales: Collection<WatchProgress>, puntos: List<PuntoSimkl>, contentIdDe: (PuntoSimkl) -> String?): List<WatchProgress> =
        puntos.mapNotNull { p ->
            val candidatos = (p.ids.candidatos + listOfNotNull(contentIdDe(p))).distinct()
            if (candidatos.isEmpty()) return@mapNotNull null
            val local = locales.firstOrNull { l ->
                l.contentId in candidatos && l.season == p.temporada.takeUnless { p.tipo.esPelicula } && l.episode == p.episodio.takeUnless { p.tipo.esPelicula }
            }
            if (local != null && local.lastWatched + MARGEN_MS >= p.pausadoEn) return@mapNotNull null
            // Sin nada en la tele, el id de IMDb primero, como Trakt: «Seguir viendo» saca la imagen de la ficha de
            // Cinemeta, que no conoce los `tmdb:` (en el emulador salían tarjetas sin imagen).
            val contentId = local?.contentId ?: p.ids.imdb ?: contentIdDe(p) ?: candidatos.first()
            val duracion = local?.duration?.takeIf { it > 1L } ?: 0L
            val posicion = if (duracion > 0) (duracion * p.porcentaje / 100f).toLong() else 0L
            val base = local ?: WatchProgress(
                contentId = contentId,
                contentType = p.tipo.contentType,
                name = p.titulo.ifBlank { contentId },
                poster = null,
                backdrop = null,
                logo = null,
                videoId = if (p.tipo.esPelicula || p.temporada == null || p.episodio == null) contentId else "$contentId:${p.temporada}:${p.episodio}",
                season = p.temporada.takeUnless { p.tipo.esPelicula },
                episode = p.episodio.takeUnless { p.tipo.esPelicula },
                episodeTitle = null,
                position = 0L,
                duration = 0L,
                lastWatched = p.pausadoEn,
            )
            base.copy(
                position = posicion,
                duration = duracion,
                lastWatched = p.pausadoEn,
                progressPercent = if (duracion > 0) null else p.porcentaje,
                source = WatchProgress.SOURCE_REMOTE_PLAYBACK,
                trackingProviderId = "simkl",
                trackingProviderItemId = p.id.toString(),
            )
        }

    /**
     * Lo visto en SIMKL como marcas de la tele (se añaden; nunca se quita nada). Los episodios, con el id de IMDb
     * primero, como los puntos: es el de la ficha de la serie, y con el de TMDB «Seguir viendo» no encontraba la
     * serie (Cinemeta no conoce los `tmdb:`) y no salía el siguiente episodio. Las películas siguen con el de TMDB.
     */
    fun vistos(vistos: List<VistoSimkl>, contentIdDe: (VistoSimkl) -> String?): List<WatchedItem> = vistos.mapNotNull { v ->
        val preferido = if (v.tipo.esPelicula) v.ids.contentId else v.ids.imdb ?: v.ids.contentId
        val contentId = preferido ?: contentIdDe(v) ?: return@mapNotNull null
        WatchedItem(
            contentId = contentId,
            contentType = v.tipo.contentType,
            title = v.titulo,
            season = v.temporada,
            episode = v.episodio,
            watchedAt = v.cuando,
            trackingProviderId = "simkl",
        )
    }

    /**
     * Las marcas de episodios que trajo SIMKL antes del 031 con el id de TMDB y que ahora entran con el de IMDb: se
     * quitan para que la serie no salga dos veces. Solo las que puso SIMKL; las de la tele no se tocan.
     */
    fun marcasViejas(locales: Collection<WatchedItem>, vistos: List<VistoSimkl>): List<Triple<String, Int?, Int?>> {
        val cambiadas = vistos
            .filter { !it.tipo.esPelicula && it.ids.imdb != null && it.ids.tmdb != null }
            .mapTo(HashSet()) { Triple("tmdb:${it.ids.tmdb}", it.temporada, it.episodio) }
        return locales
            .filter { it.trackingProviderId == "simkl" && it.season != null }
            .map { Triple(it.contentId, it.season, it.episode) }
            .filter { it in cambiadas }
    }
}
