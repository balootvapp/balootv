package com.nuvio.tv.ui.screens.player

import android.app.Activity
import android.content.Context
import android.media.AudioDeviceCallback
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.media3.common.C
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer
import com.nuvio.tv.core.player.BitrateAwareLoadControl
import com.nuvio.tv.core.debrid.DirectDebridResolver
import com.nuvio.tv.core.debrid.DirectDebridStreamPreparer
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackContext
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackProgressStore
import com.nuvio.tv.core.cloud.CloudLibraryPlaybackSessionStore
import com.nuvio.tv.core.cloud.CloudLibraryRepository
import com.nuvio.tv.core.tracking.TrackingMediaReference
import com.nuvio.tv.core.tracking.TrackingScrobbleCoordinator
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.MpvHardwareDecodeMode
import com.nuvio.tv.data.local.AudioDelayRouteDataStore
import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.DeviceLocalPlayerPreferences
import com.nuvio.tv.data.local.StreamLinkCacheDataStore
import com.nuvio.tv.data.local.StreamBadgeSettingsDataStore
import com.nuvio.tv.data.local.BingeGroupCacheDataStore
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.repository.ParentalGuideRepository
import com.nuvio.tv.data.repository.EpisodeMappingEntry
import com.nuvio.tv.data.repository.TraktEpisodeMappingService
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.StreamRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import androidx.media3.session.MediaSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.nuvio.tv.core.util.withAppLocale
import java.lang.ref.WeakReference
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class PlayerRuntimeController(
    context: Context,
    internal val watchProgressRepository: WatchProgressRepository,
    internal val metaRepository: MetaRepository,
    internal val streamRepository: StreamRepository,
    internal val addonRepository: AddonRepository,
    internal val subtitleRepository: com.nuvio.tv.domain.repository.SubtitleRepository,
    internal val parentalGuideRepository: ParentalGuideRepository,
    internal val clienteIntroDb: com.nuvio.tv.balootv.reproductor.ClienteIntroDb,
    internal val clienteAniSkip: com.nuvio.tv.balootv.reproductor.ClienteAniSkip,
    internal val clienteTheIntroDb: com.nuvio.tv.balootv.reproductor.ClienteTheIntroDb,
    internal val trackingScrobbleCoordinator: TrackingScrobbleCoordinator,
    internal val traktEpisodeMappingService: TraktEpisodeMappingService,
    internal val playerSettingsDataStore: PlayerSettingsDataStore,
    internal val deviceLocalPlayerPreferences: DeviceLocalPlayerPreferences,
    internal val streamLinkCacheDataStore: StreamLinkCacheDataStore,
    internal val streamBadgeSettingsDataStore: StreamBadgeSettingsDataStore,
    internal val bingeGroupCacheDataStore: BingeGroupCacheDataStore,
    internal val layoutPreferenceDataStore: com.nuvio.tv.data.local.LayoutPreferenceDataStore,
    internal val watchedItemsPreferences: com.nuvio.tv.data.local.WatchedItemsPreferences,
    internal val trackPreferenceDataStore: com.nuvio.tv.data.local.TrackPreferenceDataStore,
    internal val audioDelayRouteDataStore: AudioDelayRouteDataStore,
    internal val tmdbService: com.nuvio.tv.core.tmdb.TmdbService,
    internal val tmdbMetadataService: com.nuvio.tv.core.tmdb.TmdbMetadataService,
    internal val tmdbSettingsDataStore: com.nuvio.tv.data.local.TmdbSettingsDataStore,
    internal val directDebridResolver: DirectDebridResolver,
    internal val youTubeStreamResolver: com.nuvio.tv.core.streams.YouTubeStreamResolver,
    internal val directDebridStreamPreparer: DirectDebridStreamPreparer,
    internal val cloudLibraryRepository: CloudLibraryRepository,
    internal val cloudPlaybackProgressStore: CloudLibraryPlaybackProgressStore,
    internal val cloudPlaybackSessionStore: CloudLibraryPlaybackSessionStore,
    internal val streamBadgePresentation: com.nuvio.tv.core.streams.StreamBadgePresentation,
    internal val proveedorTitulosTmdb: com.nuvio.tv.balootv.fuentes.ProveedorTitulosTmdb,
    internal val almacenListaNegra: com.nuvio.tv.balootv.fuentes.AlmacenListaNegra,
    internal val profileId: Int,
    savedStateHandle: SavedStateHandle,
    internal val scope: CoroutineScope
) {

    /** Resolved once so every `context.getString(...)` here follows the app language. */
    internal val context: Context = context.withAppLocale()

    companion object {
        private val CONVERTIBLE_DV_PROFILES = setOf("5", "7")
        internal const val TAG = "PlayerViewModel"
        internal const val SWITCH_TRACE_TAG = "SwitchTrace"
        internal const val SWITCH_TRACE_ENABLED = false
        internal const val TRACK_FRAME_RATE_GRACE_MS = 1500L
        internal const val FIRST_FRAME_TIMEOUT_MS = 12_000L
        // Stall watchdog: re-seeks past the buffered edge if bufferedPosition stops
        // advancing during STATE_BUFFERING. Fires before OkHttp's readTimeout.
        internal const val STALL_WATCHDOG_THRESHOLD_MS = 15_000L
        internal const val STALL_WATCHDOG_POLL_INTERVAL_MS = 1_000L
        internal const val MAX_TIMEOUT_RECOVERY_ATTEMPTS = 2
        internal const val ADDON_SUBTITLE_TRACK_ID_PREFIX = "nuvio-addon-sub:"
    }

    internal data class PendingAudioSelection(
        val language: String?,
        val name: String?,
        val streamUrl: String
    )

    internal data class RememberedTrackSelection(
        val language: String?,
        val name: String?,
        val trackId: String? = null,
        val indexHint: Int? = null,
        val languageIndexHint: Int? = null,
        val isForcedHint: Boolean? = null
    )

    internal sealed class RememberedSubtitleSelection {
        data object Disabled : RememberedSubtitleSelection()
        data class Internal(
            val track: RememberedTrackSelection
        ) : RememberedSubtitleSelection()
        data class Addon(
            val id: String,
            val url: String,
            val language: String,
            val addonName: String
        ) : RememberedSubtitleSelection()
    }

    internal data class TrackPreference(
        val audio: RememberedTrackSelection? = null,
        val subtitle: RememberedSubtitleSelection? = null
    )

    internal data class PendingEngineSwitchTrackPreference(
        val streamUrl: String,
        val preference: TrackPreference,
        val sourceEngine: InternalPlayerEngine
    )

    internal data class ExplicitSubtitleSelectionForEngineSwitch(
        val streamUrl: String,
        val selection: RememberedSubtitleSelection
    )

    internal val navigationArgs = PlayerNavigationArgs.from(savedStateHandle)
    internal val initialStreamUrl: String = navigationArgs.streamUrl
    internal val title: String = navigationArgs.title
    internal val streamName: String? = navigationArgs.streamName
    internal val year: String? = navigationArgs.year
    internal val headersJson: String? = navigationArgs.headersJson
    /**
     * BalooTV: el idioma del contenido al abrir el reproductor. Con él se elige, se comprueba, se nombra y se guarda todo mientras
     * dure, aunque el ajuste cambie a mitad: si no, un salto dejaría un enlace castellano guardado como el último del latino.
     */
    internal val contenidoDeLaSesion: com.nuvio.tv.balootv.idioma.IdiomaContenido
        get() {
            contenidoFijado?.let { return it }
            // Si el sistema reabre la app aquí, el guardado puede no estar leído todavía. Se mira antes de tomarlo.
            val sabido = com.nuvio.tv.balootv.fuentes.PreferenciasAparato.contenidoSabido
            return com.nuvio.tv.balootv.fuentes.PreferenciasAparato.contenido.also { if (sabido) contenidoFijado = it }
        }

    @Volatile
    private var contenidoFijado: com.nuvio.tv.balootv.idioma.IdiomaContenido? = null
    internal val contentId: String? = navigationArgs.contentId
    internal val contentType: String? = navigationArgs.contentType
    internal val contentName: String? = navigationArgs.contentName
    internal val poster: String? = navigationArgs.poster
    internal val backdrop: String? = navigationArgs.backdrop
    internal val logo: String? = navigationArgs.logo
    internal val videoId: String? = navigationArgs.videoId
    internal val initialSeason: Int? = navigationArgs.initialSeason
    internal val initialEpisode: Int? = navigationArgs.initialEpisode
    internal val initialEpisodeTitle: String? = navigationArgs.initialEpisodeTitle
    internal val rememberedAudioLanguage: String? = navigationArgs.rememberedAudioLanguage
    internal val rememberedAudioName: String? = navigationArgs.rememberedAudioName
    internal val cloudSessionToken: String? = navigationArgs.cloudSessionToken
    internal val mediaSourceFactory = PlayerMediaSourceFactory(context.applicationContext).apply {
        onStreamRedirected = { requestedUrl, resolvedUrl -> handleStreamRedirect(requestedUrl, resolvedUrl) }
    }

    // The file rate is the only one every container reports, so the playhead is placed in the
    // file by how far through it is rather than by any declared bitrate.
    private val vodCachePlayheadBytesProvider: () -> Long = {
        val timeline = playbackTimeline.value
        val sizeBytes = currentVideoSize ?: 0L
        if (timeline.duration > 0L && sizeBytes > 0L && timeline.currentPosition > 0L) {
            (sizeBytes.toDouble() * timeline.currentPosition / timeline.duration).toLong()
        } else {
            0L
        }
    }

    init {
        PlayerMediaSourceFactory.vodCachePlayheadBytesProvider = vodCachePlayheadBytesProvider
    }

    // Closed on exit (stopAndRelease) or when the ViewModel is cleared, whichever comes first.
    private val playerSession = com.nuvio.tv.core.player.PlayerSessionTracker.open()

    internal var currentVideoHash: String? = navigationArgs.videoHash
    internal var currentVideoSize: Long? = navigationArgs.videoSize
    internal var currentFilename: String? = navigationArgs.filename
        ?: streamFilenameFromUrl(initialStreamUrl)
    internal var currentAddonName: String? = navigationArgs.addonName
    internal var currentAddonLogo: String? = navigationArgs.addonLogo
    internal var currentStreamDescription: String? = navigationArgs.streamDescription
    /** BalooTV: de dónde sale la copia que suena según todo lo que dice su enlace en la lista; el nombre del fichero a veces no lo trae. */
    internal var origenCopia: com.nuvio.tv.balootv.reproductor.OrigenDeVideo? =
        com.nuvio.tv.balootv.reproductor.OrigenDeVideo.de(navigationArgs.origenCopia)
    internal var contentLanguage: String? = navigationArgs.contentLanguage
        set(value) {
            field = value
            // BalooTV: el panel de audio filtra con él y puede llegar de TMDB con el panel ya abierto.
            _uiState.update { it.copy(idiomaOriginal = idiomaDeRodaje ?: value) }
        }
    /**
     * BalooTV: el idioma en que se rodó, o varios separados por comas, según TMDB, viendo en versión original; null si no se sabe o se ve de otra manera. No vale
     * [contentLanguage], que a veces se saca del país: con uno equivocado se saltaría el enlace bueno.
     */
    internal var idiomaDeRodaje: String? = null
        set(value) {
            field = value
            if (value != null) _uiState.update { it.copy(idiomaOriginal = value) }
        }
    /** BalooTV: lo mismo se vea como se vea, para el audio de un enlace sin español ([com.nuvio.tv.balootv.reproductor.AudioInicial.laOriginal]). */
    internal var idiomaDeLaObra: String? = null
    internal var currentVideoCodec: String? = null
    internal var currentVideoWidth: Int? = null
    internal var currentVideoHeight: Int? = null
    internal var currentVideoBitrate: Int? = null
    internal var currentStreamUrl: String
    internal var currentStreamResponseHeaders: Map<String, String> = emptyMap()
    internal var currentStreamCacheKey: String? = null
    internal var currentStreamMimeType: String?
    internal var currentHeaders: Map<String, String>
    internal var streamSubtitles: List<Subtitle> = emptyList()

    init {
        val initialPlaybackRequest = PlayerMediaSourceFactory.normalizePlaybackRequest(
            initialStreamUrl,
            PlayerMediaSourceFactory.parseHeaders(headersJson)
        )
        // Solo para medir (rama experimental): con la marca `enlace-muerto`, el primer enlace del proceso es uno muerto.
        currentStreamUrl = com.nuvio.tv.balootv.medida.FuenteCaida.tomarEnlaceMuerto() ?: initialPlaybackRequest.url
        currentStreamMimeType = PlayerMediaSourceFactory.inferMimeType(
            url = initialPlaybackRequest.url,
            filename = currentFilename,
            responseHeaders = currentStreamResponseHeaders
        )
        currentHeaders = initialPlaybackRequest.headers
        streamSubtitles = StreamSidecarSubtitles.forUrl(initialStreamUrl)
            .ifEmpty { StreamSidecarSubtitles.forUrl(currentStreamUrl) }
    }

    fun getCurrentStreamUrl(): String = currentStreamUrl
    fun getCurrentHeaders(): Map<String, String> = currentHeaders

    fun stopAndRelease() {
        vigilanciaImagenJob?.cancel()
        sondeoEnlaceJob?.cancel()
        vigilanciaArranqueJob?.cancel()
        // Un reintento por HEVC que se deja a medias no se recuerda.
        com.nuvio.tv.balootv.reproductor.MemoriaDolbyVision.deLaApp(context).descartar()
        mediaSourceFactory.logVodCacheStats()
        releaseProcessWideReferences()
        mediaSourceFactory.evictCachedSession()
        releasePlayer()
        playerSession.close()
    }

    // These are process wide, so without this the exited player stays reachable until the next one
    // replaces them; the identity checks keep a player that has already started from losing its own.
    private fun releaseProcessWideReferences() {
        if (PlayerMediaSourceFactory.vodCachePlayheadBytesProvider === vodCachePlayheadBytesProvider) {
            PlayerMediaSourceFactory.vodCachePlayheadBytesProvider = null
        }
        val ownAllocator = _loadControl?.allocator
        if (ownAllocator != null && NuvioExoPlayerPerformanceHelper.liveAllocator === ownAllocator) {
            NuvioExoPlayerPerformanceHelper.liveAllocator = null
        }
    }

    internal var currentVideoId: String? = videoId
    internal var currentSeason: Int? = initialSeason
    internal var currentEpisode: Int? = initialEpisode
    internal var currentEpisodeTitle: String? = initialEpisodeTitle

    internal val _uiState = MutableStateFlow(
        PlayerUiState(
            title = title,
            contentName = contentName,
            currentStreamName = streamName,
            currentStreamUrl = currentStreamUrl,
            currentStreamInfoHash = navigationArgs.infoHash,
            currentStreamFileIdx = navigationArgs.fileIdx,
            currentStreamAddonName = navigationArgs.addonName,
            releaseYear = year,
            contentType = contentType,
            backdrop = backdrop,
            logo = logo,
            showLoadingOverlay = true,
            currentSeason = currentSeason,
            currentEpisode = currentEpisode,
            currentVideoId = currentVideoId,
            currentEpisodeTitle = currentEpisodeTitle,
            idiomaOriginal = navigationArgs.contentLanguage
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    internal fun consumePendingExitReason() {
        _uiState.update { it.copy(pendingExitReason = null) }
    }

    internal val _playbackTimeline = MutableStateFlow(PlaybackTimelineState())
    val playbackTimeline: StateFlow<PlaybackTimelineState> = _playbackTimeline.asStateFlow()

    internal val liveWatchClock = LivePlaybackWatchClock()
    internal var livePlaybackLatched: Boolean = false

    internal fun updatePlaybackTimeline(
        currentPosition: Long = _playbackTimeline.value.currentPosition,
        duration: Long = _playbackTimeline.value.duration,
        bufferedPosition: Long = _playbackTimeline.value.bufferedPosition,
        isLive: Boolean = _playbackTimeline.value.isLive,
        watchedDurationMs: Long = _playbackTimeline.value.watchedDurationMs
    ) {
        if (_uiState.value.isLive != isLive) {
            _uiState.update { it.copy(isLive = isLive) }
        }
        _playbackTimeline.update {
            it.copy(
                currentPosition = currentPosition.coerceAtLeast(0L),
                duration = duration.coerceAtLeast(0L),
                bufferedPosition = bufferedPosition.coerceAtLeast(0L),
                isLive = isLive,
                watchedDurationMs = watchedDurationMs.coerceAtLeast(0L)
            )
        }
    }

    internal fun publishPlaybackTimeline(
        currentPosition: Long,
        duration: Long,
        bufferedPosition: Long,
        playerReportsLive: Boolean,
        isPlaying: Boolean
    ) {
        livePlaybackLatched = LivePlaybackUiPolicy.nextLiveLatch(
            playerReportsLive = playerReportsLive,
            previouslyLatched = livePlaybackLatched
        )
        val isLive = LivePlaybackUiPolicy.isLivePlayback(
            playerReportsLive = playerReportsLive,
            contentType = contentType,
            latchedLive = livePlaybackLatched
        )
        val watched = liveWatchClock.watchedDurationMs(
            isLive = isLive,
            isPlaying = isPlaying,
            nowElapsedMs = android.os.SystemClock.elapsedRealtime()
        )
        updatePlaybackTimeline(
            currentPosition = currentPosition,
            duration = duration,
            bufferedPosition = bufferedPosition,
            isLive = isLive,
            watchedDurationMs = watched
        )
    }

    internal fun resetPlaybackTimeline() {
        livePlaybackLatched = false
        liveWatchClock.reset()
        pendingPreviewSeekPosition = null
        if (_uiState.value.isLive) {
            _uiState.update { it.copy(isLive = false) }
        }
        _playbackTimeline.value = PlaybackTimelineState()
    }

    internal var _exoPlayer: ExoPlayer? = null
        set(value) {
            field = value
            exoDelVideoAnterior = false
        }
    /** BalooTV: el que hay está parado y es del vídeo que se deja; el del episodio nuevo se crea unos segundos después. */
    internal var exoDelVideoAnterior: Boolean = false
    val exoPlayer: ExoPlayer?
        get() = _exoPlayer
    @Volatile var videoAspectRatio: Float = 0f
    @Volatile var exoPlayerView: androidx.media3.ui.PlayerView? = null
    internal var _loadControl: DefaultLoadControl? = null
    internal var playbackSpeedAwareAudioSink: PlaybackSpeedAwareAudioSink? = null

    internal var progressJob: Job? = null
    /** BalooTV: despierta la reproducción si el reloj del audio directo se atasca tras buscar. */
    internal val vigilanteAtascos = com.nuvio.tv.balootv.reproductor.VigilanteAtascos()
    internal var vodTelemetryJob: Job? = null
    internal var firstFrameWatchdogJob: Job? = null
    internal var stallWatchdogJob: Job? = null
    internal var seekSourceLogJob: Job? = null
    internal var hideControlsJob: Job? = null
    internal var hideSeekOverlayJob: Job? = null
    internal var watchProgressSaveJob: Job? = null
    internal var seekProgressSyncJob: Job? = null
    internal var frameRateProbeJob: Job? = null
    internal var frameRateProbeToken: Long = 0L
    internal val afrPreflightGate = AfrPreflightGate()
    internal var hideStreamSourceIndicatorJob: Job? = null
    internal var hidePlayerEngineSwitchInfoJob: Job? = null
    /** mpv: the add-on subtitle download and sub-add in flight. */
    internal var mpvAddonSubtitleSelectionJob: Job? = null
    /** ExoPlayer sidecar path: external addon cues without setMediaSource (preserves buffer). */
    internal var sidecarSubtitleJob: Job? = null
    internal var sidecarGenerationCounter: Long = 0L
    internal var activeSidecarGeneration: Long = 0L
    internal var activeSidecarSubtitleKey: String? = null
    internal var sidecarTimedCues: List<androidx.media3.extractor.text.CuesWithTiming> = emptyList()
    internal var lastSidecarCueSignature: Long? = null
    internal var exoSubtitleViewRef: WeakReference<androidx.media3.ui.SubtitleView>? = null
    /** Cancels previous TEXT-track bounce jobs when subtitle delay is adjusted repeatedly. */
    internal var subtitleTimingRefreshJob: Job? = null
    internal var nextEpisodeAutoPlayJob: Job? = null
    internal var debridResolveJob: Job? = null
    internal var stillWatchingPromptJob: Job? = null
    internal var sourceStreamsJob: Job? = null
    internal var sourceBadgeJob: Job? = null
    internal var sourceFilterFullList: List<com.nuvio.tv.domain.model.Stream> = emptyList()
    internal var sourceBadgedAddonNames: Set<String> = emptySet()
    internal var sourceStreamsScope: kotlinx.coroutines.CoroutineScope? = null
    internal var episodeStreamsScope: kotlinx.coroutines.CoroutineScope? = null
    internal var episodeBadgeJob: Job? = null
    internal var sourceChipErrorDismissJob: Job? = null
    internal var sourceStreamsCacheRequestKey: String? = null
    internal var sourceStreamsFetchCompleted: Boolean = false
    internal var hostActivityRef: WeakReference<Activity>? = null
    internal var initialPlaybackStarted: Boolean = false

    internal var lastSavedPosition: Long = 0L
    internal val saveThresholdMs = 5000L
    internal var hasMarkedCurrentEpisodeCompleted: Boolean = false
    internal var lastKnownDuration: Long = 0L

    internal var playbackStartedForParentalGuide = false
    /** BalooTV: el enlace que suena lo eligió alguien en la lista (PlayerRuntimeControllerEnlaceElegido). */
    internal var enlaceElegidoAMano: Boolean = navigationArgs.aMano
    internal var recordandoElegido: kotlinx.coroutines.Job? = null
    internal var hasRenderedFirstFrame = false
        set(value) {
            if (value && !field) recordarSiEsElegido()
            field = value
            // Con imagen, la posición del reproductor ya es la buena.
            if (value) {
                puntoDeArranqueMs = 0L
                enlaceConImagen = currentStreamUrl
            }
        }
    /** BalooTV: el último enlace que dio imagen. Si es el de ahora, se está volviendo a abrir y su punto se puede guardar. */
    internal var enlaceConImagen: String? = null
    /** BalooTV: la última posición buena de mpv. Al cortarse el vídeo lo descarga antes de avisar, y desde entonces dice 0. */
    internal var ultimaPosicionMpvMs: Long = 0L
    /** BalooTV: dónde se abrió el vídeo; vale hasta la primera imagen (ver PlayerRuntimeControllerPunto). */
    internal var puntoDeArranqueMs: Long = 0L
    /** BalooTV: el punto pendiente lo pidió el mando mientras se abría: en mpv se va a él aunque sea hacia atrás. */
    internal var saltoPedidoAlAbrir: Boolean = false
    /** BalooTV: enlace y la duración que se espera de él (la de antes de recrearlo, la del enlace anterior o la guardada), hasta leer la suya. */
    internal var duracionAntesDeRecrear: Pair<String, Long>? = null
    // Prevent the previous stream's end from completing the new stream.
    internal var endDetectionArmed = false
    // Ignore EOF until MPV has reported a non-EOF state for this stream.
    internal var mpvEofSeenClear = false
    internal var shouldEnforceAutoplayOnFirstReady = true

    internal var rebufferCount: Int = 0
    internal var rebufferTotalMs: Long = 0L
    internal var rebufferStartedAtMs: Long = 0L
    /** Back buffer (ms) currently in force, after the first-frame DV7/low-RAM resolution. */
    internal var effectiveBackBufferDurationMs: Int = 0
    /** Custom LoadControl for this playback (null when using stock); used to resolve the back buffer at first frame. */
    internal var currentBitrateAwareLoadControl: BitrateAwareLoadControl? = null
    /** Parallel chunk buffer overhead (MB) currently deducted from the target buffer size. */
    internal var currentParallelChunkOverheadMb: Int = 0
    /** Back buffer (ms) the user configured, captured at build to restore once DV7 status is known. */
    internal var configuredBackBufferMs: Int = 0
    internal var metaVideos: List<Video> = emptyList()
    /** BalooTV: títulos y sinopsis de TMDB en castellano por (temporada, episodio), para el siguiente episodio. */
    internal var episodiosTmdb: Map<Pair<Int, Int>, com.nuvio.tv.core.tmdb.TmdbEpisodeEnrichment> = emptyMap()
    internal var cloudPlaybackContext: CloudLibraryPlaybackContext? =
        cloudPlaybackSessionStore.load(cloudSessionToken)
    internal var metaGenres: List<String> = emptyList()
    internal var metaCountry: String? = null
    internal var metaFetchJob: Job? = null
    internal var nextEpisodeVideo: Video? = null
    internal var nextEpisodePreloadJob: Job? = null
    internal var nextEpisodePreloadTriggered: Boolean = false
    internal var userPausedManually = false
    // BalooTV: salto automático de una fuente que falla al principio (PlayerRuntimeControllerSaltoFuente).
    internal val fuentesFallidas = mutableSetOf<String>()
    internal var saltosFuente = 0
    /** Cuándo empezó esta tanda de saltos (0: ninguno), para no pasar de un minuto probando. */
    internal var primerSaltoEnMs = 0L
    /** Servicios cuya cuenta ha fallado en esta tanda (clave rechazada, caducada): no se vuelven a probar. */
    internal val serviciosCaidos = mutableSetOf<com.nuvio.tv.balootv.cuenta.Servicio>()
    /** El enlace que falló por la cuenta: su servicio entra en [serviciosCaidos] al buscar el siguiente. */
    internal var urlFalloCuenta: String? = null
    /** BalooTV: la huella de lo que suena (infohash y fichero, o la URL), para apuntar lo comprobado. */
    internal var huellaFuente: String? = com.nuvio.tv.balootv.fuentes.Huella.de(navigationArgs.infoHash, navigationArgs.fileIdx, initialStreamUrl)
    /** BalooTV: el enlace cuyas pistas de audio ya se miraron. */
    internal var audioComprobadoDe: String? = null
    /** BalooTV: en esta tanda algún enlace aún no estaba listo en el servicio; si no queda otro, eso es lo que se dice. */
    internal var huboEnlacePreparando = false
    /** BalooTV: los que el servicio ha dicho que no tenía preparados, hasta que suenen; su fila de «Cambiar enlace» lo dice. */
    internal var enlacesSinPreparar: Set<String> = emptySet()
    internal var primeraImagenEnMs = 0L
    /** BalooTV: el usuario ha elegido subtítulos en el panel; al cambiar de audio ya no se tocan. */
    internal var subtitulosAMano = false
    /** BalooTV: la traducción automática elegida a mano. Como los de otro idioma, vale para este vídeo y no se recuerda. */
    internal var automaticaElegida: RememberedSubtitleSelection? = null
    /** BalooTV: la pista de subtítulos que se puso por recordada, la que se eligió a mano otro día o en otro episodio (`claveInterna`). */
    internal var pistaElegidaOtroDia: String? = null
    internal var urlPrimeraImagen: String? = null
    internal var vigilanciaImagenJob: kotlinx.coroutines.Job? = null
    /** BalooTV: vigila que la fuente arranque aunque el reproductor no dé error (ArranqueAtascado). */
    internal var vigilanciaArranqueJob: kotlinx.coroutines.Job? = null
    /** BalooTV: el sondeo del enlace que acaba de empezar ([com.nuvio.tv.balootv.reproductor.SondeoEnlace]). */
    internal var sondeoEnlaceJob: kotlinx.coroutines.Job? = null
    internal var urlSondeada: String? = null
    /** BalooTV: los enlaces que el sondeo ha dado por muertos en esta tanda; el salto no los elige. */
    internal val enlacesMuertos = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    /** BalooTV: los que contestan con algo que no es el vídeo (un fichero de unos KB); van también en [enlacesMuertos]. */
    internal val enlacesSinVideo = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    /** BalooTV: el veredicto del sondeo de [urlSondeada], para quien falle antes de que llegue. */
    internal var veredictoSondeo: kotlinx.coroutines.CompletableDeferred<com.nuvio.tv.balootv.reproductor.SondeoEnlace.Veredicto>? = null
    /** BalooTV: el decodificador de vídeo en uso (para saber si es el de Dolby Vision). */
    internal var decodificadorVideo: String? = null
    /** BalooTV: el enlace que ya se reintentó por HEVC al no dar imagen con Dolby Vision (DolbyVisionSinImagen). */
    internal var dvReintentadaPorHevc: String? = null
    /** BalooTV: desde cuándo hay datos suficientes cargados sin primera imagen (reloj real); 0 si aún no. */
    internal var dvDatosDesdeMs: Long = 0L
    internal var saltoFuenteJob: kotlinx.coroutines.Job? = null
    /** BalooTV: el reproductor (con mpv, el enlace) en el que ya se eligió la pista de audio del principio (AudioInicial). */
    internal var audioInicialEn: Any? = null
    /** BalooTV: el título es anime (audio japonés y subtítulos en castellano completos). */
    internal var esAnime = false
        set(value) {
            field = value
            _uiState.update { it.copy(esAnime = value) }
        }
    /** BalooTV: la obra se rodó en español, según la misma ficha que dice si es anime. */
    internal var originalEnEspanol = false
        set(value) {
            field = value
            _uiState.update { it.copy(originalEnEspanol = value) }
        }
    internal var animeComprobadoPara: String? = null
    internal var comprobandoSubsAnime = false
    internal var comprobacionAnimeJob: kotlinx.coroutines.Job? = null
    /** BalooTV: baja y lee aparte los subtítulos de fuera en español para saber si son castellano. */
    internal var lecturaSubtitulosJob: kotlinx.coroutines.Job? = null
    /** BalooTV: había unos de fuera en español elegidos en el episodio anterior; al acabar de leer, el mejor. */
    internal var ponerMejorExternoAlLeer = false
    /** BalooTV: se cambió a un audio que no es castellano mientras se leían; al acabar, los completos. */
    internal var completosAlLeer = false
    /** BalooTV: lo que se va viendo de las pistas de texto del vídeo, para leerlas mientras suenan. */
    internal val lecturaEnVivo = com.nuvio.tv.balootv.reproductor.LecturaEnVivo()
    /** BalooTV: si los subtítulos de fuera van a compás con la copia que suena, y lo que hay que moverlos. */
    @Volatile internal var acompasados: com.nuvio.tv.balootv.reproductor.SubtitulosAcompasados? = null
    /** BalooTV: los últimos de fuera que se dieron a mpv (su clave y su texto), para medirlos sin bajarlos otra vez. */
    internal var textoDadoAMpv: Pair<String, String>? = null
    /** BalooTV: los retrasos puestos a mano en este vídeo, cada uno de sus subtítulos. */
    internal var retrasos: com.nuvio.tv.balootv.reproductor.RetrasosDeVideo? = null

    internal var isInBackground: Boolean = false
    internal var pendingBackgroundCrashRecovery: Boolean = false
    internal var backgroundCrashSavedPositionMs: Long = 0L

    internal var parentalGuideEnabled: Boolean = false
    /** BalooTV (C6): ya se avisó de la escena al intentar salir; el siguiente Atrás sale. */
    internal var poscreditosAvisadoAlSalir: Boolean = false
    /** BalooTV: los tramos de IntroDB del vídeo en curso; [Saltos.NINGUNO] mientras llegan o si no hay. */
    internal var saltos: com.nuvio.tv.balootv.reproductor.Saltos = com.nuvio.tv.balootv.reproductor.Saltos.NINGUNO
    /** BalooTV: de qué vídeo son [saltos], para no pedirlos dos veces. */
    internal var saltosClave: String? = null
    internal var saltosJob: Job? = null
    /** BalooTV: la duración real del vídeo en curso, en cuanto se sabe (AniSkip la necesita). */
    internal var duracionSaltos = kotlinx.coroutines.CompletableDeferred<Long>()
    internal var autoSubtitleSelected: Boolean = false
    internal var isUserExplicitSubtitleSelection: Boolean = false
    internal var lastSubtitlePreferredLanguage: String? = null
    internal var lastSubtitleSecondaryLanguage: String? = null
    internal var lastUseForcedSubtitles: Boolean? = null
    internal var pendingAddonSubtitleLanguage: String? = null
    internal var pendingAddonSubtitleTrackId: String? = null
    internal var pendingAudioSelectionAfterSubtitleRefresh: PendingAudioSelection? = null
    internal var rememberedTrackPreference: TrackPreference? = null
    internal var persistedTrackPreference: TrackPreference? = null
    internal var pendingEngineSwitchTrackPreference: PendingEngineSwitchTrackPreference? = null
    internal var explicitSubtitleSelectionForEngineSwitch: ExplicitSubtitleSelectionForEngineSwitch? = null
    internal var effectiveSubtitleSelectionForEngineSwitch: ExplicitSubtitleSelectionForEngineSwitch? = null
    internal var switchTraceSessionId: Long = 0L
    internal var switchTraceSequence: Long = 0L
    internal var subtitleDisabledByPersistedPreference: Boolean = false
    internal var subtitleAddonRestoredByPersistedPreference: Boolean = false
    internal var pendingRestoredAddonSubtitle: com.nuvio.tv.domain.model.Subtitle? = null
    internal var attachedAddonSubtitleKeys: Set<String> = emptySet()
    internal var hasScannedTextTracksOnce: Boolean = false
    internal var streamReuseLastLinkEnabled: Boolean = false
    // BalooTV: enlace que ya pasó a mpv por un fallo del decodificador de vídeo (una vez por enlace).
    internal var urlRescateMpv: String? = null
    internal var runtimeInternalPlayerEngineOverride: InternalPlayerEngine? = null
    internal var resolvedAutoPlayerEngine: InternalPlayerEngine? = null
    internal var currentInternalPlayerEngine: InternalPlayerEngine = InternalPlayerEngine.EXOPLAYER
    internal var streamAutoPlayModeSetting: StreamAutoPlayMode = StreamAutoPlayMode.MANUAL
    internal var streamAutoPlayNextEpisodeEnabledSetting: Boolean = false
    internal var streamAutoPlayPreferBingeGroupForNextEpisodeSetting: Boolean = false
    internal var streamAutoPlayTimeoutSecondsSetting: Int = 10
    internal var preloadNextEpisodeSourcesSetting: Boolean = false
    /** BalooTV: la cuenta de la pastilla de «Siguiente» que sacó la regla común; null si no hay o se pidió a mano. */
    internal var cuentaSiguiente: com.nuvio.tv.balootv.reproductor.CuentaSiguiente? = null
    /** BalooTV: con Atrás se canceló el paso solo de este episodio; la pastilla se queda para pulsarla. */
    internal var siguienteCancelado: Boolean = false
    /** BalooTV: OK en la tarjeta o pedido a mano: el siguiente episodio va en cuanto haya fuente, sin cuenta. */
    internal var siguienteYa: Boolean = false
    internal var mpvHi10pGnextSoftwareFallbackEnabledSetting: Boolean = false
    internal var mpvHardwareDecodeModeSetting: MpvHardwareDecodeMode = MpvHardwareDecodeMode.AUTO_SAFE
    internal var mpvPreferredAudioLanguages: List<String> = emptyList()
    internal var currentStreamBingeGroup: String? = navigationArgs.bingeGroup
    internal var hasAppliedRememberedAudioSelection: Boolean = false
    internal var hasInitializedAudioAmplificationForSession: Boolean = false
    internal var hasInitializedCenterMixForSession: Boolean = false
    internal var rememberAudioDelayPerDeviceEnabled: Boolean = false
    internal var currentAudioOutputRoute: AudioOutputRoute? = null
    internal var audioOutputRouteCallback: AudioDeviceCallback? = null
    internal var audioRouteChangeJob: Job? = null

    internal var lastBufferLogTimeMs: Long = 0L
    internal var pendingSeekFlush: Boolean = false
    internal var suppressBufferingUiForSeek: Boolean = false
    internal var isScrubbingModeActive: Boolean = false
    internal var seekBufferingUiJob: Job? = null
    internal var seekBufferingUiDeferred: Boolean = false
    internal val seekBufferingUiDelayMs = 1000L

    internal var lastVodTelemetryRefreshTimeMs: Long = 0L
    internal var cachedVodCacheLogState: String = "vod=warming"
    internal var bufferLogsEnabled: Boolean = false
    internal var lastProgressUiUpdateUptimeMs: Long = 0L
    internal var lastNextEpisodeEvaluationUptimeMs: Long = 0L
    /** BalooTV: subtítulos encendidos al retroceder, hasta volver al punto de partida. */
    internal var tramoSubtitulos: com.nuvio.tv.balootv.reproductor.SubtitulosAlRetroceder.Tramo? = null
    internal var bufferLogJob: Job? = null
    internal val gainAudioProcessor = GainAudioProcessor()
    internal var trackSelector: DefaultTrackSelector? = null
    internal var currentMediaSession: MediaSession? = null
    internal var ffmpegAudioRenderer: FfmpegAudioRenderer? = null
    internal var mpvView: NuvioMpvSurfaceView? = null
    internal var mpvInitializationInProgress: Boolean = false
    internal var mpvMediaLoadPrepared: Boolean = false
    internal var mpvTrackRefreshJob: Job? = null
    internal var mpvTrackRefreshInProgress: Boolean = false
    internal val mpvTrackRefreshGate = MpvTrackRefreshGate()
    internal var pendingMpvHardRestartOnNextAttach: Boolean = false
    internal var mpvEventRelay: MpvEventRelay? = null
    internal var mpvEventRelayEpoch: Long = 0
    internal var mpvSurfaceWaitTicks: Int = 0
    internal var mpvIdleActiveTicks: Int = 0
    internal var mpvStartupStallTicks: Int = 0
    internal var mpvStartupAbsoluteTicks: Int = 0
    internal var mpvLastDemuxerCacheSec: Double = 0.0
    internal var mpvActivePlaylistEntryId: Long? = null
    internal var mpvLastFileError: String? = null
    internal var mpvErrorRecoveryArmed: Boolean = false
    internal var mpvStableProgressResetJob: Job? = null
    @Volatile internal var mpvLastErrorLogLine: String? = null
    internal val mpvErrorHandlingInProgress = AtomicBoolean(false)
    internal var delayMpvResumeSeekUntilVideoTrack: Boolean = false
    internal var mpvDelayStartAfterAfrSwitch: Boolean = false
    internal var pauseOverlayJob: Job? = null
    internal val pauseOverlayDelayMs = 5000L
    internal val seekProgressSyncDebounceMs = 700L
    internal val audioDelayUs = AtomicLong(0L)
    internal val subtitleDelayUs = AtomicLong(0L)
    internal var pendingPreviewSeekPosition: Long?
        get() = _uiState.value.pendingPreviewSeekPosition
        set(value) {
            _uiState.update { state ->
                if (state.pendingPreviewSeekPosition == value) {
                    state
                } else {
                    state.copy(pendingPreviewSeekPosition = value)
                }
            }
        }
    internal var pendingResumeProgress: WatchProgress? = null
    internal var hasRetriedCurrentStreamAfter416: Boolean = false
    internal var isReleasingPlayer: Boolean = false
    internal var cachedDecoderPriority: Int = 1
    internal var hasTriedAudioPcmFallback: Boolean = false
    internal var pendingAudioPcmFallbackRebuild: Boolean = false
    internal var hasTriedDv7HevcFallback: Boolean = false
    internal var forceDv7ToHevc: Boolean = false
    internal var startupRetryCount: Int = 0
    internal var parsingErrorProbeAttempted: Boolean = false
    internal var hasRetriedCurrentStreamAfterUnexpectedNpe: Boolean = false
    internal var hasRetriedCurrentStreamAfterMediaPeriodHolderCrash: Boolean = false
    internal var timeoutRecoveryAttempts: Int = 0
    internal var errorRetryCount: Int = 0
    internal var consecutiveAutoPlayCount: Int = 0
    internal var errorRetryJob: Job? = null
    internal var stableProgressResetJob: Job? = null
    @Volatile internal var currentPlayerSettingsForReport: PlayerSettings = PlayerSettings()

    internal val dv7ToHevcForcedStreamUrls: MutableSet<String> = mutableSetOf()
    // Streams where manual Convert-to-DV8.1 mode 2 failed to play, so the next
    // attempt is forced to libdovi mode 1 before falling back to HDR10 base layer.
    internal val dv7Mode1ForcedStreamUrls: MutableSet<String> = mutableSetOf()
    internal val vc1TrackSelectionBypassStreamUrls: MutableSet<String> = mutableSetOf()
    internal val safeAudioForcedStreamUrls: MutableSet<String> = mutableSetOf()
    internal val audioDisabledForcedStreamUrls: MutableSet<String> = mutableSetOf()
    internal var isMapDv7ToHevcActiveForCurrentPlayback: Boolean = false
    internal var isManualDv81Mode2ActiveForCurrentPlayback: Boolean = false
    internal var isExperimentalDv7ToDv81ActiveForCurrentPlayback: Boolean = false
    internal var isVc1TrackSelectionBypassActiveForCurrentPlayback: Boolean = false
    internal var isSafeAudioModeActiveForCurrentPlayback: Boolean = false
    internal var isAudioDisabledForCurrentPlayback: Boolean = false
    internal var hasAttemptedDv7ToDv81ForCurrentPlayback: Boolean = false
    internal var dv7ToDv81BridgeVersionForCurrentPlayback: String? = null
    internal var dv7ToDv81LastProbeReasonForCurrentPlayback: String? = null

    internal var pendingSeekTelemetryRequestedAtMs: Long = 0L
    internal var pendingSeekTelemetryTargetMs: Long = -1L
    internal var pendingSeekTelemetryReadyAtMs: Long = 0L
    internal var pendingSeekTelemetryReadyLatencyMs: Long = -1L
    internal var pendingSeekTelemetryAwaitingFirstFrame: Boolean = false
    internal var pendingSeekTelemetryReadyAssumed: Boolean = false

    internal var currentScrobbleItem: TrackingMediaReference? = null
    internal var currentTraktEpisodeMapping: EpisodeMappingEntry? = null
    internal var currentTraktEpisodeMappingKey: String? = null
    internal var hasSentScrobbleStartForCurrentItem: Boolean = false
    internal var hasRequestedScrobbleStartForCurrentItem: Boolean = false
    internal var scrobbleStartRequestGeneration: Long = 0L
    internal var playbackPreparationJob: Job? = null
    internal var traktMappingJob: Job? = null
    internal var hasSentCompletionScrobbleForCurrentItem: Boolean = false

    internal var requestedUseLibassByUser: Boolean = false
    internal var libassPipelineOverrideForCurrentStream: Boolean? = null
    internal var activePlayerUsesLibass: Boolean = false
    internal var libassPipelineSwitchInFlight: Boolean = false
    internal var hasDetectedAssSsaTrackForCurrentStream: Boolean = false
    internal var libassPipelineDecisionStreamUrl: String? = null
    internal var currentInfoHash: String? = navigationArgs.infoHash
    internal var currentFileIdx: Int? = navigationArgs.fileIdx

    internal var currentStreamHasVideoTrack: Boolean = false
    internal var currentVideoTrackIsLikelyVc1: Boolean = false
    internal var currentVideoTrackMimeType: String? = null
    internal var currentVideoTrackCodecs: String? = null
    internal var currentVideoTrackWidth: Int = 0
    internal var currentVideoTrackHeight: Int = 0
    internal var currentVideoTrackBitrate: Int = -1
    internal var currentVideoTrackColorTransfer: Int? = null
    internal var currentVideoTrackSelected: Boolean = false
    internal var currentVideoTrackBestSupport: Int = C.FORMAT_UNSUPPORTED_TYPE
    internal var lastLoggedVideoTrackSignature: String? = null

    internal var episodeStreamsJob: Job? = null
    internal var episodeStreamsCacheRequestKey: String? = null
    internal val streamCacheKey: String?
        get() {
            val type = contentType?.lowercase()
            val vid = currentVideoId
            return if (type.isNullOrBlank() || vid.isNullOrBlank()) null else "$type|$vid"
        }

    init {
        // NOTE: Saved watch progress is loaded inside preparePlaybackBeforeStart()
        // via loadSavedProgressSuspend() — NOT here.  Loading it in the init block
        // was a fire-and-forget coroutine that raced against initializePlayer(),
        // causing the resume seek to be silently lost when ExoPlayer's STATE_READY
        // fired before the DB read completed.
        observeSubtitleSettings()
        if (contentType.equals("cloud", ignoreCase = true)) {
            initializeCloudPlaybackSequence()
        } else {
            fetchMetaDetails(contentId, contentType)
        }
        observeEpisodeOptionsOverlayStyle()
        observeEpisodeWatchProgress()
        observeStreamBadgeSettings()
        observeDeviceLocalAspectMode()
        observeDeviceLocalTransparentLetterbox()
        observePlayerStatsHud()
        vigilarLecturaSubtitulos()
        vigilarCompasSubtitulos()
        vigilarSinSubtitulos()
        vigilarSonidoConError()
    }

    private fun observeStreamBadgeSettings() {
        scope.launch {
            streamBadgeSettingsDataStore.settings.collect { settings ->
                _uiState.update {
                    it.copy(
                        showFileSizeBadges = settings.showFileSizeBadges,
                        showAddonLogo = settings.showAddonLogo,
                        streamBadgePlacement = settings.badgePlacement
                    )
                }
            }
        }
    }

    fun onCleared() {
        playerSession.close()
        releasePlayer()
        vodTelemetryJob?.cancel()
        mediaSourceFactory.shutdown()
        sourceChipErrorDismissJob?.cancel()
        sourceStreamsScope?.cancel()
        sourceStreamsScope = null
        episodeStreamsScope?.cancel()
        episodeStreamsScope = null
    }

}

internal fun PlayerRuntimeController.beginSwitchTraceSession(
    reason: String,
    targetEngine: InternalPlayerEngine?
) {
    switchTraceSessionId = System.currentTimeMillis()
    switchTraceSequence = 0L
    logSwitchTrace(
        stage = "session-begin",
        message = "reason=$reason sourceEngine=$currentInternalPlayerEngine targetEngine=$targetEngine"
    )
}

internal fun PlayerRuntimeController.logSwitchTrace(
    stage: String,
    message: String
) {
    if (!PlayerRuntimeController.SWITCH_TRACE_ENABLED) return
    if (switchTraceSessionId == 0L) {
        switchTraceSessionId = System.currentTimeMillis()
        switchTraceSequence = 0L
    }
    val sequence = ++switchTraceSequence
    val streamToken = currentStreamUrl.hashCode().toUInt().toString(16)
    Log.w(
        PlayerRuntimeController.SWITCH_TRACE_TAG,
        "sid=$switchTraceSessionId seq=$sequence stage=$stage engine=$currentInternalPlayerEngine streamToken=$streamToken $message"
    )
}
