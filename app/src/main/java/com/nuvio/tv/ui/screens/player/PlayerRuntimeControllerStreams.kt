package com.nuvio.tv.ui.screens.player

import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.media3.common.util.UnstableApi
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.debrid.DirectDebridPlayableResult
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.player.StreamAutoPlaySelector
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.StreamAutoPlaySource
import com.nuvio.tv.domain.model.AddonStreams
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.enabledAddons
import com.nuvio.tv.ui.components.SourceChipItem
import com.nuvio.tv.ui.components.SourceChipStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Hard ceiling for next-episode stream search to prevent hanging forever. */
private const val NEXT_EPISODE_HARD_TIMEOUT_MS = 120_000L
private const val CLOUD_LIBRARY_AUTO_NEXT_TIMEOUT_MS = 65_000L

/**
 * Schedules incremental badge matching for source streams in the background.
 * Only processes addon groups not yet badged, emits UI update every 5 streams.
 */
internal fun PlayerRuntimeController.scheduleSourceBadgeApplication() {
    val state = _uiState.value
    val newAddons = state.sourceAvailableAddons.filter { it !in sourceBadgedAddonNames }
    if (newAddons.isEmpty()) return

    sourceBadgeJob = scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val allNewStreams = newAddons.flatMap { addonName ->
            _uiState.value.sourceAllStreams.filter { it.addonName == addonName }
        }
        if (allNewStreams.isEmpty() || !streamBadgePresentation.hasActiveFilters()) {
            sourceBadgedAddonNames = sourceBadgedAddonNames + newAddons.toSet()
            return@launch
        }
        val chunks = allNewStreams.chunked(5)
        for (chunk in chunks) {
            val chunkGroup = com.nuvio.tv.domain.model.AddonStreams(addonName = "", addonLogo = null, streams = chunk)
            val badgedChunk = streamBadgePresentation.apply(listOf(chunkGroup))
                .firstOrNull()?.streams ?: chunk
            val badgedByKey = badgedChunk.associateBy { it.sourceBadgeMergeKey() }
            _uiState.update { current ->
                val updatedAll = current.sourceAllStreams.map { s ->
                    badgedByKey[s.sourceBadgeMergeKey()] ?: s
                }
                val selectedAddon = current.sourceSelectedAddonFilter
                val fullFiltered = updatedAll.filterByAddon(selectedAddon)
                sourceFilterFullList = fullFiltered
                val pageEnd = current.sourceFilteredStreams.size.coerceAtMost(fullFiltered.size)
                    .coerceAtLeast(SOURCE_FILTER_PAGE_SIZE.coerceAtMost(fullFiltered.size))
                current.copy(
                    sourceAllStreams = updatedAll,
                    sourceFilteredStreams = if (pageEnd >= fullFiltered.size) fullFiltered
                        else fullFiltered.subList(0, pageEnd)
                )
            }
            val coveredAddons = chunk.map { it.addonName }.toSet()
            sourceBadgedAddonNames = sourceBadgedAddonNames + coveredAddons
        }
    }
}

/**
 * Schedules badge matching for episode streams in the background.
 */
internal fun PlayerRuntimeController.scheduleEpisodeBadgeApplication() {
    episodeBadgeJob?.cancel()
    episodeBadgeJob = scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val streams = _uiState.value.episodeAllStreams
        if (streams.isEmpty()) return@launch
        val group = com.nuvio.tv.domain.model.AddonStreams(addonName = "", addonLogo = null, streams = streams)
        val badged = streamBadgePresentation.apply(listOf(group))
        val badgedStreams = badged.flatMap { it.streams }
        if (badgedStreams == streams) return@launch
        _uiState.update { current ->
            val selectedAddon = current.episodeSelectedAddonFilter
            current.copy(
                episodeAllStreams = badgedStreams,
                episodeFilteredStreams = if (selectedAddon == null) badgedStreams else badgedStreams.filter { it.addonName == selectedAddon }
            )
        }
    }
}

private fun Stream.sourceBadgeMergeKey(): String {
    infoHash?.lowercase()?.let { return "$addonName|$it:${fileIdx ?: ""}" }
    val playableUrl = url ?: clientResolve?.let { resolve ->
        resolve.stream?.raw?.filename ?: resolve.infoHash
    }
    if (playableUrl != null) return "$addonName|$playableUrl"
    return "$addonName|${name}:${title}:${description?.hashCode() ?: 0}"
}

internal fun PlayerRuntimeController.showEpisodesPanel() {
    _uiState.update {
        it.copy(
            showEpisodesPanel = true,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showMoreDialog = false
        )
    }

    val desiredSeason = currentSeason ?: _uiState.value.episodesSelectedSeason
    if (_uiState.value.episodesAll.isNotEmpty() && desiredSeason != null) {
        selectEpisodesSeason(desiredSeason)
    } else {
        loadEpisodesIfNeeded()
    }
}

private fun Stream.isReadyForDebridPreparation(): Boolean =
    getStreamUrl().isNullOrBlank() &&
        (isDirectDebrid() || (needsLocalDebridResolve() && debridCacheStatus?.state == StreamDebridCacheState.CACHED))

internal fun PlayerRuntimeController.showSourcesPanel() {
    _uiState.update {
        it.copy(
            showSourcesPanel = true,
            // BalooTV: el aviso de la última elección no se queda al volver a abrir el panel.
            sourceStreamsError = null,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showMoreDialog = false,
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            lineasFuente = it.lineasFuente ?: emptyList(),
            // Sin líneas (la primera vez o tras apartar un enlace) hay que calcularlas, aunque los enlaces ya estén.
            fuentesListas = it.fuentesListas && it.lineasFuente != null
        )
    }
    loadSourceStreams(forceRefresh = false)
    // Con las fuentes ya en memoria no llega otra tanda: se recalculan las líneas (marca de la que suena).
    val yaCargadas = _uiState.value.sourceAllStreams
    if (yaCargadas.isNotEmpty()) scope.launch {
        actualizarLineasFuente(yaCargadas)
        // Si aún se están pidiendo fuentes, lo dice la búsqueda al acabar.
        if (sourceStreamsFetchCompleted) _uiState.update { it.copy(fuentesListas = true) }
    }
}

internal fun PlayerRuntimeController.buildSourceRequestKey(type: String, videoId: String, season: Int?, episode: Int?): String {
    return "$type|$videoId|${season ?: -1}|${episode ?: -1}"
}

private data class SourceStreamsRequest(
    val type: String,
    val videoId: String,
    val season: Int?,
    val episode: Int?
)

internal data class PeticionFuentesBalooTV(val type: String, val videoId: String, val season: Int?, val episode: Int?)

internal fun PlayerRuntimeController.currentSourceStreamsRequestForBalooTV(): PeticionFuentesBalooTV? =
    currentSourceStreamsRequest()?.let { PeticionFuentesBalooTV(it.type, it.videoId, it.season, it.episode) }

private fun PlayerRuntimeController.currentSourceStreamsRequest(): SourceStreamsRequest? =
    if (contentType in listOf("series", "tv") && currentSeason != null && currentEpisode != null) {
        SourceStreamsRequest(
            type = contentType ?: return null,
            videoId = currentVideoId ?: contentId ?: return null,
            season = currentSeason,
            episode = currentEpisode
        )
    } else {
        SourceStreamsRequest(
            type = contentType ?: "movie",
            videoId = contentId ?: return null,
            season = null,
            episode = null
        )
    }

internal fun PlayerRuntimeController.loadSourceStreams(forceRefresh: Boolean) {
    val request = currentSourceStreamsRequest() ?: run {
        // Sin nada que pedir no hay búsqueda que acabe.
        _uiState.update { it.copy(fuentesListas = true) }
        return
    }
    val type = request.type
    val vid = request.videoId
    val seasonArg = request.season
    val episodeArg = request.episode

    val requestKey = buildSourceRequestKey(type = type, videoId = vid, season = seasonArg, episode = episodeArg)
    val state = _uiState.value
    val hasCachedPayload = state.sourceAllStreams.isNotEmpty() || state.sourceStreamsError != null

    // Fully completed cache hit — nothing to do
    if (!forceRefresh && requestKey == sourceStreamsCacheRequestKey && hasCachedPayload && sourceStreamsFetchCompleted) {
        return
    }
    // Already loading the same request — don't restart
    if (!forceRefresh && state.isLoadingSourceStreams && requestKey == sourceStreamsCacheRequestKey) {
        return
    }

    val targetChanged = requestKey != sourceStreamsCacheRequestKey
    val isResume = !forceRefresh && !targetChanged && requestKey == sourceStreamsCacheRequestKey && hasCachedPayload && !sourceStreamsFetchCompleted
    sourceStreamsScope?.cancel()
    sourceStreamsJob = null
    val newScope = kotlinx.coroutines.CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob())
    sourceStreamsScope = newScope
    sourceChipErrorDismissJob?.cancel()
    sourceStreamsJob = newScope.launch {
        sourceStreamsCacheRequestKey = requestKey
        sourceStreamsFetchCompleted = false
        if (forceRefresh || targetChanged) sourceBadgedAddonNames = emptySet()
        _uiState.update {
            it.copy(
                isLoadingSourceStreams = true,
                fuentesListas = false,
                sourceStreamsError = null,
                sourceAllStreams = if (forceRefresh || targetChanged) emptyList() else it.sourceAllStreams,
                sourceSelectedAddonFilter = if (forceRefresh || targetChanged) null else it.sourceSelectedAddonFilter,
                sourceFilteredStreams = if (forceRefresh || targetChanged) emptyList() else it.sourceFilteredStreams,
                sourceAvailableAddons = if (forceRefresh || targetChanged) emptyList() else it.sourceAvailableAddons,
                sourceChips = if (forceRefresh || targetChanged) emptyList() else it.sourceChips
            )
        }

        val installedAddons = addonRepository.getInstalledAddons().first().enabledAddons()
        val installedAddonOrder = installedAddons.map { it.displayName }
        val installedAddonNames = installedAddonOrder.toSet()
        var debridPreparationLaunched = false

        // On resume, skip chip reset — keep existing chip statuses
        if (!isResume) {
            updateSourceChipsForFetchStart(type, vid, installedAddons)
        }

        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = vid,
            season = seasonArg,
            episode = episodeArg,
            forceRefresh = forceRefresh
        ).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    val addonStreams = StreamAutoPlaySelector.orderAddonStreams(result.data, installedAddonOrder)
                    val allStreams = addonStreams.flatMap { it.streams }
                    val availableAddons = addonStreams.map { it.addonName }
                    _uiState.update {
                        // On resume, merge fresh results with any previously cached streams
                        val mergedAllStreams = if (isResume && it.sourceAllStreams.isNotEmpty()) {
                            mergeSourceStreams(it.sourceAllStreams, allStreams)
                        } else {
                            allStreams
                        }
                        // Preserve badges already computed by prior badge jobs
                        val existingBadged = it.sourceAllStreams
                            .filter { s -> s.badges.isNotEmpty() }
                            .associateBy { s -> s.sourceBadgeMergeKey() }
                        val badgePreserved = if (existingBadged.isEmpty()) {
                            mergedAllStreams
                        } else {
                            mergedAllStreams.map { s ->
                                val existing = existingBadged[s.sourceBadgeMergeKey()]
                                if (existing != null && s.badges.isEmpty()) s.copy(badges = existing.badges) else s
                            }
                        }
                        val mergedAvailableAddons = if (isResume && it.sourceAvailableAddons.isNotEmpty()) {
                            (it.sourceAvailableAddons + availableAddons).distinct()
                        } else {
                            availableAddons
                        }
                        val selectedAddon = it.sourceSelectedAddonFilter
                        val filteredStreams = if (selectedAddon == null) {
                            badgePreserved
                        } else {
                            badgePreserved.filter { stream -> stream.addonName == selectedAddon }
                        }
                        sourceFilterFullList = filteredStreams
                        val paginatedStreams = if (filteredStreams.size > SOURCE_FILTER_PAGE_SIZE) {
                            filteredStreams.subList(0, SOURCE_FILTER_PAGE_SIZE)
                        } else {
                            filteredStreams
                        }
                        it.copy(
                            isLoadingSourceStreams = false,
                            sourceAllStreams = badgePreserved,
                            sourceFilteredStreams = paginatedStreams,
                            sourceAvailableAddons = mergedAvailableAddons,
                            sourceChips = mergeSourceChipStatuses(
                                existing = it.sourceChips,
                                succeededNames = addonStreams.map { group -> group.addonName }
                            ),
                            sourceStreamsError = null
                        )
                    }
                    launchSourceDebridPreparationIfNeeded(
                        launched = debridPreparationLaunched,
                        streams = allStreams,
                        season = seasonArg,
                        episode = episodeArg,
                        installedAddonNames = installedAddonNames,
                    ) { debridPreparationLaunched = true }
                    scheduleSourceBadgeApplication()
                    actualizarLineasFuente(allStreams)
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingSourceStreams = false,
                            // BalooTV: en castellano, no el texto de la excepción.
                            sourceStreamsError = com.nuvio.tv.balootv.errores.MensajesError
                                .sinFuentes(hayRed(), conError = 1, total = 1).texto
                        )
                    }
                }

                NetworkResult.Loading -> {
                    _uiState.update { it.copy(isLoadingSourceStreams = true) }
                }
            }
        }
        sourceStreamsFetchCompleted = true
        _uiState.update { it.copy(fuentesListas = true) }
        markRemainingSourceChipsAsError()
    }
}

/**
 * Merge fresh stream results with previously cached streams.
 * Newer entries for the same stream (matched by addon + url/infoHash) replace older ones.
 */
private fun mergeSourceStreams(cached: List<Stream>, fresh: List<Stream>): List<Stream> {
    val merged = LinkedHashMap<String, Stream>()
    cached.forEach { stream -> merged[stream.mergeKey()] = stream }
    fresh.forEach { stream -> merged[stream.mergeKey()] = stream }
    return merged.values.toList()
}

private fun Stream.mergeKey(): String =
    infoHash?.lowercase()?.let { hash -> "$addonName|$hash:${fileIdx ?: ""}" }
        ?: "$addonName|${getStreamUrl() ?: externalUrl ?: ytId ?: "${name}:${title}"}"

private fun PlayerRuntimeController.launchSourceDebridPreparationIfNeeded(
    launched: Boolean,
    streams: List<Stream>,
    season: Int?,
    episode: Int?,
    installedAddonNames: Set<String>,
    markLaunched: () -> Unit
) {
    if (launched || streams.none { it.isReadyForDebridPreparation() }) {
        return
    }
    markLaunched()
    // Off the main thread, like the stream screen: each prepared link rewrites the stream list.
    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val playerSettings = playerSettingsDataStore.playerSettings.first()
        directDebridStreamPreparer.prepare(
            streams = streams,
            season = season,
            episode = episode,
            playerSettings = playerSettings,
            installedAddonNames = installedAddonNames
        ) { original, prepared ->
            replacePreparedSourceStream(original, prepared)
        }
    }
}

private fun PlayerRuntimeController.replacePreparedSourceStream(
    original: Stream,
    prepared: Stream
) {
    _uiState.update { state ->
        val updatedStreams = replacePreparedFlatStreams(
            streams = state.sourceAllStreams,
            original = original,
            prepared = prepared
        )
        if (updatedStreams == state.sourceAllStreams) {
            state
        } else {
            val selectedAddon = state.sourceSelectedAddonFilter
            val fullFiltered = updatedStreams.filterByAddon(selectedAddon)
            sourceFilterFullList = fullFiltered
            val pageEnd = state.sourceFilteredStreams.size.coerceAtMost(fullFiltered.size)
                .coerceAtLeast(SOURCE_FILTER_PAGE_SIZE.coerceAtMost(fullFiltered.size))
            state.copy(
                sourceAllStreams = updatedStreams,
                sourceFilteredStreams = if (pageEnd >= fullFiltered.size) fullFiltered
                    else fullFiltered.subList(0, pageEnd)
            )
        }
    }
}

internal fun PlayerRuntimeController.dismissSourcesPanel() {
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    sourceChipErrorDismissJob?.cancel()
    _uiState.update {
        it.copy(
            showSourcesPanel = false,
            isLoadingSourceStreams = false
        )
    }
    scheduleHideControls()
}

internal fun PlayerRuntimeController.expandSourceFilteredStreamsIfNeeded() {
    val current = _uiState.value.sourceFilteredStreams
    val full = sourceFilterFullList
    if (current.size >= full.size) return
    val nextEnd = (current.size + SOURCE_FILTER_PAGE_SIZE).coerceAtMost(full.size)
    _uiState.update {
        it.copy(sourceFilteredStreams = full.subList(0, nextEnd))
    }
}

private const val SOURCE_FILTER_PAGE_SIZE = 100

private suspend fun PlayerRuntimeController.updateSourceChipsForFetchStart(
    type: String,
    videoId: String,
    installedAddons: List<com.nuvio.tv.domain.model.Addon>
) {
    val addonNames = installedAddons
        .filter { it.supportsStreamResourceForChip(type, videoId) }
        .map { it.displayName }

    val ordered = addonNames.distinct()
    _uiState.update {
        it.copy(
            sourceChips = ordered.map { name -> SourceChipItem(name, SourceChipStatus.LOADING) }
        )
    }
}

private fun PlayerRuntimeController.mergeSourceChipStatuses(
    existing: List<SourceChipItem>,
    succeededNames: List<String>
): List<SourceChipItem> {
    if (succeededNames.isEmpty()) return existing
    if (existing.isEmpty()) {
        return succeededNames.distinct().map { SourceChipItem(it, SourceChipStatus.SUCCESS) }
    }

    val successSet = succeededNames.toSet()
    val updated = existing.map { chip ->
        if (chip.name in successSet) chip.copy(status = SourceChipStatus.SUCCESS) else chip
    }.toMutableList()

    val known = updated.map { it.name }.toSet()
    succeededNames.forEach { name ->
        if (name !in known) updated += SourceChipItem(name, SourceChipStatus.SUCCESS)
    }
    return updated
}

private fun PlayerRuntimeController.markRemainingSourceChipsAsError() {
    var markedAnyError = false
    _uiState.update { state ->
        if (!state.sourceChips.any { it.status == SourceChipStatus.LOADING }) return@update state
        markedAnyError = true
        state.copy(
            sourceChips = state.sourceChips.map { chip ->
                if (chip.status == SourceChipStatus.LOADING) {
                    chip.copy(status = SourceChipStatus.ERROR)
                } else {
                    chip
                }
            }
        )
    }
    if (!markedAnyError) return

    sourceChipErrorDismissJob?.cancel()
    sourceChipErrorDismissJob = scope.launch {
        delay(1600L)
        _uiState.update { state ->
            state.copy(
                sourceChips = state.sourceChips.filterNot { it.status == SourceChipStatus.ERROR }
            )
        }
    }
}

private suspend fun PlayerRuntimeController.updateEpisodeSourceChipsForFetchStart(
    type: String,
    videoId: String,
    installedAddons: List<com.nuvio.tv.domain.model.Addon>
) {
    val addonNames = installedAddons
        .filter { it.supportsStreamResourceForChip(type, videoId) }
        .map { it.displayName }

    val ordered = addonNames.distinct()
    _uiState.update {
        it.copy(
            episodeSourceChips = ordered.map { name -> SourceChipItem(name, SourceChipStatus.LOADING) }
        )
    }
}

private fun PlayerRuntimeController.markRemainingEpisodeSourceChipsAsError() {
    var markedAnyError = false
    _uiState.update { state ->
        if (!state.episodeSourceChips.any { it.status == SourceChipStatus.LOADING }) return@update state
        markedAnyError = true
        state.copy(
            episodeSourceChips = state.episodeSourceChips.map { chip ->
                if (chip.status == SourceChipStatus.LOADING) {
                    chip.copy(status = SourceChipStatus.ERROR)
                } else {
                    chip
                }
            }
        )
    }
    if (!markedAnyError) return

    scope.launch {
        delay(1600L)
        _uiState.update { state ->
            state.copy(
                episodeSourceChips = state.episodeSourceChips.filterNot { it.status == SourceChipStatus.ERROR }
            )
        }
    }
}

private fun com.nuvio.tv.domain.model.Addon.supportsStreamResourceForChip(type: String, videoId: String): Boolean {
    return resources.any { resource ->
        resource.name == "stream" &&
            (resource.types.isEmpty() || resource.types.any { it.equals(type, ignoreCase = true) }) &&
            run {
                val prefixes = resource.idPrefixes?.takeIf { it.isNotEmpty() }
                    ?: idPrefixes.takeIf { it.isNotEmpty() }
                prefixes == null || prefixes.any { prefix -> videoId.startsWith(prefix) }
            }
    }
}

// The launch stream's filename belongs to that stream only, so a newly selected stream without a
// filename hint falls back to its own url rather than inheriting it.
internal fun streamFilenameFromUrl(url: String): String? =
    url.substringBefore('?').substringAfterLast('/', "")
        .takeIf { it.isNotBlank() && it.contains('.') }

private fun PlayerRuntimeController.applySelectedStreamState(
    stream: Stream,
    url: String,
    headers: Map<String, String>
) {
    val playbackRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(url, headers)
    currentStreamUrl = playbackRequest.url
    currentHeaders = playbackRequest.headers
    currentFilename = stream.behaviorHints?.filename ?: streamFilenameFromUrl(playbackRequest.url)
    currentStreamResponseHeaders = stream.behaviorHints?.proxyHeaders?.response.orEmpty()
    currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
        url = playbackRequest.url,
        filename = currentFilename,
        responseHeaders = currentStreamResponseHeaders
    )
    // A source switch mints a new debrid link for the same file, and without a file index a
    // multi-file torrent could hand one file's bytes to another, so that case keys on the url.
    val fileIdx = stream.getEffectiveFileIdx()
    huellaFuente = com.nuvio.tv.balootv.fuentes.Huella.de(stream.getEffectiveInfoHash(), fileIdx, stream.url ?: playbackRequest.url)
    currentStreamCacheKey = stream.getEffectiveInfoHash()?.lowercase()?.takeIf { fileIdx != null }?.let { hash ->
        "$hash:$fileIdx"
    }
    parsingErrorProbeAttempted = false
    applyStreamMetadata(stream)
}

/**
 * Apply stream metadata that is common to source and episode switches.
 * Ensures binge-group, addon info, and video hints are always set regardless
 * of stream type — critical for next-episode binge matching.
 */
private fun PlayerRuntimeController.applyStreamMetadata(stream: Stream) {
    currentStreamBingeGroup = stream.behaviorHints?.bingeGroup
    currentVideoHash = stream.behaviorHints?.videoHash
    currentVideoSize = stream.behaviorHints?.videoSize
    streamSubtitles = stream.subtitles
    currentAddonName = stream.addonName
    currentAddonLogo = stream.addonLogo
    currentStreamDescription = stream.description
    origenCopia = com.nuvio.tv.balootv.reproductor.RelojesSubtitulos.origen(stream)
    currentVideoCodec = null
    currentVideoWidth = null
    currentVideoHeight = null
    currentVideoBitrate = null
    persistBingeGroup(stream.behaviorHints?.bingeGroup, stream.behaviorHints?.filename, stream.infoHash)
}

// Persist binge group per content so subsequent episode plays
// (from CW, Details, or next-episode) can reuse the same source group.
private fun PlayerRuntimeController.persistBingeGroup(bingeGroup: String?, filename: String? = null, infoHash: String? = null) {
    val cid = contentId
    if (cid != null) {
        scope.launch(kotlinx.coroutines.NonCancellable) {
            bingeGroupCacheDataStore.replace(cid, bingeGroup, filename, infoHash, contenidoDeLaSesion)
        }
    }
}

/**
 * Moves the stream metadata onto the release an addon redirected playback to.
 *
 * Some addons fail over by redirecting the player to the next stream they listed, and the player
 * follows that silently, so without this the stream info, the filename hints and the saved link
 * keep describing the stream that never opened. The target is looked up
 * only among streams already in memory: a search started here would compete with playback.
 */
internal fun PlayerRuntimeController.handleStreamRedirect(requestedUrl: String, resolvedUrl: String) {
    scope.launch {
        if (requestedUrl != currentStreamUrl) return@launch
        // BalooTV: el enlace ha acabado en un vídeo de aviso de la fuente (AllDebrid bloqueado, u otro fallo), no en la
        // película. Se para y se trata como un fallo de la cuenta o de la fuente.
        com.nuvio.tv.balootv.cuenta.BloqueoServicio.aviso(resolvedUrl)?.let { aviso ->
            atenderVideoDeAviso(aviso)
            return@launch
        }
        val addonName = currentAddonName
        val target = findRedirectTargetStream(_uiState.value.sourceAllStreams, addonName, requestedUrl, resolvedUrl)
            ?: currentSourceStreamsRequest()?.let { request ->
                streamRepository.getCachedStreamsFromAllAddons(
                    type = request.type,
                    videoId = request.videoId,
                    season = request.season,
                    episode = request.episode
                )?.let { cached ->
                    findRedirectTargetStream(cached.flatMap { it.streams }, addonName, requestedUrl, resolvedUrl)
                }
            }
        if (target == null) {
            Log.d(PlayerRuntimeController.TAG, "Stream redirect matched no listed stream")
            return@launch
        }
        // The lookup suspends, so the user may have switched streams meanwhile.
        if (requestedUrl != currentStreamUrl) return@launch
        Log.i(
            PlayerRuntimeController.TAG,
            "Stream redirected to another listed release, now showing ${target.name ?: target.addonName}"
        )
        currentFilename = target.behaviorHints?.filename
        currentVideoHash = target.behaviorHints?.videoHash
        currentVideoSize = target.behaviorHints?.videoSize
        currentStreamBingeGroup = target.behaviorHints?.bingeGroup
        currentAddonName = target.addonName
        currentAddonLogo = target.addonLogo
        currentStreamDescription = target.description
        origenCopia = com.nuvio.tv.balootv.reproductor.RelojesSubtitulos.origen(target)
        // BalooTV: si se aparta, que sea lo que suena y no lo que se pidió.
        com.nuvio.tv.balootv.fuentes.Huella.de(target.getEffectiveInfoHash(), target.getEffectiveFileIdx(), target.url ?: resolvedUrl)
            ?.let { huellaFuente = it }
        persistBingeGroup(currentStreamBingeGroup)
        _uiState.update {
            it.copy(
                currentStreamName = target.name ?: target.addonName,
                currentStreamAddonName = target.addonName
            )
        }
        // The saved link points at the release that played, so a resume goes straight to it.
        val targetRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(
            target.getStreamUrl() ?: resolvedUrl,
            currentHeaders
        )
        persistSelectedStreamForReuse(stream = target, url = targetRequest.url, headers = targetRequest.headers)
    }
}

private fun PlayerRuntimeController.persistSelectedStreamForReuse(
    stream: Stream,
    url: String,
    headers: Map<String, String>
) {
    if (!streamReuseLastLinkEnabled) return

    val key = streamCacheKey ?: return
    val streamName = (stream.name?.takeIf { it.isNotBlank() } ?: stream.addonName)?.takeIf { it.isNotBlank() }
        ?: title

    scope.launch {
        streamLinkCacheDataStore.save(
            contentKey = key,
            url = url,
            streamName = streamName,
            headers = headers,
            filename = currentFilename,
            videoHash = currentVideoHash,
            videoSize = currentVideoSize,
            bingeGroup = stream.behaviorHints?.bingeGroup,
            contentLanguage = contentLanguage,
            year = year,
            contenido = contenidoDeLaSesion,
            origenCopia = origenCopia,
        )
    }
}

private fun PlayerRuntimeController.openExternalStreamInBrowser(
    stream: Stream,
    fromEpisodePanel: Boolean
): Boolean {
    if (!stream.isExternal()) return false

    val externalUrl = stream.getStreamUrl()
    if (externalUrl.isNullOrBlank()) {
        _uiState.update {
            if (fromEpisodePanel) {
                it.copy(episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_external_url))
            } else {
                it.copy(sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_external_url))
            }
        }
        return true
    }

    val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(externalUrl))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    runCatching {
        context.startActivity(browserIntent)
    }.onSuccess {
        _uiState.update {
            if (fromEpisodePanel) {
                it.copy(
                    showEpisodesPanel = false,
                    showEpisodeStreams = false,
                    isLoadingEpisodeStreams = false,
                    episodeStreamsError = null
                )
            } else {
                it.copy(
                    showSourcesPanel = false,
                    isLoadingSourceStreams = false,
                    sourceStreamsError = null
                )
            }
        }
    }.onFailure { error ->
        _uiState.update {
            if (fromEpisodePanel) {
                it.copy(episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_open_external_link_failed))
            } else {
                it.copy(sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_open_external_link_failed))
            }
        }
    }

    return true
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun PlayerRuntimeController.switchToSourceStream(
    stream: Stream,
    /** BalooTV: tocado en la lista, no puesto por la app. */
    aMano: Boolean = false,
) {
    sourceStreamsScope?.cancel()
    sourceStreamsScope = null
    sourceStreamsJob = null
    if (openExternalStreamInBrowser(stream = stream, fromEpisodePanel = false)) {
        return
    }

    if (stream.youTubeIdToResolve() != null) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveYouTubeStream(stream)
            debridResolveJob = null
            if (resolved != null) {
                switchToSourceStream(resolved, aMano)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingSourceStreams = false,
                        sourceStreamsError = Frases.heredadas.youtubeSinAbrir ?: context.getString(com.nuvio.tv.R.string.youtube_resolution_failed)
                    )
                }
            }
        }
        return
    }

    if (stream.isTorrent()) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
        // BalooTV: sin TorBox para el torrent no hay nada que esperar; se dice ya en el panel por qué.
        debridResolveJob = scope.launch {
            val resolved = resolveDirectDebridStreamIfNeeded(stream, currentSeason, currentEpisode)
            debridResolveJob = null
            if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                switchToSourceStream(resolved, aMano)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingSourceStreams = false,
                        sourceStreamsError = if (!directDebridResolver.shouldResolveToPlayableStream(stream)) {
                            com.nuvio.tv.balootv.fuentes.TextoNoReproducible.ENLACE_TORRENT
                        } else {
                            context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                        }
                    )
                }
            }
        }
        return
    }

    val url = stream.getStreamUrl()
    if (url.isNullOrBlank()) {
        if (stream.isDirectDebrid()) {
            debridResolveJob?.cancel()
            _uiState.update { it.copy(isLoadingSourceStreams = true, sourceStreamsError = null) }
            debridResolveJob = scope.launch {
                val resolved = resolveDirectDebridStreamIfNeeded(stream, currentSeason, currentEpisode)
                if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                    debridResolveJob = null
                    switchToSourceStream(resolved, aMano)
                } else {
                    debridResolveJob = null
                    _uiState.update {
                        it.copy(
                            isLoadingSourceStreams = false,
                            sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                        )
                    }
                }
            }
            return
        }
        _uiState.update { it.copy(sourceStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)) }
        return
    }

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null

    // BalooTV: la fuente nueva sigue donde iba la vieja, no donde diga lo guardado (que se escribe a la vez).
    val posicionAhora = _uiState.value.pendingSeekPosition ?: currentPlaybackPositionMs()?.takeIf { it > 0L } ?: playbackTimeline.value.currentPosition
    val seguirEn = com.nuvio.tv.balootv.reproductor.CambioFuente.dondeSeguir(
        posicionMs = posicionAhora,
        duracionMs = getEffectiveDuration(posicionAhora),
        seVeia = hasRenderedFirstFrame,
        pedido = puntoPendienteMs(),
    )
    val duracionDelAnterior = duracionConocidaMs()

    flushPlaybackSnapshotForSwitchOrExit()

    val newHeaders = PlayerMediaSourceFactory.sanitizeHeaders(
        stream.behaviorHints?.proxyHeaders?.request
    )

    resetLoadingOverlayForNewStream()
    releasePlayer(flushPlaybackState = false)

    applySelectedStreamState(
        stream = stream,
        url = url,
        headers = newHeaders
    )
    enlaceElegidoAMano = aMano
    val playbackUrl = currentStreamUrl
    val playbackHeaders = currentHeaders
    persistSelectedStreamForReuse(stream = stream, url = playbackUrl, headers = playbackHeaders)

    // Reset stream-state error flags for the new stream.
    hasRetriedCurrentStreamAfter416 = false
    resetErrorRetryState()
    hasRetriedCurrentStreamAfterUnexpectedNpe = false
    hasRetriedCurrentStreamAfterMediaPeriodHolderCrash = false
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    lastSavedPosition = 0L
    _exoPlayer?.stop()
    resetLoadingOverlayForNewStream()

    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = playbackUrl,
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            showSourcesPanel = false,
            isLoadingSourceStreams = false,
            sourceStreamsError = null,
            pendingSeekPosition = seguirEn ?: it.pendingSeekPosition
        )
    }
    if (seguirEn != null) {
        // Es la misma película: hasta leer la del enlace nuevo, para no saltar más allá del final.
        apuntarDuracion(duracionDelAnterior)
        pendingResumeProgress = null
    }
    showStreamSourceIndicator(stream)
    resetPostPlayOverlayState(clearEpisode = false)

    _exoPlayer?.let { player ->
        scope.launch {
            try {
                val playerSettings = playerSettingsDataStore.playerSettings.first()
                runAfrPreflightIfEnabled(
                    url = playbackUrl,
                    headers = playbackHeaders,
                    frameRateMatchingMode = playerSettings.frameRateMatchingMode,
                    resolutionMatchingEnabled = playerSettings.resolutionMatchingEnabled,
                    mimeType = currentStreamMimeType
                )
                player.setMediaSource(
                    mediaSourceFactory.createMediaSource(
                        context = context,
                        url = playbackUrl,
                        headers = playbackHeaders,
                        filename = currentFilename,
                        responseHeaders = currentStreamResponseHeaders,
                        mimeTypeOverride = currentStreamMimeType,
                        audioDelayUsProvider = audioDelayUs::get,
                        cacheKey = currentStreamCacheKey
                    )
                )
                player.playWhenReady = true
                player.prepare()
            } catch (e: Exception) {
                _uiState.update { it.copy(error = e.message ?: context.getString(com.nuvio.tv.R.string.player_error_play_stream_failed)) }
            }
        }
    } ?: run {
        initializePlayer(playbackUrl, playbackHeaders)
    }

    // Lo guardado solo si no se sabe dónde iba: leerlo llega tarde y movería la imagen a un punto viejo.
    if (seguirEn == null) loadSavedProgressFor(currentSeason, currentEpisode)
}

internal fun PlayerRuntimeController.dismissEpisodesPanel() {
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    _uiState.update {
        it.copy(
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false
        )
    }
    scheduleHideControls()
}

internal fun PlayerRuntimeController.selectEpisodesSeason(season: Int) {
    val all = _uiState.value.episodesAll
    if (all.isEmpty()) return

    val seasons = _uiState.value.episodesAvailableSeasons
    if (seasons.isNotEmpty() && season !in seasons) return

    val episodesForSeason = all
        .filter { (it.season ?: -1) == season }
        .sortedWith(compareBy<Video> { it.episode ?: Int.MAX_VALUE }.thenBy { it.title })

    _uiState.update {
        it.copy(
            episodesSelectedSeason = season,
            episodes = episodesForSeason
        )
    }
}

/**
 * BalooTV: pone en castellano (TMDB) todas las temporadas del panel «Episodios», igual que la ficha. El addon los da
 * en inglés y el reproductor solo había traducido la temporada en curso y la siguiente.
 */
private suspend fun PlayerRuntimeController.traducirEpisodiosDelPanel(id: String, type: String) {
    val settings = tmdbSettingsDataStore.settings.first()
    if (!settings.enabled || !settings.useBasicInfo) return
    val pedidos = _uiState.value.episodesAll.mapNotNull { v -> v.season?.let { t -> v.episode?.let { t to it } } }
    if (pedidos.isEmpty()) return
    val tmdbId = runCatching { tmdbService.ensureTmdbId(id, type) }.getOrNull() ?: return
    val mapa = runCatching { tmdbMetadataService.fetchEpisodeEnrichmentFicha(tmdbId, pedidos, settings.language) }.getOrNull().orEmpty()
    if (mapa.isEmpty() || id != contentId) return
    episodiosTmdb = episodiosTmdb + mapa
    _uiState.update {
        val todos = com.nuvio.tv.balootv.reproductor.EpisodiosTmdb.localizar(it.episodesAll, mapa)
        it.copy(episodesAll = todos, episodes = com.nuvio.tv.balootv.reproductor.EpisodiosTmdb.localizar(it.episodes, mapa))
    }
}

internal fun PlayerRuntimeController.loadEpisodesIfNeeded() {
    val type = contentType
    val id = contentId
    if (type.isNullOrBlank() || id.isNullOrBlank()) return
    if (type !in listOf("series", "tv")) return
    if (_uiState.value.episodesAll.isNotEmpty() || _uiState.value.isLoadingEpisodes) return

    scope.launch {
        _uiState.update { it.copy(isLoadingEpisodes = true, episodesError = null) }

        when (
            val result = metaRepository.getMetaFromAllAddons(type = type, id = id)
                .first { it !is NetworkResult.Loading }
        ) {
            is NetworkResult.Success -> {
                // BalooTV: como la ficha, títulos y sinopsis de TMDB en castellano. De entrada, las temporadas que el
                // reproductor ya tiene traducidas; el resto llega enseguida (traducirEpisodiosDelPanel).
                val allEpisodes = com.nuvio.tv.balootv.reproductor.EpisodiosTmdb.localizar(result.data.videos, episodiosTmdb)
                    .sortedWith(
                        compareBy<Video> { it.season ?: Int.MAX_VALUE }
                            .thenBy { it.episode ?: Int.MAX_VALUE }
                            .thenBy { it.title }
                    )

                applyMetaDetails(result.data)

                val seasons = allEpisodes
                    .mapNotNull { it.season }
                    .distinct()
                    .sorted()

                val preferredSeason = when {
                    currentSeason != null && seasons.contains(currentSeason) -> currentSeason
                    initialSeason != null && seasons.contains(initialSeason) -> initialSeason
                    else -> seasons.firstOrNull { it > 0 } ?: seasons.firstOrNull() ?: 1
                }

                val selectedSeason = preferredSeason ?: 1
                val episodesForSeason = allEpisodes
                    .filter { (it.season ?: -1) == selectedSeason }
                    .sortedWith(compareBy<Video> { it.episode ?: Int.MAX_VALUE }.thenBy { it.title })

                _uiState.update {
                    it.copy(
                        isLoadingEpisodes = false,
                        episodesAll = allEpisodes,
                        episodesAvailableSeasons = seasons,
                        episodesSelectedSeason = selectedSeason,
                        episodes = episodesForSeason,
                        episodesError = null
                    )
                }
                traducirEpisodiosDelPanel(id, type)
            }

            is NetworkResult.Error -> {
                _uiState.update { it.copy(isLoadingEpisodes = false, episodesError = result.message) }
            }

            NetworkResult.Loading -> {
            }
        }
    }
}

internal fun PlayerRuntimeController.loadStreamsForEpisode(video: Video) {
    loadStreamsForEpisode(video = video, forceRefresh = false)
}

internal fun PlayerRuntimeController.buildEpisodeRequestKey(type: String, video: Video): String {
    return "$type|${video.id}|${video.season ?: -1}|${video.episode ?: -1}"
}

internal fun PlayerRuntimeController.loadStreamsForEpisode(video: Video, forceRefresh: Boolean) {
    val type = contentType
    if (type.isNullOrBlank()) {
        _uiState.update { it.copy(episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_missing_content_type)) }
        return
    }

    val requestKey = buildEpisodeRequestKey(type = type, video = video)
    val state = _uiState.value
    val hasCachedPayload = state.episodeAllStreams.isNotEmpty() || state.episodeStreamsError != null
    if (!forceRefresh && requestKey == episodeStreamsCacheRequestKey && hasCachedPayload) {
        _uiState.update {
            it.copy(
                showEpisodeStreams = true,
                isLoadingEpisodeStreams = false,
                episodeStreamsForVideoId = video.id,
                episodeStreamsSeason = video.season,
                episodeStreamsEpisode = video.episode,
                episodeStreamsTitle = video.title,
                episodioListo = false,
            )
        }
        // Se recalculan: puede haberse apartado alguno desde la otra vez.
        scope.launch {
            actualizarLineasEpisodio(state.episodeAllStreams, video.id, video.season, video.episode)
            if (episodeStreamsJob?.isActive != true) _uiState.update { it.copy(episodioListo = true) }
        }
        return
    }

    val targetChanged = requestKey != episodeStreamsCacheRequestKey
    episodeStreamsScope?.cancel()
    episodeStreamsScope = null
    episodeStreamsJob = null
    val newScope = kotlinx.coroutines.CoroutineScope(scope.coroutineContext + kotlinx.coroutines.SupervisorJob())
    episodeStreamsScope = newScope
    episodeStreamsJob = newScope.launch {
        episodeStreamsCacheRequestKey = requestKey
        val previousAddonFilter = _uiState.value.episodeSelectedAddonFilter
        _uiState.update {
            it.copy(
                showEpisodeStreams = true,
                isLoadingEpisodeStreams = true,
                episodeStreamsError = null,
                episodeAllStreams = if (forceRefresh || targetChanged) emptyList() else it.episodeAllStreams,
                episodeSelectedAddonFilter = if (forceRefresh || targetChanged) null else it.episodeSelectedAddonFilter,
                episodeFilteredStreams = if (forceRefresh || targetChanged) emptyList() else it.episodeFilteredStreams,
                episodeAvailableAddons = if (forceRefresh || targetChanged) emptyList() else it.episodeAvailableAddons,
                episodeSourceChips = if (forceRefresh || targetChanged) emptyList() else it.episodeSourceChips,
                episodeStreamsForVideoId = video.id,
                episodeStreamsSeason = video.season,
                episodeStreamsEpisode = video.episode,
                episodeStreamsTitle = video.title,
                lineasEpisodio = if (forceRefresh || targetChanged) emptyList() else it.lineasEpisodio,
                episodioListo = false,
            )
        }

        val installedAddons = addonRepository.getInstalledAddons().first().enabledAddons()
        val installedAddonOrder = installedAddons.map { it.displayName }
        val installedAddonNames = installedAddonOrder.toSet()
        var debridPreparationLaunched = false

        // Initialize episode source chips with LOADING status
        updateEpisodeSourceChipsForFetchStart(type, video.id, installedAddons)

        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = video.id,
            season = video.season,
            episode = video.episode,
            forceRefresh = forceRefresh
        ).collect { result ->
            when (result) {
                is NetworkResult.Success -> {
                    // BalooTV: sin los enlaces apartados, como en las demás listas.
                    val addonStreams = StreamAutoPlaySelector.orderAddonStreams(result.data, installedAddonOrder)
                        .map { it.copy(streams = sinApartados(it.streams, video.season, video.episode)) }
                        .filter { it.streams.isNotEmpty() }
                    val allStreams = addonStreams.flatMap { it.streams }
                    val availableAddons = addonStreams.map { it.addonName }
                    val currentFilter = _uiState.value.episodeSelectedAddonFilter
                    val filteredStreams = if (currentFilter == null) {
                        allStreams
                    } else {
                        allStreams.filter { it.addonName == currentFilter }
                    }
                    _uiState.update {
                        it.copy(
                            isLoadingEpisodeStreams = false,
                            episodeAllStreams = allStreams,
                            episodeFilteredStreams = filteredStreams,
                            episodeAvailableAddons = availableAddons,
                            episodeSourceChips = mergeSourceChipStatuses(
                                existing = it.episodeSourceChips,
                                succeededNames = addonStreams.map { group -> group.addonName }
                            ),
                            episodeStreamsError = null
                        )
                    }
                    launchEpisodeDebridPreparationIfNeeded(
                        launched = debridPreparationLaunched,
                        streams = allStreams,
                        season = video.season,
                        episode = video.episode,
                        installedAddonNames = installedAddonNames,
                    ) { debridPreparationLaunched = true }
                    scheduleEpisodeBadgeApplication()
                    actualizarLineasEpisodio(allStreams, video.id, video.season, video.episode)
                }

                is NetworkResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoadingEpisodeStreams = false,
                            // BalooTV: en castellano, no el texto de la excepción.
                            episodeStreamsError = com.nuvio.tv.balootv.errores.MensajesError
                                .sinFuentes(hayRed(), conError = 1, total = 1).texto
                        )
                    }
                }

                NetworkResult.Loading -> {
                    _uiState.update { it.copy(isLoadingEpisodeStreams = true) }
                }
            }
        }
        _uiState.update { it.copy(episodioListo = true) }
        markRemainingEpisodeSourceChipsAsError()
    }
}

private fun PlayerRuntimeController.launchEpisodeDebridPreparationIfNeeded(
    launched: Boolean,
    streams: List<Stream>,
    season: Int?,
    episode: Int?,
    installedAddonNames: Set<String>,
    markLaunched: () -> Unit
) {
    if (launched || streams.none { it.isReadyForDebridPreparation() }) {
        return
    }
    markLaunched()
    // Off the main thread, like the stream screen: each prepared link rewrites the stream list.
    scope.launch(kotlinx.coroutines.Dispatchers.Default) {
        val playerSettings = playerSettingsDataStore.playerSettings.first()
        directDebridStreamPreparer.prepare(
            streams = streams,
            season = season,
            episode = episode,
            playerSettings = playerSettings,
            installedAddonNames = installedAddonNames
        ) { original, prepared ->
            replacePreparedEpisodeStream(original, prepared)
        }
    }
}

private fun PlayerRuntimeController.replacePreparedEpisodeStream(
    original: Stream,
    prepared: Stream
) {
    _uiState.update { state ->
        val updatedStreams = replacePreparedFlatStreams(
            streams = state.episodeAllStreams,
            original = original,
            prepared = prepared
        )
        if (updatedStreams == state.episodeAllStreams) {
            state
        } else {
            val selectedAddon = state.episodeSelectedAddonFilter
            state.copy(
                episodeAllStreams = updatedStreams,
                episodeFilteredStreams = updatedStreams.filterByAddon(selectedAddon)
            )
        }
    }
}

private fun PlayerRuntimeController.replacePreparedFlatStreams(
    streams: List<Stream>,
    original: Stream,
    prepared: Stream
): List<Stream> {
    if (streams.isEmpty()) return streams
    return directDebridStreamPreparer.replacePreparedStream(
        groups = listOf(
            AddonStreams(
                addonName = "",
                addonLogo = null,
                streams = streams
            )
        ),
        original = original,
        prepared = prepared
    ).firstOrNull()?.streams ?: streams
}

private fun List<Stream>.filterByAddon(addonName: String?): List<Stream> =
    if (addonName == null) {
        this
    } else {
        filter { it.addonName == addonName }
    }

internal fun PlayerRuntimeController.reloadEpisodeStreams() {
    val state = _uiState.value
    val targetVideoId = state.episodeStreamsForVideoId
    val targetVideo = sequenceOf(
        state.episodes.firstOrNull { it.id == targetVideoId },
        state.episodesAll.firstOrNull { it.id == targetVideoId },
        state.episodes.firstOrNull {
            it.season == state.episodeStreamsSeason && it.episode == state.episodeStreamsEpisode
        },
        state.episodesAll.firstOrNull {
            it.season == state.episodeStreamsSeason && it.episode == state.episodeStreamsEpisode
        }
    ).firstOrNull { it != null }

    if (targetVideo != null) {
        loadStreamsForEpisode(video = targetVideo, forceRefresh = true)
    }
}

internal fun PlayerRuntimeController.switchToEpisodeStream(
    stream: Stream,
    forcedTargetVideo: Video? = null,
    isAutoPlay: Boolean = false,
    /** BalooTV: tocado en la lista, no puesto por la app. */
    aMano: Boolean = false,
) {
    reiniciarSaltosDeFuente()
    // BalooTV: lo que el usuario tocó en Subtítulos valía para ese episodio; en el siguiente, la app vuelve a ajustarlos.
    subtitulosAMano = false
    pistaElegidaOtroDia = null
    if (openExternalStreamInBrowser(stream = stream, fromEpisodePanel = true)) {
        return
    }

    if (stream.youTubeIdToResolve() != null) {
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveYouTubeStream(stream)
            debridResolveJob = null
            if (resolved != null) {
                switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, aMano)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingEpisodeStreams = false,
                        episodeStreamsError = Frases.heredadas.youtubeSinAbrir ?: context.getString(com.nuvio.tv.R.string.youtube_resolution_failed)
                    )
                }
            }
        }
        return
    }

    if (stream.isTorrent()) {
        val resolveSeason = forcedTargetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
        val resolveEpisode = forcedTargetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
        debridResolveJob?.cancel()
        _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
        debridResolveJob = scope.launch {
            val resolved = resolveDirectDebridStreamIfNeeded(stream, resolveSeason, resolveEpisode)
            debridResolveJob = null
            if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, aMano)
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingEpisodeStreams = false,
                        episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                    )
                }
            }
        }
        return
    }

    val url = stream.getStreamUrl()
    if (url.isNullOrBlank()) {
        if (stream.isDirectDebrid()) {
            val resolveSeason = forcedTargetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
            val resolveEpisode = forcedTargetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
            debridResolveJob?.cancel()
            _uiState.update { it.copy(isLoadingEpisodeStreams = true, episodeStreamsError = null) }
            debridResolveJob = scope.launch {
                val resolved = resolveDirectDebridStreamIfNeeded(stream, resolveSeason, resolveEpisode)
                if (resolved != null && !resolved.getStreamUrl().isNullOrBlank()) {
                    debridResolveJob = null
                    switchToEpisodeStream(resolved, forcedTargetVideo, isAutoPlay, aMano)
                } else {
                    debridResolveJob = null
                    _uiState.update {
                        it.copy(
                            isLoadingEpisodeStreams = false,
                            episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)
                        )
                    }
                }
            }
            return
        }
        _uiState.update { it.copy(episodeStreamsError = context.getString(com.nuvio.tv.R.string.player_stream_error_invalid_url)) }
        return
    }

    consecutiveAutoPlayCount = nextConsecutiveAutoPlayCount(
        currentCount = consecutiveAutoPlayCount,
        isAutoPlay = isAutoPlay,
    )

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    stillWatchingPromptJob?.cancel()
    stillWatchingPromptJob = null

    flushPlaybackSnapshotForSwitchOrExit()

    // Pause current playback immediately so the old stream doesn't continue
    // playing audio/video in the background while the new episode is being prepared.
    _exoPlayer?.stop()
    exoDelVideoAnterior = _exoPlayer != null
    cancelAfrPreflight()

    val newHeaders = PlayerMediaSourceFactory.sanitizeHeaders(
        stream.behaviorHints?.proxyHeaders?.request
    )
    val targetVideo = forcedTargetVideo
        ?: _uiState.value.episodes.firstOrNull { it.id == _uiState.value.episodeStreamsForVideoId }

    currentStreamBingeGroup = stream.behaviorHints?.bingeGroup
    currentVideoHash = stream.behaviorHints?.videoHash
    currentVideoSize = stream.behaviorHints?.videoSize
    pendingAddonSubtitleLanguage = null
    pendingAddonSubtitleTrackId = null
    pendingAudioSelectionAfterSubtitleRefresh = null
    attachedAddonSubtitleKeys = emptySet()

    applySelectedStreamState(
        stream = stream,
        url = url,
        headers = newHeaders
    )
    enlaceElegidoAMano = aMano
    val playbackUrl = currentStreamUrl
    val playbackHeaders = currentHeaders
    val targetVideoId = targetVideo?.id ?: _uiState.value.episodeStreamsForVideoId ?: currentVideoId
    val mismoEpisodio = targetVideoId == currentVideoId
    // Do not persist an episode switch under the outgoing episode's reuse key.
    if (mismoEpisodio) {
        persistSelectedStreamForReuse(stream = stream, url = playbackUrl, headers = playbackHeaders)
    }
    persistedTrackPreference = null
    subtitleDisabledByPersistedPreference = false
    subtitleAddonRestoredByPersistedPreference = false
    pendingRestoredAddonSubtitle = null
    hasRetriedCurrentStreamAfter416 = false
    resetErrorRetryState()
    currentVideoId = targetVideoId
    currentSeason = targetVideo?.season ?: _uiState.value.episodeStreamsSeason ?: currentSeason
    currentEpisode = targetVideo?.episode ?: _uiState.value.episodeStreamsEpisode ?: currentEpisode
    currentEpisodeTitle = targetVideo?.title ?: _uiState.value.episodeStreamsTitle ?: currentEpisodeTitle
    // El punto sin aplicar era del episodio que se deja.
    if (!mismoEpisodio) {
        olvidarLosDeEsteVideo()
        olvidarPuntoPendiente()
        duracionAntesDeRecrear = null
        // También la barra y lo avanzado con el botón pulsado.
        resetPlaybackTimeline()
    }
    puntoDeArranqueMs = 0L
    enlaceConImagen = null
    // Until the new file loads, MPV keeps reporting the old one, which is often at its end.
    hasRenderedFirstFrame = false
    mpvView?.markMediaRequested(playbackUrl)
    endDetectionArmed = false
    cuentaSiguiente = null
    siguienteYa = false
    siguienteCancelado = false
    mpvEofSeenClear = false
    currentTraktEpisodeMapping = null
    currentTraktEpisodeMappingKey = null
    lastSavedPosition = 0L

    _uiState.update {
        it.clearFrameRateDetection().copy(
            isBuffering = true,
            error = null,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            currentVideoId = currentVideoId,
            currentEpisodeTitle = currentEpisodeTitle,
            currentStreamName = stream.name ?: stream.addonName,
            currentStreamUrl = playbackUrl,
            currentStreamInfoHash = stream.infoHash ?: stream.clientResolve?.infoHash,
            currentStreamFileIdx = stream.clientResolve?.fileIdx,
            currentStreamAddonName = stream.addonName,
            audioTracks = emptyList(),
            subtitleTracks = emptyList(),
            selectedAudioTrackIndex = -1,
            selectedSubtitleTrackIndex = -1,
            showEpisodesPanel = false,
            showEpisodeStreams = false,
            isLoadingEpisodeStreams = false,
            episodeStreamsError = null,

            parentalWarnings = emptyList(),
            showParentalGuide = false,
            parentalGuideHasShown = false,

            postPlayMode = null,
            postPlayDismissedForCurrentEpisode = true,
            playbackEnded = false,
            isNextEpisodeMetadataResolved = false,
            // «Detener al acabar» vale para el episodio en el que se pidió; cambiar de fuente no lo quita.
            pararAlAcabar = it.pararAlAcabar && mismoEpisodio,
        )
    }
    showStreamSourceIndicator(stream)
    recomputeNextEpisode(resetVisibility = true)

    updateEpisodeDescription()

    playbackStartedForParentalGuide = false
    tramoSubtitulos = null

    fetchParentalGuide(contentId, contentType, currentSeason, currentEpisode)
    buscarSaltos()

    preparePlaybackBeforeStart(
        url = playbackUrl,
        headers = playbackHeaders,
        loadSavedProgress = true
    )
}

internal fun PlayerRuntimeController.showEpisodeStreamPicker(video: Video, forceRefresh: Boolean = true) {
    _uiState.update {
        it.copy(
            showEpisodesPanel = true,
            showEpisodeStreams = true,
            showSourcesPanel = false,
            showControls = true,
            showAudioOverlay = false,
            showSubtitleOverlay = false,
            showMoreDialog = false,
            episodesSelectedSeason = video.season ?: it.episodesSelectedSeason
        )
    }
    loadEpisodesIfNeeded()
    loadStreamsForEpisode(video = video, forceRefresh = forceRefresh)
}

internal suspend fun PlayerRuntimeController.resolveYouTubeStream(stream: Stream): Stream? {
    return youTubeStreamResolver.resolve(stream)
}

internal suspend fun PlayerRuntimeController.resolveDirectDebridStreamIfNeeded(
    stream: Stream,
    season: Int?,
    episode: Int?
): Stream? {
    return when (val result = directDebridResolver.resolveToPlayableStream(stream, season, episode)) {
        is DirectDebridPlayableResult.Success -> {
            result.stream
        }
        DirectDebridPlayableResult.MissingApiKey,
        DirectDebridPlayableResult.NotCached,
        DirectDebridPlayableResult.Stale,
        DirectDebridPlayableResult.Error -> {
            null
        }
    }
}

/**
 * Starts fetching addon streams for the next episode in the background.
 * Results are stored in [StreamSearchSessionCache] so that the subsequent
 * [playNextEpisode] call hits the cache and plays instantly.
 */
internal fun PlayerRuntimeController.preloadNextEpisodeSources() {
    if (nextEpisodePreloadTriggered) return
    val nextVideo = nextEpisodeVideo ?: return
    val type = contentType ?: return
    val nextInfo = _uiState.value.nextEpisode ?: return
    if (!nextInfo.hasAired) return

    nextEpisodePreloadTriggered = true
    nextEpisodePreloadJob?.cancel()
    nextEpisodePreloadJob = scope.launch {
        Log.d(PlayerRuntimeController.TAG, "Preloading sources for next episode: S${nextVideo.season}E${nextVideo.episode}")
        streamRepository.getStreamsFromAllAddons(
            type = type,
            videoId = nextVideo.id,
            season = nextVideo.season,
            episode = nextVideo.episode
        ).collect { /* results cached by StreamSearchSessionCache */ }
    }
}

internal fun PlayerRuntimeController.cancelNextEpisodePreload() {
    nextEpisodePreloadJob?.cancel()
    nextEpisodePreloadJob = null
    nextEpisodePreloadTriggered = false
}

/**
 * BalooTV: el siguiente episodio no se puede elegir solo («Preguntar siempre», o ninguna fuente vale): se abren sus fuentes.
 * Si se cierran sin elegir, la pastilla vuelve y ya solo espera un OK.
 */
private fun PlayerRuntimeController.abrirFuentesDelSiguiente(video: Video, forceRefresh: Boolean) {
    cuentaSiguiente = null
    siguienteYa = false
    siguienteCancelado = true
    _uiState.update { it.copy(postPlayMode = null, postPlayDismissedForCurrentEpisode = false) }
    showEpisodeStreamPicker(video = video, forceRefresh = forceRefresh)
}

internal fun PlayerRuntimeController.playNextEpisode(userInitiated: Boolean = false) {
    val nextVideo = nextEpisodeVideo ?: return
    val type = contentType ?: return
    nextEpisodePreloadTriggered = false

    val state = _uiState.value
    val nextInfo = state.nextEpisode ?: return
    if (!nextInfo.hasAired) {
        return
    }
    val activeAutoPlay = state.postPlayMode as? PostPlayMode.AutoPlay
    if (activeAutoPlay?.enMarcha == true) {
        // BalooTV: OK en la tarjeta mientras busca o cuenta: se pone en cuanto haya fuente, sin esperar.
        if (userInitiated) siguienteYa = true
        return
    }
    // Pedido a mano (tarjeta, botón «Siguiente» de los controles): sin cuenta.
    if (userInitiated) {
        siguienteYa = true
        cuentaSiguiente = null
    }

    if (type.equals("cloud", ignoreCase = true)) {
        playNextCloudLibraryFile(nextVideo = nextVideo, userInitiated = userInitiated)
        return
    }

    val episodeForMode = state.nextEpisode ?: nextInfo
    _uiState.update {
        it.copy(
            postPlayMode = PostPlayMode.AutoPlay(
                nextEpisode = episodeForMode,
                searching = true,
            ),
            playbackEnded = false,
        )
    }

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = scope.launch {
        // BalooTV: la cuenta de 10 s de la regla común corre a la vez que la búsqueda, así que la línea avanza desde el
        // principio. Pedido a mano, no hay cuenta. Se cambia al llenarse, con OK antes, o al encontrar fuente si tarda más.
        val cuenta = launch { esperarCuentaSiguiente() }
        // Y otra vez al final: si se llenó buscando y mientras se abrió un panel, espera a que se cierre.
        suspend fun esperarTurno() {
            cuenta.join()
            esperarCuentaSiguiente()
        }
        try {
            val playerSettings = playerSettingsDataStore.playerSettings.first()
            // BalooTV: en "Preguntarme siempre" el siguiente episodio también pregunta (nunca el primer enlace).
            val shouldAutoSelectInManualMode = false
            val bingeGroupOnlyManualMode =
                shouldAutoSelectInManualMode &&
                    (!playerSettings.streamAutoPlayNextEpisodeEnabled ||
                        !playerSettings.streamAutoPlayNextEpisodeFallbackEnabled) &&
                    playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode
            if (playerSettings.streamAutoPlayMode == StreamAutoPlayMode.MANUAL && !shouldAutoSelectInManualMode) {
                // No se busca nada hasta abrir las fuentes: la pastilla solo cuenta.
                _uiState.update { s -> s.copy(postPlayMode = (s.postPlayMode as? PostPlayMode.AutoPlay)?.copy(searching = false) ?: s.postPlayMode) }
                esperarTurno()
                abrirFuentesDelSiguiente(video = nextVideo, forceRefresh = true)
                return@launch
            }

            val installedAddons = addonRepository.getInstalledAddons().first().enabledAddons()
            val installedAddonOrder = installedAddons.map { it.displayName }
            val effectiveMode = if (shouldAutoSelectInManualMode) {
                StreamAutoPlayMode.FIRST_STREAM
            } else {
                playerSettings.streamAutoPlayMode
            }
            val effectiveSource = if (shouldAutoSelectInManualMode) {
                StreamAutoPlaySource.ALL_SOURCES
            } else {
                playerSettings.streamAutoPlaySource
            }
            val effectiveSelectedAddons = if (shouldAutoSelectInManualMode) {
                emptySet()
            } else {
                playerSettings.streamAutoPlaySelectedAddons
            }
            val effectiveSelectedPlugins = if (shouldAutoSelectInManualMode) {
                emptySet()
            } else {
                playerSettings.streamAutoPlaySelectedPlugins
            }
            val effectiveRegex = if (shouldAutoSelectInManualMode) {
                ""
            } else {
                playerSettings.streamAutoPlayRegex
            }
            // BalooTV: el siguiente episodio también pasa por el selector de castellano (nunca latino); los
            // atajos por nombre de fichero no miran el idioma y se saltan.
            val peticionBalooTV = if (effectiveMode == StreamAutoPlayMode.BALOOTV) {
                proveedorTitulosTmdb.repositorio.peticion(
                    imdbId = com.nuvio.tv.balootv.fuentes.TitulosTmdbRepositorio.idDe(contentId ?: nextVideo.id),
                    esSerie = true,
                    anio = year?.take(4)?.toIntOrNull(),
                    temporada = nextVideo.season,
                    episodio = nextVideo.episode
                )
            } else null
            var selectedStream: Stream? = null
            var lastSuccessData: List<AddonStreams>? = null
            var autoSelectTriggered = false
            var timeoutElapsed = false
            var lastError: NetworkResult.Error? = null
            // Completed as soon as a stream is selected or the addon search
            // finishes, so the waiting code below resumes without polling.
            val searchSettled = CompletableDeferred<Unit>()

            // Clasificar los enlaces cuesta del orden de 1 s en la tele: fuera del hilo principal.
            suspend fun trySelectStream(data: List<AddonStreams>): Stream? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(data, installedAddonOrder)
                val allStreams = orderedStreams.flatMap { it.streams }
                StreamAutoPlaySelector.selectAutoPlayStream(
                    streams = allStreams,
                    mode = effectiveMode,
                    regexPattern = effectiveRegex,
                    source = effectiveSource,
                    installedAddonNames = installedAddonOrder.toSet(),
                    selectedAddons = effectiveSelectedAddons,
                    selectedPlugins = effectiveSelectedPlugins,
                    preferredBingeGroup = if (playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode) {
                        currentStreamBingeGroup
                    } else {
                        null
                    },
                    preferBingeGroupInSelection = playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode,
                    bingeGroupOnly = bingeGroupOnlyManualMode,
                    peticion = peticionBalooTV,
                    contenido = contenidoDeLaSesion,
                )
            }

            suspend fun inicioAnticipado(data: List<AddonStreams>): Stream? {
                val p = peticionBalooTV ?: return null
                val candidatos = data.flatMap { it.streams }.map(com.nuvio.tv.balootv.fuentes.Candidato::desde)
                val eleccion = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    com.nuvio.tv.balootv.fuentes.SelectorBalooTV.elegir(candidatos, p, com.nuvio.tv.balootv.fuentes.PreferenciasAparato.con(contenidoDeLaSesion))
                }
                return if (com.nuvio.tv.balootv.fuentes.InicioAnticipado.puedeEmpezar(eleccion)) trySelectStream(data) else null
            }

            suspend fun tryBingeGroupOnly(data: List<AddonStreams>): Stream? = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) binge@{
                if (currentStreamBingeGroup == null || !playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode) return@binge null
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(data, installedAddonOrder)
                val allStreams = orderedStreams.flatMap { it.streams }
                // Early: binge group + filename match (most precise)
                val nextFilename = com.nuvio.tv.core.player.FilenameEpisodeMatcher.buildNextFilename(
                    filename = currentFilename.orEmpty(),
                    currentSeason = _uiState.value.currentSeason,
                    currentEpisode = _uiState.value.currentEpisode ?: 0,
                    nextSeason = nextVideo.season,
                    nextEpisode = nextVideo.episode ?: 0
                ) ?: currentFilename?.takeIf { it.isNotBlank() }
                if (nextFilename != null && peticionBalooTV == null) {
                    val bingeAndFilename = allStreams.firstOrNull { stream ->
                        !stream.isExternal() &&
                            stream.behaviorHints?.bingeGroup == currentStreamBingeGroup &&
                            com.nuvio.tv.core.player.FilenameEpisodeMatcher.matches(
                                stream.behaviorHints?.filename, nextFilename
                            )
                    }
                    if (bingeAndFilename != null) return@binge bingeAndFilename
                }
                // Early fallback: binge group alone
                StreamAutoPlaySelector.selectAutoPlayStream(
                    streams = allStreams,
                    mode = effectiveMode,
                    regexPattern = effectiveRegex,
                    source = effectiveSource,
                    installedAddonNames = installedAddonOrder.toSet(),
                    selectedAddons = effectiveSelectedAddons,
                    selectedPlugins = effectiveSelectedPlugins,
                    preferredBingeGroup = currentStreamBingeGroup,
                    preferBingeGroupInSelection = true,
                    bingeGroupOnly = true,
                    peticion = peticionBalooTV,
                    contenido = contenidoDeLaSesion,
                )
            }

            fun tryFilenameOnly(data: List<AddonStreams>): Stream? {
                if (peticionBalooTV != null) return null
                val nextFilename = com.nuvio.tv.core.player.FilenameEpisodeMatcher.buildNextFilename(
                    filename = currentFilename.orEmpty(),
                    currentSeason = _uiState.value.currentSeason,
                    currentEpisode = _uiState.value.currentEpisode ?: 0,
                    nextSeason = nextVideo.season,
                    nextEpisode = nextVideo.episode ?: 0
                ) ?: currentFilename?.takeIf { it.isNotBlank() }
                    ?: return null
                val orderedStreams = StreamAutoPlaySelector.orderAddonStreams(data, installedAddonOrder)
                return orderedStreams.flatMap { it.streams }.firstOrNull { stream ->
                    !stream.isExternal() &&
                        com.nuvio.tv.core.player.FilenameEpisodeMatcher.matches(
                            stream.behaviorHints?.filename, nextFilename
                        )
                }
            }

            fun recordSelection(candidate: Stream) {
                autoSelectTriggered = true
                selectedStream = candidate
                searchSettled.complete(Unit)
            }

            val timeoutSeconds = playerSettings.streamAutoPlayTimeoutSeconds

            val innerJob = launch {
                streamRepository.getStreamsFromAllAddons(
                    type = type,
                    videoId = nextVideo.id,
                    season = nextVideo.season,
                    episode = nextVideo.episode
                ).collect { result ->
                    when (result) {
                        is NetworkResult.Success -> {
                            lastSuccessData = result.data
                            if (!autoSelectTriggered) {
                                val candidate = when {
                                    timeoutElapsed -> trySelectStream(result.data)
                                    playerSettings.streamAutoPlayPreferBingeGroupForNextEpisode ->
                                        tryBingeGroupOnly(result.data)
                                    else -> null
                                } ?: if (!timeoutElapsed) inicioAnticipado(result.data) else null
                                if (candidate != null) recordSelection(candidate)
                            }
                        }
                        is NetworkResult.Error -> lastError = result
                        NetworkResult.Loading -> Unit
                    }
                }
                // Every addon has responded: take whatever matched, then settle so
                // the waiting code below resumes even if nothing was selected.
                if (!autoSelectTriggered) {
                    lastSuccessData?.let { data -> trySelectStream(data)?.let { recordSelection(it) } }
                }
                searchSettled.complete(Unit)
            }

            val timeoutMs = timeoutSeconds * 1_000L
            if (PlayerSettings.isBoundedTimeout(timeoutSeconds)) {
                // Wait for the timeout, resuming as soon as a stream is settled.
                withTimeoutOrNull(timeoutMs) { searchSettled.await() }
                timeoutElapsed = true
                if (!autoSelectTriggered) {
                    // Filename match before full select — same release, any binge group.
                    lastSuccessData?.let { tryFilenameOnly(it)?.let { s -> recordSelection(s) } }
                }
                if (!autoSelectTriggered) {
                    val data = lastSuccessData
                    if (data != null) {
                        trySelectStream(data)?.let { recordSelection(it) }
                    } else {
                        withTimeoutOrNull(timeoutMs) { searchSettled.await() }
                        if (!autoSelectTriggered) {
                            lastSuccessData?.let { tryFilenameOnly(it)?.let { s -> recordSelection(s) } }
                        }
                        if (!autoSelectTriggered) {
                            lastSuccessData?.let { trySelectStream(it)?.let { s -> recordSelection(s) } }
                        }
                    }
                }
                innerJob.cancel()
            } else if (timeoutSeconds == 0) {
                timeoutElapsed = true
                withTimeoutOrNull(NEXT_EPISODE_HARD_TIMEOUT_MS) { searchSettled.await() }
                if (!autoSelectTriggered) {
                    lastSuccessData?.let { tryFilenameOnly(it)?.let { s -> recordSelection(s) } }
                }
                if (!autoSelectTriggered) {
                    lastSuccessData?.let { data -> trySelectStream(data)?.let { recordSelection(it) } }
                }
                innerJob.cancel()
            } else {
                withTimeoutOrNull(NEXT_EPISODE_HARD_TIMEOUT_MS) { searchSettled.await() }
                if (!autoSelectTriggered) {
                    lastSuccessData?.let { tryFilenameOnly(it)?.let { s -> recordSelection(s) } }
                }
                if (!autoSelectTriggered) {
                    lastSuccessData?.let { data -> trySelectStream(data)?.let { recordSelection(it) } }
                }
                innerJob.cancel()
            }

            val streamToPlay = selectedStream?.let {
                resolveDirectDebridStreamIfNeeded(it, nextVideo.season, nextVideo.episode)
            }
            if (streamToPlay != null) {
                val sourceName = (streamToPlay.name?.takeIf { it.isNotBlank() } ?: streamToPlay.addonName).trim()
                if (cuenta.isActive) _uiState.update { current ->
                    val modo = current.postPlayMode as? PostPlayMode.AutoPlay ?: return@update current
                    current.copy(postPlayMode = modo.copy(searching = false, sourceName = sourceName))
                }
                esperarTurno()
                // Con OK en la pastilla hay alguien delante: no suma para «¿Sigues viendo?».
                val pedidoAMano = userInitiated || siguienteYa
                cuentaSiguiente = null
                siguienteYa = false
                _uiState.update {
                    it.copy(
                        postPlayMode = null,
                        postPlayDismissedForCurrentEpisode = true,
                        playbackEnded = false,
                    )
                }
                switchToEpisodeStream(
                    stream = streamToPlay,
                    forcedTargetVideo = nextVideo,
                    isAutoPlay = !pedidoAMano
                )
            } else {
                esperarTurno()
                abrirFuentesDelSiguiente(
                    video = nextVideo,
                    forceRefresh = lastError != null || selectedStream != null
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            esperarTurno()
            abrirFuentesDelSiguiente(video = nextVideo, forceRefresh = false)
        }
    }
}

private fun PlayerRuntimeController.playNextCloudLibraryFile(
    nextVideo: Video,
    userInitiated: Boolean
) {
    val playbackContext = cloudPlaybackContext ?: return
    val nextFile = playbackContext.nextFile ?: return
    val nextInfo = _uiState.value.nextEpisode ?: return
    _uiState.update {
        it.copy(postPlayMode = PostPlayMode.AutoPlay(nextEpisode = nextInfo, searching = true))
    }

    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = scope.launch {
        try {
            when (val result = withTimeoutOrNull(CLOUD_LIBRARY_AUTO_NEXT_TIMEOUT_MS) {
                cloudLibraryRepository.resolvePlayback(playbackContext.item, nextFile)
            }) {
                is com.nuvio.tv.core.cloud.CloudLibraryPlaybackResult.Success -> {
                    val filename = result.filename ?: nextFile.name
                    val stream = Stream(
                        name = playbackContext.item.providerName,
                        title = filename,
                        description = playbackContext.item.name,
                        url = result.url,
                        ytId = null,
                        infoHash = null,
                        fileIdx = null,
                        externalUrl = null,
                        behaviorHints = com.nuvio.tv.domain.model.StreamBehaviorHints(
                            notWebReady = null,
                            bingeGroup = null,
                            countryWhitelist = null,
                            proxyHeaders = null,
                            videoSize = result.videoSizeBytes ?: nextFile.sizeBytes,
                            filename = filename
                        ),
                        addonName = playbackContext.item.providerName,
                        addonLogo = null
                    )
                    // Antes de avanzar: si se cancela, el siguiente sigue siendo este.
                    esperarCuentaSiguiente()
                    val advancedContext = playbackContext.advanceTo(nextFile)
                    cloudSessionToken?.let { cloudPlaybackSessionStore.update(it, advancedContext) }
                    cloudPlaybackContext = advancedContext
                    val pedidoAMano = userInitiated || siguienteYa
                    _uiState.update { it.copy(title = filename) }
                    switchToEpisodeStream(
                        stream = stream,
                        forcedTargetVideo = nextVideo,
                        isAutoPlay = !pedidoAMano
                    )
                }
                else -> {
                    _uiState.update {
                        it.copy(
                            postPlayMode = null,
                            postPlayDismissedForCurrentEpisode = true,
                            error = context.getString(com.nuvio.tv.R.string.cloud_library_play_failed)
                        )
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            _uiState.update {
                it.copy(
                    postPlayMode = null,
                    postPlayDismissedForCurrentEpisode = true,
                    error = context.getString(com.nuvio.tv.R.string.cloud_library_play_failed)
                )
            }
        }
    }
}
