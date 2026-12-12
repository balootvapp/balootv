package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.components.LogoPlataforma
import java.util.Locale
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import com.nuvio.tv.balootv.ui.movimiento.LocalRitmo
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import com.nuvio.tv.balootv.ui.ficha.NavegacionFichas
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.focusProperties
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.balootv.ficha.LogosDePlataforma
import com.nuvio.tv.balootv.catalogo.CartelesAnime
import com.nuvio.tv.balootv.catalogo.CatalogoEntryPoint
import com.nuvio.tv.balootv.catalogo.cartelElegido
import com.nuvio.tv.balootv.ficha.LogosEntryPoint
import com.nuvio.tv.domain.model.InsigniaPlataforma
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.delay

private val RADIO = RoundedCornerShape(7.dp)
private const val ESCALA_FOCO = 1.1f
/** Ancho de un cartel normal (100 × 150 dp). */
private val ANCHO_CARTEL = 100.dp
private const val ESCALA_PULSADO = 1.03f

/** Alto del título de una fila de carteles (una línea de CUERPO): fijo, para saber dónde quedan los carteles. */
private val ALTO_TITULO_FILA = 18.dp

/** Del borde de arriba de una fila de carteles a sus carteles: el título, su margen y el de la fila. */
val CARTEL_EN_FILA = ALTO_TITULO_FILA + 8.dp + 8.dp
private val CAPSULA = RoundedCornerShape(13.dp)

/** Opacidad del título de una fila sin el foco: atenuado, para que se vea dónde estás (como en el Apple TV). */
const val TITULO_SIN_FOCO = 0.55f

/** Opacidad de lo que no tiene el foco cuando la pantalla está en reposo. */
const val ALFA_REPOSO = 0.3f

/**
 * Fondo de lo elegido sin el foco (pestaña, chip, temporada, botón principal): cristal más claro. El blanco queda
 * solo para lo enfocado, para que nunca haya dos cosas blancas a la vez.
 */
val ELEGIDO = Color.White.copy(alpha = 0.22f)

/** Marca el primer elemento de una fila para que la fila le dé el foco al entrar en ella la primera vez. */
fun Modifier.primero(indice: Int, foco: FocusRequester): Modifier = if (indice == 0) focusRequester(foco) else this
private val AMARILLO_IMDB = Color(0xFFF5C518)

/**
 * Cartel 2:3: crece y se bordea de blanco al enfocarlo; logo de plataforma arriba.
 * El crecimiento lo hace el propio Surface, por dentro: si se escalara el cartel por fuera, las listas lo verían
 * crecer y se recolocarían mientras dura la animación (el rebote vertical al pasar carteles).
 */
@Composable
fun Cartel(
    item: MetaPreview,
    onFoco: (MetaPreview) -> Unit,
    onClick: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
    /** Pulsación larga: el menú de quitar, marcar como vista y añadir a Mi lista. */
    onMantener: ((MetaPreview) -> Unit)? = null,
    /** Ya vista: una marca en la esquina (la saga de la ficha). */
    vista: Boolean = false,
    /** Ancho del cartel (el alto, 1,5 veces): más pequeños en el buscador, para que quepan sus tres filas. */
    ancho: Dp = ANCHO_CARTEL,
) {
    val ritmo = LocalRitmo.current
    var enfocado by remember { mutableStateOf(false) }
    // En reposo se apagan los carteles sin foco (despacio) y vuelven al momento con cualquier tecla.
    val apagado = ritmo.inactivo && !enfocado
    val alfa by animateFloatAsState(if (apagado) ALFA_REPOSO else 1f, tween(if (apagado) 900 else 150), label = "reposo")
    Surface(
        onClick = { onClick(item) },
        onLongClick = onMantener?.let { mantener -> { mantener(item) } },
        modifier = modifier
            .size(ancho, ancho * 1.5f)
            .graphicsLayer { alpha = alfa }
            .onFocusChanged {
                enfocado = it.isFocused
                if (it.isFocused) onFoco(item)
            },
        shape = ClickableSurfaceDefaults.shape(RADIO),
        colors = ClickableSurfaceDefaults.colors(containerColor = GRIS_CARTEL, focusedContainerColor = GRIS_CARTEL),
        border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)), shape = RADIO)),
        // Se hunde un poco al pulsarlo, antes de abrir la ficha (como en el Apple TV).
        scale = ClickableSurfaceDefaults.scale(focusedScale = ESCALA_FOCO, pressedScale = ESCALA_PULSADO),
    ) {
        Box(Modifier.fillMaxSize()) {
            val cartel = cartelDe(item)
            AsyncImage(model = cartel, contentDescription = item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            if (cartel == null) {
                Text(item.name, Modifier.align(Alignment.BottomStart).padding(6.dp), fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.Bold, maxLines = 3)
            }
            insigniaDe(item)?.let { LogoPlataforma(it, Modifier.align(Alignment.TopStart).padding(5.dp).size(15.dp)) }
            if (vista) {
                Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(17.dp).background(Color.White.copy(alpha = 0.92f), CircleShape),
                    contentAlignment = Alignment.Center) {
                    Icono(Simbolo.VISTO, 13.dp, color = Color.Black, descripcion = "Vista")
                }
            }
        }
    }
}

/**
 * Una fila de rejilla: [columnas] huecos fijos que no se desplazan, con la misma geometría que [FilaCarteles] (el
 * título, o su hueco si no lo hay, encima de los carteles). En una lista con [rememberFilasArriba] la fila enfocada
 * sube entera con su título y la de encima desaparece entera, sin asomar cortada bajo lo que haya arriba.
 */
@Composable
fun <T> FilaRejilla(titulo: String?, items: List<T>, columnas: Int, celda: @Composable (T) -> Unit) {
    var conFoco by remember { mutableStateOf(false) }
    val alfaTitulo by animateFloatAsState(if (conFoco) 1f else TITULO_SIN_FOCO, tween(200), label = "tituloRejilla")
    Column(Modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }) {
        Text(
            titulo.orEmpty(), Modifier.padding(start = 50.dp, bottom = 8.dp).height(ALTO_TITULO_FILA).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 50.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(17.dp)) {
            repeat(columnas) { i -> Box(Modifier.weight(1f)) { items.getOrNull(i)?.let { celda(it) } } }
        }
    }
}

/**
 * El cartel de [item]: si es un anime con cartel en castellano o en inglés ya elegido ([CartelesAnime]), ese, en
 * cualquier pantalla; si no, el suyo. Solo mira lo ya sabido, sin red.
 */
@Composable
private fun cartelDe(item: MetaPreview): String? {
    val contexto = LocalContext.current.applicationContext
    // Sin Hilt (vistas previas y pruebas), el suyo.
    val carteles = remember(contexto) {
        runCatching { EntryPointAccessors.fromApplication(contexto, CatalogoEntryPoint::class.java).catalogo().carteles }.getOrNull()
    }
    val esSerie = item.apiType == "series" || item.apiType == "tv"
    return remember(carteles, item.id, esSerie, item.poster) { cartelElegido(carteles, item.id, esSerie, item.poster) }
}

/** Espera antes de preguntar a TMDB por el logo de un cartel: los que se pasan de largo no consultan nada. */
private const val ESPERA_LOGO_MS = 300L

/**
 * El logo de plataforma de un cartel. Si la fila ya lo trae (una plataforma elegida en la pestaña), ese; si no, el de
 * [com.nuvio.tv.balootv.ficha.ReglaLogo]: lo ya sabido sale al momento y lo demás llega después, sin frenar la fila.
 */
@Composable
private fun insigniaDe(item: MetaPreview): InsigniaPlataforma? {
    val contexto = LocalContext.current.applicationContext
    // Sin Hilt (vistas previas y pruebas) no hay logos.
    val logos = remember(contexto) {
        runCatching { EntryPointAccessors.fromApplication(contexto, LogosEntryPoint::class.java).logos() }.getOrNull()
    }
    return item.plataforma ?: logos?.let { insigniaBuscada(item, it) }
}

@Composable
private fun insigniaBuscada(item: MetaPreview, logos: LogosDePlataforma): InsigniaPlataforma? {
    val esSerie = item.apiType == "series" || item.apiType == "tv"
    val activas = logos.activas()
    var sabido by remember(item.id, esSerie, activas) { mutableStateOf(logos.yaSabido(item.id, esSerie, activas)) }
    LaunchedEffect(item.id, esSerie, activas) {
        if (sabido != null) return@LaunchedEffect
        logos.guardado(item.id, esSerie, activas)?.let { sabido = it; return@LaunchedEffect }
        delay(ESPERA_LOGO_MS)
        logos.preguntar(item.id, esSerie, activas)?.let { sabido = it }
    }
    return sabido?.insignia
}

/** Una fila de carteles con su título. */
@Composable
fun FilaCarteles(
    titulo: String,
    items: List<MetaPreview>,
    onFoco: (MetaPreview) -> Unit,
    onClick: (MetaPreview) -> Unit,
    modifier: Modifier = Modifier,
    idAlVolver: String? = null,
    onVuelto: () -> Unit = {},
    onMantener: ((MetaPreview) -> Unit)? = null,
    /** El nombre bajo cada cartel, donde no hay cabecera que diga cuál es el enfocado («Más como esta»). */
    conTitulos: Boolean = false,
    vista: (MetaPreview) -> Boolean = { false },
    /** El foco ha llegado cerca del final ([cercaDelFinal]): para pedir más títulos. Se llama a cada paso por esa zona. */
    onCercaDelFinal: (() -> Unit)? = null,
    /** Ancho de los carteles (ver [Cartel]). */
    anchoCartel: Dp = ANCHO_CARTEL,
    /** Margen izquierdo del título y del primer cartel. */
    margen: Dp = 50.dp,
) {
    var conFoco by remember { mutableStateOf(false) }
    val ritmo = LocalRitmo.current
    val alfaTitulo by animateFloatAsState(
        when {
            ritmo.inactivo -> ALFA_REPOSO
            conFoco -> 1f
            else -> TITULO_SIN_FOCO
        },
        tween(if (ritmo.inactivo) 900 else 200), label = "tituloFila",
    )
    Column(modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }) {
        Text(
            titulo, Modifier.padding(start = margen, bottom = 8.dp).height(ALTO_TITULO_FILA).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        // Al entrar en la fila desde arriba o abajo se cae en el último cartel enfocado en ella; la primera vez, en el
        // primero (no en el que quede debajo). Se guarda aparte del focusRestorer: el Inicio deja de pintar la fila al
        // subir a la cabecera y con ella se perdía el recuerdo, así que al bajar se caía en otro cartel.
        var ultimo by rememberSaveable { mutableStateOf<String?>(null) }
        val focos = remember { HashMap<String, FocusRequester>() }
        val estadoFila = androidx.compose.foundation.lazy.rememberLazyListState()
        // Como estado: al alargarse la fila no se vuelven a componer los carteles que ya estaban.
        val total by rememberUpdatedState(items.size)
        val alFinal by rememberUpdatedState(onCercaDelFinal)
        // Atrás con el foco lejos del principio lo lleva al primer cartel (AtrasEnFila).
        AtrasAlPrincipio(
            conFoco = conFoco,
            indice = ultimo?.let { k -> items.indexOfFirst { clave(it) == k } } ?: -1,
            estado = estadoFila,
            primero = { items.firstOrNull()?.let { focos[clave(it)] } },
        )
        LazyRow(
            state = estadoFila,
            modifier = Modifier
                .focusProperties {
                    onEnter = {
                        val destino = ultimo?.let(focos::get) ?: items.firstOrNull()?.let { focos[clave(it)] }
                        if (destino != null) runCatching { destino.requestFocus() }
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = margen, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            itemsIndexed(items, key = { _, it -> clave(it) }) { indice, it ->
                val k = clave(it)
                val foco = remember { FocusRequester() }
                DisposableEffect(k) {
                    focos[k] = foco
                    onDispose { if (focos[k] === foco) focos.remove(k) }
                }
                val cartel = @Composable {
                    Cartel(it, { enfocado ->
                        ultimo = k
                        onFoco(enfocado)
                        if (cercaDelFinal(indice, total)) alFinal?.invoke()
                    }, { abierto ->
                        NavegacionFichas.actual.abrir(abierto)
                        onClick(abierto)
                    }, Modifier.focusRequester(foco).devolverFoco(it.id == idAlVolver, onVuelto), onMantener, vista(it), anchoCartel)
                }
                if (!conTitulos) {
                    cartel()
                } else {
                    Column(Modifier.width(100.dp)) {
                        cartel()
                        // Con hueco arriba: el cartel crece con el foco y no debe tapar el nombre.
                        Text(
                            it.name, Modifier.padding(top = 12.dp), fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Cuántos carteles antes del final de una fila se piden más: a paso normal da tiempo a que lleguen antes de tocar el
 * final, y es menos de lo que cabe en pantalla (unos 15).
 */
const val MARGEN_FINAL = 10

/** Si el cartel [indice] de una fila de [total] está tan cerca del final que hay que pedir más. */
fun cercaDelFinal(indice: Int, total: Int): Boolean = total > 0 && indice >= total - MARGEN_FINAL

/** Gris de un cartel sin imagen (y de su esqueleto). */
val GRIS_CARTEL = Color(0xFF1C1C1E)

/**
 * Esqueleto de una fila de carteles mientras llega (cristal.md §9.11: el sitio de lo que viene, sin «Cargando…»). Misma
 * geometría que [FilaCarteles] para que nada salte al llegar, y quieto: sin brillo que se pinte en cada fotograma.
 */
@Composable
fun FilaEsqueleto(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = 50.dp, bottom = 8.dp).size(150.dp, ALTO_TITULO_FILA).padding(vertical = 3.dp)
            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)))
        Row(Modifier.padding(horizontal = 50.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(15.dp)) {
            // Ocho carteles llenan el ancho de la tele (960 dp); los que no caben se recortan.
            repeat(8) { Box(Modifier.size(100.dp, 150.dp).background(GRIS_CARTEL, RADIO)) }
        }
    }
}

val ALTO_CABECERA_ENFOCADA = 150.dp

private fun clave(item: MetaPreview) = "${item.apiType}:${item.id}"

/** Píldora amarilla con la nota IMDb (formato español: 8,5). */
@Composable
fun NotaImdbEtiqueta(nota: Float, modifier: Modifier = Modifier) {
    Text(
        "IMDb " + String.format(Locale("es", "ES"), "%.1f", nota),
        modifier.background(AMARILLO_IMDB, RoundedCornerShape(3.dp)).padding(horizontal = 4.5.dp, vertical = 1.5.dp),
        color = Color.Black, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.Bold,
    )
}

/**
 * Información del título enfocado: el logo de su plataforma (sin «En Prime Video»),
 * título, nota IMDb, año y sinopsis. Se reserva siempre su alto para que las filas no salten al cambiar de título.
 */
@Composable
fun CabeceraEnfocada(item: MetaPreview?, nota: Float?, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().height(ALTO_CABECERA_ENFOCADA).padding(start = 50.dp, end = 400.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (item == null) return@Column
        insigniaDe(item)?.let { LogoPlataforma(it, Modifier.size(22.dp)) }
        Text(item.name, fontSize = EscalaTv.TITULO_2, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        // Alto fijo: la nota IMDb llega 400 ms después y es algo más alta que el año; sin esto la sinopsis bajaba y
        // subía unos píxeles en cada cartel.
        Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            nota?.let { NotaImdbEtiqueta(it) }
            item.releaseInfo?.let { Text(it, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = ALFA_ANO_CABECERA)) }
        }
        item.description?.let(com.nuvio.tv.balootv.ficha.SinopsisSinAnuncio::limpiar)?.let {
            Text(it, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = ALFA_SINOPSIS_CABECERA), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Opacidades del texto secundario de [CabeceraEnfocada] (año y sinopsis); su contraste lo mide ContrasteTest. */
const val ALFA_ANO_CABECERA = 0.8f
const val ALFA_SINOPSIS_CABECERA = 0.78f

/** Paradas horizontales del velo del título enfocado (posición en el ancho → negro con su opacidad). */
internal val PARADAS_VELO_ENFOCADO = arrayOf(0f to Color.Black.copy(alpha = 0.9f), 0.4f to Color.Black.copy(alpha = 0.6f), 0.75f to Color.Transparent)

/** Velo del fondo del título enfocado: oscuro a la izquierda (donde va el texto) y abajo. */
val VELO_ENFOCADO = veloDoble(
    PARADAS_VELO_ENFOCADO,
    arrayOf(0.45f to Color.Transparent, 1f to Color.Black),
)

/** Fondo del título enfocado, arriba a la derecha y fundido a negro (sin desenfoque en tiempo real). */
@Composable
fun FondoEnfocado(url: String?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(340.dp)) {
        FondoFundido(url, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().velo(VELO_ENFOCADO))
    }
}

@Immutable
data class OpcionChip(val nombre: String, val plataforma: Plataforma?)

/** Chips de cristal para filtrar por plataforma. */
@Composable
fun ChipsPlataforma(plataformas: List<Plataforma>, elegida: Plataforma?, onElegir: (Plataforma?) -> Unit, modifier: Modifier = Modifier) {
    val opciones = listOf(OpcionChip("Todas", null)) + plataformas.map { OpcionChip(it.nombre, it) }
    // Al entrar en los chips, la primera vez el foco cae en el elegido.
    val elegido = remember { FocusRequester() }
    LazyRow(modifier.focusRestorer(elegido), contentPadding = PaddingValues(horizontal = 50.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(opciones, key = { it.nombre }) { o ->
            val activa = o.plataforma == elegida
            Surface(
                onClick = { onElegir(o.plataforma) },
                modifier = if (activa) Modifier.focusRequester(elegido) else Modifier,
                shape = ClickableSurfaceDefaults.shape(CAPSULA),
                // Blanco solo con el foco; el elegido, en cristal más claro (si no, parecían dos enfocados).
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (activa) ELEGIDO else Color.White.copy(alpha = 0.08f),
                    contentColor = Color.White,
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)), shape = CAPSULA)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            ) {
                Text(o.nombre, Modifier.padding(horizontal = 11.dp, vertical = 5.5.dp), fontSize = EscalaTv.PIE_2,
                    fontWeight = if (activa) FontWeight.Bold else FontWeight.SemiBold)
            }
        }
    }
}
