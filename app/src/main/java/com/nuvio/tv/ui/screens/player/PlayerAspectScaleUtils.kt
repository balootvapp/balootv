package com.nuvio.tv.ui.screens.player

import android.graphics.Rect
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import androidx.media3.ui.PlayerView
import com.nuvio.tv.balootv.textos.Frases

/**
 * Cómo llena la imagen la pantalla (BalooTV): los tres modos del panel del reproductor, con los mismos nombres que
 * el móvil y Windows. El nombre del enum es lo que se guarda (`aspect_mode`): no se cambia. Un modo viejo guardado
 * (los cuatro que se retiraron) se lee como Ajustar.
 */
enum class AspectMode {
    /** Entera, con bandas si no es de la forma de la pantalla. */
    ORIGINAL,
    /** Llena la pantalla sin deformar: recorta lo que sobra. */
    FULL_SCREEN,
    /** Llena la pantalla deformando la imagen. */
    STRETCH;

    val nombre: String
        get() = when (this) {
            ORIGINAL -> Frases.reproductor.imagenAjustar
            FULL_SCREEN -> Frases.reproductor.imagenRellenar
            STRETCH -> Frases.reproductor.imagenEstirar
        }
}

/** Con túnel la escala de la vista no cuenta (el modo va en el tamaño de la superficie): se queda en Ajustar. */
internal fun aspectModeAppliedToExoSurface(
    tunnelingEnabled: Boolean,
    aspectMode: AspectMode
): AspectMode {
    return if (tunnelingEnabled) AspectMode.ORIGINAL else aspectMode
}

internal data class AspectScale(val scaleX: Float, val scaleY: Float)

internal fun readViewAspectRatio(width: Int, height: Int): Float {
    return if (width > 0 && height > 0) {
        width.toFloat() / height.toFloat()
    } else {
        0f
    }
}

internal fun readExoVideoAspectRatio(playerView: PlayerView): Float? {
    val videoSize = playerView.player?.videoSize
    return if ((videoSize?.height ?: 0) > 0) {
        ((videoSize?.width ?: 0).toFloat() * (videoSize?.pixelWidthHeightRatio ?: 1f)) /
            videoSize!!.height.toFloat()
    } else {
        null
    }
}

/**
 * La escala que se aplica a la vista del vídeo, ya ajustada a la pantalla (con bandas), para cada modo. Rellenar
 * escala igual en los dos ejes hasta que no quedan bandas (lo que sobra se sale de la pantalla); Estirar escala solo
 * el eje que tiene bandas.
 */
internal fun resolveAspectScale(mode: AspectMode, viewAspect: Float, videoAspect: Float?): AspectScale {
    if (viewAspect <= 0f) {
        return AspectScale(scaleX = 1.0f, scaleY = 1.0f)
    }
    val video = videoAspect?.takeIf { it > 0f } ?: return AspectScale(scaleX = 1.0f, scaleY = 1.0f)
    return when (mode) {
        AspectMode.ORIGINAL -> AspectScale(scaleX = 1.0f, scaleY = 1.0f)
        AspectMode.FULL_SCREEN -> {
            val uniforme = if (video > viewAspect) video / viewAspect else viewAspect / video
            AspectScale(scaleX = uniforme, scaleY = uniforme)
        }
        AspectMode.STRETCH ->
            if (video > viewAspect) AspectScale(scaleX = 1.0f, scaleY = video / viewAspect)
            else AspectScale(scaleX = viewAspect / video, scaleY = 1.0f)
    }
}

internal fun applyExoAspectMode(playerView: PlayerView, mode: AspectMode) {
    val contentFrame = playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)
    val surfaceView = resolveVideoSurfaceView(playerView)
    val targetView = contentFrame ?: surfaceView ?: playerView
    val viewAspect = readViewAspectRatio(playerView.width, playerView.height)
    val videoAspect = readExoVideoAspectRatio(playerView)

    resetAspectTransform(playerView)
    contentFrame?.let(::resetAspectTransform)
    surfaceView?.let(::resetAspectTransform)

    applyAspectScale(targetView, mode, viewAspect, videoAspect)
    centerTargetInPlayer(playerView, targetView)
}

internal fun addExoAspectLayoutChangeListener(
    playerView: PlayerView,
    listener: View.OnLayoutChangeListener
): () -> Unit {
    val targets = linkedSetOf<View>()
    targets.add(playerView)
    playerView.findViewById<View>(androidx.media3.ui.R.id.exo_content_frame)?.let(targets::add)
    resolveVideoSurfaceView(playerView)?.let(targets::add)
    targets.forEach { it.addOnLayoutChangeListener(listener) }
    return {
        targets.forEach { it.removeOnLayoutChangeListener(listener) }
    }
}

private fun applyAspectScale(targetView: View, mode: AspectMode, viewAspect: Float, videoAspect: Float?) {
    val scale = resolveAspectScale(
        mode = mode,
        viewAspect = viewAspect,
        videoAspect = videoAspect
    )
    targetView.scaleX = scale.scaleX
    targetView.scaleY = scale.scaleY
}

private fun resetAspectTransform(view: View) {
    view.scaleX = 1.0f
    view.scaleY = 1.0f
    view.translationX = 0.0f
    view.translationY = 0.0f
    if (view.width > 0) {
        view.pivotX = view.width / 2.0f
    }
    if (view.height > 0) {
        view.pivotY = view.height / 2.0f
    }
}

private fun centerTargetInPlayer(playerView: PlayerView, targetView: View) {
    if (
        targetView === playerView ||
        playerView.width <= 0 ||
        playerView.height <= 0 ||
        targetView.width <= 0 ||
        targetView.height <= 0
    ) {
        return
    }

    val targetRect = Rect(0, 0, targetView.width, targetView.height)
    playerView.offsetDescendantRectToMyCoords(targetView, targetRect)
    val playerCenterX = playerView.width / 2.0f
    val playerCenterY = playerView.height / 2.0f
    val targetCenterX = targetRect.left + targetRect.width() / 2.0f
    val targetCenterY = targetRect.top + targetRect.height() / 2.0f
    targetView.translationX = playerCenterX - targetCenterX
    targetView.translationY = playerCenterY - targetCenterY
}

private fun resolveVideoSurfaceView(playerView: PlayerView): View? {
    return findVideoSurfaceView(playerView)
}

private fun findVideoSurfaceView(view: View): View? {
    return when (view) {
        is SurfaceView, is TextureView -> view
        is ViewGroup -> {
            for (index in 0 until view.childCount) {
                val child = findVideoSurfaceView(view.getChildAt(index))
                if (child != null) {
                    return child
                }
            }
            null
        }

        else -> null
    }
}
