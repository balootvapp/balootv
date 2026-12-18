package com.nuvio.tv.balootv.actualizador

import android.content.Context
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ajustes.Fila
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.Text
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ActualizacionViewModel @Inject constructor(private val actualizador: Actualizador) : ViewModel() {
    val estado: StateFlow<EstadoActualizacion> = actualizador.estado
    val activo: Boolean get() = actualizador.activo

    fun comprobar(aunqueAplazada: Boolean = false, hecho: (Actualizacion?) -> Unit = {}) =
        viewModelScope.launch {
            val a = actualizador.comprobar(aunqueAplazada)
            hecho(a)
            if (a != null && actualizador.quedoPendiente(a)) actualizador.actualizar(a)
        }

    /** Al volver de los ajustes del sistema con el permiso ya dado, la instalación sigue sola. */
    fun alVolver() = viewModelScope.launch { actualizador.alVolver() }

    fun actualizar(a: Actualizacion) = viewModelScope.launch { actualizador.actualizar(a) }
    fun aplazar(a: Actualizacion) = viewModelScope.launch { actualizador.aplazar(a) }

    fun abrirPermiso(context: Context) {
        runCatching { context.startActivity(actualizador.ajustesDelPermiso()) }
    }
}

/** Cuándo se pide el foco dentro del aviso, contando desde que aparece: una vez y dos repeticiones por si aún no se pintó. */
private val ESPERAS_FOCO_MS = listOf(100L, 400L, 1_000L)

/** Cómo se da el permiso de instalar apps según el aparato (cada sistema lo esconde en un sitio). */
const val PERMISO_INSTALAR = "Para instalarla, BalooTV necesita permiso para instalar apps. En Google TV y Android TV: " +
    "Ajustes → Apps → Seguridad y restricciones → Fuentes desconocidas → BalooTV. En Fire TV: Configuración → Mi Fire TV → " +
    "Opciones para desarrolladores → Instalar apps desconocidas → BalooTV. Al volver a BalooTV, la instalación sigue sola."

/**
 * El aviso de versión nueva: una tarjeta abajo a la derecha del Inicio con «Actualizar» y «Más tarde». Solo se
 * pinta donde lo pone quien lo llama (el Inicio), nunca en el reproductor. Busca una vez al abrir la app.
 *
 * Mientras pregunta algo va en una ventana propia (`Dialog`): el Inicio coloca su foco cuando termina de cargar y se
 * lo quitaba al aviso, que con el mando no se puede alcanzar (visto en un Fire TV con la 1.1.9: salía el aviso y no
 * había forma de pulsar «Actualizar»). En su ventana el foco no sale de los dos botones y Atrás es «Más tarde».
 * Mientras baja no pregunta nada: se pinta encima del Inicio, sin foco, y se puede seguir usando la app.
 */
@Composable
fun AvisoActualizacion(visible: Boolean, viewModel: ActualizacionViewModel = hiltViewModel()) {
    LaunchedEffect(Unit) { if (viewModel.activo) viewModel.comprobar() }
    // Tras dar el permiso de instalar en los ajustes del sistema y volver, no hay que pulsar «Actualizar» otra vez.
    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.alVolver() }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }
    val estado by viewModel.estado.collectAsState()
    if (!visible || estado == EstadoActualizacion.Nada) return
    val aplazable = (estado as? EstadoActualizacion.Disponible)?.a ?: (estado as? EstadoActualizacion.FaltaPermiso)?.a
        ?: (estado as? EstadoActualizacion.Fallo)?.a
    if (aplazable == null) {
        Tarjeta(estado, viewModel, foco = null)
        return
    }
    Dialog(onDismissRequest = { viewModel.aplazar(aplazable) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val foco = remember { FocusRequester() }
        val focusManager = LocalFocusManager.current
        var tieneFoco by remember { mutableStateOf(false) }
        // Soltar y pedir, porque si el botón ya tenía el foco antes de que su Surface escuche no se pintaría (ver
        // PrimerArranque). Se repite un par de veces mientras no lo tenga, por si el aparato va lento.
        LaunchedEffect(estado::class) {
            tieneFoco = false
            for (espera in ESPERAS_FOCO_MS) {
                kotlinx.coroutines.delay(espera)
                if (tieneFoco) break
                focusManager.clearFocus(force = true)
                runCatching { foco.requestFocus() }
            }
        }
        Tarjeta(estado, viewModel, foco, Modifier.onFocusChanged { tieneFoco = it.hasFocus })
    }
}

/** La tarjeta del aviso, abajo a la derecha. [foco] es el botón principal; sin él (mientras baja) no hay botones. */
@Composable
private fun Tarjeta(estado: EstadoActualizacion, viewModel: ActualizacionViewModel, foco: FocusRequester?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val principal = if (foco != null) Modifier.focusRequester(foco) else Modifier
    Box(Modifier.fillMaxSize().padding(end = 48.dp, bottom = 40.dp), contentAlignment = Alignment.BottomEnd) {
        Column(
            modifier.widthIn(max = 460.dp)
                .background(Color(0xF0161A1C), RoundedCornerShape(16.dp))
                .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when (val e = estado) {
                is EstadoActualizacion.Disponible -> {
                    Text("BalooTV ${e.a.version} ya está aquí", color = Color.White, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.SemiBold)
                    Notas(e.a.notas)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Fila("Actualizar", "", principal) { viewModel.actualizar(e.a) } }
                        Box(Modifier.weight(1f)) { Fila("Más tarde", "") { viewModel.aplazar(e.a) } }
                    }
                }
                is EstadoActualizacion.Bajando -> {
                    val pct = e.progreso?.let { " · ${(it * 100).toInt()} %" }.orEmpty()
                    Text("Bajando BalooTV ${e.a.version}$pct", color = Color.White, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.SemiBold)
                    Text("Puedes seguir usando la app; al terminar, Android pregunta si instalarla.", color = Color.White.copy(alpha = 0.7f), fontSize = EscalaTv.PIE_1)
                }
                is EstadoActualizacion.FaltaPermiso -> {
                    Text("Falta un permiso", color = Color.White, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.SemiBold)
                    Text(PERMISO_INSTALAR, color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.PIE_1)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Fila("Abrir ajustes", "", principal) { viewModel.abrirPermiso(context) } }
                        Box(Modifier.weight(1f)) { Fila("Ya está", "") { viewModel.actualizar(e.a) } }
                    }
                }
                is EstadoActualizacion.Fallo -> {
                    Text(e.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { Fila("Reintentar", "", principal) { viewModel.actualizar(e.a) } }
                        Box(Modifier.weight(1f)) { Fila("Más tarde", "") { viewModel.aplazar(e.a) } }
                    }
                }
                EstadoActualizacion.Nada -> Unit
            }
        }
    }
}

@Composable
private fun Notas(notas: String) {
    val linea = lineaDeNotas(notas) ?: return
    Text(linea, color = Color.White.copy(alpha = 0.7f), fontSize = EscalaTv.PIE_1, maxLines = 2)
}

/**
 * Las notas de GitHub vienen en Markdown: basta la primera línea con texto que no sea un título, sin las marcas
 * de código (`` ` ``) ni de negrita, que en la tele saldrían tal cual.
 */
internal fun lineaDeNotas(notas: String): String? =
    notas.lines().map { it.trim() }.filterNot { it.startsWith("#") }
        .map { it.trimStart('-', '*', ' ').replace("`", "").replace("**", "").replace("__", "").trim() }
        .firstOrNull { it.isNotBlank() }
