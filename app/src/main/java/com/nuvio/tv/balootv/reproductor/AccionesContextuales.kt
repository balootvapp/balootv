package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.tmdb.TmdbEpisodeEnrichment
import com.nuvio.tv.domain.model.Video

/**
 * Textos de las acciones contextuales del reproductor (la tarjeta de siguiente episodio), como las de tvOS:
 * aparecen solas en su momento, se ejecutan con OK y hablan como el resto de BalooTV.
 */
object AccionesContextuales {

    /** Segundos que la tarjeta de siguiente episodio deja para reaccionar antes de empezar sola. */
    const val CUENTA_ATRAS_S = SaltosYFinal.CUENTA_S

    /** "T1 · E2 · El camino real", como en las fichas. */
    fun episodio(temporada: Int, episodio: Int, titulo: String?): String =
        Frases.reproductor.episodio(temporada, episodio, titulo?.trim()?.takeIf { it.isNotEmpty() })

    /** Línea de estado de la tarjeta de siguiente episodio, o null si no hay nada que contar. [rodadaEnEspanol]: la serie. */
    fun estado(buscando: Boolean, cuentaAtras: Int?, rodadaEnEspanol: Boolean = false): String? = when {
        buscando -> if (rodadaEnEspanol) Frases.contenido.buscandoRodadaEnEspanol else Frases.contenido.buscando
        cuentaAtras != null -> Frases.reproductor.empiezaEn(cuentaAtras)
        else -> null
    }

    /** Hasta dónde llega la línea al acabar el segundo en curso, de 0 a 1, cuando quedan [restante]. */
    fun avance(restante: Int): Float = ((CUENTA_ATRAS_S - restante + 1).toFloat() / CUENTA_ATRAS_S).coerceIn(0f, 1f)
}

/** Episodios del addon con el título, la sinopsis y la imagen de TMDB en castellano cuando los hay. */
object EpisodiosTmdb {

    fun localizar(videos: List<Video>, tmdb: Map<Pair<Int, Int>, TmdbEpisodeEnrichment>): List<Video> {
        if (tmdb.isEmpty()) return videos
        return videos.map { v ->
            val e = tmdb[(v.season ?: return@map v) to (v.episode ?: return@map v)] ?: return@map v
            v.copy(
                title = e.title?.trim()?.takeIf { it.isNotEmpty() } ?: v.title,
                overview = e.overview?.trim()?.takeIf { it.isNotEmpty() } ?: v.overview,
                thumbnail = v.thumbnail ?: e.thumbnail,
            )
        }
    }
}
