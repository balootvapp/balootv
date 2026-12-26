package com.nuvio.tv.balootv.ui.componentes

import android.view.KeyEvent as KeyEventAndroid
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.invalidatePlacement
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.focus.FocusEventModifierNode
import androidx.compose.ui.unit.Dp
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import kotlinx.coroutines.launch

/**
 * Tarjeta enfocable ligera para los carteles y «Seguir viendo», en lugar del `Surface` de tv-material.
 *
 * Se ve y se enfoca igual: fondo con su forma, crece al enfocarla y se hunde un poco al pulsar OK, con borde blanco
 * mientras tiene el foco, y los mismos tiempos que tv-material 1.1.0 (300 ms al entrar, 500 al salir, 120 al pulsar,
 * curva `0, 0, 0,2, 1`). La diferencia está en cómo: el `Surface` anima la escala con `animateFloatAsState` (cada
 * fotograma de la animación recompone el cartel) y monta capa, brillo, borde e interacciones aparte. Aquí todo lo
 * visual lo hace un solo nodo ([NodoTarjeta]) que se redibuja sin recomponer, y el crecimiento es solo de dibujo: no
 * cambia el tamaño, así que la fila no se recoloca mientras dura (el rebote que ya evitaba el `Surface`).
 */
@Composable
fun TarjetaFoco(
    onClick: () -> Unit,
    forma: Shape,
    fondo: Color,
    anchoBorde: Dp,
    colorBorde: Color,
    escalaFoco: Float,
    escalaPulsado: Float,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    contenido: @Composable BoxScope.() -> Unit,
) {
    val pulsacion = remember { Pulsacion() }
    Box(
        modifier
            .then(TarjetaElement(forma, fondo, anchoBorde, colorBorde, escalaFoco, escalaPulsado, pulsacion))
            .onKeyEvent { evento -> pulsacion.tecla(evento.nativeKeyEvent, evento.type, onClick, onLongClick) }
            .focusable(),
        propagateMinConstraints = true,
    ) {
        // El color de los textos que el Surface daba a su contenido (el título cuando no hay cartel).
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(content = contenido)
        }
    }
}

/** Pulsar y mantener OK como en tv-material: al soltar, clic; si se mantiene, la pulsación larga y ningún clic. */
internal class Pulsacion {
    var nodo: NodoTarjeta? = null
    private var larga = false

    fun tecla(evento: KeyEventAndroid, tipo: KeyEventType, onClick: () -> Unit, onLongClick: (() -> Unit)?): Boolean {
        if (!esOk(evento.keyCode)) return false
        when (tipo) {
            KeyEventType.KeyDown -> when {
                evento.repeatCount == 0 -> { larga = false; nodo?.pulsada(true) }
                evento.repeatCount == 1 && onLongClick != null -> { larga = true; nodo?.pulsada(false); onLongClick() }
            }
            KeyEventType.KeyUp -> {
                nodo?.pulsada(false)
                if (!larga) onClick()
                larga = false
            }
            else -> return false
        }
        return true
    }

    companion object {
        fun esOk(codigo: Int) = codigo == KeyEventAndroid.KEYCODE_DPAD_CENTER || codigo == KeyEventAndroid.KEYCODE_ENTER ||
            codigo == KeyEventAndroid.KEYCODE_NUMPAD_ENTER
    }
}

private data class TarjetaElement(
    val forma: Shape,
    val fondo: Color,
    val anchoBorde: Dp,
    val colorBorde: Color,
    val escalaFoco: Float,
    val escalaPulsado: Float,
    val pulsacion: Pulsacion,
) : ModifierNodeElement<NodoTarjeta>() {
    override fun create() = NodoTarjeta(forma, fondo, anchoBorde, colorBorde, escalaFoco, escalaPulsado, pulsacion)

    override fun update(node: NodoTarjeta) {
        node.pulsacion.nodo = null
        node.forma = forma
        node.fondo = fondo
        node.anchoBorde = anchoBorde
        node.colorBorde = colorBorde
        node.escalaFoco = escalaFoco
        node.escalaPulsado = escalaPulsado
        node.pulsacion = pulsacion
        pulsacion.nodo = node
        node.contorno = null
        node.invalidateDraw()
    }
}

/** Curva de entrada de tv-material (`SurfaceScaleTokens.enterEasing`). */
private val CURVA = CubicBezierEasing(0f, 0f, 0.2f, 1f)

internal class NodoTarjeta(
    var forma: Shape,
    var fondo: Color,
    var anchoBorde: Dp,
    var colorBorde: Color,
    var escalaFoco: Float,
    var escalaPulsado: Float,
    var pulsacion: Pulsacion,
) : Modifier.Node(), DrawModifierNode, FocusEventModifierNode, LayoutModifierNode {

    private var escala = Animatable(1f)
    private var enfocada = false

    // El contorno solo cambia con el tamaño: se guarda para no rehacer el trazado en cada fotograma.
    var contorno: Outline? = null
    private var tamanoContorno = Size.Unspecified
    private var recorte: Path? = null

    override fun onAttach() {
        pulsacion.nodo = this
    }

    override fun onDetach() {
        if (pulsacion.nodo === this) pulsacion.nodo = null
    }

    /**
     * La fila reutiliza el nodo para otro cartel (al reciclar un hueco). Al soltarlo se cancela la animación, así que
     * sin esto el cartel nuevo saldría a medio crecer y sin borde.
     */
    override fun onReset() {
        enfocada = false
        escala = Animatable(1f)
    }

    override fun onFocusEvent(focusState: FocusState) {
        if (focusState.isFocused == enfocada) return
        enfocada = focusState.isFocused
        invalidatePlacement()
        animar(if (enfocada) escalaFoco else 1f, if (enfocada) 300 else 500)
    }

    /** Como el Surface: la enfocada se pinta por encima de las vecinas (en Mi lista crece sobre el título de debajo). */
    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) { placeable.place(0, 0, zIndex = if (enfocada) 0.5f else 0f) }
    }

    fun pulsada(si: Boolean) {
        if (!enfocada) return
        animar(if (si) escalaPulsado else escalaFoco, if (si) 120 else 300)
    }

    private fun animar(destino: Float, ms: Int) {
        if (!isAttached) return
        coroutineScope.launch { escala.animateTo(destino, tween(ms, easing = CURVA)) }
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        if (contorno == null || tamanoContorno != size) {
            contorno = forma.createOutline(size, layoutDirection, this)
            tamanoContorno = size
            recorte = Path().apply { addOutline(contorno!!) }
        }
        val s = escala.value // leído aquí: la animación solo vuelve a dibujar este nodo
        scale(s, pivot = Offset(size.width / 2f, size.height / 2f)) {
            clipPath(recorte!!) {
                drawRect(fondo)
                this@draw.drawContent()
            }
            // Encima de la imagen y centrado en el contorno, sin recortar, como el borde del Surface.
            if (enfocada) drawOutline(contorno!!, colorBorde, style = Stroke(anchoBorde.toPx()))
        }
    }
}
