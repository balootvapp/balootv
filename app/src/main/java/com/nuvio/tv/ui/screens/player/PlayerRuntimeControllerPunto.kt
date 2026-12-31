package com.nuvio.tv.ui.screens.player

import androidx.media3.exoplayer.SeekParameters
import kotlinx.coroutines.flow.update

// BalooTV: por dónde va el vídeo mientras el reproductor se cierra y se vuelve a abrir (sonido que falla, imagen parada, otro motor, otro
// enlace). En ese rato no hay reproductor, o el nuevo aún dice 0, y todo lo que preguntaba «¿por dónde va?» recibía ese cero: los saltos del
// mando empezaban en 0:10 y el punto bueno los pisaba al acabar de abrir.

/**
 * El punto al que va el vídeo y en el que el reproductor aún no está; null si ya está en él o no se sabe. Manda lo último que se pidió, después
 * lo guardado y, hasta la primera imagen, donde se abrió. Lo guardado solo como porcentaje no es un punto hasta saber la duración.
 */
internal fun PlayerRuntimeController.puntoPendienteMs(): Long? {
    _uiState.value.pendingSeekPosition?.let { return it.coerceAtLeast(0L) }
    pendingResumeProgress?.resolveResumePosition(duracionConocidaMs())?.takeIf { it > 0L }?.let { return it }
    if (hasRenderedFirstFrame || puntoDeArranqueMs <= 0L) return null
    val enExo = if (isUsingMpvEngine() || exoDelVideoAnterior) null else _exoPlayer?.currentPosition?.takeIf { it > 0L }
    return enExo ?: puntoDeArranqueMs
}

/** Mientras se prepara otro episodio, el reproductor sigue siendo el del anterior: ni su posición ni su duración valen para el nuevo. */
internal fun PlayerRuntimeController.esDelVideoAnterior(): Boolean =
    if (isUsingMpvEngine()) !hasRenderedFirstFrame && mpvView?.isPositionFromRequestedMedia() == false else exoDelVideoAnterior

/** La duración del enlace, aunque el reproductor nuevo aún no la haya leído. 0 si no se sabe. */
internal fun PlayerRuntimeController.duracionConocidaMs(): Long {
    // Hasta la primera imagen, mpv puede dar la del vídeo anterior.
    val delReproductor = if (isUsingMpvEngine() && !hasRenderedFirstFrame) 0L else currentPlaybackDurationMs()
    return delReproductor.takeIf { it > 0L && !esDelVideoAnterior() }
        ?: lastKnownDuration.takeIf { it > 0L && !esDelVideoAnterior() }
        ?: duracionAntesDeRecrear?.takeIf { it.first == currentStreamUrl }?.second
        ?: pendingResumeProgress?.duration?.takeIf { it > 0L }
        ?: 0L
}

/** Que no se olvide la duración al soltar el reproductor o lo guardado, que es de donde sale. La de un vídeo de aviso no es la de la película. */
internal fun PlayerRuntimeController.apuntarDuracion(duracionMs: Long = duracionConocidaMs()) {
    if (duracionMs > 0L && !isShortPlaceholderDuration(duracionMs)) duracionAntesDeRecrear = currentStreamUrl to duracionMs
}

/** De dónde parte un salto del mando. Null si se retoma por un porcentaje y aún no se sabe la duración: se deja pasar la pulsación. */
internal fun PlayerRuntimeController.baseDelSaltoMs(): Long? {
    puntoPendienteMs()?.let { return it }
    if (pendingResumeProgress != null) return null
    if (esDelVideoAnterior()) return 0L
    return currentPlaybackPositionMs()?.coerceAtLeast(0L) ?: 0L
}

internal fun PlayerRuntimeController.destinoDelSaltoMs(baseMs: Long, deltaMs: Long): Long =
    (baseMs + deltaMs).coerceAtLeast(0L).coerceAtMost(duracionConocidaMs().takeIf { it > 0L } ?: Long.MAX_VALUE)

/** Lleva el vídeo a [destinoMs]. Si se está abriendo, queda apuntado y se empieza ahí. */
internal fun PlayerRuntimeController.saltarA(destinoMs: Long, parametros: SeekParameters) {
    apuntarDuracion()
    pendingResumeProgress = null
    if (!hasRenderedFirstFrame) puntoDeArranqueMs = destinoMs
    val abriendo = if (isUsingMpvEngine()) {
        mpvView == null || !hasRenderedFirstFrame || errorRetryJob?.isActive == true
    } else {
        _exoPlayer == null || exoDelVideoAnterior
    }
    saltoPedidoAlAbrir = abriendo
    _uiState.update { it.copy(pendingSeekPosition = if (abriendo) destinoMs else null) }
    if (!abriendo) seekPlaybackTo(destinoMs, parametros)
}

/** Apunta dónde tiene que empezar el reproductor que se va a abrir. Un cero de uno que aún no había cargado no pisa el punto que ya había. */
internal fun PlayerRuntimeController.apuntarPuntoParaRecrear(posicionMs: Long? = currentPlaybackPositionMs()) {
    apuntarDuracion()
    val punto = puntoPendienteMs() ?: posicionMs?.takeIf { it > 0L } ?: return
    pendingResumeProgress = null
    _uiState.update { it.copy(pendingSeekPosition = punto) }
}

/**
 * Cierra el reproductor y lo vuelve a abrir con el mismo enlace, por donde iba y con el audio y los subtítulos que había. Todo el que lo recrea
 * pasa por aquí. [desdeElPrincipio] solo para un enlace que no deja empezar por el medio.
 */
internal fun PlayerRuntimeController.recrearReproductor(
    enPausa: Boolean = false,
    guardarAntes: Boolean = false,
    posicionMs: Long? = currentPlaybackPositionMs(),
    desdeElPrincipio: Boolean = false,
) {
    apuntarDuracion()
    if (desdeElPrincipio) olvidarPuntoPendiente() else apuntarPuntoParaRecrear(posicionMs)
    // Lo que se acaba de saltar esperaba un momento para guardarse, y al cerrar el reproductor se cancela.
    if (!guardarAntes && hasRenderedFirstFrame) saveWatchProgress()
    // Antes de la primera imagen no hay nada elegido que recordar, o sigue apuntado lo de la vez anterior.
    if (hasRenderedFirstFrame) rememberCurrentTrackPreferenceForEngineSwitch()
    // Con Derecha pulsada, lo que se lleva avanzado sin soltar.
    val sinSoltar = pendingPreviewSeekPosition.takeUnless { desdeElPrincipio }
    releasePlayer(flushPlaybackState = guardarAntes)
    hasRenderedFirstFrame = false
    pendingPreviewSeekPosition = sinSoltar
    (sinSoltar ?: puntoPendienteMs())?.let { updatePlaybackTimeline(currentPosition = it) }
    initializePlayer(currentStreamUrl, currentHeaders, startPaused = enPausa)
}

/** Dónde se abre el vídeo en el reproductor nuevo (0, desde el principio). El punto deja de estar pendiente, porque ya se abre en él. */
internal fun PlayerRuntimeController.puntoParaAbrir(): Long {
    val punto = resolvePendingInitialResumePosition().takeIf { it > 0L } ?: _uiState.value.pendingSeekPosition?.coerceAtLeast(0L) ?: 0L
    puntoDeArranqueMs = punto
    if (punto > 0L) {
        apuntarDuracion()
        saltoPedidoAlAbrir = false
        clearPendingInitialResumePosition()
        updatePlaybackTimeline(currentPosition = pendingPreviewSeekPosition ?: punto)
    }
    return punto
}

/** Lo que se deja antes del final si el punto cae más allá: abierto justo en el final no hay imagen, y se quedaría cargando. */
private const val MARGEN_DEL_FINAL_MS = 5_000L

/**
 * Al leer la duración de verdad: si el vídeo se abrió más allá de su final (se saltó sin saber cuánto duraba), dónde tiene que ir. Null si está
 * bien. Un vídeo de aviso corto no cuenta, que el punto es el de la película.
 */
internal fun PlayerRuntimeController.puntoSiSePasoDelFinal(duracionMs: Long): Long? {
    if (hasRenderedFirstFrame || duracionMs <= 0L || isShortPlaceholderDuration(duracionMs)) return null
    val tope = duracionMs - MARGEN_DEL_FINAL_MS
    if (puntoDeArranqueMs <= tope) return null
    puntoDeArranqueMs = tope
    return tope
}

internal fun PlayerRuntimeController.olvidarPuntoPendiente() {
    pendingResumeProgress = null
    puntoDeArranqueMs = 0L
    saltoPedidoAlAbrir = false
    _uiState.update { it.copy(pendingSeekPosition = null) }
}

/** Se sabe que no va por el principio, pero no por qué parte: a Trakt y SIMKL no se les manda un 0 %. */
internal fun PlayerRuntimeController.progresoDesconocido(): Boolean {
    if (duracionConocidaMs() > 0L) return false
    return pendingResumeProgress != null || (puntoPendienteMs() ?: 0L) > 0L
}
