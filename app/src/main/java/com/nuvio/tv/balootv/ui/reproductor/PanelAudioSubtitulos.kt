package com.nuvio.tv.balootv.ui.reproductor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.nuvio.tv.balootv.reproductor.RetrasoSubtitulos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.reproductor.EleccionSubtitulos
import com.nuvio.tv.balootv.reproductor.EtiquetaPista
import com.nuvio.tv.balootv.reproductor.FilasSubtitulos
import com.nuvio.tv.balootv.reproductor.OpcionesSubtitulos
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.balootv.ui.componentes.FilaPanel
import com.nuvio.tv.balootv.ui.componentes.cristal
import com.nuvio.tv.ui.screens.player.TrackInfo
import com.nuvio.tv.ui.screens.player.AspectMode
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.Icono

/**
 * Panel de cristal de audio, subtítulos e imagen. Subtítulos solo en castellano: forzados, completos (del vídeo y
 * descargados, cada uno con su fila) o desactivados; si no hay ninguno, la fila lo dice. Al final, apartada, la
 * traducción automática si la hay. Lo latino no sale. Cada subtítulo dice de dónde sale con una
 * palabra apagada al final de su fila («Vídeo» o «Descargado»). Imagen: Ajustar, Rellenar o Estirar.
 */
@Composable
fun PanelAudioSubtitulos(
    audio: List<TrackInfo>,
    textoFuente: String?,
    audioElegido: Int,
    opciones: OpcionesSubtitulos,
    subtituloActual: EleccionSubtitulos,
    /** El de fuera que está puesto, o null. */
    externoPuesto: Subtitle?,
    /** Se están leyendo los descargados: aún no se sabe cuáles valen. */
    leyendo: Boolean,
    onAudio: (Int) -> Unit,
    onSubtitulos: (EleccionSubtitulos) -> Unit,
    /** Poner uno de fuera concreto: se puede probar otro sin salir del vídeo. */
    onExterno: (Subtitle) -> Unit,
    /** La pista del vídeo que suena (−1, ninguna) y cómo poner una concreta: las apartadas por su texto. */
    internaPuesta: Int,
    onInterna: (Int) -> Unit,
    retrasoMs: Int,
    onRetraso: (Int) -> Unit,
    imagen: AspectMode,
    onImagen: (AspectMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    // Si la fila con el foco desaparece (llega el idioma original y el filtro la quita, o la elección automática
    // cambia la que suena), el foco vuelve a la que suena en vez de quedarse en el aire.
    var pistaEnfocada by remember { mutableStateOf<Int?>(null) }
    val visibles = audio.map { it.index }
    LaunchedEffect(visibles) {
        if (pistaEnfocada != null && pistaEnfocada !in visibles) {
            pistaEnfocada = null
            runCatching { foco.requestFocus() }
        }
    }
    Box(modifier.fillMaxSize()) {
        Row(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 50.dp, bottom = 115.dp)
                .width(620.dp)
                .cristal(RoundedCornerShape(15.dp))
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            // 620 dp, para que el origen de cada subtítulo quepa en su fila: «Traducción automática»
            // y «Descargado» suman ~211 dp en Pie 2 y la columna de subtítulos deja 225. La de audio sigue con ~192 dp:
            // «Castellano · E-AC-3 estéreo» (la etiqueta más larga, ~155 dp en negrita) cabe en una línea con margen; si
            // una no cabe, parte en dos en vez de cortarse.
            Columna(Simbolo.AUDIO, "Audio", Modifier.weight(1.3f)) {
                // Con clave: si el filtro quita filas al llegar el idioma original, el foco sigue en la misma pista.
                audio.forEach { pista ->
                    key(pista.index) {
                        val elegida = pista.index == audioElegido
                        FilaPanel(
                            texto = EtiquetaPista.audio(pista, textoFuente),
                            elegida = elegida,
                            lineas = 2,
                            onClick = { onAudio(pista.index) },
                            modifier = (if (elegida) Modifier.focusRequester(foco) else Modifier).onFocusChanged {
                                // Al quitar la fila puede llegar un «sin foco»: no se borra aquí, sino al ir a subtítulos.
                                if (it.isFocused) pistaEnfocada = pista.index
                            },
                        )
                    }
                }
                // Mientras llegan las pistas, el sitio de dos filas (cristal.md §9.11), del alto de una fila de una línea:
                // la letra de Pie 2 (30 px de interlineado = 15 dp) más 6 dp arriba y abajo.
                if (audio.isEmpty()) repeat(2) {
                    Box(Modifier.fillMaxWidth().height(27.dp).padding(horizontal = 9.dp, vertical = 7.dp)
                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)))
                }
            }
            Columna(Simbolo.SUBTITULOS, "Subtítulos", Modifier.weight(1.5f).onFocusChanged { if (it.hasFocus) pistaEnfocada = null }) {
                if (opciones.forzados != null) {
                    FilaPanel(
                        "Solo forzados", subtituloActual == EleccionSubtitulos.FORZADOS, { onSubtitulos(EleccionSubtitulos.FORZADOS) },
                        valor = FilasSubtitulos.VIDEO,
                    )
                }
                // Cada fila dice de dónde sale, en una palabra al final: la del vídeo primero, luego los descargados por orden
                // de la regla.
                val filas = FilasSubtitulos.de(opciones)
                if (opciones.completoInterno != null) {
                    FilaPanel(
                        texto = FilasSubtitulos.CASTELLANO,
                        elegida = externoPuesto == null && internaPuesta == opciones.completoInterno.index,
                        onClick = { onSubtitulos(EleccionSubtitulos.CASTELLANO) },
                        valor = FilasSubtitulos.VIDEO,
                    )
                }
                filas.descargados.forEach { fila ->
                    key(fila.externo.subtitulo.url) {
                        FilaPanel(
                            texto = fila.texto,
                            elegida = externoPuesto?.url == fila.externo.subtitulo.url,
                            onClick = { onExterno(fila.externo.subtitulo) },
                            valor = fila.origen,
                        )
                    }
                }
                if (leyendo) {
                    // Mientras se leen los descargados, su sitio (como las pistas de audio que aún no han llegado).
                    Box(Modifier.fillMaxWidth().height(27.dp).padding(horizontal = 9.dp, vertical = 7.dp)
                        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)))
                } else if (opciones.completoInterno == null && filas.descargados.isEmpty()) {
                    FilaPanel("No hay subtítulos en castellano", elegida = false, onClick = {}, activa = false)
                }
                // La traducción automática, al final y apartada: nunca se pone sola. Primero las del vídeo que, leídas
                // mientras sonaban, resultaron serlo; luego la descargada. Lo latino no sale.
                opciones.internasApartadas.forEachIndexed { i, a ->
                    key("interna-${a.pista.index}") {
                        FilaPanel(
                            texto = FilasSubtitulos.AUTOMATICA,
                            elegida = externoPuesto == null && internaPuesta == a.pista.index,
                            onClick = { onInterna(a.pista.index) },
                            valor = FilasSubtitulos.VIDEO,
                            modifier = if (i == 0) Modifier.padding(top = 8.dp) else Modifier,
                        )
                    }
                }
                filas.apartados.forEachIndexed { i, fila ->
                    key(fila.externo.subtitulo.url) {
                        FilaPanel(
                            texto = fila.texto,
                            elegida = externoPuesto?.url == fila.externo.subtitulo.url,
                            onClick = { onExterno(fila.externo.subtitulo) },
                            valor = fila.origen,
                            modifier = if (i == 0 && opciones.internasApartadas.isEmpty()) Modifier.padding(top = 8.dp) else Modifier,
                        )
                    }
                }
                FilaPanel(
                    "Desactivados",
                    subtituloActual == EleccionSubtitulos.DESACTIVADOS,
                    { onSubtitulos(EleccionSubtitulos.DESACTIVADOS) },
                    modifier = if (audio.none { it.index == audioElegido }) Modifier.focusRequester(foco) else Modifier,
                )
                if (subtituloActual != EleccionSubtitulos.DESACTIVADOS) FilaRetraso(retrasoMs, onRetraso)
            }
            // Cómo llena la imagen la pantalla; lo elegido vale también para lo siguiente que se vea.
            Columna(Simbolo.IMAGEN, "Imagen", Modifier.weight(0.7f).onFocusChanged { if (it.hasFocus) pistaEnfocada = null }) {
                AspectMode.entries.forEach { modo ->
                    FilaPanel(modo.nombre, modo == imagen, { onImagen(modo) })
                }
            }
        }
    }
}

/**
 * Sincronizar los subtítulos con la voz: izquierda y derecha los mueven de 0,25 en 0,25 s (a la derecha salen más tarde)
 * y el nombre de la fila dice hacia dónde van. Mientras tiene el foco, izquierda y derecha no cambian de columna. Debajo,
 * «Restablecer» los deja como venían; solo sale si se han movido, y al pulsarlo el foco vuelve a «Sincronizar».
 */
@Composable
private fun FilaRetraso(retrasoMs: Int, onRetraso: (Int) -> Unit) {
    var enfocada by remember { mutableStateOf(false) }
    val sincronizar = remember { FocusRequester() }
    val valor = RetrasoSubtitulos.texto(retrasoMs)
    FilaPanel(
        texto = RetrasoSubtitulos.etiqueta(retrasoMs),
        elegida = false,
        onClick = {},
        secundario = if (enfocada) "‹ $valor ›" else valor,
        modifier = Modifier
            .padding(top = 6.dp)
            .focusRequester(sincronizar)
            .onFocusChanged { enfocada = it.isFocused }
            .onPreviewKeyEvent { e ->
                val direccion = when (e.key) {
                    Key.DirectionLeft -> -1
                    Key.DirectionRight -> 1
                    else -> return@onPreviewKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) onRetraso(RetrasoSubtitulos.paso(retrasoMs, direccion))
                true
            },
    )
    if (retrasoMs != 0) {
        FilaPanel("Restablecer", elegida = false, onClick = {
            runCatching { sincronizar.requestFocus() }
            onRetraso(0)
        })
    }
}

@Composable
private fun Columna(simbolo: Simbolo, titulo: String, modifier: Modifier, contenido: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // La cabecera es su icono; las opciones siguen en palabras.
        Icono(simbolo, 18.dp, Modifier.padding(start = 9.dp, bottom = 2.dp), Color.White.copy(alpha = 0.5f), titulo)
        contenido()
    }
}
