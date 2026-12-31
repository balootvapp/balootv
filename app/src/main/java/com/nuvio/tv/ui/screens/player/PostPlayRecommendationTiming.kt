package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.reproductor.Saltos
import com.nuvio.tv.balootv.reproductor.SaltosYFinal
import com.nuvio.tv.domain.model.ContentType

private const val MOVIE_RECOMMENDATION_PREFETCH_LEAD_PERCENT = 5

// BalooTV: el final de una película ya no es un porcentaje (antes, el 96 % de los ajustes). Sale al empezar
// unos créditos de fiar de IntroDB o, si no los hay o hay escena (IntroDB o TMDB), al terminar el vídeo. La regla
// está en balootv/reproductor/SaltosYFinal.

internal fun postPlayRecommendationPrefetchProgress(
    contentType: String?,
    durationMs: Long = 0L,
    saltos: Saltos = Saltos.NINGUNO,
    escenaSegunTmdb: Boolean = false
): Float {
    if (resolvePostPlayContentType(contentType) != ContentType.MOVIE) {
        return POST_PLAY_RECOMMENDATION_PREFETCH_PROGRESS
    }
    val inicio = SaltosYFinal.inicioFinalPeliculaMs(durationMs, saltos, escenaSegunTmdb) ?: return 1f
    val triggerProgress = inicio.toFloat() / durationMs
    return (triggerProgress - MOVIE_RECOMMENDATION_PREFETCH_LEAD_PERCENT / 100f).coerceAtLeast(0f)
}

/** Si ya toca la pantalla de final (película) o la tarjeta de siguiente (serie). El fin real del vídeo va aparte. */
internal fun shouldShowPostPlayRecommendation(
    contentType: String?,
    positionMs: Long,
    durationMs: Long,
    saltos: Saltos = Saltos.NINGUNO,
    escenaSegunTmdb: Boolean = false
): Boolean {
    return when (resolvePostPlayContentType(contentType)) {
        ContentType.MOVIE -> {
            val inicio = SaltosYFinal.inicioFinalPeliculaMs(durationMs, saltos, escenaSegunTmdb) ?: return false
            positionMs.coerceIn(0L, durationMs) >= inicio
        }
        ContentType.SERIES -> PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
            positionMs = positionMs,
            durationMs = durationMs,
            saltos = saltos
        )
        else -> false
    }
}
