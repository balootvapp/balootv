package com.nuvio.tv.balootv.simkl

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.nuvio.tv.core.tracking.TrackingExternalIds
import com.nuvio.tv.core.tracking.TrackingHistoryItem
import com.nuvio.tv.core.tracking.TrackingMediaKind
import com.nuvio.tv.core.tracking.TrackingMediaReference
import java.time.Instant
import kotlin.math.roundToInt

/**
 * Los cuerpos que se mandan a SIMKL a partir de lo que la app sabe de un título (docs «Standard media objects»,
 * «Scrobble» y «Add to History»). SIMKL busca por los ids (imdb, tmdb…) y no hace falta el suyo.
 *
 * Series con temporada: `show` + `episode{season,number}`, con la numeración de la ficha de la tele (SIMKL resuelve él
 * el anime en el scrobble: «You do not need to set use_tvdb_anime_seasons», api.simkl.org/guides/anime). Anime sin
 * temporada (ids de MAL o AniList): `anime` + `episode{number}`.
 */
object MediosSimkl {

    fun ids(ids: TrackingExternalIds): JsonObject? {
        val j = JsonObject()
        ids.imdb?.takeIf(String::isNotBlank)?.let { j.addProperty("imdb", it) }
        ids.tmdb?.let { j.addProperty("tmdb", it) }
        ids.tvdb?.takeIf(String::isNotBlank)?.let { v -> v.toLongOrNull()?.let { j.addProperty("tvdb", it) } ?: j.addProperty("tvdb", v) }
        ids.mal?.let { j.addProperty("mal", it) }
        ids.anidb?.let { j.addProperty("anidb", it) }
        ids.anilist?.let { j.addProperty("anilist", it) }
        ids.kitsu?.let { j.addProperty("kitsu", it) }
        return j.takeIf { it.size() > 0 }
    }

    /** `{title, year, ids}`; null sin ningún id (SIMKL no adivina por el título y no se manda nada). */
    fun objeto(m: TrackingMediaReference): JsonObject? {
        val ids = ids(m.ids) ?: return null
        return JsonObject().apply {
            m.title?.takeIf(String::isNotBlank)?.let { addProperty("title", it) }
            m.year?.let { addProperty("year", it) }
            add("ids", ids)
        }
    }

    /** El cuerpo de `/scrobble/start|pause|stop`; null si no se puede identificar el título o el episodio. */
    fun scrobble(m: TrackingMediaReference, progreso: Double): String? {
        val obj = objeto(m) ?: return null
        val j = JsonObject()
        j.addProperty("progress", (progreso.coerceIn(0.0, 100.0) * 100).roundToInt() / 100.0)
        if (m.kind == TrackingMediaKind.MOVIE) {
            j.add("movie", obj)
            return j.toString()
        }
        val ep = m.episode ?: return null
        val temporada = ep.season
        if (temporada != null) {
            j.add("show", obj)
            j.add("episode", JsonObject().apply { addProperty("season", temporada); addProperty("number", ep.number) })
        } else {
            j.add("anime", obj)
            j.add("episode", JsonObject().apply { addProperty("number", ep.number) })
        }
        return j.toString()
    }

    /**
     * El cuerpo de `/sync/history` (marcar visto, con [conFecha]) o de `/sync/history/remove`; null si no queda nada
     * que mandar. Nunca manda una serie sin episodios: en SIMKL marcaría la serie entera o, al quitar, la borraría de la
     * cuenta con todo su historial (docs «Remove from History»).
     */
    fun historial(items: Collection<Pair<TrackingMediaReference, Long?>>, conFecha: Boolean): String? {
        val peliculas = JsonArray()
        val series = LinkedHashMap<String, Pair<JsonObject, LinkedHashMap<Int?, JsonArray>>>()
        for ((m, cuando) in items) {
            val obj = objeto(m) ?: continue
            if (m.kind == TrackingMediaKind.MOVIE && m.episode == null) {
                if (conFecha) cuando?.let { obj.addProperty("watched_at", iso(it)) }
                peliculas.add(obj)
                continue
            }
            val ep = m.episode ?: continue
            val (_, temporadas) = series.getOrPut(obj.get("ids").toString()) { obj to LinkedHashMap() }
            temporadas.getOrPut(ep.season) { JsonArray() }.add(JsonObject().apply {
                addProperty("number", ep.number)
                if (conFecha) cuando?.let { addProperty("watched_at", iso(it)) }
            })
        }
        if (peliculas.size() == 0 && series.isEmpty()) return null
        val j = JsonObject()
        if (peliculas.size() > 0) j.add("movies", peliculas)
        if (series.isNotEmpty()) {
            j.add("shows", JsonArray().apply {
                series.values.forEach { (obj, temporadas) ->
                    temporadas[null]?.let { obj.add("episodes", it) }
                    val conNumero = temporadas.filterKeys { it != null }
                    if (conNumero.isNotEmpty()) obj.add("seasons", JsonArray().apply {
                        conNumero.forEach { (n, eps) -> add(JsonObject().apply { addProperty("number", n); add("episodes", eps) }) }
                    })
                    // Sin `use_tvdb_anime_seasons` ni `use_tmdb_seasons`, ni al marcar ni al quitar: los episodios de la tele
                    // llevan la numeración de su ficha (la de Cinemeta), que en el anime no es siempre la de TVDB ni la
                    // de TMDB. Va como el scrobble del reproductor, y SIMKL lo sitúa igual al marcar y al quitar.
                    add(obj)
                }
            })
        }
        return j.toString()
    }

    fun marcar(items: Collection<TrackingHistoryItem>): String? =
        historial(items.filterNot(TrackingHistoryItem::isWholeSeriesMark).map { it.media to it.watchedAtEpochMs }, conFecha = true)

    fun desmarcar(items: Collection<TrackingMediaReference>): String? = historial(items.map { it to null }, conFecha = false)

    /**
     * La pregunta de `POST /sync/watched` por un título, como la manda el móvil: `[{"tmdb":"603","imdb":"tt…","type":"movie"}]`
     * (el anime va como `show`). null sin ids.
     */
    fun consultaVisto(p: PendienteSimkl): String? {
        if (p.ids.tmdb == null && p.ids.imdb == null) return null
        val obj = JsonObject().apply {
            p.ids.tmdb?.let { addProperty("tmdb", it.toString()) }
            p.ids.imdb?.let { addProperty("imdb", it) }
            addProperty("type", if (p.tipo.esPelicula) "movie" else "show")
        }
        return JsonArray().apply { add(obj) }.toString()
    }

    /**
     * Para apuntar en pendientes (`/sync/add-to-list` con `to: plantowatch`) o quitarlo (`/sync/history/remove`, sin
     * temporadas: el título entero). Con [a], a esa lista de SIMKL en vez de a pendientes. null sin ids.
     */
    fun pendiente(p: PendienteSimkl, apuntar: Boolean, a: String = "plantowatch"): String? {
        val ids = ids(com.nuvio.tv.core.tracking.TrackingExternalIds(imdb = p.ids.imdb, tmdb = p.ids.tmdb)) ?: return null
        p.ids.simkl?.let { ids.addProperty("simkl", it) }
        val obj = JsonObject().apply {
            if (p.titulo.isNotBlank()) addProperty("title", p.titulo)
            p.anio?.let { addProperty("year", it) }
            add("ids", ids)
            if (apuntar) addProperty("to", a)
        }
        // SIMKL reconoce el anime también en `shows`, pero pide la clave que toca cuando se sabe (docs «Add to Watchlist»).
        val clave = when (p.tipo) {
            TipoSimkl.PELICULA -> "movies"
            TipoSimkl.SERIE -> "shows"
            TipoSimkl.ANIME -> "anime"
        }
        return JsonObject().apply { add(clave, JsonArray().apply { add(obj) }) }.toString()
    }

    /** Cuántos títulos dijo SIMKL que no encontró (`not_found`). */
    fun noEncontrados(cuerpo: String): Int {
        val nf = ClienteSimkl.objeto(cuerpo)?.get("not_found")?.takeIf { it.isJsonObject }?.asJsonObject ?: return 0
        return nf.entrySet().sumOf { (_, v) -> if (v.isJsonArray) v.asJsonArray.size() else 0 }
    }

    private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()
}
