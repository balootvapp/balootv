package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

// BalooTV: con el error en pantalla no suena nada detrás, sea cual sea el motivo y el sitio que lo ponga.

/**
 * Avisa cada vez que hay que callar el vídeo: al salir un error y, con él en pantalla, si algo vuelve a ponerlo en marcha
 * (un botón de reproducir del mando, un enlace que arranca tarde). El valor dice si estaba sonando.
 */
internal fun Flow<PlayerUiState>.callarConError(): Flow<Boolean> =
    map { (it.error != null) to it.isPlaying }
        .distinctUntilChanged()
        .filter { (hayError, _) -> hayError }
        .map { (_, sonando) -> sonando }

internal fun PlayerRuntimeController.vigilarSonidoConError() {
    scope.launch { _uiState.callarConError().collect(::callarPorError) }
}

/**
 * En pausa y no suelto: «Reintentar» sigue donde iba. No vale [pauseForLifecycle], que da la app por apartada y deja sin
 * atender los fallos del enlace que se abra después.
 */
private fun PlayerRuntimeController.callarPorError(sonando: Boolean) {
    // Al abrir otro enlace o reintentar vuelve a false (`resetLoadingOverlayForNewStream`).
    userPausedManually = true
    shouldEnforceAutoplayOnFirstReady = false
    runCatching { setPlaybackPaused(true) }
    if (sonando && isUsingMpvEngine()) {
        stopProgressUpdates()
        stopWatchProgressSaving()
        emitPauseScrobbleForCurrentProgress()
    }
}
