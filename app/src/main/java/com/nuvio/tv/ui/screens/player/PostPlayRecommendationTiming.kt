package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.data.local.NextEpisodeThresholdMode
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.domain.model.ContentType

private const val MOVIE_RECOMMENDATION_PREFETCH_LEAD_PERCENT = 5

internal fun postPlayRecommendationPrefetchProgress(
    contentType: String?,
    movieThresholdPercent: Int,
    durationMs: Long = 0L,
    escenaSegunTmdb: Boolean = false
): Float {
    if (resolvePostPlayContentType(contentType) != ContentType.MOVIE) {
        return POST_PLAY_RECOMMENDATION_PREFETCH_PROGRESS
    }
    val threshold = movieThresholdPercent.coerceIn(
        PlayerSettings.MIN_POST_PLAY_MOVIE_THRESHOLD_PERCENT,
        PlayerSettings.MAX_POST_PLAY_MOVIE_THRESHOLD_PERCENT
    )
    val triggerProgress = if (durationMs > 0L) {
        movieRecommendationTriggerPositionMs(durationMs, threshold, escenaSegunTmdb).toFloat() / durationMs
    } else {
        threshold / 100f
    }
    return (triggerProgress - MOVIE_RECOMMENDATION_PREFETCH_LEAD_PERCENT / 100f).coerceAtLeast(0f)
}

internal fun shouldShowPostPlayRecommendation(
    contentType: String?,
    positionMs: Long,
    durationMs: Long,
    movieThresholdPercent: Int,
    episodeThresholdMode: NextEpisodeThresholdMode,
    episodeThresholdPercent: Float,
    episodeThresholdMinutesBeforeEnd: Float,
    escenaSegunTmdb: Boolean = false
): Boolean {
    return when (resolvePostPlayContentType(contentType)) {
        ContentType.MOVIE -> shouldShowMovieRecommendation(
            positionMs = positionMs,
            durationMs = durationMs,
            thresholdPercent = movieThresholdPercent,
            escenaSegunTmdb = escenaSegunTmdb
        )
        ContentType.SERIES -> PlayerNextEpisodeRules.shouldShowNextEpisodeCard(
            positionMs = positionMs,
            durationMs = durationMs,
            thresholdMode = episodeThresholdMode,
            thresholdPercent = episodeThresholdPercent,
            thresholdMinutesBeforeEnd = episodeThresholdMinutesBeforeEnd
        )
        else -> false
    }
}

private fun shouldShowMovieRecommendation(
    positionMs: Long,
    durationMs: Long,
    thresholdPercent: Int,
    escenaSegunTmdb: Boolean
): Boolean {
    if (durationMs <= 0L) return false
    val position = positionMs.coerceIn(0L, durationMs)
    return position >= movieRecommendationTriggerPositionMs(durationMs, thresholdPercent, escenaSegunTmdb)
}

private fun movieRecommendationTriggerPositionMs(
    durationMs: Long,
    thresholdPercent: Int,
    escenaSegunTmdb: Boolean
): Long {
    // BalooTV (C6): TMDB dice que hay escena: la recomendación espera al final para no taparla.
    if (escenaSegunTmdb) return durationMs
    val threshold = thresholdPercent.coerceIn(
        PlayerSettings.MIN_POST_PLAY_MOVIE_THRESHOLD_PERCENT,
        PlayerSettings.MAX_POST_PLAY_MOVIE_THRESHOLD_PERCENT
    )
    return kotlin.math.ceil(durationMs * (threshold / 100.0)).toLong()
}
