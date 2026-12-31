package com.nuvio.tv.domain.repository

import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * Repository for managing watch progress data.
 */
interface WatchProgressRepository {
    
    /**
     * Get all watch progress items sorted by last watched (most recent first)
     */
    val allProgress: Flow<List<WatchProgress>>
    
    /**
     * Get items currently in progress (not completed, suitable for "Continue Watching")
     */
    val continueWatching: Flow<List<WatchProgress>>

    val watchedItems: Flow<List<WatchedItem>>
        get() = flowOf(emptyList())
    
    /**
     * Get watch progress for a specific content item (movie or series)
     */
    fun getProgress(contentId: String): Flow<WatchProgress?>

    fun getProgress(contentId: String, profileId: Int): Flow<WatchProgress?> =
        getProgress(contentId)
    
    /**
     * Get watch progress for a specific episode
     */
    fun getEpisodeProgress(contentId: String, season: Int, episode: Int): Flow<WatchProgress?>

    fun getEpisodeProgress(
        contentId: String,
        season: Int,
        episode: Int,
        profileId: Int
    ): Flow<WatchProgress?> = getEpisodeProgress(contentId, season, episode)
    
    /**
     * Get all episode progress for a series as a map of (season, episode) to progress
     */
    fun getAllEpisodeProgress(contentId: String): Flow<Map<Pair<Int, Int>, WatchProgress>>

    fun getAllEpisodeProgress(
        contentId: String,
        profileId: Int
    ): Flow<Map<Pair<Int, Int>, WatchProgress>> = getAllEpisodeProgress(contentId)

    /**
     * Get the aired episode order for a series when available from the current progress backend.
     */
    fun getAiredEpisodeOrder(contentId: String): Flow<List<Pair<Int, Int>>>

    /**
     * Get completed series episode seeds suitable for building a lightweight "Next Up".
     */
    fun observeNextUpSeeds(): Flow<List<WatchProgress>>

    /**
     * Emits true when the remote progress source has completed its initial load.
     */
    fun observeRemoteProgressLoaded(): Flow<Boolean>

    /** BalooTV: si la cuenta ya ha dicho qué episodios de la serie [contentId] se han visto. Sin cuenta, siempre. */
    fun observeEpisodeProgressLoaded(contentId: String): Flow<Boolean>

    /** BalooTV: los episodios vistos de la serie [contentId]; null si la cuenta no los ha dicho a tiempo. Sin [esperar], los que se sepan ya. */
    suspend fun episodiosVistos(contentId: String, esperar: Boolean = true): Set<Pair<Int, Int>>?

    /** BalooTV: si la película [contentId] está vista; null si no consta y la cuenta no ha contestado. */
    suspend fun peliculaVista(contentId: String): Boolean?

    /**
     * Emits immediate optimistic updates that should patch Continue Watching
     * without waiting for the regular progress flows to settle.
     */
    fun observeOptimisticContinueWatchingUpdates(): Flow<WatchProgress>

    suspend fun prepareNextUpSeed(progress: WatchProgress): WatchProgress


    /**
     * Returns whether the item is marked as watched/completed.
     * For series episodes pass both [season] and [episode].
     */
    fun isWatched(contentId: String, videoId: String? = null, season: Int? = null, episode: Int? = null): Flow<Boolean>
    
    fun observeWatchedMovieIds(): Flow<Set<String>>

    /**
     * Apply an optimistic addition or removal to the watched movie IDs set.
     * Used for immediate badge feedback before the backend confirms the change.
     * Pass [add] = true to mark as watched, false to unmark.
     * The [ids] should include all ID variants for the content (e.g. "tmdb:123", "tt1234567").
     */
    fun applyOptimisticWatchedMovie(ids: Set<String>, add: Boolean) {}

    /**
     * Revert a previous optimistic update (e.g. on failure).
     */
    fun revertOptimisticWatchedMovie(ids: Set<String>, add: Boolean) {}

    /**
     * Returns per-show watched episodes from the active source.
     * Empty map when no data is available.
     */
    suspend fun getWatchedShowEpisodes(): Map<String, Set<Pair<Int, Int>>>

    /**
     * Returns sibling ID mapping: each content ID maps to its alternate IDs
     * from the same show (e.g. IMDB ↔ TMDB). Empty map for non-Trakt sources.
     */
    suspend fun getShowIdSiblings(): Map<String, Set<String>>

    fun isWatchedByVideoId(videoId: String, episode: Int): Boolean? = null

    /**
     * Save or update watch progress
     */
    suspend fun saveProgress(progress: WatchProgress, syncRemote: Boolean = true)

    suspend fun saveProgress(
        progress: WatchProgress,
        profileId: Int,
        syncRemote: Boolean = true
    ) = saveProgress(progress, syncRemote)

    /**
     * Save or update multiple watch progress entries in a single batch.
     */
    suspend fun saveProgressBatch(progressList: List<WatchProgress>, syncRemote: Boolean = true)
    
    suspend fun removeProgress(contentId: String, season: Int? = null, episode: Int? = null)

    suspend fun removeFromHistory(contentId: String, videoId: String? = null, season: Int? = null, episode: Int? = null)

    /** BalooTV: deja de constar visto en la tele, sin tocar la cuenta, que ya lo ha quitado (la pantalla de Historial). */
    suspend fun olvidarVisto(contentId: String, season: Int?, episode: Int?)

    /** BalooTV: consta en la tele visto, o a medias, después de [momento]. */
    suspend fun vistoDespuesDe(contentId: String, season: Int?, episode: Int?, momento: Long): Boolean

    /** Quita la serie de «Seguir viendo» en los servicios conectados (Trakt: la oculta del progreso). */
    suspend fun hideFromContinueWatching(contentId: String) {}

    /**
     * Mark content as completed
     */
    suspend fun markAsCompleted(progress: WatchProgress, broadcastTrackingHistory: Boolean = true)

    suspend fun markAsCompleted(
        progress: WatchProgress,
        profileId: Int,
        broadcastTrackingHistory: Boolean = true
    ) = markAsCompleted(progress, broadcastTrackingHistory)

    /**
     * Mark multiple episodes as completed in a single batch operation.
     * More efficient than calling [markAsCompleted] in a loop.
     * BalooTV: primero en la cuenta; si no lo guarda, lanza y aquí no cambia nada.
     */
    suspend fun markAsCompletedBatch(progressList: List<WatchProgress>)

    /**
     * Remove multiple episodes from history in a single batch operation.
     * BalooTV: primero en la cuenta; si no lo quita, lanza y aquí no cambia nada.
     */
    suspend fun removeFromHistoryBatch(
        contentId: String,
        videoId: String?,
        episodes: List<Triple<Int, Int, String?>>
    )
    
    /**
     * Clear all watch progress
     */
    suspend fun clearAll()

    /**
     * Returns true if the show is dropped/hidden from progress on the active source.
     */
    fun isDroppedShow(contentId: String): Boolean

    fun hasActiveTrackingProgressProvider(): Boolean
    fun activeProviderOwnsCompletedHistoryProjection(): Boolean
    fun activeProviderContinueWatchingCutoffEpochMs(daysCap: Int, nowEpochMs: Long): Long?
    fun shouldUseAsNextUpSeed(progress: WatchProgress, nowEpochMs: Long): Boolean
    suspend fun normalizeParentContentId(parentContentId: String, videoId: String?): String

    suspend fun normalizeParentContentId(
        parentContentId: String,
        videoId: String?,
        profileId: Int
    ): String = normalizeParentContentId(parentContentId, videoId)
}
