package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.Meta
import com.nuvio.tv.domain.model.NextToWatch
import com.nuvio.tv.domain.model.Video

/** El episodio (o la película) que reproduce el botón principal de la ficha. */
internal fun resolveHeroPlaybackVideo(
    meta: Meta,
    nextToWatch: NextToWatch?,
    episodesForSeason: List<Video>
): Video? {
    if (meta.type != ContentType.SERIES && meta.videos.isEmpty()) return null
    nextToWatch?.nextVideoId?.let { id -> meta.videos.firstOrNull { it.id == id }?.let { return it } }
    nextToWatch?.takeIf { it.isResume }?.watchProgress?.let { progress ->
        return Video(
            id = progress.videoId, title = progress.episodeTitle.orEmpty(), released = null,
            thumbnail = null, season = progress.season, episode = progress.episode, overview = null
        )
    }
    if (nextToWatch?.nextSeason != null && nextToWatch.nextEpisode != null) {
        meta.videos.firstOrNull {
            it.season == nextToWatch.nextSeason && it.episode == nextToWatch.nextEpisode
        }?.let { return it }
    }
    return meta.videos.firstOrNull {
        it.id == meta.behaviorHints?.defaultVideoId && it.available != false
    } ?: episodesForSeason.firstOrNull()
}
