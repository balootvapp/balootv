package com.nuvio.tv.balootv.simkl

import com.nuvio.tv.core.tracking.TrackingProgressProvider
import com.nuvio.tv.core.tracking.TrackingProviderId
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.domain.model.WatchProgress
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * SIMKL como fuente de progreso, en modo «espejo»: con SIMKL vinculado, lo visto y «Seguir viendo» siguen
 * saliendo de lo guardado en la tele, que es lo que manda. Este proveedor nunca es el activo (no hay
 * `WatchProgressSource` de SIMKL), así que sus flujos van vacíos; existe para que la app, con SIMKL conectado:
 * - le mande lo que se marca y desmarca (el reparto de `WatchProgressRepositoryImpl` solo escribe en los conectados),
 * - lo refresque al volver a la app (trae a la tele lo que se vio en otros aparatos),
 * - y borre su punto guardado al quitar algo de «Seguir viendo».
 */
@Singleton
class ProgresoSimkl @Inject constructor(
    cuenta: CuentaSimkl,
    private val sincronizacion: SincronizacionSimkl,
) : TrackingProgressProvider {
    override val providerId = TrackingProviderId.SIMKL
    override val isAuthenticated: Flow<Boolean> = cuenta.vinculada
    override val allProgress: Flow<List<WatchProgress>> = flowOf(emptyList())
    override val remoteProgressLoaded: Flow<Boolean> = flowOf(true)
    override val nextUpSeeds: Flow<List<WatchProgress>> = flowOf(emptyList())
    override val watchedMovieIds: Flow<Set<String>> = flowOf(emptySet())

    override fun episodeProgress(contentId: String): Flow<Map<Pair<Int, Int>, WatchProgress>> = flowOf(emptyMap())
    override fun airedEpisodeOrder(contentId: String): Flow<List<Pair<Int, Int>>> = flowOf(emptyList())
    override fun isWatched(contentId: String, videoId: String?, season: Int?, episode: Int?): Flow<Boolean> = flowOf(false)
    override suspend fun watchedShowEpisodes(): Map<String, Set<Pair<Int, Int>>> = emptyMap()
    override suspend fun showIdSiblings(): Map<String, Set<String>> = emptyMap()

    override suspend fun refresh(intent: TrackingRefreshIntent) = sincronizacion.sincronizar(intent)

    override suspend fun removeProgress(contentId: String, season: Int?, episode: Int?) =
        sincronizacion.quitarPunto(contentId, season, episode)

    /** SIMKL no tiene «ocultar»: lo que hace salir algo de «Seguir viendo» es borrar su punto guardado. */
    override suspend fun hideFromProgress(contentId: String) = sincronizacion.quitarPunto(contentId, null, null)

    override fun applyOptimisticProgress(progress: WatchProgress, quiet: Boolean) = Unit
    override fun applyOptimisticRemoval(contentId: String, season: Int?, episode: Int?) = Unit
    override fun clearOptimistic() = Unit
    override fun isHiddenFromProgress(contentId: String): Boolean = false
    override suspend fun prepareNextUpSeed(progress: WatchProgress): WatchProgress = progress
}
