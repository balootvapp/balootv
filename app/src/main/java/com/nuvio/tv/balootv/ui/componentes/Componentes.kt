package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Image
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.CompositingStrategy
import coil3.compose.asPainter
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.cabecera.HuecoTitulo
import com.nuvio.tv.balootv.ui.cabecera.ImagenesDeLogo
import com.nuvio.tv.balootv.ui.cabecera.PeticionLogo
import com.nuvio.tv.balootv.ui.cabecera.ReglaHueco
import com.nuvio.tv.balootv.ui.cabecera.claveTitulo
import com.nuvio.tv.balootv.ui.EnTuLista
import com.nuvio.tv.balootv.ui.ReglaVisto
import com.nuvio.tv.balootv.ui.VistoEnCarteles
import com.nuvio.tv.balootv.nota.ReglaNotasCarteles
import com.nuvio.tv.balootv.carteles.Avance
import com.nuvio.tv.balootv.carteles.CartelAPintar
import com.nuvio.tv.balootv.carteles.CartelesEnUso
import com.nuvio.tv.balootv.carteles.ContenidoCartel
import com.nuvio.tv.balootv.carteles.EjemploCartel
import com.nuvio.tv.balootv.carteles.EsperaDeEstilo
import com.nuvio.tv.balootv.carteles.FichaCartel
import com.nuvio.tv.balootv.carteles.EstiloCartel
import com.nuvio.tv.balootv.carteles.FormaCartel
import com.nuvio.tv.balootv.carteles.LoSabido
import com.nuvio.tv.balootv.carteles.DatosCarteles
import com.nuvio.tv.balootv.carteles.EtiquetaCartel
import com.nuvio.tv.balootv.carteles.FormaNotas
import com.nuvio.tv.balootv.carteles.SitioNota
import com.nuvio.tv.balootv.carteles.LocalOpcionesCarteles
import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.balootv.carteles.TituloDeEjemplo
import com.nuvio.tv.balootv.carteles.ProgresoEnCarteles
import com.nuvio.tv.balootv.carteles.VistoEnCartel
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.memory.MemoryCache
import coil3.size.Precision
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import com.nuvio.tv.balootv.catalogo.CartelesLatinos
import com.nuvio.tv.balootv.catalogo.CatalogoEntryPoint
import com.nuvio.tv.balootv.catalogo.cartelElegido
import com.nuvio.tv.balootv.ficha.LogosEntryPoint
import com.nuvio.tv.domain.model.InsigniaPlataforma
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay

private val RADIO = RoundedCornerShape(7.dp)
const val ESCALA_FOCO = 1.1f
private val BORDE_FOCO = 1.5.dp
private val COLOR_BORDE_FOCO = Color.White.copy(alpha = 0.9f)
private const val ESCALA_PULSADO = 1.03f

/** Alto del título de una fila de carteles (una línea de CUERPO): fijo, para saber dónde quedan los carteles. */
internal val ALTO_TITULO_FILA = 18.dp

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
/** Fondo de la marca «en tu lista»: el cristal de los paneles, algo más opaco para leerse sobre cualquier cartel. */
private val MARCA_LISTA = Color(0xFF242428).copy(alpha = 0.85f)

/**
 * Cartel 2:3: crece y se bordea de blanco al enfocarlo; logo de plataforma arriba.
 * El crecimiento lo hace la propia [TarjetaFoco], al dibujar: si se escalara el cartel por fuera, las listas lo verían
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
    /** Sobre el tamaño elegido en Ajustes: más pequeños en el buscador, para que quepan más filas. */
    proporcion: Float = 1f,
    /** Marca lo que ya está en Mi lista ([EnTuLista]); en la propia Mi lista no, que lo estaría todo. */
    marcaLista: Boolean = true,
    /**
     * En Buscar: un cartel que va a llevar estilo no pinta antes el de siempre. Deja su hueco gris hasta que se sabe lo que le
     * falta ([EsperaDeEstilo]) y sale ya compuesto.
     */
    esperaEstilo: Boolean = false,
) {
    val ritmo = LocalRitmo.current
    // Una sola lectura del conjunto ya calculado: cambia solo cuando cambia la lista.
    val claves = if (marcaLista) EnTuLista.actual else emptySet()
    val enLista = remember(claves, item.id, item.imdbId) { EnTuLista.contiene(claves, item) }
    // Lo visto, igual: un conjunto ya calculado con los dos ids de cada título ([VistoEnCarteles]).
    val vistos = VistoEnCarteles.actual
    val visto = remember(vistos, item.id, item.imdbId) { ReglaVisto.contiene(vistos, item) }
    // El estilo elegido en Ajustes › Catálogo › Carteles. Con el de siempre no se compone, ni se lee, ni se pide nada más.
    val opciones = LocalOpcionesCarteles.current ?: CartelesEnUso.actual
    val ancho = opciones.tamano.ancho * proporcion
    val avances = if (opciones.porDondeVas || opciones.aspecto.ano) ProgresoEnCarteles.actual else emptyMap()
    val avance = if (visto) null else remember(avances, item.id, item.imdbId) { ProgresoEnCarteles.de(avances, item) }
    val elegido = cartelDe(item)
    val porLlegar = elegido.porLlegar
    // El cartel de siempre se va bajando sin verse mientras se mira si es el bueno, que casi siempre lo es; así sale en cuanto se sabe.
    val bajando = porLlegar && opciones.talCual && item.rotulo == null
    val base = elegido.url.takeIf { bajando || !porLlegar }
    val enEspera = if (esperaEstilo) remember { booleanArrayOf(false) } else null
    val compuesto = when {
        !opciones.talCual -> contenidoDe(item, base, opciones, avance, visto, enEspera)
        // Con el estilo de siempre, el día de «Episodios de esta semana» se compone igual. No le falta nada, así que sale de una vez.
        item.rotulo != null -> remember(item.name, item.apiType, base, item.ficha, avance, visto, opciones, item.rotulo, Frases.idioma) {
            ContenidoCartel.de(item.name, item.apiType.let { it == "series" || it == "tv" }, base, item.ficha ?: FichaCartel(), null, avance, visto, opciones, rotulo = item.rotulo)
        }
        else -> null
    }
    // Con el hueco gris no hay imagen, ni nombre, ni marcas: todo sale a la vez.
    val hueco = porLlegar || enEspera != null && !opciones.talCual && enEspera[0]
    // Si su imagen no llega, el cartel de siempre (hasta que vuelva a salir en pantalla) y no un hueco.
    var fallido by remember(compuesto) { mutableStateOf(false) }
    val contenido = compuesto.takeUnless { fallido }
    var enfocado by remember { mutableStateOf(false) }
    // En reposo se apagan los carteles sin foco (despacio) y vuelven al momento con cualquier tecla.
    val apagado = ritmo.inactivo && !enfocado
    val alfa by animateFloatAsState(if (apagado) ALFA_REPOSO else 1f, tween(if (apagado) 900 else 150), label = "reposo")
    // Tarjeta ligera en vez del Surface de tv-material; se hunde un poco al pulsarlo, antes de abrir la ficha
    // (como en el Apple TV).
    TarjetaFoco(
        onClick = { onClick(item) },
        onLongClick = onMantener?.let { mantener -> { mantener(item) } },
        modifier = modifier
            .size(ancho, ancho * 1.5f)
            .graphicsLayer { alpha = alfa }
            .onFocusChanged {
                enfocado = it.isFocused
                if (it.isFocused) onFoco(item)
            },
        forma = RADIO,
        // La Entrada tiene dos muescas por las que se ve lo de detrás.
        fondo = if (contenido?.estilo == EstiloCartel.ENTRADA) Color.Transparent else GRIS_CARTEL,
        anchoBorde = BORDE_FOCO,
        colorBorde = COLOR_BORDE_FOCO,
        escalaFoco = ESCALA_FOCO,
        escalaPulsado = ESCALA_PULSADO,
    ) {
        Box(Modifier.fillMaxSize()) {
            // Al tamaño de la tarjeta enfocada, que crece (TamanoImagen, idea de Nuvio Arc).
            val anchoPx = with(androidx.compose.ui.platform.LocalDensity.current) { (ancho * ESCALA_FOCO).roundToPx() }
            val cartel = remember(base, anchoPx) { com.nuvio.tv.balootv.rendimiento.TamanoImagen.cartel(base, anchoPx) }
            // Lo último pintado: si el cartel cambia de tamaño (en Buscar, al recogerse el teclado), se ve hasta que llega
            // la imagen nueva, y no un hueco gris.
            val pintada = remember(item.id) { arrayOfNulls<MemoryCache.Key>(1) }
            // Lo que ha llegado sin verse: cuenta como pintado solo si acaba siendo el bueno.
            val sinVer = remember(item.id) { arrayOfNulls<Pair<String?, MemoryCache.Key?>>(1) }
            if (!porLlegar) sinVer[0]?.let { (de, clave) -> if (de == cartel) pintada[0] = clave; sinVer[0] = null }
            // Con [esperaEstilo], debajo del compuesto que llega no va el cartel de siempre, aunque esté en memoria.
            val modelo = if (contenido == null) pedidoSinHueco(cartel, anchoPx, pintada[0]) else pedidoCompuesto(contenido, anchoPx, cartel.takeUnless { esperaEstilo }, pintada[0])
            val fundido = remember { Fundido() }
            if (contenido != null) LaunchedEffect(fundido) { fundido.repintar() }
            if (!hueco || bajando) AsyncImage(
                model = modelo, contentDescription = item.name, contentScale = ContentScale.Crop,
                modifier = if (bajando) Modifier.fillMaxSize().alpha(0f) else if (contenido == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().then(fundido.alAcabar),
                // Lo visto en gris: compuesto ya viene gris; el de siempre, con un filtro.
                colorFilter = GRIS_VISTO.takeIf { contenido == null && visto && opciones.visto == VistoEnCartel.GRIS },
                // Medida (rama experimental): cuándo tiene sus carteles la primera fila del Inicio.
                onSuccess = {
                    com.nuvio.tv.balootv.medida.MedidaCarteles.pintado(clave(item))
                    if (bajando) sinVer[0] = cartel to it.result.memoryCacheKey else pintada[0] = it.result.memoryCacheKey
                    if (contenido != null) fundido.vez++
                },
                onError = { if (contenido != null) fallido = true },
            )
            if (cartel == null && contenido == null && !hueco) {
                Text(item.name, Modifier.align(Alignment.BottomStart).padding(6.dp * opciones.tamano.escala), fontSize = EscalaTv.PIE_2 * opciones.tamano.escala, fontWeight = FontWeight.Bold, maxLines = 3)
            }
            if (!hueco) MarcasDelCartel(opciones, opciones.tamano.escala, if (opciones.plataforma) insigniaDe(item) else null, visto, enLista, avance, porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE, conRotulo = item.rotulo != null)
        }
    }
}

/**
 * Las marcas de un cartel, iguales en todos los estilos; crecen con el cartel ([e]: lo que mide respecto al Normal). [porSalir]: con la
 * etiqueta de lo que aún no se puede ver, sin plataforma ni notas a la derecha.
 */
@Composable
private fun BoxScope.MarcasDelCartel(opciones: OpcionesCarteles, e: Float, insignia: InsigniaPlataforma?, visto: Boolean, enLista: Boolean, avance: Avance?, porSalir: Boolean, conRotulo: Boolean = false) {
    // Las mismas medidas que [PlanoCartel.ARRIBA] y [PlanoCartel.ARRIBA_CON_NOVEDADES], de 5 en 5.
    val arriba = if (opciones.bajan || porSalir || conRotulo) 16.dp else 5.dp
    if (insignia != null && !porSalir) LogoPlataforma(insignia, Modifier.align(Alignment.TopStart).padding(start = 5.dp * e, top = arriba * e).size(15.dp * e))
    // Con las notas en columna, visto y Mi lista les dejan la esquina y van debajo de la plataforma.
    val sitio = if (!opciones.marcasALaIzquierda || porSalir) Modifier.align(Alignment.TopEnd).padding(end = 5.dp * e, top = arriba * e)
    else Modifier.align(Alignment.TopStart).padding(start = 4.dp * e, top = (if (insignia != null) arriba + 18.dp else arriba) * e)
    if (visto && opciones.visto == VistoEnCartel.MARCA) {
        Box(sitio.size(17.dp * e).background(Color.White.copy(alpha = 0.92f), CircleShape),
            contentAlignment = Alignment.Center) {
            Icono(Simbolo.VISTO, 13.dp * e, color = Color.Black, descripcion = Frases.navegacion.vista)
        }
    } else if (enLista && !visto && opciones.enMiLista) {
        // En Mi lista: discreta, en cristal oscuro y con el icono de «ya en Mi lista», para no confundirla con
        // el ✓ blanco de vista ni competir con el foco (el blanco es solo para lo enfocado).
        Box(sitio.size(17.dp * e).background(MARCA_LISTA, RoundedCornerShape(5.dp * e)),
            contentAlignment = Alignment.Center) {
            Icono(Simbolo.APUNTADA, 12.dp * e, color = Color.White.copy(alpha = 0.9f), descripcion = Frases.navegacion.enTuLista)
        }
    }
    // Por dónde vas; en la Entrada lo dicen los puntos.
    if (avance != null && opciones.porDondeVas && opciones.estilo != EstiloCartel.ENTRADA) {
        // Sobre una pestaña o una barra clara, lo que falta va en oscuro: en blanco no se vería dónde acaba.
        val pegada = opciones.look.forma.let { it == FormaCartel.PESTANA || it == FormaCartel.BARRA } && opciones.conLinea ||
            opciones.sitioNota == SitioNota.ABAJO && opciones.formaNotas.let { it == FormaNotas.PESTANA || it == FormaNotas.BARRA }
        Spacer(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().height(1.5.dp * e).drawBehind {
                drawRect(if (pegada) Color.Black.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.28f))
                drawRect(Color.White, size = Size(size.width * avance.fraccion, size.height))
            },
        )
    }
}

/**
 * El cartel de [titulo] con [o], quieto y sin foco: el grande de Ajustes › Catálogo › Carteles. Al cambiar algo, pasa de uno a otro
 * con un fundido. Null: no hay título que mostrar, y queda su hueco. [ancho]: lo que mide; el dibujo y las marcas crecen con él.
 * [tamanoImagen]: el de TMDB que se pide para su imagen.
 */
@Composable
fun CartelDeEjemplo(
    titulo: TituloDeEjemplo?, caso: EjemploCartel, o: OpcionesCarteles, modifier: Modifier = Modifier, ancho: Dp = o.tamano.ancho, tamanoImagen: String = IMAGEN_CARTEL,
) {
    var entrada by remember { mutableStateOf(false) }
    Box(
        modifier.size(ancho, ancho * 1.5f).clip(RADIO_GRANDE.takeIf { ancho > TamanoCartel.MUY_GRANDE.ancho } ?: RADIO)
            .background(if (entrada) Color.Transparent else GRIS_CARTEL),
    ) {
        if (titulo != null) DibujoDeEjemplo(titulo, caso, o, ancho, with(LocalDensity.current) { ancho.roundToPx() }, tamanoImagen) { entrada = it }
    }
}

/**
 * Un cartel del Inicio de ejemplo de Ajustes: se enfoca, crece y se bordea como los de verdad, pero OK y mantener pulsado no hacen
 * nada. Sus datos ya se saben, así que sale de una vez con su estilo. Mide lo que el tamaño de [o].
 */
@Composable
fun CartelDeMuestra(titulo: TituloDeEjemplo, caso: EjemploCartel, o: OpcionesCarteles, modifier: Modifier = Modifier) {
    val ancho = o.tamano.ancho
    var entrada by remember { mutableStateOf(false) }
    TarjetaFoco(
        onClick = {},
        modifier = modifier.size(ancho, ancho * 1.5f),
        forma = RADIO,
        fondo = if (entrada) Color.Transparent else GRIS_CARTEL,
        anchoBorde = BORDE_FOCO,
        colorBorde = COLOR_BORDE_FOCO,
        escalaFoco = ESCALA_FOCO,
        escalaPulsado = ESCALA_FOCO,
    ) {
        // Los mismos píxeles que piden los carteles de verdad, los de la tarjeta enfocada: sus imágenes ya suelen estar guardadas.
        Box(Modifier.fillMaxSize()) { DibujoDeEjemplo(titulo, caso, o, ancho, with(LocalDensity.current) { (ancho * ESCALA_FOCO).roundToPx() }, IMAGEN_CARTEL) { entrada = it } }
    }
}

/** Lo de dentro de un cartel de ejemplo: su imagen, compuesta o tal cual, y sus marcas. [esEntrada]: avisa de si el estilo deja ver lo de detrás. */
@Composable
private fun BoxScope.DibujoDeEjemplo(titulo: TituloDeEjemplo, caso: EjemploCartel, o: OpcionesCarteles, ancho: Dp, anchoPx: Int, tamanoImagen: String, esEntrada: (Boolean) -> Unit) {
    val contexto = LocalContext.current
    val visto = caso == EjemploCartel.VISTO
    val avance = remember(titulo, caso) { titulo.avance(caso) }
    val base = cartelDe(titulo.item).url?.let { if (tamanoImagen == IMAGEN_CARTEL) it else it.replace("/$IMAGEN_CARTEL/", "/$tamanoImagen/") }
    val conClave = DatosCarteles.conClave
    val compuesto = remember(titulo, caso, base, avance, visto, o, conClave, tamanoImagen, Frases.idioma) {
        if (o.talCual) null
        else ContenidoCartel.de(titulo.item.name, titulo.serie, base, titulo.fichaDe(caso), titulo.nota, avance, visto, o, titulo.webs, conClave, premio = titulo.premioDe(caso), tamanoImagen = tamanoImagen)
    }
    // Como en [Cartel]: sin su imagen (sin red y sin haberla bajado nunca), el cartel de siempre y no un hueco.
    var fallido by remember(compuesto) { mutableStateOf(false) }
    val contenido = compuesto.takeUnless { fallido }
    // La Entrada tiene dos muescas por las que se ve lo de detrás.
    val entrada = contenido?.estilo == EstiloCartel.ENTRADA
    LaunchedEffect(entrada) { esEntrada(entrada) }
    var anterior by remember { mutableStateOf<MemoryCache.Key?>(null) }
    val fundido = remember { Fundido() }
    LaunchedEffect(fundido) { fundido.repintar() }
    AsyncImage(
        model = remember(contenido, anchoPx, base, contenido?.let(CartelAPintar::idiomasDe)) {
            ImageRequest.Builder(contexto)
                .data(contenido?.let { CartelAPintar(it, anchoPx) } ?: com.nuvio.tv.balootv.rendimiento.TamanoImagen.cartel(base, anchoPx))
                .placeholderMemoryCacheKey(anterior).crossfade(FUNDIDO_MS).build()
        },
        contentDescription = titulo.item.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().then(fundido.alAcabar),
        colorFilter = GRIS_VISTO.takeIf { contenido == null && visto && o.visto == VistoEnCartel.GRIS },
        onSuccess = { anterior = it.result.memoryCacheKey; fundido.vez++ },
        onError = { if (contenido != null) fallido = true },
    )
    MarcasDelCartel(o, ancho / TamanoCartel.NORMAL.ancho, titulo.plataforma.takeIf { o.plataforma }, visto, caso == EjemploCartel.EN_MI_LISTA, avance, porSalir = contenido?.etiqueta == EtiquetaCartel.PROXIMAMENTE)
}

/** El tamaño de TMDB de los carteles de las listas, y el del cartel grande de Ajustes. */
private const val IMAGEN_CARTEL = "w342"
const val IMAGEN_CARTEL_GRANDE = "w500"
/** El radio del cartel grande de Ajustes: el de siempre, crecido con él. */
private val RADIO_GRANDE = RoundedCornerShape(13.dp)

/** Lo visto, en gris y un poco más oscuro. */
private val GRIS_VISTO = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f); timesAssign(ColorMatrix().apply { setToScale(0.8f, 0.8f, 0.8f, 1f) }) },
)

/**
 * Lo que va pintado en un cartel con estilo, o null mientras se pinta el de siempre: aún no se sabe lo que le falta, no
 * se ha podido saber, o no hay nada que añadirle. Lo que falta se pide solo si el cartel sigue en pantalla un momento.
 */
@Composable
private fun contenidoDe(
    item: MetaPreview, cartel: String?, o: OpcionesCarteles, avance: Avance?, visto: Boolean,
    /**
     * Solo en Buscar: aquí se apunta si el cartel deja su hueco mientras tanto ([EsperaDeEstilo]). Entonces no hay pausa antes de
     * pedir, salvo en ráfaga: pasar de largo sigue sin pedir nada.
     */
    enEspera: BooleanArray? = null,
): ContenidoCartel? {
    val ritmo = LocalRitmo.current
    val tipo = item.apiType
    val conClave = DatosCarteles.conClave
    // Lo que se pide depende de estas opciones; con otra letra o en otra escala vale lo mismo.
    val pide = listOf(o.arte, o.aspecto.genero, o.aspecto.ano, o.aspecto.nota, o.websEnUso(conClave).takeIf { o.aspecto.nota.conWebs }, o.conFechas, o.premios)
    // Las del idioma del contenido: al cambiar, se vuelve a mirar y lo que se estaba pidiendo ya no llega aquí.
    val fichas = DatosCarteles.fichas
    var sabido by remember(item.id, item.imdbId, tipo, item.ficha, pide, fichas) { mutableStateOf(LoSabido.ahora(item, o)) }
    if (sabido.falta || sabido.faltaPremio) {
        LaunchedEffect(item.id, item.imdbId, tipo, item.ficha, pide, fichas) {
            if (enEspera == null || ritmo.rafaga) delay(ReglaNotasCarteles.PAUSA_MS)
            sabido = LoSabido.pedir(item, o)
        }
    }
    val s = sabido
    if (enEspera != null) {
        // Si lo que falta tarda, el cartel de siempre, como en las demás pantallas.
        val pasado = if (s.falta) produceState(false, item.id, item.imdbId, tipo, listOf(pide, fichas)) { delay(EsperaDeEstilo.TOPE_MS); value = true }.value else false
        enEspera[0] = !EsperaDeEstilo.pinta(esperaEstilo = true, talCual = false, falta = s.falta, fallo = s.fallo, pasado = pasado)
    }
    return remember(s, cartel, item.name, o, avance, visto, conClave, item.rotulo, Frases.idioma) {
        // Con el día de «Episodios de esta semana» se compone con lo que ya se sabe: el día no espera a la nota ni depende de la red.
        if ((s.falta || s.fallo) && item.rotulo == null) null
        else ContenidoCartel.de(item.name, tipo == "series" || tipo == "tv", cartel, s.ficha, s.nota, avance, visto, o, s.webs, conClave, premio = s.premio, rotulo = item.rotulo)
            .takeIf { it.escrito || it.conTitulo || it.etiqueta != null || it.rotulo != null }
    }
}

/**
 * Un repintado al acabar el fundido de Coil: su último fotograma aún lleva debajo la imagen de antes, y ahí se quedaría
 * (se pintarían dos imágenes por cartel y, en la Entrada, se vería el cartel viejo por las muescas).
 */
private class Fundido {
    /** Imágenes llegadas. */
    var vez by mutableIntStateOf(0)
    private var acabado by mutableIntStateOf(0)
    private var dibujada = 0
    private val empieza = Channel<Unit>(Channel.CONFLATED)

    /**
     * Lee el estado solo al dibujar: el repintado no recompone nada. El fundido cuenta desde el primer dibujo, no desde
     * que llega la imagen (un cartel preparado fuera de la pantalla se dibuja mucho después).
     */
    val alAcabar = Modifier.drawWithContent {
        acabado
        drawContent()
        if (dibujada != vez) { dibujada = vez; empieza.trySend(Unit) }
    }

    suspend fun repintar() {
        while (true) {
            empieza.receive()
            delay(FUNDIDO_MS + 60L)
            acabado++
        }
    }
}

private const val FUNDIDO_MS = 220

/** La imagen compuesta, pedida a Coil. Si ya se veía otra ([pintada], o el cartel de siempre), pasa a ella con un fundido corto. */
@Composable
private fun pedidoCompuesto(c: ContenidoCartel, anchoPx: Int, antes: String?, pintada: MemoryCache.Key?): ImageRequest {
    val contexto = LocalContext.current
    return remember(c, anchoPx, antes, CartelAPintar.idiomasDe(c)) {
        ImageRequest.Builder(contexto).data(CartelAPintar(c, anchoPx)).crossfade(FUNDIDO_MS)
            .apply { if (pintada != null) placeholderMemoryCacheKey(pintada) else placeholderMemoryCacheKey(antes) }.build()
    }
}

/**
 * El cartel de siempre: su dirección tal cual o, si cambia de tamaño, un pedido con el suyo (dos tamaños pueden compartir
 * dirección, y sin él se estiraría la imagen pequeña) y con lo que ya se veía ([pintada]) debajo mientras llega.
 */
@Composable
private fun pedidoSinHueco(cartel: String?, anchoPx: Int, pintada: MemoryCache.Key?): Any? {
    val contexto = LocalContext.current
    val anchoPrimero = remember { anchoPx }
    return remember(cartel, anchoPx) {
        if (cartel == null || (pintada == null && anchoPx == anchoPrimero)) cartel
        else ImageRequest.Builder(contexto).data(cartel).size(anchoPx, anchoPx * 3 / 2).precision(Precision.INEXACT)
            .placeholderMemoryCacheKey(pintada).build()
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
        Row(Modifier.fillMaxWidth().padding(horizontal = 50.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TamanoCartel.HUECO_REJILLA)) {
            repeat(columnas) { i -> Box(Modifier.weight(1f)) { items.getOrNull(i)?.let { celda(it) } } }
        }
    }
}

/**
 * El cartel de [item]: si es un anime con cartel en castellano o en inglés ya elegido ([CartelesAnime]), ese, en
 * cualquier pantalla; si no, el suyo. Solo mira lo ya sabido, sin red. En latino, además, ni el del anime ni el suyo si es el de España y dice
 * otro nombre ([CartelesLatinos]). Mientras se mira, el suyo con [CartelElegido.porLlegar], para no enseñar uno y cambiarlo por otro.
 */
@Composable
private fun cartelDe(item: MetaPreview): CartelElegido {
    val contexto = LocalContext.current.applicationContext
    // Sin Hilt (vistas previas y pruebas), el suyo.
    val catalogo = remember(contexto, Frases.region) {
        runCatching { EntryPointAccessors.fromApplication(contexto, CatalogoEntryPoint::class.java).catalogo().let { it.carteles to it.latinos } }.getOrNull()
    }
    val carteles = catalogo?.first
    val esSerie = item.apiType == "series" || item.apiType == "tv"
    val cartel = remember(carteles, item.id, esSerie, item.poster) { cartelElegido(carteles, item.id, esSerie, item.poster) }
    val latinos = catalogo?.second ?: return CartelElegido(cartel)
    if (cartel == null) return CartelElegido(null)
    var bueno by remember(latinos, item.id, esSerie, cartel) { mutableStateOf(latinos.de(item.id, esSerie, cartel)) }
    if (bueno == null) LaunchedEffect(latinos, item.id, esSerie, cartel) {
        bueno = latinos.resuelto(item.id, esSerie, cartel)
    }
    return CartelElegido(bueno ?: cartel, porLlegar = bueno == null)
}

/** Lo que da [cartelDe]. [porLlegar]: aún no se sabe si [url] es el que va, y deja su hueco. */
private data class CartelElegido(val url: String?, val porLlegar: Boolean = false)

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

/** Se rehace al cambiar el idioma del contenido, también en un cartel ya pintado. */
@Composable
internal fun insigniaBuscada(item: MetaPreview, logos: LogosDePlataforma): InsigniaPlataforma? {
    val esSerie = item.apiType == "series" || item.apiType == "tv"
    val contenido = Frases.region
    val activas = logos.activas(contenido)
    var sabido by remember(item.id, esSerie, activas, contenido) { mutableStateOf(logos.yaSabido(item.id, esSerie, activas, contenido)) }
    LaunchedEffect(item.id, esSerie, activas, contenido) {
        if (sabido != null) return@LaunchedEffect
        logos.guardado(item.id, esSerie, activas, contenido)?.let { sabido = it; return@LaunchedEffect }
        delay(ESPERA_LOGO_MS)
        logos.preguntar(item.id, esSerie, activas, contenido)?.let { sabido = it }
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
    /** La memoria de qué se abrió desde la pantalla, y el nombre de esta fila en ella: al volver, el foco va a ese cartel. */
    vuelta: VueltaFoco? = null,
    claveVuelta: String = titulo,
    onMantener: ((MetaPreview) -> Unit)? = null,
    /** El nombre bajo cada cartel, donde no hay cabecera que diga cuál es el enfocado («Más como esta»). */
    conTitulos: Boolean = false,
    /** El foco ha llegado cerca del final ([cercaDelFinal]): para pedir más títulos. Se llama a cada paso por esa zona. */
    onCercaDelFinal: (() -> Unit)? = null,
    /** El foco ha llegado a un cartel: la fila como está ahora y su sitio en ella. */
    onVecinos: ((items: List<MetaPreview>, indice: Int) -> Unit)? = null,
    /** Ver [Cartel]. */
    proporcion: Float = 1f,
    /** Margen izquierdo del título y del primer cartel. */
    margen: Dp = 50.dp,
    /** Ver [Cartel]. */
    marcaLista: Boolean = true,
    /** Al subir, los títulos son otros (otra plataforma) y la fila vuelve al principio, salvo que tenga el foco. */
    tanda: Int = 0,
    /** Ver [Cartel]. */
    esperaEstilo: Boolean = false,
) {
    val tamano = tamanoDeCarteles()
    val idAlVolver = vuelta?.en(claveVuelta)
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
            titulo, Modifier.padding(start = margen, bottom = 8.dp).height(ALTO_TITULO_FILA.conLetra()).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        // Al entrar en la fila desde arriba o abajo se cae en el último cartel enfocado en ella; la primera vez, en el
        // primero (no en el que quede debajo). Se guarda aparte del focusRestorer: el Inicio deja de pintar la fila al
        // subir a la cabecera y con ella se perdía el recuerdo, así que al bajar se caía en otro cartel.
        var ultimo by rememberSaveable { mutableStateOf<String?>(null) }
        val focos = remember { HashMap<String, FocusRequester>() }
        // Al precargar la fila desde la lista de filas se construye también una pantalla de carteles (ARVIO 9bdddf70).
        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
        val estadoFila = androidx.compose.foundation.lazy.rememberLazyListState(
            // Sin clave: con otra estrategia la fila empezaría de cero y perdería su sitio.
            prefetchStrategy = remember { androidx.compose.foundation.lazy.LazyListPrefetchStrategy(nestedPrefetchItemCount = com.nuvio.tv.balootv.ui.cartelesPrecargaFila(tamano)) }
        )
        // Sin esto se quedaba en el cartel que tenía delante si también está en la lista nueva, a media fila.
        var tandaVista by rememberSaveable { mutableIntStateOf(tanda) }
        LaunchedEffect(tanda) {
            if (tandaVista != tanda && !conFoco) {
                ultimo = null
                estadoFila.scrollToItem(0)
            }
            tandaVista = tanda
        }
        // Como estado: al alargarse la fila no se vuelven a componer los carteles que ya estaban.
        val total by rememberUpdatedState(items.size)
        val alFinal by rememberUpdatedState(onCercaDelFinal)
        val lista by rememberUpdatedState(items)
        val alLlegar by rememberUpdatedState(onVecinos)
        // Atrás con el foco lejos del principio lo lleva al primer cartel (AtrasEnFila).
        AtrasAlPrincipio(
            conFoco = conFoco,
            indice = ultimo?.let { k -> items.indexOfFirst { clave(it) == k } } ?: -1,
            estado = estadoFila,
            primero = { items.firstOrNull()?.let { focos[clave(it)] } },
        )
        // Los carteles y el nombre de debajo no siguen «Tamaño del texto»; el título de la fila, sí.
        SinEscalaDeLetra { LazyRow(
            state = estadoFila,
            modifier = Modifier
                .cederVuelta(vuelta, claveVuelta)
                .focusProperties {
                    onEnter = {
                        // Lo que toca al volver va primero: en una ficha rehecha tras cerrar Android la app, la
                        // fila es nueva, no recuerda el último y llevaba el foco al primero.
                        val destino = idAlVolver?.let { id -> items.firstOrNull { it.id == id } }?.let { focos[clave(it)] }
                            ?: ultimo?.let(focos::get) ?: items.firstOrNull()?.let { focos[clave(it)] }
                        if (destino != null) runCatching { destino.requestFocus() }
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = margen, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(TamanoCartel.HUECO_FILA),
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
                        alLlegar?.invoke(lista, indice)
                        if (cercaDelFinal(indice, total)) alFinal?.invoke()
                    }, { abierto ->
                        NavegacionFichas.actual.abrir(abierto)
                        onClick(abierto)
                    }, Modifier.focusRequester(foco).devolverFoco(it.id == idAlVolver, { vuelta?.cumplida() }, { si -> vuelta?.alPonerse(si) }), onMantener, proporcion, marcaLista, esperaEstilo)
                }
                if (!conTitulos) {
                    cartel()
                } else {
                    Column(Modifier.width(tamano.ancho * proporcion)) {
                        cartel()
                        // Con hueco arriba: el cartel crece con el foco y no debe tapar el nombre.
                        Text(
                            it.name, Modifier.padding(top = tamano.huecoNombre), fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        } }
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
    val tamano = tamanoDeCarteles()
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.padding(start = 50.dp, bottom = 8.dp).size(150.dp, ALTO_TITULO_FILA).padding(vertical = 3.dp)
            .background(Color.White.copy(alpha = 0.1f), RoundedCornerShape(4.dp)))
        Row(Modifier.padding(horizontal = 50.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TamanoCartel.HUECO_FILA)) {
            // Los que caben enteros y el que asoma; lo que no cabe se recorta.
            repeat(tamano.porFila + 1) { Box(Modifier.size(tamano.ancho, tamano.ancho * 1.5f).background(GRIS_CARTEL, RADIO)) }
        }
    }
}

val ALTO_CABECERA_ENFOCADA = 150.dp

internal fun clave(item: MetaPreview) = item.claveTitulo

/** Píldora amarilla con la nota IMDb (formato español: 8,5). */
@Composable
fun NotaImdbEtiqueta(nota: Float, modifier: Modifier = Modifier) {
    Text(
        "IMDb " + Frases.formatos.decimal(nota),
        modifier.background(AMARILLO_IMDB, RoundedCornerShape(3.dp)).padding(horizontal = 4.5.dp, vertical = 1.5.dp),
        color = Color.Black, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.Bold,
    )
}

/**
 * Información del título enfocado: el logo de su plataforma (sin «En Prime Video»),
 * título (su logotipo o, si no tiene, el nombre), nota IMDb, año y sinopsis. Se reserva siempre su alto para que las filas no
 * salten al cambiar de título.
 */
@Composable
fun CabeceraEnfocada(
    item: MetaPreview?,
    nota: Float?,
    /** Lo que va en el sitio del título. Sin valor por defecto, para que ninguna pantalla se quede en texto por olvido. */
    hueco: HuecoTitulo,
    recuperarLogo: suspend (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().height(ALTO_CABECERA_ENFOCADA).padding(start = 50.dp, end = 400.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (item == null) return@Column
        insigniaDe(item)?.let { LogoPlataforma(it, Modifier.size(22.dp)) }
        TituloCabecera(item, hueco, recuperarLogo)
        // Alto fijo: la nota IMDb llega 400 ms después y es algo más alta que el año; sin esto la sinopsis bajaba y
        // subía unos píxeles en cada cartel.
        Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
            nota?.let { NotaImdbEtiqueta(it) }
            item.releaseInfo?.let { Text(it, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = ALFA_ANO_CABECERA)) }
        }
        item.description?.let(com.nuvio.tv.balootv.ficha.SinopsisSinAnuncio::limpiar)?.let {
            val tamano = DescripcionEnUso.tamano
            Text(it, fontSize = tamano.letraCabecera, lineHeight = tamano.interlineadoCabecera, color = Color.White.copy(alpha = ALFA_SINOPSIS_CABECERA), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Alto del título de [CabeceraEnfocada]: el mismo vacío, con texto o con logotipo, para que nada salte cuando llega. */
val ALTO_TITULO_CABECERA = ImagenesDeLogo.ALTO_DP.dp

/** Entrada del título cuando su sitio ha estado vacío. En la tele, con las animaciones a 0,5x, son 200 ms. */
private const val FUNDIDO_TITULO_MS = 400

/**
 * El logotipo del título o, si no tiene o no llega, su nombre; mientras se mira, nada ([ReglaHueco]). Solo entra con un
 * fundido si se ha llegado a ver el sitio vacío de este mismo título: lo que ya estaba listo sale puesto.
 */
@Composable
private fun TituloCabecera(item: MetaPreview, hueco: HuecoTitulo, recuperarLogo: suspend (String) -> Boolean) {
    val titulo = clave(item)
    val vistoVacio = remember(titulo) { booleanArrayOf(false) }
    SideEffect { if (hueco == HuecoTitulo.Vacio) vistoVacio[0] = true }
    val entrada = remember(titulo, hueco) { Animatable(if (vistoVacio[0]) 0f else 1f) }
    LaunchedEffect(entrada) { if (hueco != HuecoTitulo.Vacio) entrada.animateTo(1f, tween(FUNDIDO_TITULO_MS)) }
    Box(
        Modifier.fillMaxWidth().height(ALTO_TITULO_CABECERA).graphicsLayer {
            // Transparencia directa, sin una capa aparte; y leída aquí, para no recomponer en cada fotograma.
            compositingStrategy = CompositingStrategy.ModulateAlpha
            alpha = entrada.value
        },
        contentAlignment = Alignment.CenterStart,
    ) {
        when (hueco) {
            HuecoTitulo.Vacio -> Unit
            HuecoTitulo.Texto ->
                Text(item.name, fontSize = EscalaTv.TITULO_2, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            is HuecoTitulo.Logotipo -> LogotipoCabecera(hueco.url, item.name, entrada, recuperarLogo)
        }
    }
}

/**
 * El logotipo, sacado directamente de la memoria para que salga en el mismo fotograma que el resto de la cabecera. Si la
 * memoria lo ha soltado (al volver de una ficha, por ejemplo), [recuperar] lo trae y entra con el mismo fundido.
 */
@Composable
private fun LogotipoCabecera(url: String, nombre: String, entrada: Animatable<Float, AnimationVector1D>, recuperar: suspend (String) -> Boolean) {
    val contexto = LocalContext.current
    var lista by remember(url) { mutableStateOf(PeticionLogo.enMemoria(contexto, url)?.asPainter(contexto)) }
    LaunchedEffect(url) {
        if (lista == null && recuperar(url)) {
            entrada.snapTo(0f)
            lista = PeticionLogo.enMemoria(contexto, url)?.asPainter(contexto)
            entrada.animateTo(1f, tween(FUNDIDO_TITULO_MS))
        }
    }
    lista?.let { Image(it, nombre, Modifier.size(ImagenesDeLogo.ANCHO_DP.dp, ALTO_TITULO_CABECERA), Alignment.CenterStart, ContentScale.Fit) }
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
    val opciones = listOf(OpcionChip(Frases.navegacion.todasLasPlataformas, null)) + plataformas.map { OpcionChip(it.nombre, it) }
    // Al entrar en los chips, la primera vez el foco cae en el elegido.
    val elegido = remember { FocusRequester() }
    LazyRow(modifier.focusRestorer(elegido), contentPadding = PaddingValues(horizontal = 50.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        // Por el id de la plataforma y no por el nombre, que en «Todas» cambia con el idioma.
        items(opciones, key = { it.plataforma?.id ?: 0 }) { o ->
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
