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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.reproductor.EleccionSubtitulos
import com.nuvio.tv.balootv.reproductor.EtiquetaPista
import com.nuvio.tv.balootv.reproductor.FilasSubtitulos
import com.nuvio.tv.balootv.reproductor.OpcionesSubtitulos
import com.nuvio.tv.balootv.reproductor.SubtituloAMano
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.FilaPanel
import com.nuvio.tv.balootv.ui.componentes.cristal
import com.nuvio.tv.balootv.ui.fuentes.FilaPlegada
import com.nuvio.tv.ui.screens.player.TrackInfo
import com.nuvio.tv.ui.screens.player.AspectMode
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.Icono

/**
 * Panel de cristal de audio y subtítulos, en dos columnas y pequeño: no pasa de un tercio del ancho de la pantalla
 * ([ANCHO_PANEL]) ni de la mitad del alto ([ALTO_PANEL]); si hay más filas, cada columna se desplaza por dentro con el
 * foco. Subtítulos solo en castellano (viendo en latino, en cualquier español): forzados, completos (del vídeo y descargados, cada uno con su fila) o
 * desactivados; si no hay ninguno, la fila lo dice y al final quedan plegados los de traducción automática, los de inglés y los del idioma original. Lo latino no sale. Cada subtítulo dice
 * de dónde sale en una segunda línea apagada: «Vídeo» o el nombre de su fuente, cortado si no cabe. Con «Tamaño del
 * texto» mayor, el panel crece lo mismo. La imagen
 * (Ajustar, Rellenar, Estirar) tiene su propio botón y su panel ([PanelImagen]).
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
    /** La pista del vídeo que suena (−1, ninguna). */
    internaPuesta: Int,
    retrasoMs: Int,
    onRetraso: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Todas las pistas del vídeo, también las que no se enseñan. */
    todas: List<TrackInfo> = audio,
    /** Lo que se sabe del enlace, para llamar por su nombre a una pista que no dice cuál es ([EtiquetaPista.delPanel]). */
    idiomaDelEnlace: com.nuvio.tv.balootv.fuentes.Idioma? = null,
    originalEnEspanol: Boolean = false,
    contenido: com.nuvio.tv.balootv.idioma.IdiomaContenido = com.nuvio.tv.balootv.fuentes.PreferenciasAparato.contenido,
    /** En qué idioma se rodó, si se sabe: solo cuenta en versión original. */
    idiomaOriginal: String? = null,
    /** Sin subtítulos en el idioma de la aplicación, los de otros que se pueden poner a mano ([FilasSubtitulos.aMano]). */
    aMano: List<SubtituloAMano> = emptyList(),
    /** Poner una pista del vídeo de [aMano]. */
    onInterna: (Int) -> Unit = {},
    /** Aún se pregunta por los de fuera: no se sabe si los hay. */
    cargando: Boolean = false,
    /** Ninguna fuente de subtítulos ha contestado. */
    sinRespuesta: Boolean = false,
) = ConLetraElegida {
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
                .width(ANCHO_PANEL.conLetra())
                .heightIn(max = ALTO_PANEL.conLetra())
                .cristal(RoundedCornerShape(15.dp))
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // La de audio, algo más estrecha: una etiqueta larga («Castellano · E-AC-3 estéreo») parte en dos líneas en
            // vez de cortarse. La de subtítulos lleva el nombre de la fuente debajo, con todo su ancho.
            Columna(Simbolo.AUDIO, Frases.reproductor.audio, Modifier.weight(1f)) {
                // Con clave: si el filtro quita filas al llegar el idioma original, el foco sigue en la misma pista.
                val etiquetas = remember(audio, todas, textoFuente, idiomaDelEnlace, originalEnEspanol, contenido, idiomaOriginal, Frases.idioma) {
                    EtiquetaPista.delPanel(audio, todas, textoFuente, idiomaDelEnlace, originalEnEspanol, contenido, idiomaOriginal)
                }
                audio.forEachIndexed { i, pista ->
                    key(pista.index) {
                        val elegida = pista.index == audioElegido
                        FilaPanel(
                            texto = etiquetas[i],
                            elegida = elegida,
                            lineas = 2,
                            relleno = RELLENO,
                            onClick = { onAudio(pista.index) },
                            modifier = (if (elegida) Modifier.focusRequester(foco) else Modifier).onFocusChanged {
                                // Al quitar la fila puede llegar un «sin foco»: no se borra aquí, sino al ir a subtítulos.
                                if (it.isFocused) pistaEnfocada = pista.index
                            },
                        )
                    }
                }
                // Mientras llegan las pistas, el sitio de dos filas (cristal.md §9.11), del alto de una fila de una línea.
                if (audio.isEmpty()) repeat(2) { Hueco() }
            }
            Columna(Simbolo.SUBTITULOS, Frases.reproductor.subtitulos, Modifier.weight(1.2f).onFocusChanged { if (it.hasFocus) pistaEnfocada = null }) {
                if (opciones.forzados != null) {
                    FilaPanel(
                        Frases.reproductor.soloForzados, subtituloActual == EleccionSubtitulos.FORZADOS, { onSubtitulos(EleccionSubtitulos.FORZADOS) },
                        secundario = FilasSubtitulos.VIDEO, relleno = RELLENO,
                    )
                }
                // Cada fila dice de dónde sale, debajo: la del vídeo primero, luego los descargados por orden de la regla.
                val filas = FilasSubtitulos.de(opciones, contenido)
                if (opciones.completoInterno != null) {
                    FilaPanel(
                        texto = FilasSubtitulos.delVideo(opciones, contenido),
                        elegida = externoPuesto == null && internaPuesta == opciones.completoInterno.index,
                        onClick = { onSubtitulos(EleccionSubtitulos.CASTELLANO) },
                        secundario = FilasSubtitulos.VIDEO,
                        relleno = RELLENO,
                    )
                }
                filas.forEach { fila ->
                    key(fila.externo.subtitulo.url) {
                        FilaPanel(
                            texto = fila.texto,
                            elegida = externoPuesto?.url == fila.externo.subtitulo.url,
                            onClick = { onExterno(fila.externo.subtitulo) },
                            secundario = fila.origen,
                            relleno = RELLENO,
                        )
                    }
                }
                val sinNinguno = FilasSubtitulos.porQueNoHay(opciones, sinRespuesta, contenido)
                if (leyendo || cargando && sinNinguno != null) {
                    // Mientras se leen los descargados, su sitio (como las pistas de audio que aún no han llegado).
                    Hueco()
                } else if (sinNinguno != null) {
                    // Solo informa: apagada no enseña el foco, así que no lo coge.
                    FilaPanel(
                        sinNinguno.titulo, elegida = false, onClick = {}, activa = false, lineas = 2, relleno = RELLENO,
                        modifier = Modifier.focusProperties { canFocus = false },
                    )
                    sinNinguno.porque?.let {
                        Text(it, Modifier.padding(start = 8.dp, end = 8.dp, bottom = 4.dp), Color.White.copy(alpha = 0.4f), fontSize = EscalaTv.PIE_2)
                    }
                }
                val otros = FilasSubtitulos.aLaVista(aMano, leyendo, externoPuesto, internaPuesta)
                val plegados = FilasSubtitulos.seOfrecenPlegados(contenido)
                if (!plegados) FilasAMano(otros, externoPuesto, internaPuesta, onInterna, onExterno)
                FilaPanel(
                    Frases.reproductor.desactivados,
                    subtituloActual == EleccionSubtitulos.DESACTIVADOS && aMano.none { it.puesto(externoPuesto, internaPuesta) },
                    { onSubtitulos(EleccionSubtitulos.DESACTIVADOS) },
                    relleno = RELLENO,
                    modifier = if (audio.none { it.index == audioElegido }) Modifier.focusRequester(foco) else Modifier,
                )
                if (plegados && otros.isNotEmpty()) {
                    // Plegados cada vez que se abre, salvo si uno de ellos es el que está puesto. Debajo de «Desactivados», para que al
                    // desplegarlos no se mueva nada de lo de arriba.
                    val puesto = otros.any { it.puesto(externoPuesto, internaPuesta) }
                    var desplegados by remember(puesto) { mutableStateOf(puesto) }
                    FilaPlegada(
                        if (desplegados) Frases.reproductor.ocultarOtrosIdiomas else Frases.reproductor.verOtrosIdiomas,
                        onClick = { desplegados = !desplegados },
                    )
                    if (desplegados) FilasAMano(otros, externoPuesto, internaPuesta, onInterna, onExterno)
                }
                if (subtituloActual != EleccionSubtitulos.DESACTIVADOS) FilaRetraso(retrasoMs, onRetraso)
            }
        }
    }
}

/** Los subtítulos de otros idiomas que solo se ponen a mano. */
@Composable
private fun FilasAMano(
    filas: List<SubtituloAMano>, externoPuesto: Subtitle?, internaPuesta: Int, onInterna: (Int) -> Unit, onExterno: (Subtitle) -> Unit,
) = filas.forEach { s ->
    key(s.pista?.index ?: s.externo?.url) {
        FilaPanel(
            texto = s.texto,
            elegida = s.puesto(externoPuesto, internaPuesta),
            onClick = { s.pista?.let { onInterna(it.index) } ?: s.externo?.let(onExterno) },
            secundario = s.origen,
            relleno = RELLENO,
        )
    }
}

/** Un tercio del ancho de la pantalla de la tele (960 dp). */
internal val ANCHO_PANEL = 320.dp

/** La mitad del alto de la pantalla de la tele (540 dp). */
internal val ALTO_PANEL = 270.dp

/** Filas más juntas que en el resto de paneles: el panel tapa menos imagen. */
private val RELLENO = PaddingValues(horizontal = 8.dp, vertical = 4.dp)

/** Una fila que aún no ha llegado: una barra quieta del alto de una fila de una línea. */
@Composable
private fun Hueco() {
    Box(Modifier.fillMaxWidth().height(23.dp.conLetra()).padding(horizontal = 8.dp, vertical = 5.dp)
        .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)))
}

/**
 * Cómo llena la imagen la pantalla (Ajustar, Rellenar, Estirar), en un panel pequeño propio que abre su botón de la
 * barra. Lo elegido vale también para lo siguiente que se vea. El foco entra en lo que está puesto.
 */
@Composable
fun PanelImagen(imagen: AspectMode, onImagen: (AspectMode) -> Unit, modifier: Modifier = Modifier) = ConLetraElegida {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 50.dp, bottom = 115.dp)
                .width(170.dp.conLetra())
                .cristal(RoundedCornerShape(15.dp))
                .padding(10.dp),
        ) {
            Columna(Simbolo.IMAGEN, Frases.reproductor.imagen, Modifier) {
                AspectMode.entries.forEach { modo ->
                    FilaPanel(
                        modo.nombre, modo == imagen, { onImagen(modo) }, relleno = RELLENO,
                        modifier = if (modo == imagen) Modifier.focusRequester(foco) else Modifier,
                    )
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
        relleno = RELLENO,
        modifier = Modifier
            .padding(top = 4.dp)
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
        FilaPanel(Frases.reproductor.restablecer, elegida = false, relleno = RELLENO, onClick = {
            runCatching { sincronizar.requestFocus() }
            onRetraso(0)
        })
    }
}

@Composable
private fun Columna(simbolo: Simbolo, titulo: String, modifier: Modifier, contenido: @Composable () -> Unit) {
    // Con tope de alto, cada columna se desplaza por dentro: el foco trae a la vista la fila enfocada.
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        // La cabecera es su icono; las opciones siguen en palabras.
        Icono(simbolo, 18.dp.conLetra(), Modifier.padding(start = 9.dp, bottom = 2.dp), Color.White.copy(alpha = 0.5f), titulo)
        contenido()
    }
}
