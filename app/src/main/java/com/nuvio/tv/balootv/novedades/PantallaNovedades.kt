package com.nuvio.tv.balootv.novedades

import android.content.Context
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.view.KeyEvent
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.actualizador.pedirFocoEnVentana
import com.nuvio.tv.balootv.arranque.AlmacenPrimerArranque
import com.nuvio.tv.balootv.errores.RegistroFallos
import com.nuvio.tv.balootv.medida.FuenteCaida
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.LocalEscalaLetra
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.CristalBorde
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.movimiento.Movimiento
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Las novedades, listas para enseñar. No lleva ninguna imagen decodificada, para que nadie la sujete fuera de la pantalla: esta
 * se las pide a [leer] y las suelta ella (1216 × 684 son 3,3 MB cada una, y la tele va justa).
 */
class PasosNovedades(val novedades: List<Novedad>, val leer: suspend (Novedad) -> ImageBitmap?)

/**
 * Las imágenes que la pantalla tiene leídas, por su puesto. Solo guarda las que se le dicen en [quedarse] y lo demás lo [soltar]:
 * sin eso, un mapa de bits de la GPU vive hasta que el recolector pasa, y nada lo obliga a pasar. Se usa desde un solo hilo.
 */
internal class ImagenesLeidas<T : Any>(private val leer: suspend (Int) -> T?, private val soltar: (T) -> Unit) {
    private val leidas = HashMap<Int, T>()
    private var cerrada = false
    val puestos: Set<Int> get() = leidas.keys.toSet()

    /** La de [puesto], leída ahora si no lo estaba. Null si no tiene, si no se puede leer o si ya se ha cerrado. */
    suspend fun tomar(puesto: Int): T? {
        leidas[puesto]?.let { return it }
        val nueva = leer(puesto) ?: return null
        // Otra petición del mismo puesto pudo acabar antes, o cerrarse la pantalla mientras se leía.
        val ya = leidas[puesto]
        if (cerrada || ya != null) { soltar(nueva); return ya }
        leidas[puesto] = nueva
        return nueva
    }

    /** Suelta todas menos las de [puestos]. Lo que se suelta ya no puede estar pintándose. */
    fun quedarse(puestos: Set<Int>) = (leidas.keys - puestos).forEach { leidas.remove(it)?.let(soltar) }

    fun cerrar() {
        cerrada = true
        quedarse(emptySet())
    }
}

sealed interface EstadoNovedades {
    /** Aún no se sabe si toca. */
    data object Mirando : EstadoNovedades
    data object Nada : EstadoNovedades
    /** [pasos] null hasta que se preparan, que es ya con el Inicio delante. */
    data class Toca(val pasos: PasosNovedades?) : EstadoNovedades
}

@HiltViewModel
class NovedadesViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val almacen: AlmacenNovedades,
    private val primerArranque: AlmacenPrimerArranque,
) : ViewModel() {
    private val version = BuildConfig.VERSION_NAME
    private val novedades get() = Novedades.de(version)

    private val _estado = MutableStateFlow<EstadoNovedades>(EstadoNovedades.Mirando)
    val estado: StateFlow<EstadoNovedades> = _estado.asStateFlow()

    init {
        // Al abrir, y no al llegar al Inicio: en una instalación nueva, para entonces el primer arranque ya está hecho.
        viewModelScope.launch {
            _estado.value = try {
                val vista = withContext(Dispatchers.IO) { FuenteCaida.tomarVersionVista(context) } ?: almacen.vista()
                when (ReglaNovedades.alAbrir(version, vista, primerArranque.pendiente.first(), novedades.isNotEmpty())) {
                    AlAbrir.ENSENAR -> EstadoNovedades.Toca(null)
                    AlAbrir.GUARDAR -> EstadoNovedades.Nada.also { almacen.guardar(version) }
                    AlAbrir.NADA -> EstadoNovedades.Nada
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RegistroFallos.anotar("NOVEDADES", "No se ha podido mirar qué versión se vio", e)
                EstadoNovedades.Nada
            }
        }
    }

    /** Las deja listas para la pantalla. Las imágenes las lee ella, fuera del hilo principal, y las suelta ella. */
    fun preparar() {
        if ((_estado.value as? EstadoNovedades.Toca)?.pasos != null) return
        _estado.value = EstadoNovedades.Toca(PasosNovedades(novedades, ::leer))
    }

    private suspend fun leer(novedad: Novedad): ImageBitmap? =
        withContext(Dispatchers.Default) { novedad.imagen?.let { leerImagenNovedad(context.resources, it) } }

    fun cerrar() {
        _estado.value = EstadoNovedades.Nada
        viewModelScope.launch {
            runCatching { almacen.guardar(version) }
                .onFailure { RegistroFallos.anotar("NOVEDADES", "No se ha guardado que se vieron", it) }
        }
    }
}

/**
 * La imagen de una novedad, del tamaño del fichero. [enGpu]: ya en la memoria de la GPU, para que la primera vez que se pinta no
 * haya que subirla; las capturas del PC, que pintan sin GPU, la piden sin ello. Null si no se puede leer.
 */
internal fun leerImagenNovedad(recursos: Resources, imagen: Int, enGpu: Boolean = true): ImageBitmap? = runCatching {
    val opciones = BitmapFactory.Options().apply {
        inScaled = false
        if (enGpu && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) inPreferredConfig = Bitmap.Config.HARDWARE
    }
    BitmapFactory.decodeResource(recursos, imagen, opciones)?.asImageBitmap()
}.getOrNull()

/** Lo que se deja al Inicio para pintarse antes de preparar nada: recién abierta, la tele va justa. */
private const val ESPERA_INICIO_MS = 1_500L

/**
 * Las novedades de la versión, una vez, al abrir la app ya actualizada: centradas sobre el Inicio, una por paso, con su
 * imagen grande si la lleva, un título y una línea. OK o derecha pasa, izquierda vuelve, la última es «Entendido» y Atrás cierra.
 * Si ninguna lleva imagen, no se guarda su hueco. Si la llevan unas sí y otras no, el hueco se guarda en todas, para que
 * el botón no se mueva, y en las que no la llevan el texto va centrado en él.
 * En reposo hay dos imágenes leídas, la que se ve y la siguiente, para que el paso empiece al pulsar; la que queda atrás se suelta
 * al acabar el paso. Volver atrás o saltar varias de golpe sí lee al pulsar. No se pinta nada hasta tener la primera.
 * [visible]: solo con el Inicio delante. Devuelve si el Inicio queda libre para otros avisos.
 *
 * Va en una ventana propia por lo mismo que el aviso de versión nueva: el Inicio le quitaría el foco al cargar.
 */
@Composable
fun novedadesAlAbrir(visible: Boolean, viewModel: NovedadesViewModel = hiltViewModel()): Boolean {
    val estado by viewModel.estado.collectAsState()
    val toca = estado as? EstadoNovedades.Toca ?: return estado == EstadoNovedades.Nada
    if (!visible) return false
    val pasos = toca.pasos
    if (pasos == null) {
        LaunchedEffect(Unit) {
            delay(ESPERA_INICIO_MS)
            viewModel.preparar()
        }
    } else {
        Dialog(
            onDismissRequest = viewModel::cerrar,
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) { PantallaNovedades(pasos, viewModel::cerrar) }
    }
    return false
}

private val ANCHO = 608.dp
private val ALTO = 342.dp
/** La línea puede ser más ancha que la imagen: con la letra mayor sigue en un renglón, y así la imagen no tiene que encoger por ella. */
private val ANCHO_TEXTO = 880.dp
/** Arriba y abajo. La imagen se queda con el alto que sobra, hasta [ALTO]. */
private val MARGEN = 14.dp
private val FORMA = RoundedCornerShape(18.dp)
private val VELO = Color.Black.copy(alpha = 0.86f)
/**
 * Sobre los 540 dp de la pantalla. Arriba, negro del todo hasta 73 dp, que es donde acaba la barra de pestañas con la letra más grande:
 * si se trasluce, el rótulo cae encima y se leen los dos a la vez.
 */
private val FONDO = Brush.verticalGradient(0f to Color.Black, 0.135f to Color.Black, 0.205f to VELO, 1f to VELO)
private val DESLIZA = 36.dp
/** Entre la captura y el título. */
private val HUECO_TEXTO = 18.dp
private val HUECO_TEXTO_PRIETO = 12.dp

@Composable
internal fun PantallaNovedades(pasos: PasosNovedades, onCerrar: () -> Unit, version: String = BuildConfig.VERSION_NAME) = ConLetraElegida {
    val novedades = pasos.novedades
    val leidas = remember { ImagenesLeidas({ pasos.leer(novedades[it]) }, { it.asAndroidBitmap().recycle() }) }
    // Al cerrar ya no hay nada pintándolas.
    DisposableEffect(Unit) { onDispose { leidas.cerrar() } }
    /** A cuál se va: cambia al pulsar. [actual] la sigue cuando su imagen está leída. */
    var destino by remember { mutableIntStateOf(0) }
    var actual by remember { mutableIntStateOf(0) }
    var imagen by remember { mutableStateOf<ImageBitmap?>(null) }
    /** La que se va mientras entra la nueva; null en reposo, y entonces no se compone ni se guarda su imagen. */
    var anterior by remember { mutableStateOf<Int?>(null) }
    var imagenAnterior by remember { mutableStateOf<ImageBitmap?>(null) }
    val entra = remember { Animatable(1f) }
    val aparece = remember { Animatable(0f) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        /** Con la tarjeta quieta: suelta lo que queda atrás y lee la siguiente, que es a la que casi siempre se va. */
        suspend fun reposo() {
            // Dos fotogramas después de quitar la anterior de la pantalla: antes aún puede pintarse.
            repeat(2) { withFrameNanos {} }
            leidas.quedarse(setOf(actual, actual + 1))
            if (actual < novedades.lastIndex) leidas.tomar(actual + 1)
        }
        imagen = leidas.tomar(0)
        launch { aparece.animateTo(1f, Movimiento.desplazamiento) }
        reposo()
        // De uno en uno: si se pulsa varias veces seguidas, al acabar un paso se va al último pedido, sin dejar ninguno a medias.
        snapshotFlow { destino }.collect { a ->
            if (a == actual) return@collect
            val nueva = leidas.tomar(a)
            entra.snapTo(0f)
            imagenAnterior = imagen
            anterior = actual
            imagen = nueva
            actual = a
            entra.animateTo(1f, Movimiento.desplazamiento)
            anterior = null
            imagenAnterior = null
            reposo()
        }
    }

    fun ir(a: Int) {
        if (a in novedades.indices) destino = a
    }

    // Con la letra mayor se aprietan los huecos antes de que encoja la imagen.
    val grande = LocalEscalaLetra.current > 1f
    var altoMarco by remember { mutableIntStateOf(0) }
    val hayCapturas = novedades.any { it.imagen != null }
    val conCaptura = imagen != null
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = aparece.value.coerceIn(0f, 1f) }.background(FONDO)
            .onPreviewKeyEvent { e ->
                val tecla = e.nativeKeyEvent
                val paso = when (tecla.keyCode) {
                    KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                    KeyEvent.KEYCODE_DPAD_LEFT -> -1
                    else -> return@onPreviewKeyEvent false
                }
                // Con la tecla mantenida no se pasan todas de golpe.
                if (tecla.action == KeyEvent.ACTION_DOWN && tecla.repeatCount == 0) ir(destino + paso)
                true
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.fillMaxHeight().padding(vertical = MARGEN), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                Frases.novedades.cabecera(version), color = Color.White.copy(alpha = 0.6f),
                fontSize = EscalaTv.PIE_1, fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(if (grande) 8.dp else 12.dp))
            if (hayCapturas) {
                // La anterior se queda debajo, entera, y la nueva entra encima: así no se ve el fondo entre las dos.
                // A su tamaño si cabe, que es siempre en Normal y en Grande; en Muy grande cede un poco, y la letra no.
                val marco = Modifier.weight(1f, fill = false).heightIn(max = ALTO).aspectRatio(ANCHO / ALTO).onSizeChanged { altoMarco = it.height }
                Box(if (conCaptura) marco.clip(FORMA).background(FONDO_CAPTURA).border(BorderStroke(0.5.dp, CristalBorde), FORMA) else marco) {
                    anterior?.let {
                        // Si la nueva no lleva captura, la anterior se va con ella en vez de quedarse hasta el final.
                        Captura(imagenAnterior, if (conCaptura) Modifier else Modifier.clip(FORMA).graphicsLayer {
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                            alpha = (1f - entra.value).coerceIn(0f, 1f)
                        })
                    }
                    val lado = if ((anterior ?: 0) <= actual) 1f else -1f
                    Captura(imagen, Modifier.graphicsLayer {
                        val v = entra.value
                        // Transparencia directa, sin pintar antes en una capa aparte: en esta tele se nota.
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                        alpha = v.coerceIn(0f, 1f)
                        translationX = lado * (1f - v) * DESLIZA.toPx()
                    })
                }
                Spacer(Modifier.height(if (grande) HUECO_TEXTO_PRIETO else HUECO_TEXTO))
            }
            val huecoTexto = if (grande) HUECO_TEXTO_PRIETO else HUECO_TEXTO
            Column(
                Modifier.widthIn(max = ANCHO_TEXTO).graphicsLayer {
                    val v = entra.value
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    alpha = v.coerceIn(0f, 1f)
                    translationX = (1f - v) * DESLIZA.toPx() / 2
                    // Sin captura, el texto sube al centro del hueco que deja.
                    if (hayCapturas && !conCaptura) translationY = -(altoMarco + huecoTexto.toPx()) / 2
                },
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val n = novedades[actual]
                Text(n.titulo, color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(n.linea, color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center, maxLines = 1)
            }
            val hueco = if (grande) 10.dp else 16.dp
            Spacer(Modifier.height(hueco))
            if (novedades.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    novedades.indices.forEach { Box(Modifier.size(6.dp).background(Color.White.copy(alpha = if (it == actual) 0.9f else 0.28f), CircleShape)) }
                }
                Spacer(Modifier.height(hueco))
            }
            // Con lo pintado y no con lo pedido: «Entendido» no sale, ni cierra, hasta que la última está delante.
            val ultima = actual == novedades.lastIndex
            BotonCristal(
                if (ultima) Frases.novedades.entendido else Frases.novedades.siguiente, onClick = { if (ultima) onCerrar() else ir(destino + 1) },
                modifier = Modifier.then(pedirFocoEnVentana(Unit, foco)).focusRequester(foco),
            )
        }
    }
}

private val FONDO_CAPTURA = Color(0xFF1C1C1E)

@Composable
private fun Captura(imagen: ImageBitmap?, modifier: Modifier) {
    if (imagen != null) Image(imagen, contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.fillMaxSize())
}
