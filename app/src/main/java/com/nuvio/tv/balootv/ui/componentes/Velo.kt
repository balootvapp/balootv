package com.nuvio.tv.balootv.ui.componentes

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush

/**
 * Velo negro que funde una imagen de fondo por la izquierda ([horizontal]) y por abajo ([vertical]). Se pinta con
 * [velo].
 */
class VeloDoble(val horizontal: Array<Pair<Float, Color>>, val vertical: Array<Pair<Float, Color>>) {

    /**
     * Los dos degradados en UNA sola pasada de GPU. Con dos `Box` con degradado, cada píxel del fondo se pinta dos veces
     * más; la GPU de la tele va justa de relleno a 1080p y el Inicio perdía fotogramas por eso (traza del 23-oct: ~16 ms
     * de GPU por fotograma). `ComposeShader` en SRC_OVER da exactamente el mismo resultado que apilar los dos degradados.
     */
    internal val unaPasada: ShaderBrush = object : ShaderBrush() {
        override fun createShader(size: Size): Shader {
            val h = LinearGradientShader(
                from = Offset.Zero, to = Offset(size.width, 0f),
                colors = horizontal.map { it.second }, colorStops = horizontal.map { it.first },
            )
            val v = LinearGradientShader(
                from = Offset.Zero, to = Offset(0f, size.height),
                colors = vertical.map { it.second }, colorStops = vertical.map { it.first },
            )
            return android.graphics.ComposeShader(v, h, android.graphics.PorterDuff.Mode.SRC_OVER)
        }
    }

    internal val pincelVertical: Brush = Brush.verticalGradient(*vertical)
    internal val pincelHorizontal: Brush = Brush.horizontalGradient(*horizontal)
}

fun veloDoble(horizontal: Array<Pair<Float, Color>>, vertical: Array<Pair<Float, Color>>): VeloDoble = VeloDoble(horizontal, vertical)

/**
 * Antes de Android 9 la aceleración por hardware no sabe pintar un `ComposeShader` de dos degradados: sale casi blanco
 * (Fire TV Stick 4K con Fire OS 6, Android 7.1; reproducido en el emulador de API 25). Ahí se apilan los dos degradados,
 * que es lo mismo a la vista, y en los modernos sigue la pasada única.
 */
internal fun veloEnUnaPasada(sdk: Int = Build.VERSION.SDK_INT): Boolean = sdk >= Build.VERSION_CODES.P

fun Modifier.velo(v: VeloDoble): Modifier =
    if (veloEnUnaPasada()) background(v.unaPasada) else drawBehind {
        drawRect(v.pincelVertical)
        drawRect(v.pincelHorizontal)
    }
