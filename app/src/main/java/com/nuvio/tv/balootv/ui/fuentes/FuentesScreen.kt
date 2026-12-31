package com.nuvio.tv.balootv.ui.fuentes

import android.view.KeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import com.nuvio.tv.balootv.textos.Frases
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nuvio.tv.R
import com.nuvio.tv.balootv.ajustes.FONDO
import com.nuvio.tv.balootv.ajustes.FilaAddon
import com.nuvio.tv.balootv.fuentes.Comprobacion
import com.nuvio.tv.balootv.fuentes.ComprobacionFuente
import com.nuvio.tv.balootv.fuentes.GuiaFuentes
import com.nuvio.tv.balootv.fuentes.NombresPropios
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.BotonIcono
import com.nuvio.tv.balootv.ui.componentes.ConDesplegables
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.Desplegable
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.EtiquetaGrupo
import com.nuvio.tv.balootv.ui.componentes.FilaPanel
import com.nuvio.tv.balootv.ui.componentes.GrupoAjustes
import com.nuvio.tv.balootv.ui.componentes.LetraQueCabe
import com.nuvio.tv.balootv.ui.componentes.LocalEscalaLetra
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.alPrincipioTrasEnfocar
import com.nuvio.tv.balootv.ui.componentes.conLetra

/** Cómo se añade una fuente (nunca cuáles: BalooTV no recomienda ninguna). */
val GUIA_FUENTES: String get() = Frases.fuentes.guia

/**
 * Qué es una fuente de subtítulos y cómo se añade, sin nombrar ninguna (ni addon, ni proveedor, ni web): lo que se
 * publica no las nombra y BalooTV no recomienda ninguna.
 */
val GUIA_SUBTITULOS: String get() = Frases.contenido.guiaSubtitulos

/** «Pega aquí las direcciones de tus fuentes», bajo la explicación de las fuentes (aquí y en el primer arranque). */
@Composable
fun LineaGuiaFuentes(modifier: Modifier = Modifier, texto: String = GuiaFuentes.linea) {
    Text(texto, modifier, color = Color.White, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
}

/**
 * La pantalla de fuentes: la de enlaces (Ajustes › Fuentes, o desde una ficha sin fuentes) o, con [modo]
 * [ModoFuentes.SUBTITULOS], la de subtítulos (Ajustes › Configuración avanzada).
 */
@Composable
fun FuentesScreen(onVolver: () -> Unit, modo: ModoFuentes = ModoFuentes.ENLACES, viewModel: FuentesViewModel = hiltViewModel()) {
    BackHandler { onVolver() }
    ConLetraElegida { ConDesplegables(Modifier.fillMaxSize().background(Color.Black).background(FONDO)) {
        Text(
            modo.titulo,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
            color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold,
        )
        Row(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 100.dp)) {
            ColumnaGuia(modo)
            Spacer(Modifier.width(60.dp))
            ContenidoFuentes(viewModel, Modifier.fillMaxWidth(), modo = modo, conVista = modo == ModoFuentes.ENLACES, conNombres = true)
        }
    } }
}

/** La izquierda de Fuentes: el icono de la app y cómo se añade una. */
@Composable
internal fun ColumnaGuia(modo: ModoFuentes) {
    Column(
        Modifier.width(350.dp).padding(top = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        // Con la letra más grande, el icono deja sitio a la guía, que es larga y se lee entera.
        val normal = LocalEscalaLetra.current == 1f
        Image(
            painterResource(R.drawable.balootv_banner_vector),
            contentDescription = "BalooTV",
            modifier = (if (normal) Modifier.size(280.dp, 158.dp) else Modifier.size(200.dp, 113.dp)).clip(RoundedCornerShape(15.dp)),
        )
        LetraQueCabe(262.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
                val subtitulos = modo == ModoFuentes.SUBTITULOS
                Text(if (subtitulos) GUIA_SUBTITULOS else GUIA_FUENTES, color = Color.White.copy(alpha = 0.65f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center)
                LineaGuiaFuentes(texto = if (subtitulos) GuiaFuentes.lineaSubtitulos else GuiaFuentes.linea)
            }
        }
    }
}

/**
 * Añadir (QR para el móvil y escribir con el mando), lo que pasó con lo último que se envió y la lista de fuentes
 * para quitarlas. Lo usa también el primer arranque. La página del móvil vive mientras esto se ve.
 */
/** El código QR y, a su lado, la dirección para quien no pueda escanearlo. Va dentro de una fila. */
@Composable
internal fun EnlaceParaElMovil(e: EnlaceMovil) {
    Image(e.qr.asImageBitmap(), contentDescription = Frases.fuentes.codigoQr, modifier = Modifier.size(170.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(Frases.fuentes.escaneaOEntra, color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
        DireccionMovil(e.direccion)
        Text(Frases.fuentes.unSoloEnvio, color = Color.White.copy(alpha = 0.55f), fontSize = EscalaTv.PIE_1)
    }
}

/**
 * La dirección que se copia a mano en el móvil. No cabe en una línea junto al código, y dejada a su aire se partía entre la
 * máquina y el puerto: va en dos, partida detrás de la barra ([DireccionEnLineas]), y si la primera no cabe a lo ancho la
 * letra baja lo justo, sin pasar del mínimo de la escala. No se pinta hasta saber con qué tamaño cabe.
 */
@Composable
private fun DireccionMovil(direccion: String) {
    val lineas = remember(direccion) { DireccionEnLineas.de(direccion) }
    val escala = LocalEscalaLetra.current
    val minimo = EscalaTv.PIE_2.value / escala
    var tamano by remember(lineas, escala) { mutableStateOf(EscalaTv.LLAMADA) }
    var cabe by remember(lineas, escala) { mutableStateOf(false) }
    Text(
        // Tres líneas por si ni con la letra más pequeña cabe: antes partida de más que sin el código.
        lineas, color = Color.White, fontSize = tamano, fontWeight = FontWeight.SemiBold, lineHeight = tamano * INTERLINEADO_DIRECCION, maxLines = 3,
        modifier = Modifier.drawWithContent { if (cabe) drawContent() },
        onTextLayout = { medida ->
            val pide = medida.multiParagraph.maxIntrinsicWidth
            if (medida.lineCount > 2 && tamano.value > minimo && pide > 0f) {
                val justo = tamano.value * medida.layoutInput.constraints.maxWidth / pide * 0.99f
                tamano = justo.coerceIn(minimo, tamano.value - 0.25f).sp
            } else {
                cabe = true
            }
        },
    )
}

/** El interlineado de [EscalaTv.LLAMADA] (38 px para 31), que la letra conserva al bajar. */
private const val INTERLINEADO_DIRECCION = 38f / 31f

/** Dónde se parte la dirección del móvil: detrás de la barra que separa la máquina y el puerto del código. */
internal object DireccionEnLineas {
    fun de(direccion: String): String {
        val barra = direccion.indexOf('/', startIndex = direccion.indexOf("://").let { if (it < 0) 0 else it + 3 })
        return if (barra < 0 || barra == direccion.lastIndex) direccion else direccion.substring(0, barra + 1) + "\n" + direccion.substring(barra + 1)
    }
}

@Composable
fun ContenidoFuentes(
    viewModel: FuentesViewModel,
    modifier: Modifier = Modifier,
    enfocarAlEntrar: Boolean = true,
    modo: ModoFuentes = ModoFuentes.ENLACES,
    /** Al final, «Cómo mostrar los enlaces» con su vista previa (Ajustes › Fuentes; no en el primer arranque). */
    conVista: Boolean = false,
    /** El lápiz de «Cambiar nombre» en cada fuente (en Ajustes; no en el primer arranque). */
    conNombres: Boolean = false,
) {
    val filas by viewModel.filas.collectAsState()
    val numero by viewModel.numeroFuentes.collectAsState()
    val enlace by viewModel.enlace.collectAsState()
    val sinRed by viewModel.sinRed.collectAsState()
    val resultados by viewModel.resultados.collectAsState()
    val comprobando by viewModel.comprobando.collectAsState()
    var escribiendo by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf(TextFieldValue()) }
    var quitando by remember { mutableStateOf<String?>(null) }
    /** La fuente a la que se le está cambiando el nombre. */
    var nombrando by remember { mutableStateOf<String?>(null) }
    /** La última fuente de subtítulos movida y hacia dónde: el foco sigue en su flecha. */
    var movida by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val primera = remember { FocusRequester() }
    val campo = remember { FocusRequester() }
    // Antes de abrir la página del móvil (en el efecto de abajo), que lee el modo.
    remember(modo) { viewModel.ponerModo(modo) }

    DisposableEffect(Unit) {
        viewModel.abrirPagina()
        onDispose { viewModel.cerrarPagina() }
    }
    LaunchedEffect(Unit) { if (enfocarAlEntrar) runCatching { primera.requestFocus() } }
    LaunchedEffect(escribiendo) { if (escribiendo) runCatching { campo.requestFocus() } }

    // Al volver arriba con el mando, el foco llega a «Escribir con el mando» y la lista se movía lo justo: el QR de encima
    // quedaba cortado. Con el foco en la primera fila enfocable, la lista vuelve al principio del todo.
    val lista = rememberLazyListState()
    val ambito = rememberCoroutineScope()
    LazyColumn(modifier, state = lista, contentPadding = PaddingValues(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                val e = enlace
                if (e != null) {
                    EnlaceParaElMovil(e)
                } else {
                    Text(
                        if (sinRed) Frases.fuentes.sinRedLocal else Frases.fuentes.preparandoCodigo,
                        color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO,
                    )
                }
            }
        }
        item {
            GrupoAjustes {
                FilaPanel(
                    Frases.fuentes.escribirConElMando, elegida = false, onClick = { escribiendo = !escribiendo },
                    modifier = Modifier.focusRequester(primera).onFocusChanged { if (it.isFocused) ambito.launch { lista.alPrincipioTrasEnfocar() } },
                    tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
                )
            }
        }
        if (escribiendo) {
            item {
                CampoTexto(
                    texto, { texto = it }, pista = "https://…/manifest.json", KeyboardType.Uri,
                    onHecho = { if (texto.text.isNotBlank()) { viewModel.anadir(texto.text); texto = TextFieldValue() } }, Modifier.focusRequester(campo),
                )
            }
            item {
                GrupoAjustes {
                    FilaPanel(
                        Frases.fuentes.comprobarYAnadir, elegida = false, onClick = { if (texto.text.isNotBlank()) { viewModel.anadir(texto.text); texto = TextFieldValue() } },
                        tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
                    )
                }
            }
        }
        if (comprobando) item { Aviso(Frases.fuentes.comprobando) }
        items(resultados) { r ->
            // El aviso de la única de subtítulos ya lleva su nombre.
            val texto = ComprobacionFuente.texto(r.comprobacion)
            Aviso("${if (r.comprobacion.aceptada) "✓" else "✕"}  ${if (r.comprobacion is Comprobacion.UnicaDeSubtitulos) texto else "${r.sitio}: $texto"}")
        }
        val n = numero
        val fuentes = filas.orEmpty()
        // Con clave: si no, al salir un aviso encima cambia de posición, se crea de nuevo y se pierde el foco de la fuente.
        if (n != null || fuentes.isNotEmpty()) item(key = "fuentes") {
            val titulo = n?.let(modo::instaladas)
            Column(Modifier.padding(top = 12.dp)) {
                if (titulo != null) EtiquetaGrupo(titulo, Simbolo.FUENTES)
                // Encima de la lista y no debajo: tras la última fila no hay foco que la traiga a la pantalla.
                if (modo == ModoFuentes.SUBTITULOS && fuentes.size > 1) {
                    Text(TEXTO_ORDEN_SUBTITULOS, color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.PIE_1, modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp))
                }
                if (fuentes.isNotEmpty()) {
                    GrupoAjustes {
                        fuentes.forEach { f ->
                            key(f.baseUrl.ifBlank { f.nombre }) {
                                val alQuitar = {
                                    if (quitando == f.baseUrl) { viewModel.quitar(f); quitando = null } else quitando = f.baseUrl
                                }
                                FilaConNombre(
                                    f.takeIf { conNombres && it.baseUrl.isNotBlank() }, nombrando = nombrando == f.baseUrl,
                                    onNombrar = { quitando = null; movida = null; nombrando = if (it) f.baseUrl else null },
                                    onGuardar = { viewModel.nombrar(f, it) },
                                ) { sobreLapiz ->
                                if (modo == ModoFuentes.SUBTITULOS && fuentes.size > 1) {
                                    val i = fuentes.indexOf(f)
                                    FilaFuenteConOrden(
                                        f, sobreLapiz, confirmando = quitando == f.baseUrl, primera = i == 0, ultima = i == fuentes.lastIndex,
                                        movida = movida?.takeIf { it.first == f.baseUrl }?.second,
                                        onFoco = { if (quitando != f.baseUrl) quitando = null },
                                        // En la fila (no en una flecha), lo movido ya no manda el foco.
                                        onFila = { movida = null },
                                        onMover = { paso -> quitando = null; movida = f.baseUrl to paso; viewModel.mover(f, paso) },
                                        onClick = alQuitar,
                                    )
                                } else {
                                    FilaFuente(f, sobreLapiz, confirmando = quitando == f.baseUrl, onFoco = { if (quitando != f.baseUrl) quitando = null }, onClick = alQuitar)
                                }
                                }
                            }
                        }
                    }
                }
            }
        }
        if (conVista) vistaEnlaces(viewModel)
    }
}

@Composable
private fun FilaFuente(f: FilaAddon, sobreLapiz: Boolean, confirmando: Boolean, onFoco: () -> Unit, onClick: () -> Unit) {
    FilaPanel(
        if (confirmando) Frases.fuentes.pulsaOtraVezParaQuitar(f.nombre) else f.nombre,
        elegida = false, onClick = onClick,
        modifier = Modifier.onFocusChanged { if (it.isFocused) onFoco() },
        secundario = when {
            // Con el foco en el lápiz se dice qué hace: junto a «Subir» y «Bajar» el texto no cabe en su botón.
            sobreLapiz -> CAMBIAR_NOMBRE
            confirmando -> null
            else -> f.papel.ifEmpty { null }
        },
        lineas = 2,
        tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
    )
}

private val CAMBIAR_NOMBRE: String get() = Frases.fuentes.cambiarNombre

/**
 * La [fila] de la fuente [f] con el lápiz de «Cambiar nombre» a su derecha y, al pulsarlo, debajo, el campo con el
 * nombre que tiene. Con [f] null, la fila sola. A la fila se le dice si el foco está en el lápiz.
 */
@Composable
private fun FilaConNombre(
    f: FilaAddon?,
    nombrando: Boolean,
    onNombrar: (Boolean) -> Unit,
    onGuardar: (String) -> Unit,
    fila: @Composable (sobreLapiz: Boolean) -> Unit,
) {
    if (f == null) return fila(false)
    val lapiz = remember { FocusRequester() }
    var sobreLapiz by remember { mutableStateOf(false) }
    // El foco sale del campo antes de quitarlo: si no, se perdería con él.
    val cerrar = { runCatching { lapiz.requestFocus() }; onNombrar(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { fila(sobreLapiz) }
            BotonIcono(
                Simbolo.EDITAR, Frases.fuentes.cambiarNombreDe(f.nombre), onClick = { if (nombrando) cerrar() else onNombrar(true) },
                modifier = Modifier.focusRequester(lapiz).onFocusChanged { sobreLapiz = it.isFocused },
            )
        }
        if (nombrando) {
            BackHandler { cerrar() }
            CampoNombre(f) { onGuardar(it); cerrar() }
        }
    }
}

@Composable
private fun CampoNombre(f: FilaAddon, onGuardar: (String) -> Unit) {
    val campo = remember { FocusRequester() }
    var nombre by remember { mutableStateOf(TextFieldValue(f.nombre, TextRange(f.nombre.length))) }
    LaunchedEffect(Unit) { runCatching { campo.requestFocus() } }
    CampoTexto(
        nombre, { if (it.text.length <= NombresPropios.MAXIMO || it.text.length < nombre.text.length) nombre = it },
        pista = f.nombreOriginal, KeyboardType.Text, onHecho = { onGuardar(nombre.text) }, Modifier.focusRequester(campo),
    )
    FilaPanel(
        if (nombre.text.isBlank()) Frases.fuentes.volverA(f.nombreOriginal) else Frases.fuentes.guardar, elegida = false, onClick = { onGuardar(nombre.text) },
        tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
    )
}

/** Un campo para escribir con el mando, con [pista] cuando está vacío. */
@Composable
internal fun CampoTexto(
    valor: TextFieldValue,
    onCambiar: (TextFieldValue) -> Unit,
    pista: String,
    teclado: KeyboardType,
    onHecho: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val foco = LocalFocusManager.current
    BasicTextField(
        value = valor,
        onValueChange = onCambiar,
        singleLine = true,
        textStyle = TextStyle(color = Color.White, fontSize = EscalaTv.CUERPO.conLetra()),
        cursorBrush = SolidColor(Color.White),
        keyboardOptions = KeyboardOptions(keyboardType = teclado, imeAction = ImeAction.Done, autoCorrectEnabled = false),
        keyboardActions = KeyboardActions(onDone = { onHecho() }),
        // Arriba y abajo salen del campo (es de una línea): Compose solo lo hace con los mandos que reconoce como tales.
        modifier = modifier.onPreviewKeyEvent { e ->
            val hacia = when (e.nativeKeyEvent.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP -> FocusDirection.Up
                KeyEvent.KEYCODE_DPAD_DOWN -> FocusDirection.Down
                else -> return@onPreviewKeyEvent false
            }
            if (e.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) foco.moveFocus(hacia)
            true
        }.fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)), RoundedCornerShape(10.dp))
            .padding(horizontal = 17.dp, vertical = 13.dp),
        decorationBox = { interior ->
            if (valor.text.isEmpty()) Text(pista, color = Color.White.copy(alpha = 0.4f), fontSize = EscalaTv.CUERPO)
            interior()
        },
    )
}

/**
 * Una fuente de subtítulos con «Subir» y «Bajar» a su derecha (sin «Subir» la primera ni «Bajar» la última). Tras
 * moverla, el foco sigue en la flecha pulsada; si al llegar arriba o abajo desaparece, pasa a la otra.
 */
@Composable
private fun FilaFuenteConOrden(
    f: FilaAddon,
    sobreLapiz: Boolean,
    confirmando: Boolean,
    primera: Boolean,
    ultima: Boolean,
    movida: Int?,
    onFoco: () -> Unit,
    onFila: () -> Unit,
    onMover: (Int) -> Unit,
    onClick: () -> Unit,
) {
    val subir = remember { FocusRequester() }
    val bajar = remember { FocusRequester() }
    LaunchedEffect(movida, primera, ultima) {
        when (movida) {
            -1 -> runCatching { (if (!primera) subir else bajar).requestFocus() }
            1 -> runCatching { (if (!ultima) bajar else subir).requestFocus() }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { FilaFuente(f, sobreLapiz, confirmando, { onFoco(); onFila() }, onClick) }
        if (!primera) FilaPanel(
            Frases.fuentes.subir, elegida = false, onClick = { onMover(-1) },
            modifier = Modifier.width(88.dp).focusRequester(subir).onFocusChanged { if (it.isFocused) onFoco() },
            tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
        )
        if (!ultima) FilaPanel(
            Frases.fuentes.bajar, elegida = false, onClick = { onMover(1) },
            modifier = Modifier.width(88.dp).focusRequester(bajar).onFocusChanged { if (it.isFocused) onFoco() },
            tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
        )
    }
}

/**
 * «Cómo mostrar los enlaces»: dos filas de ejemplo (inventadas, sin foco) que cambian al tocar cada opción, y debajo
 * las opciones: la fuente y el nombre del fichero se encienden y apagan; el servicio se elige en un desplegable.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.vistaEnlaces(viewModel: FuentesViewModel) {
    item(key = "vista") {
        val vista by viewModel.vistaEnlaces.collectAsState()
        val varios = com.nuvio.tv.balootv.fuentes.ServiciosDeEnlaces.actual.varios
        Column(Modifier.padding(top = 12.dp)) {
            EtiquetaGrupo(Frases.fuentes.comoMostrar)
            Column(Modifier.padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                com.nuvio.tv.balootv.fuentes.EjemploEnlaces.filas(vista, varios).forEach {
                    FilaFuentePanel(it, recomendada = false, onClick = {}, enfocable = false)
                }
                // Bajo la vista previa y no al final: tras la última opción no hay foco que la traiga a la pantalla.
                Text(
                    Frases.fuentes.siempreSeMuestran,
                    color = Color.White.copy(alpha = 0.55f), fontSize = EscalaTv.PIE_1, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp),
                )
            }
            GrupoAjustes {
                FilaPanel(
                    Frases.fuentes.fuente, elegida = false, onClick = { viewModel.alternarEnlacesFuente() }, valor = Frases.fuentes.quienOfrece,
                    marca = MARCA_VISTA.takeIf { vista.fuente }, tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
                )
                Desplegable(
                    Frases.fuentes.servicio, com.nuvio.tv.balootv.fuentes.MostrarServicio.entries.toList(), vista.servicio, { it.nombre },
                    onElegir = { viewModel.elegirEnlacesServicio(it) }, tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
                )
                FilaPanel(
                    Frases.fuentes.nombreDelArchivo, elegida = false, onClick = { viewModel.alternarEnlacesFichero() }, valor = Frases.fuentes.enUnaLinea,
                    marca = MARCA_VISTA.takeIf { vista.fichero }, tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_VISTA,
                )
            }
        }
    }
}

private val MARCA_VISTA get() = com.nuvio.tv.balootv.iconos.Pieza.Icono(com.nuvio.tv.balootv.iconos.Simbolo.VISTO, Frases.fuentes.seVe)
private val RELLENO_VISTA = PaddingValues(horizontal = 16.dp, vertical = 11.dp)

/** Cómo manda el orden de las fuentes de subtítulos, en una línea llana (la regla de calidad va por encima). */
val TEXTO_ORDEN_SUBTITULOS: String get() = Frases.contenido.ordenSubtitulos

@Composable
private fun Aviso(texto: String) {
    Text(texto, color = Color.White.copy(alpha = 0.85f), fontSize = EscalaTv.CUERPO, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}
