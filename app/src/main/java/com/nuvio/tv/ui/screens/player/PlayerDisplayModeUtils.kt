package com.nuvio.tv.ui.screens.player

import androidx.media3.ui.AspectRatioFrameLayout

internal object PlayerDisplayModeUtils {
    /**
     * El tamaño de la superficie de ExoPlayer. Con túnel la escala de la vista no cuenta, así que el modo se hace aquí:
     * Ajustar entera, Rellenar recortando (ZOOM) y Estirar deformando (FILL). Sin túnel, siempre entera: el modo lo
     * pone la escala de la vista ([resolveAspectScale]).
     */
    fun exoSurfaceResizeMode(tunnelingEnabled: Boolean, aspectMode: AspectMode): Int {
        if (!tunnelingEnabled) return AspectRatioFrameLayout.RESIZE_MODE_FIT
        return when (aspectMode) {
            AspectMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
            AspectMode.FULL_SCREEN -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            AspectMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        }
    }
}
