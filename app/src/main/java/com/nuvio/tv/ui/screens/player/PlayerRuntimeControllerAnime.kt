package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.reproductor.AvisoAnime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// BalooTV (spec F4 §5): el anime se ve en japonés con subtítulos en castellano. Si no los hay, se avisa antes de
// reproducir (tablero 23): el anime arranca en pausa hasta saber qué subtítulos hay, como mucho 10 s.

private const val ESPERA_SUBTITULOS_MS = 10_000L
private const val ESPERA_LECTURA_MS = 10_000L

/** Al crear el reproductor de un anime: en pausa hasta comprobar los subtítulos (una vez por episodio). */
internal fun PlayerRuntimeController.retenerAnimeSiHaceFalta() {
    val clave = currentVideoId ?: contentId
    if (!esAnime || animeComprobadoPara == clave) return
    animeComprobadoPara = clave
    comprobandoSubsAnime = true
    userPausedManually = true
    shouldEnforceAutoplayOnFirstReady = false
    comprobacionAnimeJob?.cancel()
    comprobacionAnimeJob = scope.launch {
        delay(ESPERA_SUBTITULOS_MS)
        // Los de fuera solo cuentan como castellano leídos; si aún se leen, se espera un poco más a que acaben.
        withTimeoutOrNull(ESPERA_LECTURA_MS) { _uiState.first { !it.isLoadingAddonSubtitles && !it.leyendoSubtitulos } }
        decidirSubtitulosAnime(forzar = true)
    }
}

/** Se llama cada vez que cambian las pistas o llegan los subtítulos externos. */
internal fun PlayerRuntimeController.decidirSubtitulosAnime(forzar: Boolean) {
    if (!comprobandoSubsAnime) return
    val state = _uiState.value
    // Con de fuera aún por leer, solo se decide si ya hay castellano (si no, al acabar de leer o por tiempo).
    // Uno que no se pudo bajar sigue «por leer»: al acabar la lectura se decide igual (ver `alAcabarDeLeer`).
    val porLeer = com.nuvio.tv.balootv.reproductor.OrdenSubtitulos
        .porLeer(state.addonSubtitles, state.lecturasSubtitulos, currentFilename, state.installedSubtitleAddonOrder).isNotEmpty()
    val listo = hasScannedTextTracksOnce && !state.isLoadingAddonSubtitles &&
        (!porLeer || opcionesSubtitulos(state).hayCastellano)
    if (!listo && !forzar) return
    comprobandoSubsAnime = false
    comprobacionAnimeJob?.cancel()
    // Con «Audio del anime» en Castellano, al empezar suena la pista castellana si el vídeo la trae.
    val pistaCastellana = com.nuvio.tv.balootv.reproductor.PistaAnime.inicial(
        state.audioTracks, com.nuvio.tv.balootv.fuentes.PreferenciasAparato.actual.audioAnime,
        // La descripción lleva las banderas del audio: sin ella no se ve un latino marcado solo con 🇲🇽.
        listOfNotNull(currentFilename, streamName, currentStreamDescription).joinToString(" / "), state.selectedAudioTrackIndex,
    )
    if (pistaCastellana != null) {
        selectAudioTrack(pistaCastellana)
        _uiState.update { it.copy(selectedAudioTrackIndex = pistaCastellana) }
    }
    // Un doblaje al castellano elegido en «Cambiar enlace» no necesita subtítulos: nada de aviso.
    val audio = selectedAudioTrackForSubtitleMatching(_uiState.value)
    val audioCastellano = audio != null && com.nuvio.tv.balootv.reproductor.IdiomaPista.grupo(audio.language) == "es" &&
        com.nuvio.tv.balootv.fuentes.AudioCastellano.esCastellano(audio.language, audio.name, currentFilename)
    if (audioCastellano || opcionesSubtitulos(state).hayCastellano) {
        reanudarAnime()
        return
    }
    val esEpisodio = state.currentSeason != null && state.currentEpisode != null
    val cabecera = if (esEpisodio) {
        "${state.contentName ?: state.title} · T${state.currentSeason} · E${state.currentEpisode}"
    } else {
        state.title
    }
    // Sin la opción de subtítulos latinos: lo latino no se ofrece.
    _uiState.update { it.copy(avisoAnimeSinSubs = AvisoAnime.de(cabecera, esEpisodio), showControls = false) }
}

internal fun PlayerRuntimeController.animeSinSubtitulos() {
    disableSubtitles()
    autoSubtitleSelected = true
    _uiState.update { it.copy(avisoAnimeSinSubs = null, selectedSubtitleTrackIndex = -1, selectedAddonSubtitle = null) }
    reanudarAnime()
}

private fun PlayerRuntimeController.reanudarAnime() {
    // Con un error en pantalla no hay nada que reanudar; «Reintentar» lo pone en marcha.
    if (_uiState.value.error != null) return
    userPausedManually = false
    if (isUsingMpvEngine()) setPlaybackPaused(false) else _exoPlayer?.play()
}
