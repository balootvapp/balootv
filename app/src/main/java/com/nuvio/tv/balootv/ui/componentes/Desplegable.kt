package com.nuvio.tv.balootv.ui.componentes

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.movimiento.Movimiento
import kotlin.math.roundToInt

/**
 * Una elección de varias opciones en una sola fila, con lo elegido a la derecha. OK abre encima de la pantalla un panel
 * con la lista corta de opciones, pegado a la fila y sin mover nada, con la elegida marcada y el foco en ella; OK en una
 * la elige y cierra; Atrás cierra sin cambiar. El foco no sale del panel y, al cerrarse, vuelve a la fila. [modifier] va
 * en la fila (para enfocarla desde fuera); [alEnfocar] se llama al enfocar la fila (con null) o una opción (con ella),
 * para la explicación de al lado. El panel lo pinta [ConDesplegables], que tiene que envolver la pantalla.
 */
@Composable
fun <T> Desplegable(
    texto: String,
    opciones: List<T>,
    elegida: T,
    nombre: (T) -> String,
    onElegir: (T) -> Unit,
    modifier: Modifier = Modifier,
    icono: Simbolo? = null,
    tamanoTexto: TextUnit = EscalaTv.PIE_2,
    relleno: PaddingValues = PaddingValues(horizontal = 9.dp, vertical = 6.dp),
    alEnfocar: (T?) -> Unit = {},
    /** Lo que se lee en la fila, si es más que el nombre de la elegida. */
    valor: String = nombre(elegida),
) {
    val capa = LocalCapaDesplegable.current
    val fila = remember { FocusRequester() }
    val sitio = remember { SitioFila() }
    val abierto = capa.panel?.sitio === sitio && capa.abierto
    // Si la fila se va de la pantalla con el panel abierto, el panel no se queda huérfano.
    DisposableEffect(capa) { onDispose { if (capa.panel?.sitio === sitio) capa.panel = null } }
    FilaPanel(
        texto, elegida = false,
        onClick = {
            capa.abrir(
                PanelDesplegable(
                    opciones.map { o -> OpcionDesplegable(nombre(o), o == elegida, { onElegir(o) }, { alEnfocar(o) }) },
                    sitio, fila, tamanoTexto, relleno,
                ),
            )
        },
        // Con el panel abierto, su fila queda en cristal más claro: se ve de quién son las opciones y el blanco es solo del foco.
        modifier = modifier.focusRequester(fila).alEnfocar { alEnfocar(null) }
            .onGloballyPositioned { capa.medir(sitio, it) }
            .then(if (abierto) Modifier.background(ELEGIDO, RoundedCornerShape(8.dp)) else Modifier),
        icono = icono, valor = valor, tamanoTexto = tamanoTexto, relleno = relleno,
    )
}

/**
 * La capa de una pantalla con [Desplegable]: pinta [contenido] y, encima, el panel abierto. Es una capa de la propia
 * pantalla y no un `Popup`: una segunda ventana obliga a la tele a componer con la GPU y dobla los fotogramas lentos
 * (lo medido en el 027 con el icono del silencio).
 */
@Composable
fun ConDesplegables(modifier: Modifier = Modifier, contenido: @Composable BoxScope.() -> Unit) {
    val capa = remember { CapaDesplegable() }
    CompositionLocalProvider(LocalCapaDesplegable provides capa) {
        Box(modifier.onGloballyPositioned { capa.raiz = it }) {
            contenido()
            capa.panel?.let { key(it) { Panel(capa, it) } }
        }
    }
}

/** Dónde está la fila de un desplegable, en coordenadas de la capa; se actualiza sola si la lista aún se mueve. */
@Stable
private class SitioFila {
    var rect by mutableStateOf(Rect.Zero)
}

private class OpcionDesplegable(val nombre: String, val elegida: Boolean, val elegir: () -> Unit, val alEnfocar: () -> Unit)

private class PanelDesplegable(
    val opciones: List<OpcionDesplegable>,
    val sitio: SitioFila,
    val fila: FocusRequester,
    val tamanoTexto: TextUnit,
    val relleno: PaddingValues,
)

@Stable
private class CapaDesplegable {
    var raiz: LayoutCoordinates? = null
    var panel by mutableStateOf<PanelDesplegable?>(null)

    /** false mientras el panel se va: ya no retiene el foco ni lo recibe. */
    var abierto by mutableStateOf(false)

    fun medir(sitio: SitioFila, fila: LayoutCoordinates) {
        val r = raiz?.takeIf { it.isAttached } ?: return
        sitio.rect = r.localBoundingBoxOf(fila, clipBounds = false)
    }

    fun abrir(p: PanelDesplegable) {
        panel = p
        abierto = true
    }

    fun cerrar() {
        abierto = false
        panel?.let { runCatching { it.fila.requestFocus() } }
    }
}

private val LocalCapaDesplegable = staticCompositionLocalOf<CapaDesplegable> { error("Falta ConDesplegables alrededor de la pantalla") }

@Composable
private fun BoxScope.Panel(capa: CapaDesplegable, p: PanelDesplegable) {
    val foco = remember { FocusRequester() }
    val aparece = remember { Animatable(0f) }
    var haciaArriba by remember { mutableStateOf(false) }
    val conFoco = p.opciones.indexOfFirst { it.elegida }.coerceAtLeast(0)
    BackHandler(enabled = capa.abierto) { capa.cerrar() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    LaunchedEffect(capa.abierto) {
        if (capa.abierto) {
            aparece.animateTo(1f, Movimiento.desplazamiento)
        } else {
            aparece.animateTo(0f, Movimiento.desplazamientoRafaga)
            if (capa.panel === p) capa.panel = null
        }
    }
    val forma = RoundedCornerShape(14.dp)
    val relleno = if (LocalEscalaLetra.current == 1f) p.relleno else rellenoQueCabe(p)
    Box(
        Modifier.matchParentSize().layout { medible, limites ->
            val hueco = medible.measure(limites.copy(minWidth = 0, minHeight = 0))
            layout(limites.maxWidth, limites.maxHeight) {
                val r = p.sitio.rect
                val y = lugarDesplegable(r.top.roundToInt(), r.bottom.roundToInt(), hueco.height, limites.maxHeight, 4.dp.roundToPx(), MARGEN_PANEL.dp.roundToPx())
                haciaArriba = y < r.top
                hueco.placeWithLayer((r.right.roundToInt() - hueco.width).coerceAtLeast(0), y) {
                    val v = aparece.value
                    alpha = v.coerceIn(0f, 1f)
                    scaleX = 0.94f + 0.06f * v
                    scaleY = scaleX
                    transformOrigin = TransformOrigin(1f, if (haciaArriba) 1f else 0f)
                }
            }
        },
    ) {
        Column(
            Modifier.shadow(16.dp, forma).background(FONDO_PANEL, forma).border(BorderStroke(0.5.dp, BORDE_PANEL), forma)
                .padding(BORDE_OPCIONES.dp).widthIn(min = 200.dp, max = 380.dp).width(IntrinsicSize.Max)
                .focusProperties {
                    onExit = { if (capa.abierto) cancelFocusChange() }
                }
                .focusGroup(),
            verticalArrangement = Arrangement.spacedBy(HUECO_OPCIONES.dp),
        ) {
            p.opciones.forEachIndexed { i, o ->
                FilaPanel(
                    o.nombre, elegida = o.elegida,
                    // La explicación, al final: al volver el foco a la fila aún se lee el valor de antes (se guarda aparte).
                    onClick = { if (capa.abierto) { capa.cerrar(); o.elegir(); o.alEnfocar() } },
                    modifier = (if (i == conFoco) Modifier.focusRequester(foco) else Modifier)
                        .focusProperties { canFocus = capa.abierto }.alEnfocar(o.alEnfocar),
                    marca = if (o.elegida) Pieza.Icono(Simbolo.VISTO, Frases.navegacion.elegido) else null, tamanoTexto = p.tamanoTexto, relleno = relleno,
                )
            }
        }
    }
}

/** El relleno de las opciones de [p] con la letra más grande ([rellenoQueCabe]). */
@Composable
private fun rellenoQueCabe(p: PanelDesplegable): PaddingValues {
    val direccion = LocalLayoutDirection.current
    val linea = with(LocalDensity.current) {
        interlineadoEscalado(p.tamanoTexto, TextUnit.Unspecified, TextUnit.Unspecified, LocalEscalaLetra.current, this)
            .let { if (it.isSp) it.toDp() else (p.tamanoTexto.conLetra() * 1.25f).toDp() }
    }
    val vertical = rellenoQueCabe(p.opciones.size, linea.value, p.relleno.calculateTopPadding().value, LocalConfiguration.current.screenHeightDp.toFloat()).dp
    return PaddingValues(p.relleno.calculateStartPadding(direccion), vertical, p.relleno.calculateEndPadding(direccion), vertical)
}

/**
 * El relleno de arriba y de abajo de cada una de las [n] opciones, con líneas de [linea], para que el panel quepa en [pantalla] con sus
 * márgenes: [relleno] o, si no cabe, lo que quede. Todo en dp.
 */
internal fun rellenoQueCabe(n: Int, linea: Float, relleno: Float, pantalla: Float): Float {
    val sitio = pantalla - 2 * MARGEN_PANEL - 2 * BORDE_OPCIONES - HUECO_OPCIONES * (n - 1)
    return minOf(relleno, (sitio / n - linea) / 2).coerceAtLeast(0f)
}

// En dp: del panel al borde de la pantalla, del panel a sus opciones y entre dos opciones.
private const val MARGEN_PANEL = 24
private const val BORDE_OPCIONES = 8
private const val HUECO_OPCIONES = 4

/**
 * A qué altura va el panel de alto [alto] de la fila que ocupa de [arriba] a [abajo]: debajo si cabe en [pantalla]
 * dejando [margen]; si no, encima; y si no cabe en ninguno de los dos lados, donde haya más sitio, sin salirse.
 */
internal fun lugarDesplegable(arriba: Int, abajo: Int, alto: Int, pantalla: Int, separacion: Int, margen: Int): Int {
    val debajo = abajo + separacion
    val encima = arriba - separacion - alto
    return when {
        debajo + alto <= pantalla - margen -> debajo
        encima >= margen -> encima
        pantalla - abajo >= arriba -> (pantalla - margen - alto).coerceAtLeast(margen)
        else -> margen
    }
}

/** Más oscuro que el recuadro de un grupo y opaco: se lee como una capa por encima. */
private val FONDO_PANEL = Color(0xFF131316)
private val BORDE_PANEL = Color.White.copy(alpha = 0.24f)

private fun Modifier.alEnfocar(f: () -> Unit): Modifier = onFocusChanged { if (it.isFocused) f() }
