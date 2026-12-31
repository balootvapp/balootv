package com.nuvio.tv.ui.screens.player

import androidx.media3.common.C
import androidx.media3.common.TrackGroup
import com.nuvio.tv.core.streams.StreamBadgePlacement
import com.nuvio.tv.data.local.FrameRateMatchingMode
import com.nuvio.tv.data.local.InternalPlayerEngine
import com.nuvio.tv.data.local.LibassRenderType
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.SubtitleStyleSettings
import com.nuvio.tv.domain.model.EpisodeOptionsOverlayStyle
import com.nuvio.tv.domain.model.MetaCastMember
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.components.SourceChipItem

enum class PlayerExitReason {
    StillWatchingPrompt
}

sealed interface PostPlayMode {
    val nextEpisode: NextEpisodeInfo

    data class AutoPlay(
        override val nextEpisode: NextEpisodeInfo,
        val searching: Boolean = false,
        val sourceName: String? = null,
        val countdownSec: Int? = null,
    ) : PostPlayMode {
        /** Busca o cuenta: se va a pasar de episodio. Si no, la pastilla solo espera un OK. */
        val enMarcha: Boolean get() = searching || countdownSec != null
    }

    data class StillWatching(
        override val nextEpisode: NextEpisodeInfo,
        val countdownSec: Int? = null,
    ) : PostPlayMode

    fun copyWithNextEpisode(nextEpisode: NextEpisodeInfo): PostPlayMode {
        if (nextEpisode == this.nextEpisode) return this
        return when (this) {
            is AutoPlay -> copy(nextEpisode = nextEpisode)
            is StillWatching -> copy(nextEpisode = nextEpisode)
        }
    }
}

data class PlayerUiState(
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = true,
    val playbackEnded: Boolean = false,
    val pendingExitReason: PlayerExitReason? = null,
    val title: String = "",
    val contentName: String? = null, // Series/show name (for series content)
    val releaseYear: String? = null, // Release year for movies
    val contentType: String? = null,
    val currentStreamName: String? = null, // Name of the current stream source
    val currentStreamUrl: String? = null,
    val currentStreamInfoHash: String? = null, // InfoHash of the currently playing stream (for debrid matching)
    val currentStreamFileIdx: Int? = null, // FileIdx of the currently playing stream (for debrid matching)
    val currentStreamAddonName: String? = null, // Addon name of the currently playing stream
    val backdrop: String? = null,
    val logo: String? = null,
    val description: String? = null,
    val castMembers: List<MetaCastMember> = emptyList(),
    val showControls: Boolean = true,
    val showSeekOverlay: Boolean = false,
    val pendingPreviewSeekPosition: Long? = null,
    val playbackSpeed: Float = 1f,
    val loadingOverlayEnabled: Boolean = true,
    val showPlayerLoadingStatus: Boolean = false,
    val showLoadingOverlay: Boolean = true,
    val loadingMessage: String? = null,
    val loadingProgress: Float? = null,
    val pauseOverlayEnabled: Boolean = true,
    val osdClockEnabled: Boolean = true,
    val transparentLetterbox: Boolean = false,
    val playerStatsHudEnabled: Boolean = false,
    val playerStatsHudButtonAvailable: Boolean = false,
    val showPauseOverlay: Boolean = false,
    val audioTracks: List<TrackInfo> = emptyList(),
    val subtitleTracks: List<TrackInfo> = emptyList(),
    val selectedAudioTrackIndex: Int = -1,
    val selectedSubtitleTrackIndex: Int = -1,
    val audioDelayMs: Int = 0,
    val audioAmplificationDb: Int = 0,
    val isAudioAmplificationAvailable: Boolean = false,
    val persistAudioAmplification: Boolean = false,
    val centerMixLevelDb: Int = 0,
    val isCenterMixAvailable: Boolean = false,
    val showAudioOverlay: Boolean = false,
    /** BalooTV: con [showAudioOverlay], el panel que se abre es el de la imagen (su botón de la barra) y no el de audio. */
    val panelImagen: Boolean = false,
    val showSubtitleOverlay: Boolean = false,
    val subtitleDelayMs: Int = 0,
    val showMoreDialog: Boolean = false,
    // Subtitle style settings
    val subtitleStyle: SubtitleStyleSettings = SubtitleStyleSettings(),
    // Addon subtitles
    val addonSubtitles: List<Subtitle> = emptyList(),
    val isLoadingAddonSubtitles: Boolean = false,
    val selectedAddonSubtitle: Subtitle? = null,
    /** BalooTV: lo leído del texto de los subtítulos de fuera, por su dirección (`OrdenSubtitulos.clave`). */
    val lecturasSubtitulos: Map<String, com.nuvio.tv.balootv.reproductor.LecturaTexto> = emptyMap(),
    /** BalooTV: se están bajando y leyendo los de fuera; el panel guarda su sitio. */
    val leyendoSubtitulos: Boolean = false,
    /** BalooTV: se ha preguntado por los de fuera y no ha contestado ninguna fuente. */
    val subtitulosSinRespuesta: Boolean = false,
    /** BalooTV: lo leído en vivo de las pistas de texto del vídeo, por `SubtitulosCastellano.claveInterna`. */
    val lecturasInternas: Map<String, com.nuvio.tv.balootv.reproductor.LecturaTexto> = emptyMap(),
    val addonSubtitlesError: String? = null,
    val installedSubtitleAddonOrder: List<String> = emptyList(),
    // Episodes/streams side panel (for series)
    val showEpisodesPanel: Boolean = false,
    val isLoadingEpisodes: Boolean = false,
    val episodesError: String? = null,
    val episodesAll: List<Video> = emptyList(),
    val episodesAvailableSeasons: List<Int> = emptyList(),
    val episodesSelectedSeason: Int? = null,
    val episodes: List<Video> = emptyList(),
    val currentSeason: Int? = null,
    val currentEpisode: Int? = null,
    val currentVideoId: String? = null,
    val currentEpisodeTitle: String? = null,
    val episodeOptionsOverlayStyle: EpisodeOptionsOverlayStyle = EpisodeOptionsOverlayStyle.BLUR,
    val episodeWatchProgressMap: Map<Pair<Int, Int>, WatchProgress> = emptyMap(),
    val watchedEpisodeKeys: Set<Pair<Int, Int>> = emptySet(),
    val showEpisodeStreams: Boolean = false,
    val isLoadingEpisodeStreams: Boolean = false,
    val episodeStreamsError: String? = null,
    val episodeAllStreams: List<Stream> = emptyList(),
    val episodeSelectedAddonFilter: String? = null, // null means "All"
    val episodeFilteredStreams: List<Stream> = emptyList(),
    val episodeAvailableAddons: List<String> = emptyList(),
    val episodeSourceChips: List<SourceChipItem> = emptyList(),
    val episodeStreamsForVideoId: String? = null,
    val episodeStreamsSeason: Int? = null,
    val episodeStreamsEpisode: Int? = null,
    val episodeStreamsTitle: String? = null,
    // Stream sources side panel (for switching streams during playback)
    val showSourcesPanel: Boolean = false,
    val isLoadingSourceStreams: Boolean = false,
    val sourceStreamsError: String? = null,
    val sourceAllStreams: List<Stream> = emptyList(),
    val sourceSelectedAddonFilter: String? = null, // null means "All"
    val sourceFilteredStreams: List<Stream> = emptyList(),
    val sourceAvailableAddons: List<String> = emptyList(),
    val sourceChips: List<SourceChipItem> = emptyList(),
    val showFileSizeBadges: Boolean = true,
    val showAddonLogo: Boolean = true,
    val streamBadgePlacement: StreamBadgePlacement = StreamBadgePlacement.BOTTOM,
    val error: String? = null,
    /** BalooTV: "Esa fuente falla. Probando la siguiente: …", arriba y unos segundos. */
    val avisoFuente: String? = null,
    /** BalooTV: anime sin subtítulos en castellano (tablero 23), antes de reproducir. */
    val avisoAnimeSinSubs: com.nuvio.tv.balootv.reproductor.AvisoAnimeSinSubs? = null,
    /** BalooTV: las fuentes del panel "Cambiar enlace" con las líneas del motor (la que suena, marcada). */
    val lineasFuente: List<com.nuvio.tv.balootv.fuentes.LineaFuente>? = null,
    /**
     * BalooTV: han contestado todas las fuentes y [lineasFuente] ya está calculada con ellas. Ordenar los enlaces tarda
     * segundos: hasta entonces, una lista vacía es «Buscando enlaces…» y no «No hay fuentes en castellano».
     */
    val fuentesListas: Boolean = false,
    /** BalooTV: lo mismo que [lineasFuente] y [fuentesListas], de los enlaces del episodio al que se pasa ([episodeAllStreams]). */
    val lineasEpisodio: List<com.nuvio.tv.balootv.fuentes.LineaFuente> = emptyList(),
    val episodioListo: Boolean = false,
    /** BalooTV: idioma original de la ficha y si es anime; el panel de audio enseña con ellos castellano y original. */
    val idiomaOriginal: String? = null,
    val esAnime: Boolean = false,
    /** BalooTV: la obra se rodó en español: cualquier audio español suyo es el original. */
    val originalEnEspanol: Boolean = false,
    val showSwitchToMpvErrorAction: Boolean = false,
    val pendingSeekPosition: Long? = null, // For resuming from saved progress
    // Parental guide overlay
    val parentalWarnings: List<ParentalWarning> = emptyList(),
    val showParentalGuide: Boolean = false,
    val parentalGuideHasShown: Boolean = false,
    /** BalooTV (C6): la escena en los créditos según TMDB (solo películas). */
    val escenaCreditosTmdb: com.nuvio.tv.balootv.ficha.EscenaCreditos? = null,
    /** BalooTV: el botón de saltar que toca ahora (intro, resumen o créditos), según IntroDB. */
    val saltoActivo: com.nuvio.tv.balootv.reproductor.Salto? = null,
    /** BalooTV: Atrás quitó el botón en este tramo; vuelve con los controles o al entrar en otro tramo. */
    val saltoDescartado: Boolean = false,
    /** BalooTV (C6): «Tiene escena poscréditos. Pulsa Atrás otra vez para salir». */
    val avisoPoscreditosAlSalir: String? = null,
    // Next episode card
    /** BalooTV: «Parar al acabar este episodio»: en los créditos se sale en vez de seguir con el siguiente. */
    val pararAlAcabar: Boolean = false,
    val nextEpisode: NextEpisodeInfo? = null,
    val isNextEpisodeMetadataResolved: Boolean = false,
    val postPlayMode: PostPlayMode? = null,
    val postPlayDismissedForCurrentEpisode: Boolean = false,
    val streamAutoPlayMode: StreamAutoPlayMode = StreamAutoPlayMode.MANUAL,
    val streamAutoPlayPreferBingeGroupForNextEpisode: Boolean = false,
    // Stream source badge
    val showStreamSourceIndicator: Boolean = false,
    val streamSourceIndicatorText: String = "",
    val showPlayerEngineSwitchInfo: Boolean = false,
    val playerEngineSwitchInfoText: String = "",
    // Frame rate matching
    val detectedFrameRateRaw: Float = 0f,
    val detectedFrameRateSource: FrameRateSource? = null,
    val detectedFrameRate: Float = 0f,
    val afrProbeRunning: Boolean = false,
    val internalPlayerEngine: InternalPlayerEngine = InternalPlayerEngine.EXOPLAYER,
    val frameRateMatchingMode: FrameRateMatchingMode = FrameRateMatchingMode.OFF,
    val useLibass: Boolean = false,
    val libassRenderType: LibassRenderType = LibassRenderType.OVERLAY_OPEN_GL,
    val displayModeInfo: DisplayModeInfo? = null,
    val showDisplayModeInfo: Boolean = false,
    // Imagen: Ajustar, Rellenar o Estirar (BalooTV)
    val aspectMode: AspectMode = AspectMode.ORIGINAL,
    val tunnelingEnabled: Boolean = false,
    // Stream info overlay
    val showStreamInfoOverlay: Boolean = false,
    val streamInfoData: StreamInfoData? = null,
    val isLive: Boolean = false
)

/** BalooTV: hay un panel delante del vídeo; el foco es suyo y no se pasa de episodio. */
internal val PlayerUiState.hayPanelAbierto: Boolean
    get() = showSubtitleOverlay || showAudioOverlay || showMoreDialog || showSourcesPanel || showEpisodesPanel || showStreamInfoOverlay

internal fun PlayerUiState.clearFrameRateDetection(): PlayerUiState = copy(
    detectedFrameRateRaw = 0f,
    detectedFrameRate = 0f,
    detectedFrameRateSource = null
)

data class PlaybackTimelineState(
    val currentPosition: Long = 0L,
    val duration: Long = 0L,
    /** Position (ms) up to which the player has buffered ahead of the playhead. */
    val bufferedPosition: Long = 0L,
    /** True for live windows (Live TV / live HLS), not VOD HLS. */
    val isLive: Boolean = false,
    /** Wall-clock time spent playing the current live stream. */
    val watchedDurationMs: Long = 0L
)

data class TrackInfo(
    val index: Int,
    val name: String,
    val language: String?,
    val trackId: String? = null,
    val codec: String? = null,
    val channelCount: Int? = null,
    val isForced: Boolean = false,
    val isSelected: Boolean = false,
    val sampleRate: Int? = null,
    /** La que el vídeo marca para ponerse sola (BalooTV: forzados sin nombre ni marca, ver SubtitulosCastellano). */
    val isDefault: Boolean = false,
    /** BalooTV: el vídeo no le pone nombre, y [name] es solo un relleno (su idioma o «Pista 2»). */
    val sinNombre: Boolean = false,
    /** BalooTV: el fichero la marca como comentarios o audiodescripción. Solo cuenta en versión original. */
    val esComentario: Boolean = false
)

data class NextEpisodeInfo(
    val videoId: String,
    val season: Int,
    val episode: Int,
    val title: String,
    val thumbnail: String?,
    val overview: String?,
    val released: String?,
    val hasAired: Boolean,
    val available: Boolean? = null,
    val unairedMessage: String?,
    val isOtherType: Boolean = false
) {
    /** Ya se ha estrenado, o no se sabe la fecha pero consta que está. */
    val sePuedeVer: Boolean get() = hasAired && !(released.isNullOrBlank() && available == false)
}

data class SubtitleSyncCue(
    val startTimeMs: Long,
    val endTimeMs: Long,
    val text: String
)

sealed class PlayerEvent {
    data object OnPlayPause : PlayerEvent()
    data class OnSeekBy(val deltaMs: Long) : PlayerEvent()
    data class OnPreviewSeekBy(val deltaMs: Long) : PlayerEvent()
    data object OnCommitPreviewSeek : PlayerEvent()
    data class OnSelectAudioTrack(val index: Int) : PlayerEvent()
    data class OnSelectSubtitleTrack(val index: Int) : PlayerEvent()
    data object OnDisableSubtitles : PlayerEvent()
    data class OnSelectAddonSubtitle(val subtitle: Subtitle) : PlayerEvent()
    data object OnToggleControls : PlayerEvent()
    data object OnPararAlAcabar : PlayerEvent()
    data object OnShowAudioOverlay : PlayerEvent()
    /** BalooTV: el panel pequeño de la imagen (Ajustar, Rellenar, Estirar). */
    data object OnShowImagenOverlay : PlayerEvent()
    data object OnShowSubtitleOverlay : PlayerEvent()
    data class OnSetSubtitleDelay(val delayMs: Int) : PlayerEvent()
    data object OnShowMoreDialog : PlayerEvent()
    data object OnDismissMoreDialog : PlayerEvent()
    data object OnShowEpisodesPanel : PlayerEvent()
    data object OnDismissEpisodesPanel : PlayerEvent()
    data object OnBackFromEpisodeStreams : PlayerEvent()
    data class OnEpisodeSeasonSelected(val season: Int) : PlayerEvent()
    data class OnEpisodeSelected(val video: Video) : PlayerEvent()
    data object OnReloadEpisodeStreams : PlayerEvent()
    data class OnEpisodeAddonFilterSelected(val addonName: String?) : PlayerEvent()
    data class OnEpisodeStreamSelected(val stream: Stream) : PlayerEvent()
    data object OnShowSourcesPanel : PlayerEvent()
    data object OnDismissSourcesPanel : PlayerEvent()
    data class OnSourceStreamSelected(val stream: Stream) : PlayerEvent()
    data object OnDismissTransientOverlay : PlayerEvent()
    data object OnRetry : PlayerEvent()
    data object OnParentalGuideHide : PlayerEvent()
    data object OnHideDisplayModeInfo : PlayerEvent()
    data object OnDismissPauseOverlay : PlayerEvent()
    data object OnSaltar : PlayerEvent()
    data object OnDescartarSalto : PlayerEvent()
    data object OnPlayNextEpisode : PlayerEvent()
    data object OnCancelarSiguiente : PlayerEvent()
    data object OnStillWatchingContinue : PlayerEvent()
    data object OnDismissStillWatchingPrompt : PlayerEvent()

    /** «Imagen» en el panel del reproductor: se recuerda para lo siguiente que se vea. */
    data class OnSetAspectMode(val mode: AspectMode) : PlayerEvent()
    data object OnSwitchToMpvPlayer : PlayerEvent()
    data object OnShowStreamInfo : PlayerEvent()
    data object OnDismissStreamInfo : PlayerEvent()
    data object OnTogglePlayerStatsHud : PlayerEvent()
}

data class ParentalWarning(
    val label: String,
    val severity: String
)

data class DisplayModeInfo(
    val width: Int,
    val height: Int,
    val refreshRate: Float,
    val statusMessage: String? = null
)

enum class FrameRateSource {
    TRACK,
    PROBE
}

val PLAYBACK_SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

data class StreamInfoData(
    // Stream source
    val addonName: String? = null,
    val addonLogo: String? = null,
    val streamName: String? = null,
    val streamDescription: String? = null,
    // File info
    val filename: String? = null,
    val fileSize: Long? = null,
    // Video
    val videoCodec: String? = null,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    val videoFrameRate: Float? = null,
    val videoBitrate: Int? = null,
    val fileBitrate: Int? = null,
    // Audio
    val audioCodec: String? = null,
    val audioChannels: String? = null,
    val audioSampleRate: Int? = null,
    val audioLanguage: String? = null,
    // Subtitle
    val subtitleName: String? = null,
    val subtitleCodec: String? = null,
    val subtitleLanguage: String? = null,
    val subtitleSource: String? = null,
    val playerEngine: String? = null
)
