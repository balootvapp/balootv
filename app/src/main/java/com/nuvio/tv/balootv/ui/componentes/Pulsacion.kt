package com.nuvio.tv.balootv.ui.componentes

import android.view.KeyEvent as KeyEventAndroid
import android.view.ViewConfiguration
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.nuvio.tv.ui.util.LongPressKeyTracker

/** Lo que se hunde mientras OK está pulsado. */
internal fun interface Hundible {
    fun pulsada(si: Boolean)
}

/**
 * Pulsar y mantener OK: al soltar, clic; si se mantiene, la pulsación larga y ningún clic.
 *
 * No todos los mandos repiten la tecla mientras se mantiene. Los que llegan por el cable HDMI (CEC) solo mandan «pulsado» y
 * «soltado», y tv-material, que espera la repetición 1, lo toma por un clic. Con repeticiones la pulsación larga salta sin
 * soltar; sin ellas, al soltar si ha pasado el tiempo. Lo mide [LongPressKeyTracker], el mismo que usa Nuvio.
 */
internal class Pulsacion(limiteMs: Long = ViewConfiguration.getLongPressTimeout().toLong()) {
    var nodo: Hundible? = null
    private val mantenida = LongPressKeyTracker(limiteMs)

    /** La pulsación empezó aquí. Si el foco llega con OK ya mantenido, sus repeticiones no son una pulsación larga de esta tarjeta. */
    private var empezada = false

    fun tecla(evento: KeyEventAndroid, tipo: KeyEventType, onClick: () -> Unit, onLongClick: (() -> Unit)?): Boolean {
        if (!esOk(evento.keyCode)) return false
        val baja = tipo == KeyEventType.KeyDown
        if (!baja && tipo != KeyEventType.KeyUp) return false
        val nueva = baja && evento.repeatCount == 0
        if (nueva) empezada = true
        val larga = onLongClick != null && empezada &&
            mantenida.handle(evento, ::esOk) { nodo?.pulsada(false); onLongClick() }
        if (nueva) nodo?.pulsada(true)
        if (!baja) {
            empezada = false
            if (!larga) { nodo?.pulsada(false); onClick() }
        }
        return true
    }

    companion object {
        fun esOk(codigo: Int) = codigo == KeyEventAndroid.KEYCODE_DPAD_CENTER || codigo == KeyEventAndroid.KEYCODE_ENTER ||
            codigo == KeyEventAndroid.KEYCODE_NUMPAD_ENTER
    }
}

/**
 * OK y OK mantenido para un `Surface` o un `Card` de tv-material, en lugar de su `onLongClick`. La tecla no llega al
 * componente, así que se le da la misma [fuente] en `interactionSource` para que se siga hundiendo al pulsar.
 */
@Composable
internal fun Modifier.pulsarYMantener(fuente: MutableInteractionSource, onClick: () -> Unit, onLongClick: () -> Unit): Modifier {
    val pulsacion = remember(fuente) {
        var pulsada: PressInteraction.Press? = null
        Pulsacion().apply {
            nodo = Hundible { si ->
                pulsada?.let { fuente.tryEmit(PressInteraction.Release(it)) }
                pulsada = if (si) PressInteraction.Press(Offset.Zero).also { fuente.tryEmit(it) } else null
            }
        }
    }
    return onPreviewKeyEvent { evento -> pulsacion.tecla(evento.nativeKeyEvent, evento.type, onClick, onLongClick) }
}
