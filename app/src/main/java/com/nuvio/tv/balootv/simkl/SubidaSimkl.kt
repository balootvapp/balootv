package com.nuvio.tv.balootv.simkl

import com.nuvio.tv.core.tracking.TrackingMediaKind
import com.nuvio.tv.core.tracking.TrackingMediaReference
import com.nuvio.tv.core.tracking.buildTrackingMediaReference
import com.nuvio.tv.core.tracking.parseTrackingExternalIds
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import kotlin.math.abs
import kotlin.math.roundToLong

/*
 * BalooTV: la subida única a SIMKL de lo que la tele ya tenía guardado antes de vincularlo (de la época de Trakt o
 * sin cuenta). Sin ella, el móvil y Windows, que solo saben lo que hay en SIMKL, enseñaban menos que la tele. Aquí está
 * la regla, sin red: qué falta por subir. La subida en sí está en [SincronizacionSimkl.subirLoDeLaTele].
 */

/** Una pausa que se subió a SIMKL: cuando vuelva en `/sync/playback` con el mismo porcentaje, manda la de la tele. */
data class PausaSubida(val ids: List<String>, val temporada: Int?, val episodio: Int?, val porcentaje: Float) {
    fun es(p: PuntoSimkl): Boolean =
        p.ids.candidatos.any(ids::contains) &&
            p.temporada.takeUnless { p.tipo.esPelicula } == temporada && p.episodio.takeUnless { p.tipo.esPelicula } == episodio &&
            // SIMKL guarda el porcentaje con decimales pero lo devuelve redondeado (docs «Sync», «Uploading playback»).
            abs(p.porcentaje - porcentaje) <= 1.5f
}

/** Lo de «Seguir viendo» de la tele que falta en SIMKL. [ids]: el id de la tele y su pareja, si se sabe. */
data class PausaPorSubir(
    val clave: String,
    val medio: TrackingMediaReference,
    val porcentaje: Double,
    val ids: List<String>,
    val temporada: Int?,
    val episodio: Int?,
)

/** Una película o un episodio visto en la tele que falta en SIMKL, con su fecha. */
data class VistoPorSubir(val clave: String, val medio: TrackingMediaReference, val cuando: Long)

data class PlanSubida(
    val pausas: List<PausaPorSubir>,
    val vistos: List<VistoPorSubir>,
    /** Lo que SIMKL ya tenía (pausa, visto o en una lista que manda): no se sube. */
    val yaEnSimkl: Int,
    /** Lo que no tiene un id que SIMKL entienda (o es una serie entera sin episodios): se salta. */
    val sinId: Int,
    /** Episodios de anime: su numeración en SIMKL no se puede saber con seguridad (ver [ReglaSubida.plan]); se saltan. */
    val sinEquivalente: Int = 0,
    /** Pausas más viejas que algo visto después de empezar la subida: subirlas ahora las pondría delante. Se saltan. */
    val atrasadas: Int = 0,
)

/** Cómo acabó una subida (para el registro y las pruebas). */
data class ResumenSubida(
    val vistos: Int,
    val pausas: Int,
    val yaEnSimkl: Int,
    val sinId: Int,
    val noEncontrados: Int,
    /** Todo subido: queda la marca y no se vuelve a hacer. Si no, sigue en el próximo arranque. */
    val terminada: Boolean,
    val sinEquivalente: Int = 0,
    val atrasadas: Int = 0,
    /** Se paró porque había un vídeo abierto: quien llama espera a que acabe y la vuelve a lanzar. */
    val porReproduccion: Boolean = false,
)

object ReglaSubida {
    /** La fecha que pide SIMKL para lo visto sin fecha («Very long time ago», docs «Sync»): `1970-01-01T00:00:01Z`. */
    const val MUY_ANTIGUO = 1_000L

    /** Semillas de Trakt (historial y progreso de series): no son pausas de verdad. */
    private val NO_SON_PAUSAS = setOf(
        WatchProgress.SOURCE_TRAKT_HISTORY,
        WatchProgress.SOURCE_TRAKT_SHOW_PROGRESS,
        WatchProgress.SOURCE_REMOTE_HISTORY,
    )

    /** Listas de SIMKL en las que un título no se toca con una pausa: ya visto, aparcado o abandonado. */
    private val SIN_PAUSA = setOf("completed", "hold", "dropped")

    /** Listas de SIMKL en las que no se añaden episodios: pendiente, aparcado o abandonado (subirlos lo movería). */
    private val SIN_EPISODIOS = setOf("plantowatch", "hold", "dropped")

    fun clavePausa(id: String, t: Int?, e: Int?) = "p|$id|${t ?: ""}|${e ?: ""}"
    fun claveVisto(id: String, t: Int?, e: Int?) = "v|$id|${t ?: ""}|${e ?: ""}"

    /**
     * Qué falta por subir. Gana siempre SIMKL: lo que allí tiene pausa, está visto o está en una lista que lo dice todo
     * (ver [SIN_PAUSA] y [SIN_EPISODIOS]) se deja como está. Nada de lo que vino de SIMKL se le devuelve.
     *
     * - [progresos], [vistos]: lo guardado en la tele (todo el perfil).
     * - [titulos], [puntos]: la biblioteca y las pausas de SIMKL ahora mismo.
     * - [hechos]: las claves ya subidas en una vuelta anterior (la subida se reanuda sin repetir).
     * - [pareja]: el otro id (IMDb ⇄ TMDB) guardado por la tele, o null.
     * - [inicio]: cuándo empezó la subida. Una pausa más vieja que algo visto (en la tele o, por SIMKL, en otro aparato)
     *   después de esa hora se salta y se cuenta en `atrasadas`: SIMKL fecha la pausa al recibirla y, subida ahora,
     *   saldría en el móvil por encima de lo que se vio después.
     *
     * Los episodios de anime no se suben (se cuentan en `sinEquivalente`). Los de la tele salen de su ficha, que numera
     * como Cinemeta: unas veces como TVDB, otras como TMDB (Demon Slayer) y otras como ninguna, y SIMKL reparte cada
     * temporada o «cour» de un anime en una entrada con su propia numeración. Sin saber con seguridad qué episodio es en
     * SIMKL, subirlo podría marcar otro en la cuenta; mejor no subirlo. Es anime lo que la tele conoce por un id de anime
     * (Kitsu, MAL…) y lo que SIMKL tiene en su lista de anime. Las películas de anime sí se suben.
     */
    fun plan(
        progresos: Collection<WatchProgress>,
        vistos: Collection<WatchedItem>,
        titulos: List<TituloSimkl>,
        puntos: List<PuntoSimkl>,
        hechos: Set<String>,
        ahora: Long,
        pareja: (pelicula: Boolean, id: String) -> String?,
        inicio: Long = Long.MAX_VALUE,
    ): PlanSubida {
        var yaEnSimkl = 0
        var sinId = 0
        var sinEquivalente = 0
        var atrasadas = 0
        // Lo último visto después de empezar la subida, aquí o en otro aparato (lo traído de SIMKL lleva su fecha).
        val vistoDespues = (progresos.asSequence().map { it.lastWatched } + vistos.asSequence().map { it.watchedAt })
            .filter { it > inicio }.maxOrNull()

        fun ids(pelicula: Boolean, id: String): List<String> = listOfNotNull(id, pareja(pelicula, id)?.takeIf { it != id })
        fun titulo(pelicula: Boolean, claves: List<String>) =
            titulos.firstOrNull { it.tipo.esPelicula == pelicula && it.claves.any(claves::contains) }
        fun medio(tipo: String, ids: List<String>, nombre: String, t: Int?, e: Int?): TrackingMediaReference? {
            val base = buildTrackingMediaReference(tipo, ids.first(), title = nombre, seasonNumber = t, episodeNumber = e)
            val todos = ids.drop(1).fold(base.ids) { acc, otro -> acc.mergeMissing(parseTrackingExternalIds(otro)) }
            return base.copy(ids = todos).takeIf { MediosSimkl.ids(todos) != null }
        }

        fun esAnime(m: TrackingMediaReference, ids: List<String>) =
            m.kind == TrackingMediaKind.ANIME || titulos.any { it.tipo == TipoSimkl.ANIME && it.claves.any(ids::contains) }

        // «Seguir viendo»: lo último de cada título, como lo enseña la tele, si está a medias.
        val pausas = progresos
            .groupBy { it.contentId }
            .mapNotNull { (_, lista) -> lista.maxWithOrNull(compareBy<WatchProgress> { it.lastWatched }.thenBy { it.season ?: 0 }.thenBy { it.episode ?: 0 }) }
            .filter { it.isInProgress() && it.trackingProviderId != "simkl" && it.source !in NO_SON_PAUSAS }
            // De la más antigua a la más reciente: SIMKL fecha cada pausa al recibirla, así que la última subida es la
            // que queda primera en el móvil. Así su orden es el de la tele.
            .sortedBy { it.lastWatched }
            .mapNotNull { p ->
                val pelicula = p.contentType.equals("movie", ignoreCase = true)
                val clave = clavePausa(p.contentId, p.season, p.episode)
                if (clave in hechos) return@mapNotNull null
                if (vistoDespues != null && p.lastWatched < vistoDespues) {
                    atrasadas++
                    return@mapNotNull null
                }
                val ids = ids(pelicula, p.contentId)
                val medio = medio(p.contentType, ids, p.name, p.season, p.episode)
                if (!pelicula && medio != null && esAnime(medio, ids)) {
                    sinEquivalente++
                    return@mapNotNull null
                }
                if (medio == null || (!pelicula && (p.season == null || p.episode == null))) {
                    sinId++
                    return@mapNotNull null
                }
                val enSimkl = titulo(pelicula, ids)
                val yaTiene = puntos.any { it.tipo.esPelicula == pelicula && it.ids.candidatos.any(ids::contains) } ||
                    enSimkl?.estado in SIN_PAUSA ||
                    (!pelicula && enSimkl != null && (p.season!! to p.episode!!) in enSimkl.episodios)
                if (yaTiene) {
                    yaEnSimkl++
                    return@mapNotNull null
                }
                val porcentaje = (p.progressPercentage * 10_000.0).roundToLong() / 100.0
                PausaPorSubir(clave, medio, porcentaje, ids, p.season, p.episode)
            }

        val subir = vistos
            .filter { it.trackingProviderId != "simkl" }
            .distinctBy { Triple(it.contentId, it.season, it.episode) }
            .sortedByDescending { it.watchedAt }
            .mapNotNull { v ->
                val clave = claveVisto(v.contentId, v.season, v.episode)
                if (clave in hechos) return@mapNotNull null
                val pelicula = v.season == null && v.episode == null && v.contentType.equals("movie", ignoreCase = true)
                val ids = ids(pelicula, v.contentId)
                val medio = medio(v.contentType, ids, v.title, v.season, v.episode)
                if (!pelicula && medio != null && esAnime(medio, ids)) {
                    sinEquivalente++
                    return@mapNotNull null
                }
                // Una serie entera sin episodios no se manda nunca: en SIMKL marcaría la serie entera (MediosSimkl).
                if (medio == null || (!pelicula && (v.season == null || v.episode == null))) {
                    sinId++
                    return@mapNotNull null
                }
                val enSimkl = titulo(pelicula, ids)
                val yaTiene = when {
                    enSimkl == null -> false
                    pelicula -> true
                    enSimkl.estado in SIN_EPISODIOS -> true
                    else -> (v.season!! to v.episode!!) in enSimkl.episodios
                }
                if (yaTiene) {
                    yaEnSimkl++
                    return@mapNotNull null
                }
                val cuando = when {
                    v.watchedAt <= 0L -> MUY_ANTIGUO
                    v.watchedAt > ahora -> ahora
                    else -> v.watchedAt
                }
                VistoPorSubir(clave, medio, cuando)
            }
        return PlanSubida(pausas, subir, yaEnSimkl, sinId, sinEquivalente, atrasadas)
    }
}
