package com.nuvio.tv.balootv.ui.acciones

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.Text

private val PANEL = RoundedCornerShape(22.dp)
private val OPCION = RoundedCornerShape(13.dp)
private val TECLAS_OK = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter)
/** Letras desde las que un aviso se queda más rato en pantalla. */
private const val AVISO_LARGO = 70

/**
 * Menú de pulsación larga sobre un título (Seguir viendo, carátulas, Mi lista, Buscar). Devuelve la función que lo
 * abre. [onQuitar] y [onFicha] solo se llaman desde las tarjetas de Seguir viendo: la pantalla que las pinta quita la
 * tarjeta al momento y avisa a Trakt, o abre la ficha del título (allí OK reproduce).
 */
@Composable
fun rememberMenuTitulo(
    onQuitar: (ObjetivoAccion) -> Unit = {}, onFicha: (ObjetivoAccion) -> Unit = {},
    /** Se ha marcado como visto, o se ha devuelto ([CambioVisto]): la pantalla quita su cartel de donde lo visto no se enseña, o lo repone. */
    onVisto: ((CambioVisto) -> Unit)? = null,
    /** Se va a dejar de seguir: donde su cartel se quita, el foco pasa antes a otro y después se llama a lo que recibe. */
    onDejar: (ObjetivoAccion, () -> Unit) -> Unit = { _, dejar -> dejar() },
):(ObjetivoAccion) -> Unit {
    val viewModel: AccionesViewModel = hiltViewModel()
    val menu by viewModel.menu.collectAsStateWithLifecycle()
    val contexto = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.avisos.collect { Toast.makeText(contexto, it, if (it.length > AVISO_LARGO) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show() }
    }
    LifecycleResumeEffect(viewModel) { onPauseOrDispose { viewModel.dejarDeAbrir() } }
    val alVer by rememberUpdatedState(onVisto)
    LaunchedEffect(viewModel) { viewModel.vistas.collect { alVer?.invoke(it) } }
    menu?.let { abierto ->
        VentanaMenu(onCerrar = viewModel::cerrar) {
            PanelMenu(
                abierto,
                onElegir = { accion ->
                    when (accion) {
                        AccionTitulo.IR_A_FICHA -> { viewModel.cerrar(); onFicha(abierto.objetivo) }
                        AccionTitulo.QUITAR -> { viewModel.cerrar(); onQuitar(abierto.objetivo) }
                        AccionTitulo.MARCAR_VISTA -> viewModel.marcarVista(abierto)
                        AccionTitulo.DESMARCAR_VISTA -> viewModel.desmarcarVista(abierto)
                        AccionTitulo.ANADIR_A_LISTA -> viewModel.anadirALista(abierto.objetivo)
                        AccionTitulo.QUITAR_DE_LISTA -> viewModel.quitarDeLista(abierto.objetivo)
                        AccionTitulo.DEJAR_DE_SEGUIR -> { viewModel.cerrar(); onDejar(abierto.objetivo) { viewModel.seguir(abierto.objetivo, seguir = false) } }
                        AccionTitulo.VOLVER_A_SEGUIR -> viewModel.seguir(abierto.objetivo, seguir = true)
                    }
                },
            )
        }
    }
    return remember(viewModel) { { objetivo: ObjetivoAccion -> viewModel.abrir(objetivo) } }
}

/** La ventana del menú, encima de la pantalla oscurecida. Atrás la cierra y el foco vuelve a la tarjeta desde la que se abrió. */
@Composable
internal fun VentanaMenu(onCerrar: () -> Unit, panel: @Composable () -> Unit) {
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)), contentAlignment = Alignment.Center) { panel() }
    }
}

@Composable
internal fun PanelMenu(menu: MenuAbierto, onElegir: (AccionTitulo) -> Unit) =
    PanelMenu(menu.objetivo.nombre, menu.opciones.map(menu::texto)) { onElegir(menu.opciones[it]) }

/** El menú de mantener pulsado, sea de un título o de un episodio. [onElegir] recibe el puesto de la opción. */
@Composable
internal fun PanelMenu(titulo: String, opciones: List<String>, onElegir: (Int) -> Unit) {
    val primera = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { primera.requestFocus() } }
    // El menú se abre con OK aún pulsado: sus repeticiones y el soltar llegarían a la primera opción y la elegirían
    // solas. Se ignora OK hasta la primera pulsación nueva.
    var okNuevo by remember { mutableStateOf(false) }
    Column(
        Modifier
            .onPreviewKeyEvent { evento ->
                if (evento.key !in TECLAS_OK || okNuevo) return@onPreviewKeyEvent false
                if (evento.type == KeyEventType.KeyDown && evento.nativeKeyEvent.repeatCount == 0) {
                    okNuevo = true
                    false
                } else {
                    true
                }
            }
            .width(340.dp).background(Color(0xFF1C1C1E), PANEL).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            titulo, Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.Bold, color = Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        opciones.forEachIndexed { i, texto ->
            Surface(
                onClick = { onElegir(i) },
                modifier = Modifier.fillMaxWidth().then(if (i == 0) Modifier.focusRequester(primera) else Modifier),
                shape = ClickableSurfaceDefaults.shape(OPCION),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.White.copy(alpha = 0.14f), contentColor = Color.White,
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
            ) {
                Text(texto, Modifier.padding(horizontal = 16.dp, vertical = 10.dp), fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold)
            }
        }
    }
}
