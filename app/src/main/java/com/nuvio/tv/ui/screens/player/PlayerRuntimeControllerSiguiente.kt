package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import androidx.media3.common.Player
import com.nuvio.tv.balootv.reproductor.CuentaSiguiente
import com.nuvio.tv.balootv.reproductor.SaltosYFinal
import com.nuvio.tv.balootv.reproductor.SiguienteSolo
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update

// BalooTV: el siguiente episodio pasa solo. La regla y la cuenta, en balootv/reproductor/SiguienteSolo.

private const val PASO_CUENTA_MS = 250L

/** Si no se sabe dónde sale la pastilla (una escena que llega al final), sale al terminar; por delante de esto ya no pinta nada. */
private const val FINAL_MS = 5_000L

internal fun PlayerRuntimeController.inicioPastillaSiguienteMs(duracionMs: Long): Long =
    SaltosYFinal.inicioSiguienteMs(duracionMs, saltos) ?: (duracionMs - FINAL_MS)

/** El vídeo ha llegado al final. ExoPlayer se mira a él, porque al buscar el siguiente se borra `playbackEnded`. */
internal fun PlayerRuntimeController.videoTerminado(): Boolean =
    _uiState.value.playbackEnded || (!isUsingMpvEngine() && _exoPlayer?.playbackState == Player.STATE_ENDED)

/** La pastilla, sin cuenta todavía. */
internal fun PlayerRuntimeController.sacarPastillaSiguiente(siguiente: NextEpisodeInfo) {
    cuentaSiguiente = CuentaSiguiente()
    siguienteYa = false
    _uiState.update { it.copy(postPlayMode = PostPlayMode.AutoPlay(nextEpisode = siguiente)) }
}

/**
 * Hay algo delante y el cambio de episodio tiene que esperar: un panel, los controles, la pausa, la derecha o la izquierda mantenidas (el
 * vídeo no salta hasta soltar) o la app en segundo plano. Al terminar el vídeo los controles no se van solos, así que ahí no cuentan.
 */
private fun PlayerRuntimeController.cuentaQuieta(terminado: Boolean): Boolean {
    val s = _uiState.value
    return isInBackground || s.hayPanelAbierto || s.pendingPreviewSeekPosition != null ||
        (!terminado && (s.showControls || (userPausedManually && !isPlaybackCurrentlyPlaying())))
}

/** Lleva la cuenta de la pastilla hasta que se llena y no hay nada delante, o hasta que se pide con OK. */
internal suspend fun PlayerRuntimeController.esperarCuentaSiguiente() {
    val cuenta = cuentaSiguiente ?: return
    while (!siguienteYa) {
        val terminado = videoTerminado()
        val quieta = cuentaQuieta(terminado)
        cuenta.paso(
            ahoraMs = SystemClock.elapsedRealtime(),
            posMs = currentPlaybackPositionMs() ?: 0L,
            viendose = isPlaybackCurrentlyPlaying() && !(isUsingMpvEngine() && _uiState.value.isBuffering),
            terminado = terminado,
            quieta = quieta,
        )
        ponerSegundosSiguiente(cuenta.restanteS)
        if (cuenta.llena && !quieta) return
        delay(PASO_CUENTA_MS)
    }
    ponerSegundosSiguiente(null)
}

private fun PlayerRuntimeController.ponerSegundosSiguiente(segundos: Int?) = _uiState.update { s ->
    val modo = s.postPlayMode as? PostPlayMode.AutoPlay ?: return@update s
    s.copy(postPlayMode = modo.copy(countdownSec = segundos))
}

/** Atrás con la cuenta o la búsqueda en marcha: ya no pasa solo. En los créditos la pastilla se queda para pulsarla. */
internal fun PlayerRuntimeController.cancelarSiguiente() {
    nextEpisodeAutoPlayJob?.cancel()
    nextEpisodeAutoPlayJob = null
    siguienteYa = false
    // Quien cancela está ahí.
    consecutiveAutoPlayCount = 0
    val siguiente = _uiState.value.nextEpisode
    val duracion = maxOf(currentPlaybackDurationMs(), lastKnownDuration)
    val enLosCreditos = videoTerminado() || (currentPlaybackPositionMs() ?: 0L) >= inicioPastillaSiguienteMs(duracion)
    siguienteCancelado = enLosCreditos
    if (enLosCreditos && siguiente != null) {
        sacarPastillaSiguiente(siguiente)
    } else {
        cuentaSiguiente = null
        _uiState.update { it.copy(postPlayMode = null) }
    }
}

/** El vídeo ha terminado sin un cambio de episodio en marcha. */
internal fun PlayerRuntimeController.siguienteAlTerminar() {
    val siguiente = _uiState.value.nextEpisode?.takeIf { it.sePuedeVer && nextEpisodeVideo != null }
    val queHacer = SiguienteSolo.alTerminar(
        haySiguiente = siguiente != null,
        encendido = streamAutoPlayNextEpisodeEnabledSetting,
        cancelado = siguienteCancelado,
        preguntar = tocaPreguntarSiSigue(),
    )
    when (queHacer) {
        SiguienteSolo.AlTerminar.SALIR -> resetPostPlayOverlayState(clearEpisode = false)
        SiguienteSolo.AlTerminar.PREGUNTAR -> enterStillWatchingPromptMode()
        SiguienteSolo.AlTerminar.ESPERAR -> sacarPastillaSiguiente(siguiente ?: return)
        SiguienteSolo.AlTerminar.PASAR -> {
            sacarPastillaSiguiente(siguiente ?: return)
            playNextEpisode()
        }
    }
}
