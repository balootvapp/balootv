package com.nuvio.tv.balootv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import android.widget.Toast
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar
import com.nuvio.tv.balootv.ui.acciones.ObjetivoAccion
import com.nuvio.tv.balootv.ui.acciones.QuitarVisto
import com.nuvio.tv.balootv.ui.acciones.CambioVisto
import com.nuvio.tv.balootv.ui.acciones.rememberMenuTitulo
import com.nuvio.tv.balootv.ui.componentes.pasarFocoYQuitar
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.ui.componentes.FilaNormal
import com.nuvio.tv.balootv.ui.componentes.MedidasSeguir
import com.nuvio.tv.balootv.ui.componentes.TarjetaSeguirViendo
import com.nuvio.tv.balootv.ui.componentes.rememberFilasArriba
import com.nuvio.tv.balootv.ui.componentes.rememberListaQuieta
import com.nuvio.tv.balootv.errores.MensajesError
import com.nuvio.tv.balootv.errores.Red
import com.nuvio.tv.balootv.ui.componentes.CabeceraEnfocada
import com.nuvio.tv.balootv.ui.componentes.FilaCarteles
import com.nuvio.tv.balootv.ui.componentes.AtrasAlPrincipio
import com.nuvio.tv.balootv.ui.componentes.FilaEsqueleto
import com.nuvio.tv.balootv.inicio.EnCurso
import com.nuvio.tv.balootv.inicio.EpisodioFicha
import com.nuvio.tv.balootv.inicio.FilaInicio
import com.nuvio.tv.balootv.inicio.FilasInicio
import com.nuvio.tv.balootv.ui.componentes.huecoFinal
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.balootv.carteles.CartelesEnUso
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import com.nuvio.tv.balootv.carteles.ProgresoEnCarteles
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.HomeEvent
import com.nuvio.tv.ui.screens.home.HomeViewModel
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import androidx.compose.ui.focus.focusRestorer
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.cederVuelta
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.componentes.pedirTrasDibujar
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.tv.balootv.ui.componentes.FondoFundido
import com.nuvio.tv.balootv.ui.componentes.TITULO_SIN_FOCO
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.lazy.itemsIndexed
import com.nuvio.tv.balootv.ui.componentes.ELEGIDO
import com.nuvio.tv.balootv.ui.componentes.primero
import com.nuvio.tv.balootv.ui.componentes.VELO_ENFOCADO
import com.nuvio.tv.balootv.ui.componentes.velo
import androidx.compose.ui.platform.LocalDensity
import com.nuvio.tv.balootv.ui.componentes.HUECO_SOBRE_FILA
import com.nuvio.tv.balootv.ui.componentes.ALTO_CABECERA_ENFOCADA
import com.nuvio.tv.balootv.ui.movimiento.Movimiento
import com.nuvio.tv.balootv.ui.movimiento.Quietud
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PILDORA = RoundedCornerShape(20.dp)

/**
 * Inicio de BalooTV: barra de pestañas, Seguir viendo de Trakt (`HomeViewModel`) y las filas de ideas del día
 * (`IdeasViewModel`: temporada nueva, episodios de esta semana, Para ti, Porque viste, lo de esta semana y lo del mes). Al bajar a las filas, arriba
 * sale la cabecera del título enfocado con su nota IMDb.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun InicioScreen(
    onIr: (String) -> Unit,
    /** La ficha de un cartel; con un episodio, con el foco en él ([FilaInicio.alEpisodio]). */
    onAbrir: (MetaPreview, EpisodioFicha?) -> Unit,
    onSeguir: (ContinueWatchingItem) -> Unit,
    /** La ficha de un título de Seguir viendo (id y tipo), desde su pulsación larga. */
    onFicha: (String, String) -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
    enfoque: EnfoqueViewModel = hiltViewModel(),
    ideas: IdeasViewModel = hiltViewModel(),
) {
    val ui by viewModel.uiState.collectAsState()
    val filas by ideas.filas.collectAsState()
    val ideasListas by ideas.listas.collectAsState()
    val foco by enfoque.estado.collectAsState()
    val contextoAvisos = LocalContext.current
    LaunchedEffect(viewModel) { viewModel.mensajes.collect { Toast.makeText(contextoAvisos, it, Toast.LENGTH_SHORT).show() } }
    // La fila desde la que se abrió el menú de mantener pulsado.
    val filaDelMenu = remember { arrayOfNulls<String>(1) }
    val alVisto = remember { mutableStateOf<(CambioVisto) -> Unit>({}) }
    val alDejar = remember { mutableStateOf<(ObjetivoAccion, () -> Unit) -> Unit>({ _, dejar -> dejar() }) }
    val alQuitar = remember { mutableStateOf<(ObjetivoAccion) -> Unit>({}) }
    val abrirMenu = rememberMenuTitulo(onDejar = { o, dejar -> alDejar.value(o, dejar) }, onQuitar = { o -> alQuitar.value(o) }, onFicha = { o -> enfoque.vuelta.abrir(FILA_SEGUIR, o.id); onFicha(o.id, o.tipo) }, onVisto = { cambio -> alVisto.value(cambio) })
    val focoBarra = remember { FocusRequester() }
    // Al marcar como visto un cartel de una fila de ideas: el foco pasa al siguiente y el cartel se quita.
    val alcanceVisto = rememberCoroutineScope()
    alVisto.value = { cambio ->
        when (cambio) {
            is CambioVisto.Marcada -> cambio.objetivo.let { o ->
                val paso = ideas.alMarcarVisto(o.id, o.esSerie, cambio.terminada, filaDelMenu[0])
                alcanceVisto.launch {
                    pasarFocoYQuitar(enfoque.vuelta, paso, ideas::quitarVisto, { ideas.quedaPorQuitar }) {
                        enfoque.limpiar()
                        focoBarra.pedirTrasDibujar()
                    }
                }
            }
            is CambioVisto.Devuelta -> ideas.devolverVisto(cambio.objetivo.id)
        }
    }
    // Al dejar de seguir una serie o quitar una tarjeta de Seguir viendo, lo mismo. Si se sale de la pantalla a medias, se hace igual.
    fun conElFoco(paso: FocoTrasQuitar, dejar: () -> Unit) {
        alcanceVisto.launch {
            var hecho = false
            try {
                pasarFocoYQuitar(enfoque.vuelta, paso, { hecho = true; dejar() }) {
                    enfoque.limpiar()
                    focoBarra.pedirTrasDibujar()
                }
            } finally {
                if (!hecho) dejar()
            }
        }
    }
    alDejar.value = { o, dejar -> conElFoco(ideas.alDejarDeSeguir(o.id, filaDelMenu[0]), dejar) }
    alQuitar.value = { o ->
        conElFoco(QuitarVisto.vecino(ui.continueWatchingItems.map(::contenido), FILA_SEGUIR, o.id)) {
            viewModel.onEvent(HomeEvent.OnRemoveContinueWatching(contentId = o.id, season = o.episodio?.temporada, episode = o.episodio?.episodio, isNextUp = o.esSerie))
        }
    }

    val ciclo = LocalLifecycleOwner.current
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { viewModel.refreshHomeCatalogsIfStale(); ideas.refrescar() } }
        ciclo.lifecycle.addObserver(observador)
        onDispose { ciclo.lifecycle.removeObserver(observador) }
    }

    // Lo que está en Seguir viendo no sale como idea.
    LaunchedEffect(ui.continueWatchingItems) {
        ideas.seguirViendo(ui.continueWatchingItems.map { EnCurso(contenido(it), esSerie(it)) })
        ProgresoEnCarteles.deSeguir.value = ui.continueWatchingItems.mapNotNull { (it as? ContinueWatchingItem.InProgress)?.progress }
    }
    val enFilas = foco.enfocado != null
    LaunchedEffect(enFilas) { ideas.enFilas(enFilas) }

    // Los logotipos de los primeros carteles, antes de bajar a ellos y sin competir con el arranque.
    val filasAhora by rememberUpdatedState(filas)
    LaunchedEffect(filas.firstOrNull()?.clave, enFilas) {
        if (enFilas || filas.isEmpty()) return@LaunchedEffect
        // Recién abierta la app nadie ha tocado el mando y Quietud no espera: la pausa la pone esto.
        delay(Quietud.QUIETO_MS)
        Quietud.esperar()
        filasAhora.firstOrNull()?.let { enfoque.antesDeBajar(it.items) }
    }
    LifecycleResumeEffect(enfoque) { onPauseOrDispose { enfoque.alSalir() } }

    // Avisa a MainActivity de que puede quitar la pantalla de carga (lo hacía el Inicio heredado).
    val arranque = com.nuvio.tv.ui.components.LocalStartupLoadingState.current
    val listo = filas.isNotEmpty() || ui.continueWatchingItems.isNotEmpty() || !ui.isLoading
    LaunchedEffect(listo, arranque) { if (listo) arranque?.complete = true }
    // Al volver de una ficha o del reproductor, el foco vuelve a lo que se abrió; si no, a las pestañas.
    RecordarAlSalir(enfoque.vuelta)
    LaunchedEffect(listo) { if (listo && !enfoque.vuelta.activa) runCatching { focoBarra.requestFocus() } }

    // Al pasar de la cabecera a las filas (o al revés) cambia lo que hay arriba: el contenido entra con un fundido
    // corto, sobre el mismo fondo, que se funde de una imagen a otra.
    val entrada = remember { Animatable(1f) }
    val primeraVez = remember { booleanArrayOf(true) }
    LaunchedEffect(enFilas) {
        if (primeraVez[0]) { primeraVez[0] = false; return@LaunchedEffect }
        entrada.snapTo(ALFA_INICIO_CAMBIO)
        entrada.animateTo(1f, tween(DURACION_CAMBIO_MS))
    }
    // La fila de carteles con el foco, para saber cuál colocar al cambiar de modo (un título puede estar en varias).
    val filaEnfocada = remember { arrayOfNulls<String>(1) }
    // Con una tarjeta de Seguir viendo enfocada, de fondo su serie o su película, como en las filas; en las pestañas, negro.
    var fondoSeguir by remember { mutableStateOf<String?>(null) }

    ConRitmo(Modifier.fillMaxSize()) {
        FondoInicio(if (enFilas) foco.fondo else fondoSeguir)
        Column(Modifier.fillMaxSize()) {
            // Solo se funde la cabecera: fundir la pantalla entera era una capa de 1080p más en cada fotograma.
            if (enFilas) CabeceraEnfocada(foco.enfocado, foco.nota, foco.hueco, enfoque::recuperarLogo, Modifier.padding(top = ARRIBA_CABECERA_ENFOCADA).graphicsLayer { alpha = entrada.value })
            // Arriba (pestañas y Seguir viendo) manda el desplazamiento normal; en las filas, la enfocada sube.
            val normal = LocalBringIntoViewSpec.current
            val arriba = rememberFilasArriba()
            // Precarga propia (idea de ARVIO 29152d5d): la fila de debajo se compone, y se piden sus carteles, en el
            // tiempo libre; al bajar llega hecha en vez de construirse en mitad del desplazamiento.
            @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
            val lista = rememberLazyListState(prefetchStrategy = remember { PrecargaSiguienteFila() })
            val densidad = LocalDensity.current
            // La fila queda donde la dejaría el foco al moverse por ella (si no, el primer paso la movía unos píxeles).
            val hueco = with(densidad) { HUECO_SOBRE_FILA.roundToPx() }
            val altoCabecera = with(densidad) { (ARRIBA_CABECERA_ENFOCADA + ALTO_CABECERA_ENFOCADA).roundToPx() }
            val alcance = rememberCoroutineScope()
            // En las filas la barra no está dibujada y con ella faltaba su Atrás: la app se cerraba sin avisar. Atrás
            // vuelve a la vista de arriba y deja el foco en las pestañas, como en las demás portadas.
            BackHandler(enabled = enFilas) {
                enfoque.limpiar()
                alcance.launch { focoBarra.pedirTrasDibujar() }
            }
            // Dónde queda Seguir viendo con la lista arriba del todo: a donde vuelve al subir desde las filas.
            val seguirArriba = remember { intArrayOf(-1) }
            val enFilasAhora by rememberUpdatedState(enFilas)
            LaunchedEffect(lista) {
                snapshotFlow {
                    if (lista.firstVisibleItemIndex != 0 || lista.firstVisibleItemScrollOffset != 0) null
                    else lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == FILA_SEGUIR }?.offset
                }.collect { y -> if (y != null && !enFilasAhora) seguirArriba[0] = y }
            }
            // Al cambiar de modo la lista cambia de elementos y se recolocaba de golpe: parecía otra pantalla. Ahora, en
            // el mismo fotograma, la fila a la que va el foco se deja donde estaba y desde ahí se desplaza a su sitio con
            // el muelle de siempre, como al pasar de una fila a otra.
            val modoAnterior = remember { booleanArrayOf(enFilas) }
            SideEffect {
                if (modoAnterior[0] == enFilas) return@SideEffect
                modoAnterior[0] = enFilas
                val visibles = lista.layoutInfo.visibleItemsInfo
                if (!enFilas) {
                    // La lista estaba bajo la cabecera del título enfocado y ahora empieza arriba del todo.
                    val antes = visibles.firstOrNull { it.key == FILA_SEGUIR }?.offset?.plus(altoCabecera)
                    if (antes == null || seguirArriba[0] < 0 || ui.continueWatchingItems.isEmpty()) {
                        lista.requestScrollToItem(0)
                    } else {
                        lista.requestScrollToItem(1, -antes)
                        alcance.launch { withFrameNanos { }; lista.animateScrollBy((antes - seguirArriba[0]).toFloat(), Movimiento.desplazamiento) }
                    }
                    return@SideEffect
                }
                val fila = filas.indexOfFirst { it.clave == filaEnfocada[0] }
                    .takeIf { it >= 0 } ?: filas.indexOfFirst { f -> f.items.any { it.id == foco.enfocado?.id } }
                if (fila < 0) return@SideEffect
                val indice = fila + if (ui.continueWatchingItems.isNotEmpty()) 1 else 0
                // Antes, la lista empezaba arriba del todo; ahora, bajo la cabecera del título enfocado.
                val antes = visibles.firstOrNull { it.key == filas[fila].clave }?.offset?.minus(altoCabecera)
                if (antes == null || antes <= hueco) {
                    lista.requestScrollToItem(indice, -hueco)
                } else {
                    lista.requestScrollToItem(indice, -antes)
                    alcance.launch { withFrameNanos { }; lista.animateScrollBy((antes - hueco).toFloat(), Movimiento.desplazamiento) }
                }
            }
            // Arriba cabe todo (pestañas y Seguir viendo): la lista no se mueve. Con el desplazamiento de
            // Android TV, que lleva lo enfocado a un tercio de la pantalla, cada paso en Seguir viendo bajaba la lista.
            val quieta = rememberListaQuieta()
            CompositionLocalProvider(LocalBringIntoViewSpec provides if (enFilas) arriba else quieta) {
                LazyColumn(Modifier.weight(1f), state = lista, contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (!enFilas) item(key = "barra") { BarraPestanas(Pestana.INICIO, onIr, focoBarra) }
                    if (ui.continueWatchingItems.isNotEmpty()) item(key = "seguir") {
                        FilaNormal(normal) {
                            FilaSeguir(
                                ui.continueWatchingItems, onFoco = { enfoque.limpiar(); fondoSeguir = it.fondo }, onSalir = { fondoSeguir = null },
                                onClick = { enfoque.vuelta.abrir(FILA_SEGUIR, contenido(it)); onSeguir(it) },
                                onMantener = { filaDelMenu[0] = FILA_SEGUIR; abrirMenu(ObjetivoAccion.de(it)) },
                                vuelta = enfoque.vuelta,
                            )
                        }
                    }
                    items(filas, key = { it.clave }) { fila ->
                        // Medida (rama experimental): los carteles que se ven de la primera fila.
                        if (fila === filas.firstOrNull()) LaunchedEffect(fila.clave) {
                            com.nuvio.tv.balootv.medida.MedidaCarteles.esperar(
                                fila.items.filter { it.poster != null }.map { com.nuvio.tv.balootv.ui.componentes.clave(it) },
                                CartelesEnUso.actual.tamano.porFila,
                            )
                        }
                        FilaNormal(normal) {
                            FilaCarteles(
                                fila.titulo, fila.items, { filaEnfocada[0] = fila.clave; enfoque.enfocar(it) },
                                onClick = { enfoque.vuelta.abrir(fila.clave, it.id); onAbrir(it, fila.temporadas[it.id]?.takeIf { fila.alEpisodio }) },
                                onMantener = { filaDelMenu[0] = fila.clave; abrirMenu(ObjetivoAccion.de(it).copy(enEstrenos = FilasInicio.esDeEstrenos(fila.clave))) },
                                vuelta = enfoque.vuelta, claveVuelta = fila.clave,
                                onVecinos = { items, i ->
                                    val abajo = filasAhora.getOrNull(filasAhora.indexOfFirst { it.clave == fila.clave } + 1)
                                    enfoque.cerca(fila.clave, items, i, abajo?.items.orEmpty())
                                },
                            )
                        }
                    }
                    // Mientras se sabe qué filas hay, su sitio (sin foco). Solo sin filas: al llegar, las filas lo sustituyen.
                    // También con las ideas sabidas mientras el Inicio aún carga: si no, quedaba un hueco vacío antes del
                    // «Volver a intentarlo» (que pide `ideasListas && !ui.isLoading`; nunca salen los dos a la vez).
                    if (filas.isEmpty() && (!ideasListas || ui.isLoading)) items(2, key = { "esqueleto-$it" }) { FilaEsqueleto() }
                    if (ideasListas && !ui.isLoading && filas.isEmpty() && ui.continueWatchingItems.isEmpty()) item(key = "sin-ideas") {
                        val contexto = LocalContext.current
                        val m = remember(ui.isLoading, Frases.idioma) { MensajesError.inicio(Red.hayConexion(contexto)) }
                        Column(Modifier.fillMaxWidth().padding(start = 50.dp, top = 80.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(m.titulo, fontSize = EscalaTv.TITULO_3, fontWeight = FontWeight.Bold, color = Color.White)
                            Text(m.texto, fontSize = EscalaTv.CUERPO, color = Color.White.copy(alpha = 0.7f))
                            Boton(Frases.inicio.reintentar, principal = true, onClick = { viewModel.onEvent(HomeEvent.OnRetry); ideas.refrescar() })
                        }
                    }
                    huecoFinal()
                }
            }
        }
    }
}

/**
 * Fondo del Inicio: el del título enfocado (en las filas o en Seguir viendo), a sangre y fundido a negro por la izquierda
 * y por abajo; en las pestañas, negro.
 */
@Composable
private fun FondoInicio(url: String?) {
    Box(Modifier.fillMaxWidth().height(400.dp)) {
        FondoFundido(url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().velo(VELO_ENFOCADO))
    }
}

private const val DURACION_CAMBIO_MS = 400
private const val ALFA_INICIO_CAMBIO = 0f
private val ARRIBA_CABECERA_ENFOCADA = 24.dp

@Composable
private fun Boton(texto: String, principal: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(PILDORA),
        colors = ClickableSurfaceDefaults.colors(
            // Blanco solo con el foco: Reproducir se distingue con un cristal más claro.
            containerColor = if (principal) ELEGIDO else Color.White.copy(alpha = 0.14f),
            contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
    ) {
        Text(if (principal) "▶  $texto" else texto, Modifier.padding(horizontal = 20.dp, vertical = 9.dp), fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun FilaSeguir(
    items: List<ContinueWatchingItem>,
    onFoco: (TarjetaSeguir) -> Unit,
    /** El foco sale de la fila (a las pestañas, a las filas o a otra pantalla). */
    onSalir: () -> Unit,
    onClick: (ContinueWatchingItem) -> Unit,
    onMantener: (ContinueWatchingItem) -> Unit,
    vuelta: VueltaFoco,
) {
    var conFoco by remember { mutableStateOf(false) }
    val alfaTitulo by animateFloatAsState(if (conFoco) 1f else TITULO_SIN_FOCO, tween(200), label = "tituloSeguir")
    Column(Modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus; if (!it.hasFocus) onSalir() }) {
        Text(
            Frases.inicio.seguirViendo, Modifier.padding(start = 50.dp, bottom = 8.dp).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        // Al entrar desde arriba, la primera vez el foco cae en la primera tarjeta (no en la que quede debajo).
        val focoPrimera = remember { FocusRequester() }
        // Atrás con el foco lejos del principio lo lleva a la primera tarjeta (AtrasEnFila).
        val estadoFila = rememberLazyListState()
        val idAlVolver = vuelta.en(FILA_SEGUIR)
        var enfocado by remember { mutableStateOf<String?>(null) }
        val claves = remember(items) { clavesSeguir(items) }
        AtrasAlPrincipio(conFoco, items.indexOfFirst { contenido(it) == enfocado }, estadoFila) { focoPrimera }
        // Lo recién visto pasa a ser lo primero, al volver o un momento después. La fila se queda donde esté eso: sin moverla quedaba fuera
        // por la izquierda, y el foco caía en otro título.
        val primero = claves.firstOrNull()
        val primeroAntes = remember { arrayOf(primero) }
        LaunchedEffect(claves) {
            val seguido = idAlVolver ?: enfocado.takeIf { conFoco }
            val cambia = primeroAntes[0] != primero
            primeroAntes[0] = primero
            withFrameNanos { }
            if (seguido != null) {
                val i = items.indexOfFirst { contenido(it) == seguido }
                if (i >= 0 && !estadoFila.enteraALaVista(i)) estadoFila.scrollToItem(i)
            } else if (cambia) {
                estadoFila.scrollToItem(0)
            }
        }
        // Al quitar una tarjeta el foco va a la vecina, que puede no estar aún en pantalla.
        LaunchedEffect(idAlVolver) {
            val i = if (idAlVolver == null) -1 else items.indexOfFirst { contenido(it) == idAlVolver }
            if (i >= 0 && !estadoFila.enteraALaVista(i)) estadoFila.scrollToItem(i)
        }
        LazyRow(
            Modifier.cederVuelta(vuelta, FILA_SEGUIR).focusRestorer(focoPrimera),
            state = estadoFila, contentPadding = PaddingValues(horizontal = 50.dp, vertical = MedidasSeguir.RELLENO_FILA), horizontalArrangement = Arrangement.spacedBy(tamanoDeCarteles().huecoSeguir)) {
            itemsIndexed(items, key = { i, _ -> claves[i] }) { i, item ->
                val t = remember(item, Frases.idioma) { TarjetaSeguir.de(item) }
                TarjetaSeguirViendo(
                    t, onClick = { onClick(item) }, onLongClick = { onMantener(item) },
                    tarjeta = Modifier.onFocusChanged { if (it.isFocused) { enfocado = contenido(item); onFoco(t) } }
                        .primero(i, focoPrimera).devolverFoco(contenido(item) == idAlVolver, vuelta::cumplida, vuelta::alPonerse),
                )
            }
        }
    }
}

private const val FILA_SEGUIR = "seguir"

/** El título, sin el episodio: al volver del reproductor la tarjeta ya puede ser la del siguiente. */
private fun contenido(item: ContinueWatchingItem): String = when (item) {
    is ContinueWatchingItem.InProgress -> item.progress.contentId
    is ContinueWatchingItem.NextUp -> item.info.contentId
}

private fun esSerie(item: ContinueWatchingItem): Boolean = when (item) {
    is ContinueWatchingItem.InProgress -> item.progress.contentType != "movie"
    is ContinueWatchingItem.NextUp -> true
}

/**
 * La clave de cada tarjeta es su título y no el episodio: al pasar al siguiente sigue siendo la misma y conserva el foco. En la fila cada
 * título sale una vez; si alguno se repitiera o no trajera id, se distingue por su puesto.
 */
private fun clavesSeguir(items: List<ContinueWatchingItem>): List<String> {
    val vistas = HashSet<String>()
    return items.mapIndexed { i, item -> contenido(item).let { if (it.isNotBlank() && vistas.add(it)) it else "$it#$i" } }
}

private fun LazyListState.enteraALaVista(indice: Int): Boolean {
    val info = layoutInfo
    val e = info.visibleItemsInfo.firstOrNull { it.index == indice } ?: return false
    return e.offset >= 0 && e.offset + e.size <= info.viewportEndOffset
}
