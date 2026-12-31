package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.reproductor.Saltos
import com.nuvio.tv.balootv.reproductor.SaltosYFinal
import com.nuvio.tv.core.util.isEpisodeReleaseAired
import com.nuvio.tv.core.util.parseEpisodeReleaseLocalDate
import com.nuvio.tv.domain.model.Video
import java.time.Clock
import java.time.LocalDate

object PlayerNextEpisodeRules {
    fun resolveNextEpisode(
        videos: List<Video>,
        currentSeason: Int?,
        currentEpisode: Int
    ): Video? {
        // Absolute-numbered content (e.g. some anime via Kitsu) carries no season; order by episode
        // number alone and advance to the next one.
        if (currentSeason == null) {
            val sorted = videos
                .filter { it.episode != null }
                .sortedWith(compareBy<Video>({ it.season ?: 0 }, { it.episode ?: 0 }))
            val index = sorted.indexOfFirst { it.episode == currentEpisode }
            return if (index < 0) null else sorted.getOrNull(index + 1)
        }

        val sortedEpisodes = videos
            .filter { it.season != null && it.episode != null }
            .sortedWith(compareBy<Video> { it.season ?: Int.MAX_VALUE }.thenBy { it.episode ?: Int.MAX_VALUE })

        val currentIndex = sortedEpisodes.indexOfFirst {
            it.season == currentSeason && it.episode == currentEpisode
        }
        if (currentIndex < 0) return null

        return sortedEpisodes.getOrNull(currentIndex + 1)
    }

    /**
     * BalooTV: la tarjeta de siguiente episodio sale al empezar unos créditos de fiar de IntroDB o 30 s antes
     * del final (la regla común, en balootv/reproductor/SaltosYFinal); ya no hay umbral de ajustes.
     */
    fun shouldShowNextEpisodeCard(
        positionMs: Long,
        durationMs: Long,
        saltos: Saltos = Saltos.NINGUNO
    ): Boolean {
        // A duration below the current position is not a valid end-of-video signal.
        if (durationMs > 0L && positionMs > durationMs + END_OF_VIDEO_EPSILON_MS) return false
        val inicio = SaltosYFinal.inicioSiguienteMs(durationMs, saltos) ?: return false
        return positionMs >= inicio
    }

    /** True when a reading is clearly before the end and outside the next-episode window. */
    fun isAwayFromEnd(
        positionMs: Long,
        durationMs: Long,
        saltos: Saltos = Saltos.NINGUNO
    ): Boolean =
        durationMs > 0L &&
            positionMs < durationMs - NEAR_END_MS &&
            !shouldShowNextEpisodeCard(positionMs = positionMs, durationMs = durationMs, saltos = saltos)

    fun parseEpisodeReleaseDate(raw: String?): LocalDate? {
        return parseEpisodeReleaseLocalDate(raw)
    }

    fun hasEpisodeAired(raw: String?, clock: Clock = Clock.systemDefaultZone()): Boolean {
        return isEpisodeReleaseAired(raw, clock) ?: true
    }

    const val END_OF_VIDEO_EPSILON_MS = 1_000L

    /** How close to the duration MPV treats as the end of the file. */
    const val NEAR_END_MS = 500L
}
