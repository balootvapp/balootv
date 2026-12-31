package com.nuvio.tv.balootv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.catalogo.CatalogoBalooTV
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.acciones.ObjetivoAccion
import com.nuvio.tv.balootv.ui.acciones.rememberMenuTitulo
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.LocalEscalaLetra
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.ELEGIDO
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.FilaCarteles
import com.nuvio.tv.balootv.ui.componentes.Icono
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.tamanoIcono
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import com.nuvio.tv.balootv.ui.movimiento.Movimiento
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.theme.InterFamily
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Busca en TMDB en el idioma del contenido (catálogo de BalooTV) mientras se escribe; ver [MotorBusqueda]. */
@HiltViewModel
class BuscarViewModel @Inject constructor(
    catalogo: CatalogoBalooTV,
    almacen: com.nuvio.tv.balootv.ajustes.AlmacenAvanzado,
    cambioDeContenido: com.nuvio.tv.balootv.fuentes.CambioDeContenido,
) : ViewModel() {
    private val motor = MotorBusqueda(
        viewModelScope, catalogo::buscarTitulos, cache = MotorBusqueda.CACHE_BUSQUEDA, contenido = PreferenciasAparato.region,
    )

    init {
        viewModelScope.launch { cambioDeContenido.region.collect(motor::enContenido) }
    }

    val estado: StateFlow<EstadoBusqueda> = motor.estado

    /** Ajustes › Configuración avanzada › Teclado del buscador: se escribe con el teclado de Android en vez del propio. */
    val tecladoAndroid: StateFlow<Boolean> = almacen.tecladoAndroid

    /** El resultado abierto, para devolverle el foco al volver de la ficha. */
    val vuelta = VueltaFoco()

    fun pulsar(tecla: String) = escribir(TecladoQwerty.pulsar(estado.value.texto, tecla))

    fun escribir(texto: String) = motor.escribir(texto)
}

private val PILDORA = RoundedCornerShape(20.dp)
private val TECLA = RoundedCornerShape(6.dp)
/** Teclas de 52 × 60 px en la tele, con la letra en Cuerpo (29 px): las diez columnas caben en un tercio de la pantalla. */
private val ANCHO_TECLA = 26.dp
private val ALTO_TECLA = 30.dp
private val HUECO_TECLA = 4.dp
/** Ancho de la columna izquierda (lo escrito, el teclado y las sugerencias): 296 dp, el 31 % de la pantalla. */
internal val ANCHO_COLUMNA = ANCHO_TECLA * TecladoQwerty.COLUMNAS + HUECO_TECLA * (TecladoQwerty.COLUMNAS - 1)
private val MARGEN_IZQUIERDO = 28.dp
private val MARGEN_ARRIBA = 22.dp
/** Lo que ocupa el teclado, con su margen: donde empiezan los resultados mientras está a la vista. */
private val COLUMNA = MARGEN_IZQUIERDO + ANCHO_COLUMNA
/** Letras que caben en la barra con el texto en Normal. */
private const val MAX_BARRA = 30

/** Dónde estuvo el foco por última vez, para no perderlo cuando cambia lo que hay debajo. */
private enum class Zona { TECLADO, SUGERENCIAS, RESULTADOS, BARRA }

/**
 * Buscar: a la izquierda, en una columna estrecha, lo escrito, el teclado propio y debajo unas sugerencias de títulos
 * ([Sugerencias], de lo que ya ha llegado); a la derecha, los resultados mientras se escribe, en filas de carteles
 * pequeños, Películas, Series y Anime en ese orden y las tres a la vista. Derecha desde el borde del teclado o desde
 * una sugerencia pasa a los resultados (a la fila de la que se salió); Izquierda desde los resultados vuelve a la
 * última tecla, y Atrás y Arriba desde la primera fila también. Una sugerencia rellena la búsqueda con su título.
 *
 * Al pasar a los resultados, el teclado se recoge por la izquierda y los carteles crecen al tamaño del resto de la app
 * ([ReglaBuscar]); al volver al teclado, reaparece con lo escrito.
 *
 * Con el teclado de Android (Ajustes › Configuración avanzada › Teclado del buscador), la misma columna sin el teclado propio: la barra y las
 * sugerencias. OK convierte la barra en un campo de texto y abre el del sistema.
 */
@Composable
fun BuscarScreen(onVolver: () -> Unit, onAbrir: (MetaPreview) -> Unit, viewModel: BuscarViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsState()
    val tecladoAndroid by viewModel.tecladoAndroid.collectAsState()
    val barra = remember { FocusRequester() }
    // Lo dictado se escribe en la barra y se busca como lo tecleado.
    val dictado = rememberDictado(viewModel::escribir)
    val teclas = TecladoQwerty.teclas(dictado.disponible)
    val focosTeclas = remember { teclas.associate { it.texto to FocusRequester() } }
    val focosSugerencias = remember { List(Sugerencias.MAXIMO) { FocusRequester() } }
    val focosFilas = remember { Resultados.Seccion.entries.associateBy({ it.name }) { FocusRequester() } }
    val lista = rememberLazyListState()
    // La barra hecha campo de texto para el teclado de Android (solo mientras se escribe: ver CampoAndroid).
    var editando by remember { mutableStateOf(false) }
    // La última tecla enfocada y la última fila de resultados, para volver a ellas (también al volver de una ficha).
    var ultima by rememberSaveable { mutableStateOf("q") }
    var filaActual by rememberSaveable { mutableStateOf<String?>(null) }
    var zona by remember { mutableStateOf(Zona.TECLADO) }
    var sugerenciaActual by remember { mutableIntStateOf(0) }
    var hayFoco by remember { mutableStateOf(false) }
    // El teclado recogido. Al volver de una ficha lo está desde el principio: el foco va a su cartel.
    var recogido by remember { mutableStateOf(viewModel.vuelta.activa) }
    val avance = animateFloatAsState(if (recogido) 1f else 0f, Movimiento.desplazamiento, label = "teclado")
    val ambito = rememberCoroutineScope()
    val sugerencias = remember(estado.peliculas, estado.series, estado.texto) {
        Sugerencias.de(estado.peliculas, estado.series, estado.texto)
    }

    fun alTeclado(): Boolean = runCatching {
        if (viewModel.tecladoAndroid.value) barra.requestFocus() else focosTeclas.getValue(ultima).requestFocus()
    }.getOrDefault(false)

    /** La fila de resultados a la que va el foco, con su puesto: la última en la que estuvo o, si ya no está, la primera. */
    fun filaDestino(): IndexedValue<String>? {
        val secciones = viewModel.estado.value.grupos.map { it.seccion.name }.withIndex()
        return secciones.firstOrNull { it.value == filaActual } ?: secciones.firstOrNull()
    }

    fun enfocarResultados(): Boolean {
        val fila = filaDestino() ?: return false
        return runCatching { focosFilas.getValue(fila.value).requestFocus() }.getOrDefault(false)
    }

    /** Como [enfocarResultados], tras colocarse la lista. Con carteles grandes la última fila puede no estar aún en ella. */
    suspend fun irAResultados(): Boolean {
        repeat(2) { withFrameNanos { } }
        val fila = filaDestino() ?: return false
        if (lista.layoutInfo.visibleItemsInfo.none { it.index == fila.index }) {
            lista.scrollToItem(fila.index)
            withFrameNanos { }
        }
        return enfocarResultados()
    }

    /**
     * Recoge el teclado y, con los resultados ya en su sitio nuevo, les da el foco: así la lista se coloca con las
     * medidas buenas. False si no hay resultados.
     */
    fun aResultados(): Boolean {
        if (viewModel.estado.value.grupos.isEmpty()) return false
        if (!recogido) {
            recogido = true
            ambito.launch {
                // Mientras tanto se han podido ir los resultados: el foco sigue en el teclado, que vuelve.
                if (!irAResultados()) recogido = false
            }
        } else {
            enfocarResultados()
        }
        return true
    }

    fun conTeclado(z: Zona) { zona = z; recogido = false }

    BackHandler(onBack = onVolver)
    // Atrás desde los resultados o las sugerencias vuelve al teclado; desde el teclado, sale.
    BackHandler(enabled = zona == Zona.RESULTADOS || zona == Zona.SUGERENCIAS) { alTeclado() }
    RecordarAlSalir(viewModel.vuelta)
    LaunchedEffect(Unit) {
        if (!viewModel.vuelta.activa) {
            withFrameNanos { }
            alTeclado()
        }
        // Al volver de una ficha, si el resultado ya no está, el foco va al teclado.
        delay(700)
        if (!hayFoco) {
            viewModel.vuelta.cumplida()
            alTeclado()
        }
    }
    // Si las sugerencias encogen bajo el foco (se ha elegido una, o ha llegado otra respuesta), el foco pasa a la última
    // que queda, o al teclado si no queda ninguna: que nunca se quede sin sitio.
    LaunchedEffect(sugerencias) {
        withFrameNanos { }
        if (hayFoco || zona != Zona.SUGERENCIAS) return@LaunchedEffect
        if (sugerencias.isEmpty()) alTeclado()
        else runCatching { focosSugerencias[minOf(sugerenciaActual, sugerencias.lastIndex)].requestFocus() }
    }

    // Lo mismo si llega otra respuesta con el foco ya en los resultados y se lleva el cartel enfocado: con el teclado
    // recogido no quedaría nada que mover.
    LaunchedEffect(estado.grupos) {
        if (zona != Zona.RESULTADOS) return@LaunchedEffect
        repeat(2) { withFrameNanos { } }
        if (!hayFoco && !viewModel.vuelta.activa && !irAResultados()) alTeclado()
    }

    ConRitmo(Modifier.fillMaxSize().onFocusChanged { hayFoco = it.hasFocus }) {
        Box(Modifier.fillMaxSize().padding(top = MARGEN_ARRIBA)) {
            ConLetraElegida { Column(
                // Recogido sigue ahí, justo fuera de la pantalla: Izquierda desde los resultados lo encuentra.
                Modifier.graphicsLayer { translationX = -COLUMNA.toPx() * avance.value; alpha = 1f - avance.value }
                    .padding(start = MARGEN_IZQUIERDO).width(ANCHO_COLUMNA)
                    .focusProperties {
                        // Desde los resultados solo se entra por la izquierda, y se cae en la última tecla (no en la
                        // que quede a la altura de la fila); por arriba o por abajo, no se entra.
                        onEnter = {
                            when (requestedFocusDirection) {
                                FocusDirection.Left -> alTeclado()
                                FocusDirection.Enter -> Unit
                                else -> cancelFocusChange()
                            }
                        }
                    }
                    .focusGroup(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val campo = Modifier.fillMaxWidth().focusRequester(barra).onFocusChanged { if (it.hasFocus) conTeclado(Zona.BARRA) }
                when {
                    !tecladoAndroid -> Campo(estado.texto, if (dictado.escuchando) Dictado.ESCUCHANDO else dictado.aviso)
                    editando -> CampoAndroid(estado.texto, viewModel::escribir, onFin = { editando = false }, onBuscar = ::aResultados, campo)
                    else -> Barra(estado.texto, campo) { editando = true }
                }
                if (!tecladoAndroid) {
                    Teclado(
                        teclas, dictado.disponible, focosTeclas, ultima, dictado.escuchando,
                        onFoco = { ultima = it; conTeclado(Zona.TECLADO) },
                        onPulsar = { if (it == TecladoQwerty.VOZ) dictado.escuchar() else viewModel.pulsar(it) },
                        abajo = { if (sugerencias.isNotEmpty()) focosSugerencias[0] else FocusRequester.Cancel },
                    )
                }
                ListaSugerencias(
                    sugerencias, focosSugerencias,
                    onFoco = { sugerenciaActual = it; conTeclado(Zona.SUGERENCIAS) },
                    onElegir = { titulo ->
                        viewModel.escribir(titulo)
                        // El título elegido pasa a ser la primera sugerencia: el foco va con él.
                        runCatching { focosSugerencias[0].requestFocus() }
                    },
                )
            } }
            ListaResultados(
                estado, viewModel, onAbrir, lista, focosFilas, recogido,
                onFila = { filaActual = it; zona = Zona.RESULTADOS; recogido = true },
                entrar = {
                    if (recogido) enfocarResultados()
                    else { aResultados(); false }
                },
                volver = { alTeclado() },
                modifier = Modifier.padding(start = if (recogido) 0.dp else COLUMNA).graphicsLayer {
                    val escala = ReglaBuscar.escala(recogido, avance.value)
                    transformOrigin = TransformOrigin(0f, 0f)
                    scaleX = escala
                    scaleY = escala
                    translationX = ReglaBuscar.desplazamiento(recogido, avance.value, COLUMNA).toPx()
                },
            )
        }
    }
}

/**
 * Lo escrito con el teclado propio, sobre el teclado (no se enfoca: se escribe con las teclas). Mientras se dicta, o
 * un rato después si algo falla, el [aviso] del dictado en su lugar.
 */
@Composable
internal fun Campo(texto: String, aviso: String?) {
    Box(
        Modifier.fillMaxWidth()
            .background(Color(0x9928282C), PILDORA)
            .border(BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f)), PILDORA),
    ) {
        ContenidoBarra {
            if (aviso != null) Text(aviso, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            else TextoBarra(texto, Frases.buscar.queSeBusca)
        }
    }
}

@Composable
private fun TextoBarra(texto: String, vacio: String) {
    // Lo último escrito se ve siempre: si no cabe, se corta por el principio.
    val caben = (MAX_BARRA / LocalEscalaLetra.current).toInt()
    Text(
        when {
            texto.isEmpty() -> vacio
            texto.length > caben -> "…" + texto.takeLast(caben - 1)
            else -> texto
        },
        fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.Medium, maxLines = 1,
        color = if (texto.isEmpty()) Color.White.copy(alpha = 0.45f) else Color.White,
    )
}

/** La barra con el teclado de Android: enseña lo escrito y OK la convierte en campo de texto ([CampoAndroid]). */
@Composable
internal fun Barra(texto: String, modifier: Modifier, vacio: String = Frases.buscar.queSeBusca, onOk: () -> Unit) {
    var enfocada by remember { mutableStateOf(false) }
    Surface(
        onClick = onOk,
        modifier = modifier.onFocusChanged { enfocada = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(PILDORA),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color(0x9928282C), contentColor = Color.White,
            focusedContainerColor = Color.White.copy(alpha = 0.16f), focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(0.5.dp, Color.White.copy(alpha = 0.2f)), shape = PILDORA),
            focusedBorder = Border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)), shape = PILDORA),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) {
        ContenidoBarra { TextoBarra(texto, if (enfocada) Frases.buscar.pulsaParaEscribir else vacio) }
    }
}

@Composable
private fun ContenidoBarra(contenido: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(13.dp.conLetra()))
        Box(Modifier.weight(1f)) { contenido() }
    }
}

private fun esOk(k: Key) = k == Key.DirectionCenter || k == Key.Enter || k == Key.NumPadEnter

/**
 * Las teclas de [TecladoQwerty] ([teclas], con el micrófono si [voz]), con el foco movido según sus filas y columnas.
 * A la derecha de la última columna, los resultados (los busca la pantalla); bajo la última fila, la primera
 * sugerencia ([abajo]). Mantener OK en borrar sigue borrando. Mientras se dicta ([escuchando]), el micrófono se queda
 * marcado.
 */
@Composable
internal fun Teclado(
    teclas: List<TecladoQwerty.Tecla>, voz: Boolean, focos: Map<String, FocusRequester>, ultima: String, escuchando: Boolean,
    onFoco: (String) -> Unit, onPulsar: (String) -> Unit, abajo: () -> FocusRequester,
) {
    // La columna que lleva el foco al subir y bajar (ver TecladoQwerty.columnaEn).
    var columna by remember { mutableIntStateOf(teclas.first { it.texto == ultima }.columna) }
    Column(verticalArrangement = Arrangement.spacedBy(HUECO_TECLA)) {
        for (f in 0 until TecladoQwerty.numeroFilas) {
            Row(horizontalArrangement = Arrangement.spacedBy(HUECO_TECLA)) {
                for (t in teclas.filter { it.fila == f }) {
                    Tecla(
                        t, voz, focos, columna, abajo, marcada = escuchando && t.texto == TecladoQwerty.VOZ,
                        onFoco = { columna = TecladoQwerty.columnaEn(t, columna); onFoco(t.texto) },
                        onPulsar = onPulsar,
                    )
                }
            }
        }
    }
}

@Composable
private fun Tecla(
    t: TecladoQwerty.Tecla, voz: Boolean, focos: Map<String, FocusRequester>, columna: Int, abajo: () -> FocusRequester,
    marcada: Boolean, onFoco: () -> Unit, onPulsar: (String) -> Unit,
) {
    fun ir(d: TecladoQwerty.Direccion) = TecladoQwerty.vecina(t, d, columna, voz)?.let { focos.getValue(it.texto) }
    val ancho = ANCHO_TECLA * t.ancho + HUECO_TECLA * (t.ancho - 1)
    val numero = t.texto.length == 1 && t.texto[0].isDigit()
    Surface(
        onClick = { onPulsar(t.texto) },
        modifier = Modifier
            .focusRequester(focos.getValue(t.texto))
            .onFocusChanged { if (it.isFocused) onFoco() }
            .focusProperties {
                up = ir(TecladoQwerty.Direccion.ARRIBA) ?: FocusRequester.Cancel
                down = ir(TecladoQwerty.Direccion.ABAJO) ?: abajo()
                left = ir(TecladoQwerty.Direccion.IZQUIERDA) ?: FocusRequester.Cancel
                // Fuera del teclado por la derecha, a los resultados: la pantalla lleva a la fila de la que se salió.
                right = ir(TecladoQwerty.Direccion.DERECHA) ?: FocusRequester.Default
            }
            .then(
                if (t.texto != TecladoQwerty.BORRAR) Modifier else Modifier.onPreviewKeyEvent { e ->
                    // OK mantenido llega repetido: cada repetición borra una letra más.
                    val repetido = esOk(e.key) && e.type == KeyEventType.KeyDown && e.nativeKeyEvent.repeatCount > 0
                    if (repetido) onPulsar(TecladoQwerty.BORRAR)
                    repetido
                },
            )
            .size(ancho, ALTO_TECLA),
        shape = ClickableSurfaceDefaults.shape(TECLA),
        colors = ClickableSurfaceDefaults.colors(
            // Marcada (el micrófono mientras escucha): el cristal de lo elegido sin foco.
            containerColor = if (marcada) ELEGIDO else Color.White.copy(alpha = if (numero) 0.07f else 0.11f),
            contentColor = Color.White.copy(alpha = if (numero) 0.8f else 0.92f),
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        // Las anchas crecen menos: ninguna crece más que el hueco que la separa de la de al lado.
        scale = ClickableSurfaceDefaults.scale(focusedScale = minOf(1.1f, 1f + HUECO_TECLA.value * 2 / ancho.value)),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (t.texto) {
                TecladoQwerty.BORRAR -> Icono(Simbolo.BORRAR, tamanoIcono(EscalaTv.CUERPO), descripcion = Frases.buscar.borrar)
                TecladoQwerty.ESPACIO -> Icono(Simbolo.ESPACIO, tamanoIcono(EscalaTv.CUERPO), descripcion = Frases.buscar.espacio)
                TecladoQwerty.VOZ -> Icono(Simbolo.MICROFONO, tamanoIcono(EscalaTv.CUERPO), descripcion = Frases.buscar.dictar)
                TecladoQwerty.BORRAR_TODO -> Text(Frases.buscar.borrarTodo, fontSize = EscalaTv.PIE_1, fontWeight = FontWeight.SemiBold)
                else -> Text(t.texto, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * Las sugerencias, en texto, una por línea. El foco va por posición (la primera, la segunda…), así que cuando cambian
 * los títulos se queda donde estaba. Derecha pasa a los resultados; Arriba desde la primera, al teclado.
 */
@Composable
internal fun ListaSugerencias(
    sugerencias: List<String>, focos: List<FocusRequester>, onFoco: (Int) -> Unit, onElegir: (String) -> Unit,
) {
    Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        sugerencias.forEachIndexed { i, titulo ->
            Surface(
                onClick = { onElegir(titulo) },
                modifier = Modifier.fillMaxWidth()
                    .focusRequester(focos[i])
                    .onFocusChanged { if (it.isFocused) onFoco(i) }
                    .focusProperties {
                        left = FocusRequester.Cancel
                        if (i == sugerencias.lastIndex) down = FocusRequester.Cancel
                    },
                shape = ClickableSurfaceDefaults.shape(TECLA),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = Color.Transparent, contentColor = Color.White.copy(alpha = 0.7f),
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
            ) {
                Text(
                    titulo, Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * La barra hecha campo de texto, con el teclado de Android. Solo existe mientras se escribe: se crea al pulsar OK en
 * la barra, pide el foco y abre el teclado del sistema, y al perder el foco vuelve a ser la barra ([onFin]). Así,
 * volver a la barra con el mando no abre el teclado (un campo de texto lo abría al enfocarse y se cerraba después:
 * asomaba y se escondía). «Buscar» en el teclado lo cierra y pasa a los resultados ([onBuscar]), igual que Derecha al
 * final de lo escrito.
 */
@Composable
internal fun CampoAndroid(
    texto: String, onTexto: (String) -> Unit, onFin: () -> Unit, onBuscar: () -> Boolean, modifier: Modifier, vacio: String = Frases.buscar.queSeBusca,
) {
    val teclado = LocalSoftwareKeyboardController.current
    val foco = LocalFocusManager.current
    val propio = remember { FocusRequester() }
    var tuvoFoco by remember { mutableStateOf(false) }
    var valor by remember { mutableStateOf(TextFieldValue(texto, TextRange(texto.length))) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { propio.requestFocus() }
        teclado?.show()
    }
    BasicTextField(
        value = valor,
        onValueChange = { valor = it; onTexto(it.text) },
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = EscalaTv.LLAMADA.conLetra(), fontWeight = FontWeight.Medium, fontFamily = InterFamily),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onSearch = { teclado?.hide(); onBuscar() }),
        modifier = modifier
            .focusRequester(propio)
            .onFocusChanged { if (it.isFocused) tuvoFoco = true else if (tuvoFoco) onFin() }
            .onPreviewKeyEvent { e ->
                // OK con el teclado cerrado (se cerró con Atrás) lo vuelve a abrir.
                val ok = esOk(e.key)
                if (ok && e.type == KeyEventType.KeyDown) teclado?.show()
                // Derecha al final de lo escrito pasa a los resultados (antes, mueve el cursor).
                val derecha = e.key == Key.DirectionRight && valor.selection.collapsed && valor.selection.end == valor.text.length
                if (derecha && e.type == KeyEventType.KeyDown) onBuscar()
                // El campo se queda Arriba y Abajo para mover el cursor (en una línea no hace nada): se pasan al foco,
                // o no se llegaría a las sugerencias.
                val vertical = when (e.key) {
                    Key.DirectionDown -> FocusDirection.Down
                    Key.DirectionUp -> FocusDirection.Up
                    else -> null
                }
                if (vertical != null && e.type == KeyEventType.KeyDown) foco.moveFocus(vertical)
                ok || derecha || vertical != null
            }
            .background(Color.White.copy(alpha = 0.16f), PILDORA)
            .border(1.5.dp, Color.White.copy(alpha = 0.9f), PILDORA),
        decorationBox = { interior ->
            ContenidoBarra {
                if (valor.text.isEmpty()) Text(vacio, fontSize = EscalaTv.LLAMADA, color = Color.White.copy(alpha = 0.4f))
                interior()
            }
        },
    )
}

/**
 * Los resultados en orden fijo: con el teclado a la vista, carteles pequeños para que se vean las tres secciones a la
 * vez; [recogido], al tamaño de toda la app. Solo se entra por la derecha (desde el teclado o una sugerencia): [entrar]
 * lleva a la fila de la que se salió, y devuelve false si el foco no se mueve todavía. Arriba desde la primera fila
 * llama a [volver]. Si cambian las secciones y el foco no está en ellas, la lista vuelve arriba.
 */
@Composable
private fun ListaResultados(
    estado: EstadoBusqueda, viewModel: BuscarViewModel, onAbrir: (MetaPreview) -> Unit,
    lista: LazyListState, focosFilas: Map<String, FocusRequester>, recogido: Boolean, onFila: (String) -> Unit, entrar: () -> Boolean,
    volver: () -> Unit, modifier: Modifier,
) {
    val abrirMenu = rememberMenuTitulo()
    var conFoco by remember { mutableStateOf(false) }
    val secciones = estado.grupos.map { it.seccion }
    // Al volver de una ficha la lista se queda donde estaba: el cartel que recibe el foco tiene que seguir en ella.
    LaunchedEffect(secciones) { if (!conFoco && !viewModel.vuelta.activa) lista.requestScrollToItem(0) }
    Box(
        modifier.fillMaxSize()
            .focusProperties {
                onEnter = {
                    when (requestedFocusDirection) {
                        FocusDirection.Right -> if (!entrar()) cancelFocusChange()
                        FocusDirection.Enter -> Unit
                        else -> cancelFocusChange()
                    }
                }
            }
            .focusGroup(),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().onFocusChanged { conFoco = it.hasFocus },
            state = lista, contentPadding = PaddingValues(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(estado.grupos, key = { _, it -> it.seccion.name }) { i, (seccion, items) ->
                val clave = seccion.name
                FilaCarteles(
                    seccion.titulo, items, onFoco = {},
                    onClick = { viewModel.vuelta.abrir(clave, it.id); onAbrir(it) },
                    modifier = Modifier.focusRequester(focosFilas.getValue(clave)).onFocusChanged { if (it.hasFocus) onFila(clave) }
                        .onKeyEvent { e ->
                            val arriba = i == 0 && e.key == Key.DirectionUp && e.type == KeyEventType.KeyDown
                            // Con la tecla mantenida se para en la primera fila, sin seguir hasta el teclado.
                            if (arriba && e.nativeKeyEvent.repeatCount == 0) volver()
                            arriba
                        },
                    onMantener = { abrirMenu(ObjetivoAccion.de(it)) },
                    vuelta = viewModel.vuelta, claveVuelta = clave,
                    proporcion = ReglaBuscar.proporcion(recogido), margen = ReglaBuscar.margen(recogido), esperaEstilo = true,
                )
            }
        }
        if (estado.sinResultados) Text(
            Frases.buscar.sinResultados(estado.texto.trim()),
            Modifier.fillMaxWidth().padding(top = 60.dp), color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center,
        )
    }
}
