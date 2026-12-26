package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.fuentes.Paginas
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.TextRange
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.R
import com.nuvio.tv.balootv.actualizador.EstadoActualizacion
import com.nuvio.tv.balootv.carteles.AcabadoCartel
import com.nuvio.tv.balootv.carteles.ArteCartel
import com.nuvio.tv.balootv.carteles.AspectoCartel
import com.nuvio.tv.balootv.carteles.CartelesGuardados
import com.nuvio.tv.balootv.carteles.FondoCartel
import com.nuvio.tv.balootv.carteles.TipoLetraCartel
import com.nuvio.tv.balootv.ui.fuentes.CampoTexto
import com.nuvio.tv.balootv.carteles.CartelesEnUso
import com.nuvio.tv.balootv.carteles.DatosCarteles
import com.nuvio.tv.balootv.carteles.EscalaNotas
import com.nuvio.tv.balootv.carteles.EtiquetaCartel
import com.nuvio.tv.balootv.carteles.FormaNotas
import com.nuvio.tv.balootv.carteles.SitioNota
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.nota.PasoClave
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.balootv.carteles.EjemploCartel
import com.nuvio.tv.balootv.carteles.EstiloCartel
import com.nuvio.tv.balootv.carteles.GeneroEnCartel
import com.nuvio.tv.balootv.carteles.LetraCartel
import com.nuvio.tv.balootv.carteles.NotaEnCartel
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.balootv.carteles.ReglaCarteles
import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.carteles.TextosCarteles
import com.nuvio.tv.balootv.carteles.VistoEnCartel
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.ui.componentes.DescripcionEnUso
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.LetraEnUso
import com.nuvio.tv.balootv.ui.componentes.LetraQueCabe
import com.nuvio.tv.balootv.ui.componentes.TamanoDescripcion
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.FilaPanel
import com.nuvio.tv.balootv.ui.componentes.ConDesplegables
import com.nuvio.tv.balootv.ui.componentes.Desplegable
import com.nuvio.tv.balootv.ui.componentes.GrupoAjustes
import com.nuvio.tv.balootv.ui.componentes.SEPARACION_GRUPOS
import com.nuvio.tv.balootv.ui.componentes.Icono
import com.nuvio.tv.balootv.ui.componentes.cristal
import com.nuvio.tv.balootv.ui.componentes.tamanoIcono
import com.nuvio.tv.balootv.ui.componentes.alPrincipioTrasEnfocar
import com.nuvio.tv.core.qr.QrCodeGenerator
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.data.local.StreamAutoPlayMode

/** Dónde está el código de BalooTV (GPL-3.0 obliga a ofrecerlo). */
const val TEXTO_CODIGO = "Código: github.com/balootvapp/balootv"

/** Atribución que exige TMDB. */
const val TEXTO_TMDB ="Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica. Fichas, carteles y fondos: The Movie Database (TMDB)."

/** El aviso que Trakt pide a las apps que usan su API. */
const val TEXTO_TRAKT = "BalooTV usa Trakt, pero no está avalada ni certificada por Trakt."

/** La frase exacta que pide Trakt, en inglés. */
const val TEXTO_TRAKT_EN = "BalooTV uses Trakt but is not endorsed or certified by Trakt."

/** SIMKL pide decir de dónde vienen sus datos (https://api.simkl.org, reglas de la API: pie o «Acerca de»). */
const val TEXTO_SIMKL = "Con SIMKL vinculado, lo visto y tu lista vienen de SIMKL (simkl.com), que no respalda ni certifica BalooTV."

/** De dónde salen las filas de Anime (su API pública pide nombrarla). */
const val TEXTO_ANILIST = "Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV."

/** MDBList pide decir de dónde vienen los datos; las webs, cada una con su nombre. */
const val TEXTO_MDBLIST = "Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los carteles son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. " +
    "Los nombres y logotipos de las webs son de sus dueños. Ninguna respalda ni certifica BalooTV."

/** Los demás servicios públicos a los que se conecta la app (la lista completa y qué se les envía, en LEGAL.md). */
const val TEXTO_SERVICIOS = "Saltos de intro, resumen y créditos: IntroDB (introdb.app, datos con licencia ODbL) y, en el anime, " +
    "AniSkip (aniskip.com) y ARM (arm.haglund.dev). Episodios, premios y nota de IMDb: Cinemeta, de Stremio (stremio.com). " +
    "Subtítulos externos: OpenSubtitles (opensubtitles.com). Avisos de contenido: api.tiffara.com. " +
    "Ninguno respalda ni certifica BalooTV."

/** Las letras de la app y su licencia (detalle en NOTICE.md). */
const val TEXTO_LETRAS = "Letras: Inter (rsms.me/inter) y Oswald (The Oswald Project Authors), con licencia SIL Open Font License 1.1."

/** El punto más claro del fondo de Ajustes: contra él se mide el contraste (ContrasteTest). */
internal val FONDO_CLARO = Color(0xFF1F2B2E)
internal val FONDO = Brush.radialGradient(listOf(FONDO_CLARO, Color(0xFF0D1012), Color.Black), radius = 1400f)

/** Opacidad de la licencia y los créditos de «Créditos y licencias»: llega a 4,5:1 sobre [FONDO_CLARO] (ContrasteTest). */
internal const val ALFA_CREDITOS = 0.5f
private val FORMA = RoundedCornerShape(10.dp)

/** El tamaño de las filas de Ajustes: la letra de cuerpo y más aire que en los paneles del reproductor. */
internal val RELLENO_FILA = PaddingValues(horizontal = 16.dp, vertical = 11.dp)

/** La marca de lo elegido: el mismo icono de «visto» que en el resto de la app. */
private val ELEGIDA = Pieza.Icono(Simbolo.VISTO, "Elegido")

/** Fila de Ajustes con el componente de la casa ([FilaPanel]) a su tamaño. */
@Composable
internal fun FilaAjustes(
    texto: String,
    modifier: Modifier = Modifier,
    valor: String? = null,
    icono: Simbolo? = null,
    elegida: Boolean = false,
    marcada: Boolean = false,
    /** false: no se puede tocar con lo elegido en otra fila; [valor] dice por qué. */
    activa: Boolean = true,
    onClick: () -> Unit,
) = FilaPanel(
    texto, elegida, onClick, modifier, activa = activa, icono = icono, valor = valor?.takeIf { it.isNotEmpty() },
    marca = ELEGIDA.takeIf { marcada }, tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_FILA,
)

/**
 * Una fila de Películas o Series con «Subir» y «Bajar» a su derecha (sin «Subir» la primera ni «Bajar» la última). Al
 * moverla, el foco sigue en el botón pulsado, o en el otro si en el borde desaparece, y la lista la sigue: con el foco
 * quieto en su sitio la fila se saldría de la pantalla. [foco] va en la fila y [modifier], en las tres cosas. [movida]:
 * hacia dónde se movió si es la última que se ha movido, y 0 si no; solo ella atrae el foco, no las que se apartan.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FilaConOrden(
    texto: String,
    visible: Boolean,
    puesto: Int,
    ultimo: Int,
    modifier: Modifier,
    foco: Modifier,
    movida: Int,
    onMover: (Int) -> Unit,
    onClick: () -> Unit,
) {
    val subir = remember { FocusRequester() }
    val bajar = remember { FocusRequester() }
    val traer = remember { BringIntoViewRequester() }
    // Solo al cambiar de puesto, no al pintarse (al entrar o al volver a verse la lista).
    val anterior = remember { intArrayOf(puesto) }
    LaunchedEffect(puesto) {
        val cambia = anterior[0] != puesto
        anterior[0] = puesto
        if (movida == 0 || !cambia) return@LaunchedEffect
        val haciaArriba = if (movida < 0) puesto > 0 else puesto == ultimo
        runCatching { (if (haciaArriba) subir else bajar).requestFocus() }
        traer.bringIntoView()
    }
    Row(Modifier.bringIntoViewRequester(traer), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FilaAjustes(texto, modifier.then(foco).weight(1f), marcada = visible, onClick = onClick)
        if (puesto > 0) FilaAjustes("Subir", modifier.focusRequester(subir).width(88.dp)) { onMover(-1) }
        if (puesto < ultimo) FilaAjustes("Bajar", modifier.focusRequester(bajar).width(88.dp)) { onMover(1) }
    }
}

/** Las pantallas a las que se entra desde Carteles: llevan su mismo ejemplo a la izquierda. */
private val DENTRO_DE_CARTELES = setOf(
    Subnivel.NOTAS, Subnivel.MDBLIST, Subnivel.ETIQUETAS, Subnivel.MARCAS, Subnivel.DISENOS, Subnivel.NOMBRE_DISENO, Subnivel.RETOCAR,
)

/** Texto sobre un grupo: lo que se lee pero no se pulsa (la cuenta conectada, la sesión caducada, la versión). */
@Composable
private fun Cabecera(texto: String) {
    Text(texto, color = Color.White, fontSize = EscalaTv.CUERPO, modifier = Modifier.padding(bottom = 12.dp, start = 24.dp, end = 24.dp))
}

/**
 * Ajustes de BalooTV: el icono y la explicación de lo enfocado a la izquierda; las filas de la configuración sencilla a
 * la derecha, con «Configuración avanzada» la penúltima. Al entrar en una fila, su detalle sustituye a la lista (y a
 * veces un nivel más: una cuenta, las plataformas, los créditos); Atrás vuelve y el foco cae en la fila de la que se
 * salió. Las fuentes (de enlaces y de subtítulos) y los primeros pasos son otras pantallas.
 */
@Composable
fun AjustesBalooTVScreen(
    onAbrirFuentes: () -> Unit,
    onAbrirFuentesSubtitulos: () -> Unit,
    onRepetirPrimerosPasos: () -> Unit,
    onVolver: () -> Unit,
    viewModel: AjustesBalooTVViewModel = hiltViewModel(),
    actualizacion: com.nuvio.tv.balootv.actualizador.ActualizacionViewModel = hiltViewModel(),
) {
    var avisoActualizacion by remember { mutableStateOf("") }
    val entradaGuardada by viewModel.entrada.collectAsState()
    val estadoAct by actualizacion.estado.collectAsState()
    val entrada = entradaGuardada?.copy(versionNueva = actualizacion.activo && estadoAct is EstadoActualizacion.Disponible)
    val plataformas by viewModel.plataformasConEstado.collectAsState()
    val vinculacion by viewModel.vinculacion.collectAsState()
    val vinculacionTrakt by viewModel.vinculacionTrakt.collectAsState()
    val vinculacionSimkl by viewModel.vinculacionSimkl.collectAsState()
    val catalogo by viewModel.catalogo.collectAsState()
    // Guardados al ir a Fuentes o a los primeros pasos: al volver, el foco sigue donde estaba.
    var abierta by rememberSaveable { mutableStateOf<SeccionAjustes?>(null) }
    var enfocada by rememberSaveable { mutableStateOf(SeccionAjustes.CUENTA) }
    /**
     * La fila que recibe el foco en la lista principal: la última que se abrió. No vale [enfocada]: al quitarse las
     * filas de una sección, el foco pasa un instante por la última fila de la lista y la cambiaría (visto en el
     * emulador: al volver de Cuenta caía en Acerca de).
     */
    var ultimaAbierta by rememberSaveable { mutableStateOf(SeccionAjustes.CUENTA) }
    var subnivel by rememberSaveable { mutableStateOf<Subnivel?>(null) }
    /** En el nivel abierto, la fila que recibe el foco al volver de uno más dentro; null, la primera. */
    var volverA by rememberSaveable { mutableStateOf<String?>(null) }
    /** La explicación del grupo enfocado dentro de una sección (Subtítulos, Géneros…); null, la de la sección. */
    var detalle by remember { mutableStateOf<String?>(null) }
    var aviso by remember { mutableStateOf<String?>(null) }
    var confirmarDesconexion by remember { mutableStateOf(false) }
    /** En Servicios, el servicio cuyas acciones se ven (vincular, cambiar la clave, mover, quitar). */
    var servicioAbierto by remember { mutableStateOf<Servicio?>(null) }
    var confirmarQuitar by remember { mutableStateOf(false) }
    /** En Carteles: lo que enseña el ejemplo mientras el foco pasa por una opción (null, lo elegido), y con qué título. */
    var previa by remember { mutableStateOf<OpcionesCarteles?>(null) }
    var ejemplo by remember { mutableStateOf(EjemploCartel.SIN_EMPEZAR) }
    val muestra by viewModel.muestraCarteles.collectAsState()
    /** El Inicio de ejemplo, abierto desde «Ver en pantalla». */
    var inicioDeMuestra by remember { mutableStateOf(false) }
    val focoPrevia = remember { FocoVistaPrevia() }
    // Y otra vez al poner, cambiar o quitar la clave de MDBList: cambian las notas que se saben.
    LaunchedEffect(abierta, DatosCarteles.mdblist) { if (abierta == SeccionAjustes.CATALOGO) viewModel.prepararEjemplos() }
    // Los demás títulos, los del Inicio de ejemplo, solo al entrar en Carteles.
    val dentroDeCarteles = subnivel == Subnivel.CARTELES || subnivel in DENTRO_DE_CARTELES
    LaunchedEffect(dentroDeCarteles) { viewModel.enCarteles(dentroDeCarteles) }
    var confirmarRestablecer by remember { mutableStateOf(false) }
    /** En Filas de Películas y de Series: la última que se movió y hacia dónde (-1 o +1), para que el foco la siga. */
    var filaMovida by remember { mutableStateOf<Pair<String, Int>?>(null) }
    /** Ahí mismo, los temas que se han apagado en la lista de arriba: siguen en ella hasta salir. */
    var recienApagadas by remember(subnivel) { mutableStateOf(emptySet<String>()) }
    val focoEnTematicas = remember { booleanArrayOf(false) }
    val hoy = remember(subnivel) { java.time.LocalDate.now() }
    var confirmarBorrarDiseno by remember { mutableStateOf(false) }
    /** Sube cuando la fila pulsada desaparece o se apaga y el foco tiene que ir a [volverA]. */
    var reenfocar by remember { mutableIntStateOf(0) }
    // Tras elegir, la vista previa se queda puesta hasta que lo elegido está guardado; desde ahí manda lo guardado.
    LaunchedEffect(CartelesEnUso.actual) { previa = null }
    /** Para que el foco vuelva a donde estaba: el último servicio abierto y la última flecha pulsada (subir o bajar). */
    var ultimoServicio by remember { mutableStateOf<Servicio?>(null) }
    var ultimaFlecha by remember { mutableStateOf<AccionServicio?>(null) }
    val primera = remember { FocusRequester() }
    val licencia = stringResource(R.string.about_gpl_attribution)

    /** Sale del nivel más interno: el foco, a la fila de la que se entró. */
    fun salir() {
        when {
            subnivel in DENTRO_DE_CARTELES -> {
                volverA = subnivel?.name
                subnivel = when (subnivel) { Subnivel.NOMBRE_DISENO -> Subnivel.DISENOS; Subnivel.MDBLIST -> Subnivel.NOTAS; else -> Subnivel.CARTELES }
                previa = null
                confirmarBorrarDiseno = false
                viewModel.cancelarVinculo()
                aviso = null
                ejemplo = EjemploCartel.SIN_EMPEZAR
            }
            subnivel != null -> {
                volverA = subnivel?.name
                subnivel = null
                confirmarDesconexion = false
                viewModel.cancelarVinculo()
            }
            servicioAbierto != null -> { servicioAbierto = null; confirmarQuitar = false; viewModel.cancelarVinculo() }
            abierta != null -> { abierta = null; volverA = null; enfocada = ultimaAbierta; viewModel.cancelarVinculo() }
            else -> onVolver()
        }
    }

    fun entrarEn(s: Subnivel) {
        subnivel = s
        volverA = null
        confirmarDesconexion = false
    }

    BackHandler { salir() }
    val lista = rememberLazyListState()
    // También al conectar Trakt o SIMKL: la fila enfocada («Pedir otro código») desaparece y la que queda es
    // «Desvincular». Y al mover un servicio: «Subir» o «Bajar» puede desaparecer.
    LaunchedEffect(abierta, subnivel, servicioAbierto, entrada != null, entrada?.usuarioTrakt, entrada?.usuarioSimkl, entrada?.servicios?.orden, reenfocar) {
        if (entrada == null) return@LaunchedEffect
        // Al volver de otra pantalla a una fila de abajo de la avanzada, su grupo aún no está puesto y el foco caía en la
        // primera: antes se lleva la lista hasta él.
        GRUPO_AL_VOLVER[volverA]?.takeIf { abierta == SeccionAjustes.AVANZADA }?.let { grupo ->
            withFrameNanos { }
            lista.scrollToItem(grupo)
            withFrameNanos { }
        }
        runCatching { primera.requestFocus() }
    }

    // El aviso de lo último hecho («SIMKL desconectado»…) se va al entrar en otra sección o en un nivel más: si no,
    // seguía ahí al volver a vincular, con la cuenta ya conectada. Al salir de un nivel se queda (es lo que se acaba
    // de hacer).
    LaunchedEffect(abierta, subnivel) {
        detalle = null
        if (volverA == null && (subnivel != null || abierta != null)) aviso = null
    }

    val ambito = rememberCoroutineScope()
    val primeraConFoco = remember { booleanArrayOf(false) }

    /**
     * El que recibe el foco en este nivel: el de clave [volverA] si está, si no [primeraClave]. Con el foco en la
     * primera fila ([primeraClave]), la lista vuelve al principio del todo: si no, al subir con el mando la cabecera de
     * encima («Subtítulos», la versión…) se quedaba fuera.
     */
    fun Modifier.foco(clave: String, primeraClave: String, claves: Collection<String>): Modifier =
        (if (clave == (volverA?.takeIf { it in claves } ?: primeraClave)) focusRequester(primera) else this)
            .then(if (clave == primeraClave) Modifier.onFocusChanged {
                primeraConFoco[0] = it.isFocused
                if (it.isFocused) ambito.launch { lista.alPrincipioTrasEnfocar { primeraConFoco[0] } }
            } else Modifier)

    /** Al enfocar una fila de un grupo, su explicación a la izquierda. */
    fun Modifier.explica(texto: String?): Modifier = onFocusChanged { if (it.isFocused) detalle = texto }

    /** Una elección de varias opciones de Ajustes: el [Desplegable] a su tamaño, con la explicación de lo enfocado. */
    @Composable
    fun <T> DesplegableAjustes(
        texto: String,
        opciones: List<T>,
        elegida: T,
        nombre: (T) -> String,
        modifier: Modifier,
        explicacion: (T?) -> String,
        onElegir: (T) -> Unit,
    ) = Desplegable(
        texto, opciones, elegida, nombre, onElegir, modifier,
        tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_FILA, alEnfocar = { detalle = explicacion(it) },
    )

    /** Una elección de la pantalla Carteles: el ejemplo de la izquierda cambia al pasar por cada opción, antes de elegirla. */
    @Composable
    fun <T> DesplegableCarteles(
        texto: String,
        opciones: List<T>,
        elegida: T,
        nombre: (T) -> String,
        modifier: Modifier,
        explicacion: (T?) -> String,
        titulo: EjemploCartel = EjemploCartel.SIN_EMPEZAR,
        valor: String = nombre(elegida),
        guardar: ((T) -> Unit)? = null,
        cambio: OpcionesCarteles.(T) -> OpcionesCarteles,
    ) = Desplegable(
        texto, opciones, elegida, nombre, { v -> previa = null; aviso = null; if (guardar != null) guardar(v) else viewModel.cambiarCarteles { it.cambio(v) } }, modifier,
        tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_FILA, valor = valor,
        alEnfocar = { v ->
            detalle = explicacion(v)
            ejemplo = titulo
            previa = v?.let { CartelesEnUso.actual.cambio(it) }
        },
    )

    if (inicioDeMuestra) VentanaInicioDeMuestra(muestra) { inicioDeMuestra = false; focoPrevia.vuelveAlBoton = true }
    ConLetraElegida { ConDesplegables(Modifier.fillMaxSize().background(Color.Black).background(FONDO)) {
        Text(
            subnivel?.titulo ?: servicioAbierto?.nombre ?: abierta?.titulo ?: "Ajustes",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
            color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold,
        )
        Row(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 100.dp)) {
            val deCarteles = subnivel == Subnivel.CARTELES || subnivel in DENTRO_DE_CARTELES
            // Donde se escribe (el nombre de un diseño, la clave de MDBList), Izquierda mueve el cursor y el botón no está.
            val conBoton = deCarteles && subnivel != Subnivel.NOMBRE_DISENO && subnivel != Subnivel.MDBLIST
            // Buscados y sin ninguno: no hay conexión ni nada guardado. Mientras se buscan (null) no se dice nada.
            val sinMuestra = deCarteles && muestra?.let { it.ejemplos == null } == true
            ColumnaExplicacion(
                detalle ?: subnivel?.explicacion ?: (abierta ?: enfocada).explicacion, if (sinMuestra) aviso ?: TextosVistaPrevia.SIN_CONEXION else aviso,
                if (deCarteles) ({
                    CartelesDeEjemplo(muestra?.ejemplos, ejemplo, previa ?: CartelesEnUso.actual, if (!conBoton) null else ({
                        BotonVerEnPantalla(focoPrevia, primera) { inicioDeMuestra = true }
                    }))
                }) else null,
            )
            Spacer(Modifier.width(44.dp))
            val e = entrada ?: return@Row
            // Sin margen a los lados: la fila enfocada crece dentro del relleno de su recuadro.
            ListaConVistaPrevia(focoPrevia) { conFoco -> LazyColumn(conFoco.fillMaxWidth(), state = lista, contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(if (subnivel == Subnivel.CREDITOS) 4.dp else SEPARACION_GRUPOS)) {
                when (abierta) {
                    null -> item(key = "secciones") {
                        GrupoAjustes {
                            ResumenAjustes.filas(e).forEach { f ->
                                key(f.seccion) {
                                    FilaAjustes(
                                        f.seccion.titulo,
                                        (if (f.seccion == ultimaAbierta) Modifier.focusRequester(primera) else Modifier)
                                            .onFocusChanged { if (it.isFocused) enfocada = f.seccion },
                                        valor = f.valor, icono = f.seccion.simbolo,
                                    ) {
                                        ultimaAbierta = f.seccion
                                        when (f.seccion) {
                                            SeccionAjustes.FUENTES -> onAbrirFuentes()
                                            else -> { abierta = f.seccion; volverA = null; ultimoServicio = null }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SeccionAjustes.CUENTA -> when (subnivel) {
                        Subnivel.TRAKT -> seccionCuenta(
                            "Trakt", e.usuarioTrakt, otro = "SIMKL".takeIf { e.usuarioSimkl != null }, vinculacionTrakt, confirmarDesconexion, primera,
                            vincular = viewModel::vincularTrakt,
                            desconectar = {
                                if (!confirmarDesconexion) confirmarDesconexion = true
                                // Revocar va por red: si mientras tanto se ha salido de Trakt, no se sale otra vez.
                                else viewModel.desconectarTrakt { if (subnivel == Subnivel.TRAKT) salir(); aviso = "Trakt desvinculado" }
                            },
                        )
                        Subnivel.SIMKL -> seccionCuenta(
                            "SIMKL", e.usuarioSimkl, otro = "Trakt".takeIf { e.usuarioTrakt != null }, vinculacionSimkl, confirmarDesconexion, primera,
                            vincular = viewModel::vincularSimkl,
                            desconectar = {
                                if (!confirmarDesconexion) confirmarDesconexion = true
                                else viewModel.desconectarSimkl { if (subnivel == Subnivel.SIMKL) salir(); aviso = "SIMKL desvinculado" }
                            },
                            caducada = com.nuvio.tv.balootv.simkl.TextosSimkl.SESION_CADUCADA.takeIf { e.simklCaducada },
                        )
                        else -> {
                            val filas = ResumenAjustes.filasCuenta(e)
                            val claves = filas.map { it.subnivel.name }
                            item(key = "cuentas") {
                                GrupoAjustes {
                                    filas.forEach { f ->
                                        key(f.subnivel.name) {
                                            val sinClave = f.subnivel == Subnivel.SIMKL && !e.simklDisponible && e.usuarioSimkl == null
                                            FilaAjustes(
                                                f.subnivel.titulo,
                                                Modifier.foco(f.subnivel.name, claves.first(), claves).explica(if (sinClave) TextosSimklAjustes.SIN_CLAVE else f.subnivel.explicacion),
                                                valor = f.valor,
                                            ) {
                                                // Sin cuenta, se pide el código al entrar, como TorBox. Si la otra está vinculada,
                                                // primero el aviso de que se desconecta: el código, al pulsar «Vincular».
                                                when (f.subnivel) {
                                                    Subnivel.TRAKT -> { entrarEn(Subnivel.TRAKT); if (e.usuarioTrakt == null && e.usuarioSimkl == null) viewModel.vincularTrakt() }
                                                    // Sin la clave de SIMKL no hay nada que abrir: la explicación de la izquierda ya dice por qué.
                                                    else -> if (!sinClave) {
                                                        entrarEn(Subnivel.SIMKL)
                                                        if (e.usuarioSimkl == null && e.usuarioTrakt == null) viewModel.vincularSimkl()
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SeccionAjustes.SERVICIOS -> {
                        val s = servicioAbierto
                        if (s == null) {
                            // Los cuatro, con su puesto y su estado; al pulsar uno, sus acciones.
                            val filas = ResumenAjustes.filasServicios(e.servicios, e.estados)
                            val foco = filas.firstOrNull { it.servicio == ultimoServicio } ?: filas.first()
                            item(key = "servicios") {
                                GrupoAjustes {
                                    filas.forEach { f ->
                                        key(f.servicio.id) {
                                            FilaAjustes(f.servicio.nombre, if (f == foco) Modifier.focusRequester(primera) else Modifier, valor = f.valor) {
                                                servicioAbierto = f.servicio
                                                ultimoServicio = f.servicio
                                                ultimaFlecha = null
                                                confirmarQuitar = false
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            val puesto = e.servicios.orden.indexOf(s) + 1
                            val acciones = ResumenAjustes.acciones(s, e.servicios)
                            // Tras subir o bajar, el foco sigue en la flecha (o en la otra, si al llegar arriba o
                            // abajo la pulsada desaparece).
                            val foco = when (ultimaFlecha) {
                                in acciones -> ultimaFlecha
                                AccionServicio.SUBIR -> AccionServicio.BAJAR.takeIf { it in acciones }
                                AccionServicio.BAJAR -> AccionServicio.SUBIR.takeIf { it in acciones }
                                else -> null
                            } ?: acciones.first()
                            item(key = "acciones") {
                                Column {
                                    GrupoAjustes {
                                        acciones.forEach { a ->
                                            key(a.name) {
                                                val (titulo, valor) = when (a) {
                                                    AccionServicio.VINCULAR -> "Vincular" to ResumenAjustes.comoSeVincula(s, null)
                                                    AccionServicio.CAMBIAR_CLAVE -> "Cambiar clave" to ResumenAjustes.comoSeVincula(s, null)
                                                    AccionServicio.SUBIR -> "Subir" to "Pasa a ser el ${puesto - 1}.º"
                                                    AccionServicio.BAJAR -> "Bajar" to "Pasa a ser el ${puesto + 1}.º"
                                                    AccionServicio.QUITAR -> (if (confirmarQuitar) "Pulsa otra vez para desvincular" else "Desvincular") to
                                                        (if (e.servicios.activos.size == 1) "Es tu único servicio" else "Sus fuentes dejan de usarse")
                                                }
                                                FilaAjustes(titulo, if (a == foco) Modifier.focusRequester(primera) else Modifier, valor = valor) {
                                                    when (a) {
                                                        AccionServicio.VINCULAR, AccionServicio.CAMBIAR_CLAVE -> viewModel.vincular(s)
                                                        AccionServicio.SUBIR -> { ultimaFlecha = a; viewModel.mover(s, -1) }
                                                        AccionServicio.BAJAR -> { ultimaFlecha = a; viewModel.mover(s, 1) }
                                                        AccionServicio.QUITAR -> if (!confirmarQuitar) confirmarQuitar = true else {
                                                            viewModel.quitar(s)
                                                            servicioAbierto = null
                                                            ultimoServicio = null
                                                            confirmarQuitar = false
                                                            aviso = "${s.nombre} desvinculado"
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    vinculacion?.takeIf { it.servicio == s }?.let { v -> PanelVinculo(v) }
                                }
                            }
                        }
                    }
                    SeccionAjustes.REPRODUCCION -> {
                        val claves = listOf("automatico")
                        val manual = e.modo == StreamAutoPlayMode.MANUAL
                        item(key = "al-pulsar") {
                            GrupoAjustes("Al pulsar Reproducir", Simbolo.REPRODUCCION) {
                                FilaAjustes("Automático", Modifier.foco("automatico", "automatico", claves).explica(TextosAjustes.AL_PULSAR), elegida = !manual, marcada = !manual) { viewModel.elegirModo(false) }
                                FilaAjustes("Preguntar siempre", Modifier.explica(TextosAjustes.AL_PULSAR), elegida = manual, marcada = manual) { viewModel.elegirModo(true) }
                            }
                        }
                        item(key = "subtitulos") {
                            GrupoAjustes("Subtítulos", Simbolo.SUBTITULOS) {
                                TamanoSubtitulos.entries.forEach { t ->
                                    key(t.name) {
                                        val sí = e.tamanoSubtitulos == t.valor
                                        FilaAjustes("Tamaño ${t.nombre.lowercase()}", Modifier.explica(TextosAjustes.SUBTITULOS), elegida = sí, marcada = sí) { viewModel.elegirTamano(t) }
                                    }
                                }
                            }
                        }
                    }
                    SeccionAjustes.CATALOGO -> if (subnivel == Subnivel.PLATAFORMAS) {
                        item(key = "lista-plataformas") {
                            GrupoAjustes {
                                plataformas.forEach { (p, activa) ->
                                    key(p.id) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            FilaAjustes(
                                                p.nombre, (if (p == plataformas.first().first) Modifier.focusRequester(primera) else Modifier).weight(1f), marcada = activa,
                                            ) { viewModel.alternarPlataforma(p) }
                                            if (activa) FilaAjustes("Subir", Modifier.width(120.dp)) { viewModel.subirPlataforma(p) }
                                        }
                                    }
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.FILAS_PELICULAS || subnivel == Subnivel.FILAS_SERIES) {
                        val portada = if (subnivel == Subnivel.FILAS_SERIES) Portada.SERIES else Portada.PELICULAS
                        val todas = ConfigCatalogo.todas(portada)
                        val elegidas = catalogo.de(portada)
                        val filas = elegidas.paraOrdenar(todas, hoy, recienApagadas)
                        val avisoUltima = { id: String ->
                            when {
                                !elegidas.esLaUltima(todas, id) -> null
                                filas.any { it.temporada != null && elegidas.visible(it) } -> TextosAjustes.ULTIMA_CON_TEMPORADA
                                else -> TextosAjustes.ULTIMA_FILA
                            }
                        }
                        item(key = "lista-filas") {
                            // La primera de cuando se entró: si se mueve, el foco se queda con la fila pulsada.
                            val alEntrar = remember { filas.first().id }
                            GrupoAjustes {
                                filas.forEachIndexed { i, f ->
                                    key(f.id) {
                                        FilaConOrden(
                                            f.titulo, visible = elegidas.visible(f), puesto = i, ultimo = filas.lastIndex,
                                            Modifier.explica(TextosAjustes.FILAS),
                                            if (f.id == alEntrar) Modifier.focusRequester(primera) else Modifier,
                                            movida = filaMovida?.takeIf { it.first == f.id }?.second ?: 0,
                                            onMover = { paso -> aviso = null; filaMovida = f.id to paso; viewModel.moverFila(portada, f.id, paso, filas.map { it.id }) },
                                        ) {
                                            aviso = avisoUltima(f.id)
                                            // Apagada aquí, se queda en la lista hasta salir: si se quitara, el foco se perdería.
                                            if (f.tematica) recienApagadas = recienApagadas + f.id
                                            viewModel.alternarFila(portada, f.id)
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "filas-tematicas") {
                            // Al encender un tema, la lista de arriba crece una fila: se compensa para que la pulsada no se mueva.
                            // Solo si esa lista manda en el desplazamiento; si ya ha salido por arriba, nada se mueve.
                            LaunchedEffect(Unit) {
                                var antes = -1
                                snapshotFlow { lista.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "lista-filas" && it.index == lista.firstVisibleItemIndex }?.size ?: -1 }.collect { alto ->
                                    if (antes >= 0 && alto >= 0 && alto != antes && focoEnTematicas[0]) lista.scrollBy((alto - antes).toFloat())
                                    antes = alto
                                }
                            }
                            Box(Modifier.onFocusChanged { focoEnTematicas[0] = it.hasFocus }) {
                                GrupoAjustes("Temáticas") {
                                    todas.filter { it.tematica }.forEach { f ->
                                        key(f.id) {
                                            FilaAjustes(f.titulo, Modifier.explica(TextosAjustes.tematica(f)), marcada = elegidas.visible(f)) {
                                                filaMovida = null
                                                recienApagadas = recienApagadas - f.id
                                                aviso = avisoUltima(f.id)
                                                viewModel.alternarFila(portada, f.id)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        item(key = "filas-restablecer") {
                            GrupoAjustes {
                                FilaAjustes(
                                    if (confirmarRestablecer) "Pulsa otra vez para restablecer" else "Restablecer",
                                    Modifier.explica(TextosAjustes.RESTABLECER_FILAS).onFocusChanged { if (!it.isFocused) confirmarRestablecer = false },
                                ) {
                                    if (confirmarRestablecer) {
                                        filaMovida = null
                                        recienApagadas = emptySet()
                                        viewModel.restablecerFilas(portada)
                                        aviso = "Filas restablecidas"
                                    }
                                    confirmarRestablecer = !confirmarRestablecer
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.CARTELES) {
                        val primeraClave = "estilo"
                        val claves = listOf(primeraClave, Subnivel.NOTAS.name, Subnivel.ETIQUETAS.name, Subnivel.MARCAS.name, Subnivel.DISENOS.name, Subnivel.RETOCAR.name)
                        item(key = "carteles-estilo") {
                            val o = CartelesEnUso.actual
                            GrupoAjustes {
                                DesplegableCarteles(
                                    "Estilo", EstiloCartel.entries.toList(), o.estilo, { it.nombre }, Modifier.foco(primeraClave, primeraClave, claves),
                                    explicacion = { (it ?: o.estilo).descripcion }, valor = o.resumenEstilo,
                                    guardar = { e -> viewModel.cambiarDisenos { it.conEstilo(e) } },
                                ) { con(it) }
                                FilaAjustes(
                                    Subnivel.DISENOS.titulo, Modifier.foco(Subnivel.DISENOS.name, primeraClave, claves).explica(TextosCarteles.DISENOS),
                                    valor = CartelesEnUso.guardados.resumen,
                                ) { entrarEn(Subnivel.DISENOS); volverA = CartelesEnUso.guardados.activo; ejemplo = EjemploCartel.SIN_EMPEZAR }
                                val nadaQueRetocar = ReglaCarteles.retocarApagado(o)
                                FilaAjustes(
                                    Subnivel.RETOCAR.titulo, Modifier.foco(Subnivel.RETOCAR.name, primeraClave, claves).explica(TextosCarteles.RETOCAR),
                                    valor = nadaQueRetocar ?: o.resumenRetoques, activa = nadaQueRetocar == null,
                                ) { entrarEn(Subnivel.RETOCAR); ejemplo = EjemploCartel.SIN_EMPEZAR }
                                DesplegableCarteles(
                                    "Tamaño de los carteles", TamanoCartel.entries.toList(), o.tamano, { it.nombre }, Modifier,
                                    explicacion = { TextosCarteles.TAMANO },
                                ) { copy(tamano = it) }
                                val porque = ReglaCarteles.letraApagada(o)
                                if (porque != null) FilaAjustes("Tamaño de letra", valor = porque, activa = false) {}
                                else DesplegableCarteles(
                                    "Tamaño de letra", LetraCartel.entries.toList(), o.letra, { it.nombre }, Modifier,
                                    explicacion = { TextosCarteles.letra(o) }, titulo = EjemploCartel.LETRA,
                                ) { copy(letra = it) }
                            }
                        }
                        item(key = "carteles-que-sale") {
                            val o = CartelesEnUso.actual
                            GrupoAjustes("Datos del cartel", Simbolo.CATALOGO) {
                                val porque = ReglaCarteles.cartelApagado(o)
                                if (porque != null) FilaAjustes("Cartel", valor = porque, activa = false) {}
                                else DesplegableCarteles(
                                    "Cartel", ArteCartel.entries.toList(), o.arte, { it.nombre }, Modifier,
                                    explicacion = { v -> TextosCarteles.cartel(if (v == null) o else o.copy(aspecto = o.aspecto.copy(arte = v))) },
                                ) { copy(aspecto = aspecto.copy(arte = it)) }
                                DesplegableCarteles(
                                    "Género", GeneroEnCartel.entries.toList(), o.aspecto.genero, { it.nombre }, Modifier,
                                    // Con un género largo, para que se vea qué hace «Abreviado».
                                    explicacion = { TextosCarteles.GENERO }, titulo = EjemploCartel.GENERO_LARGO,
                                ) { copy(aspecto = aspecto.copy(genero = it)) }
                                DesplegableCarteles(
                                    "Año", listOf(false, true), o.aspecto.ano, { if (it) "Sí" else "No" }, Modifier, explicacion = { TextosCarteles.ANO },
                                ) { copy(aspecto = aspecto.copy(ano = it)) }
                                FilaAjustes(
                                    Subnivel.NOTAS.titulo, Modifier.foco(Subnivel.NOTAS.name, primeraClave, claves).explica(TextosCarteles.NOTAS),
                                    valor = o.resumenNotas(DatosCarteles.conClave),
                                ) { entrarEn(Subnivel.NOTAS); ejemplo = EjemploCartel.SIN_EMPEZAR }
                                FilaAjustes(
                                    Subnivel.ETIQUETAS.titulo, Modifier.foco(Subnivel.ETIQUETAS.name, primeraClave, claves).explica(TextosCarteles.ETIQUETAS),
                                    valor = o.resumenEtiquetas,
                                ) { entrarEn(Subnivel.ETIQUETAS); ejemplo = EjemploCartel.NOVEDAD }
                                FilaAjustes(
                                    "Marcas", Modifier.foco(Subnivel.MARCAS.name, primeraClave, claves).explica(TextosCarteles.MARCAS), valor = o.resumenMarcas,
                                ) { entrarEn(Subnivel.MARCAS) }
                            }
                        }
                        item(key = "carteles-restablecer") {
                            GrupoAjustes {
                                FilaAjustes(
                                    if (confirmarRestablecer) "Pulsa otra vez para restablecer" else "Restablecer",
                                    Modifier.explica(TextosCarteles.RESTABLECER).onFocusChanged { if (!it.isFocused) confirmarRestablecer = false },
                                ) {
                                    if (confirmarRestablecer) {
                                        viewModel.cambiarDisenos { it.restablecer() }
                                        aviso = "Carteles restablecidos"
                                    }
                                    confirmarRestablecer = !confirmarRestablecer
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.NOTAS) {
                        val primeraClave = "nota"
                        val claves = listOf(primeraClave, Subnivel.MDBLIST.name)
                        item(key = "notas-cual") {
                            val o = CartelesEnUso.actual
                            /** Una fila de la nota de cada web, o apagada con su porqué. */
                            @Composable
                            fun <T> DeCadaWeb(
                                texto: String, porque: String?, opciones: List<T>, elegida: T, nombre: (T) -> String, ayuda: (T?) -> String,
                                cambio: OpcionesCarteles.(T) -> OpcionesCarteles,
                            ) {
                                if (porque != null) FilaAjustes(texto, valor = porque, activa = false) {}
                                else DesplegableCarteles(texto, opciones, elegida, nombre, Modifier, explicacion = ayuda, cambio = cambio)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(SEPARACION_GRUPOS)) {
                                GrupoAjustes {
                                    DesplegableCarteles(
                                        "Qué nota se ve", NotaEnCartel.entries.toList(), o.aspecto.nota, { it.nombre }, Modifier.foco(primeraClave, primeraClave, claves),
                                        explicacion = { TextosCarteles.nota(it ?: o.aspecto.nota) },
                                    ) { copy(aspecto = aspecto.copy(nota = it)) }
                                }
                                GrupoAjustes("Nota de cada web", Simbolo.CATALOGO) {
                                    DeCadaWeb(
                                        "Sitio", ReglaCarteles.sitioApagado(o), SitioNota.ELEGIBLES, o.aspecto.sitioNotas, { it.nombre },
                                        { TextosCarteles.sitioNotas(it ?: o.aspecto.sitioNotas) },
                                    ) { copy(aspecto = aspecto.copy(sitioNotas = it)) }
                                    DeCadaWeb(
                                        "Forma", ReglaCarteles.formaNotasApagada(o), FormaNotas.de(o.aspecto.sitioNotas), o.formaNotas, { it.nombre },
                                        { TextosCarteles.formaNotas(if (it == null) o else o.copy(aspecto = o.aspecto.copy(formaNotas = it))) },
                                    ) { copy(aspecto = aspecto.copy(formaNotas = it)) }
                                    DeCadaWeb(
                                        "Escala", ReglaCarteles.sitioApagado(o), EscalaNotas.entries.toList(), o.escala, { it.nombre }, { TextosCarteles.ESCALA },
                                    ) { copy(escala = it) }
                                }
                            }
                        }
                        item(key = "notas-webs") {
                            val o = CartelesEnUso.actual
                            val conClave = DatosCarteles.conClave
                            val enUso = o.websEnUso(conClave)
                            GrupoAjustes("Tus webs", Simbolo.CATALOGO) {
                                WebNota.entries.forEach { w ->
                                    key(w.name) {
                                        val porque = ReglaCarteles.webApagada(o, w, conClave)
                                        val siCabe = o.aspecto.nota == NotaEnCartel.CADA && enUso.indexOf(w) >= o.maximoNotas
                                        FilaAjustes(
                                            w.nombre, Modifier.explica(TextosCarteles.web(o, w, conClave)), valor = porque ?: "Si cabe".takeIf { siCabe },
                                            marcada = porque == null && w in o.webs, activa = porque == null,
                                        ) { viewModel.cambiarCarteles { it.copy(webs = if (w in it.webs) it.webs - w else it.webs + w) } }
                                    }
                                }
                                val estado = DatosCarteles.mdblist
                                FilaAjustes(
                                    if (conClave) Subnivel.MDBLIST.titulo else "Añadir más webs",
                                    Modifier.foco(Subnivel.MDBLIST.name, primeraClave, claves).explica(TextosCarteles.estadoMdblist(estado) ?: if (conClave) TextosCarteles.CLAVE else TextosCarteles.MAS_WEBS),
                                    valor = when (estado) {
                                        EstadoMdblist.SIN_CLAVE -> "Clave gratuita"
                                        EstadoMdblist.FUNCIONA -> "Funcionando"
                                        EstadoMdblist.AGOTADA -> "Agotada por hoy"
                                        EstadoMdblist.CLAVE_MALA -> "Clave no válida"
                                    },
                                ) {
                                    entrarEn(Subnivel.MDBLIST)
                                    if (!conClave) viewModel.pedirClaveMdblist()
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.MDBLIST) {
                        item(key = "mdblist") {
                            val paso by viewModel.pasoClave.collectAsState()
                            val conClave = DatosCarteles.conClave
                            var escribiendo by remember { mutableStateOf(false) }
                            var clave by remember { mutableStateOf(TextFieldValue()) }
                            var comprobando by remember { mutableStateOf(false) }
                            var confirmarQuitarClave by remember { mutableStateOf(false) }
                            fun guardada() {
                                salir()
                                aviso = "Clave guardada"
                            }
                            LaunchedEffect(paso) { if (paso is PasoClave.Guardada) guardada() }
                            fun guardar() {
                                if (comprobando || clave.text.isBlank()) return
                                comprobando = true
                                aviso = null
                                viewModel.escribirClaveMdblist(clave.text) { motivo ->
                                    comprobando = false
                                    if (subnivel == Subnivel.MDBLIST) { if (motivo == null) guardada() else aviso = motivo }
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(SEPARACION_GRUPOS)) {
                                if (escribiendo) {
                                    CampoTexto(clave, { clave = it }, pista = "Tu clave de MDBList", KeyboardType.Text, onHecho = { guardar() }, Modifier.focusRequester(primera))
                                    GrupoAjustes { FilaAjustes(if (comprobando) "Comprobando la clave…" else "Guardar") { guardar() } }
                                } else {
                                    GrupoAjustes {
                                        if (conClave && paso == null) FilaAjustes("Cambiar la clave", Modifier.focusRequester(primera).explica(TextosCarteles.CAMBIAR_CLAVE)) {
                                            viewModel.pedirClaveMdblist()
                                            reenfocar++
                                        } else FilaAjustes("Escribirla con el mando", Modifier.focusRequester(primera).explica(TextosCarteles.MAS_WEBS)) {
                                            viewModel.cancelarVinculo()
                                            escribiendo = true
                                            reenfocar++
                                        }
                                        if (conClave) FilaAjustes(
                                            if (confirmarQuitarClave) "Pulsa otra vez para quitarla" else "Quitar la clave",
                                            Modifier.explica(TextosCarteles.QUITAR_CLAVE).onFocusChanged { if (!it.isFocused) confirmarQuitarClave = false },
                                        ) {
                                            if (confirmarQuitarClave) viewModel.quitarClaveMdblist { if (subnivel == Subnivel.MDBLIST) { salir(); aviso = "Clave quitada" } }
                                            confirmarQuitarClave = !confirmarQuitarClave
                                        }
                                    }
                                    paso?.let { PanelClaveMdblist(it) }
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.ETIQUETAS) {
                        item(key = "etiquetas") {
                            val o = CartelesEnUso.actual
                            /** Al enfocar una etiqueta, el ejemplo la lleva, también antes de activarla. */
                            fun Modifier.con(titulo: EjemploCartel, texto: String, puesta: OpcionesCarteles) =
                                onFocusChanged { if (it.isFocused) { ejemplo = titulo; detalle = texto; previa = puesta } }
                            GrupoAjustes {
                                FilaAjustes(
                                    "Novedades", Modifier.focusRequester(primera).con(EjemploCartel.NOVEDAD, TextosCarteles.NOVEDADES, o.copy(novedades = true)), marcada = o.novedades,
                                ) { viewModel.cambiarCarteles { it.copy(novedades = !it.novedades) } }
                                FilaAjustes(
                                    "Premios", Modifier.con(EjemploCartel.PREMIO, TextosCarteles.PREMIOS, o.copy(premios = true)), marcada = o.premios,
                                ) { viewModel.cambiarCarteles { it.copy(premios = !it.premios) } }
                                FilaAjustes(
                                    EtiquetaCartel.PROXIMAMENTE.nombre, Modifier.con(EjemploCartel.POR_SALIR, TextosCarteles.POR_SALIR, o.copy(proximamente = true)), marcada = o.proximamente,
                                ) { viewModel.cambiarCarteles { it.copy(proximamente = !it.proximamente) } }
                            }
                        }
                    } else if (subnivel == Subnivel.RETOCAR) {
                        item(key = "retocar") {
                            val o = CartelesEnUso.actual
                            val apagadas = linkedMapOf(
                                "fondo" to ReglaCarteles.fondoApagado(o), "letra" to ReglaCarteles.tipoLetraApagado(o),
                                "forma" to ReglaCarteles.formaApagada(o), "acabado" to ReglaCarteles.acabadoApagado(o),
                                "color" to ReglaCarteles.colorApagado(o),
                            )
                            val primeraClave = apagadas.entries.firstOrNull { it.value == null }?.key ?: "restablecer"
                            /** Una fila de esta pantalla, o apagada con su porqué. */
                            @Composable
                            fun <T> Retoque(
                                clave: String, texto: String, opciones: List<T>, elegida: T, nombre: (T) -> String, ayuda: String,
                                cambio: AspectoCartel.(T) -> AspectoCartel,
                            ) {
                                val porque = apagadas[clave]
                                if (porque != null) FilaAjustes(texto, Modifier.explica(ayuda), valor = porque, activa = false) {}
                                else DesplegableCarteles(
                                    texto, opciones, elegida, nombre, Modifier.foco(clave, primeraClave, emptyList()), explicacion = { ayuda },
                                ) { copy(aspecto = aspecto.cambio(it)) }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(SEPARACION_GRUPOS)) {
                                GrupoAjustes {
                                    Retoque(
                                        "fondo", "Fondo del texto", FondoCartel.entries.toList(), o.aspecto.fondo,
                                        { if (it == FondoCartel.DEL_ESTILO) "El de ${o.estilo.nombre}" else it.nombre }, TextosCarteles.FONDO,
                                    ) { copy(fondo = it) }
                                    Retoque("letra", "Letra", TipoLetraCartel.entries.toList(), o.aspecto.letra, { it.nombre }, TextosCarteles.TIPO_LETRA) { copy(letra = it) }
                                }
                                GrupoAjustes("Género, nota y año", Simbolo.CATALOGO) {
                                    Retoque("forma", "Forma", ReglaCarteles.formas(o), o.forma, { it.nombre }, TextosCarteles.forma(o)) { copy(forma = it) }
                                    Retoque(
                                        "acabado", "Acabado", AcabadoCartel.de(o.forma), o.acabado ?: o.aspecto.acabado, { it.nombre }, TextosCarteles.ACABADO,
                                    ) { copy(acabado = it) }
                                    Retoque(
                                        "color", if (o.estilo == EstiloCartel.ENTRADA) "Color de la entrada" else "Color de las pestañas",
                                        ReglaCarteles.colores(o), o.aspecto.color, { it.nombre }, TextosCarteles.color(o),
                                    ) { copy(color = it) }
                                }
                                GrupoAjustes {
                                    FilaAjustes(
                                        "Restablecer el estilo",
                                        Modifier.foco("restablecer", primeraClave, emptyList()).explica(TextosCarteles.restablecerEstilo(o)),
                                        activa = o.retocado,
                                    ) {
                                        viewModel.cambiarCarteles { it.conEstiloDeSerie() }
                                        aviso = "Estilo restablecido"
                                        // La fila se apaga; en Clásico, todas.
                                        if (ReglaCarteles.retocarApagado(o.conEstiloDeSerie()) != null) { salir(); volverA = null } else reenfocar++
                                    }
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.DISENOS) {
                        item(key = "disenos") {
                            val g = CartelesEnUso.guardados
                            val claves = g.disenos.map { it.id } + Subnivel.NOMBRE_DISENO.name + "nuevo"
                            val primeraClave = g.disenos.firstOrNull()?.id ?: if (g.sueltas != null) "sueltas" else "nuevo"
                            /** Al enfocar una fila, los carteles del ejemplo son [o] (null, los de ahora), al tamaño de ahora: el diseño no lo cambia. */
                            fun Modifier.con(o: OpcionesCarteles?, texto: String) = onFocusChanged { if (it.isFocused) { previa = o?.copy(tamano = g.actual.tamano); detalle = texto } }
                            /** Lo hecho quita o apaga la fila pulsada: el foco va a [clave]. */
                            fun yEnfocar(clave: String?) { previa = null; volverA = clave; reenfocar++ }
                            Column(verticalArrangement = Arrangement.spacedBy(SEPARACION_GRUPOS)) {
                                if (g.disenos.isNotEmpty() || g.sueltas != null) GrupoAjustes {
                                    g.disenos.forEach { d ->
                                        key(d.id) {
                                            val puesto = d.id == g.activo
                                            FilaAjustes(
                                                d.nombre, Modifier.foco(d.id, primeraClave, claves).con(d.opciones, TextosCarteles.diseno(d, g)),
                                                valor = if (puesto && g.conCambios) "Con cambios" else null, marcada = puesto && !g.conCambios,
                                            ) { aviso = null; viewModel.cambiarDisenos { it.usar(d.id) }; detalle = TextosCarteles.diseno(d, CartelesEnUso.guardados) }
                                        }
                                    }
                                    g.sueltas?.let { s ->
                                        key("sueltas") {
                                            FilaAjustes("Sin guardar", Modifier.foco("sueltas", primeraClave, claves).con(s, TextosCarteles.SIN_GUARDAR)) {
                                                aviso = null
                                                viewModel.cambiarDisenos { it.usarSueltas() }
                                                // Si lo de ahora ya estaba guardado, la fila se va.
                                                // Con todos los huecos llenos no queda otra fila que enseñe los carteles de ahora: se sale.
                                                if (g.usarSueltas().sueltas == null) { if (g.lleno) salir() else yEnfocar("nuevo") }
                                            }
                                        }
                                    }
                                }
                                g.puesto?.let { d ->
                                    GrupoAjustes(d.nombre, Simbolo.EDITAR) {
                                        if (g.conCambios) FilaAjustes("Guardar los cambios", Modifier.con(null, TextosCarteles.GUARDAR_CAMBIOS)) {
                                            viewModel.cambiarDisenos { it.guardarCambios() }
                                            aviso = "Cambios guardados"
                                            yEnfocar(d.id)
                                        }
                                        FilaAjustes(
                                            Subnivel.NOMBRE_DISENO.titulo, Modifier.foco(Subnivel.NOMBRE_DISENO.name, primeraClave, claves).con(null, "Ahora se llama «${d.nombre}»."),
                                        ) { entrarEn(Subnivel.NOMBRE_DISENO) }
                                        FilaAjustes(
                                            if (confirmarBorrarDiseno) "Pulsa otra vez para borrarlo" else "Borrar este diseño",
                                            Modifier.con(null, TextosCarteles.BORRAR).onFocusChanged { if (!it.isFocused) confirmarBorrarDiseno = false },
                                        ) {
                                            if (confirmarBorrarDiseno) {
                                                viewModel.cambiarDisenos { it.borrar() }
                                                aviso = "Diseño borrado"
                                                // No a otro diseño, que enseñaría los suyos y parecería que los carteles han cambiado.
                                                yEnfocar("nuevo")
                                            }
                                            confirmarBorrarDiseno = !confirmarBorrarDiseno
                                        }
                                    }
                                }
                                GrupoAjustes {
                                    val porque = g.nuevoApagado
                                    FilaAjustes(
                                        "Guardar como nuevo", Modifier.foco("nuevo", primeraClave, claves).con(null, TextosCarteles.GUARDAR_NUEVO),
                                        valor = porque ?: "${g.disenos.size} de ${CartelesGuardados.MAXIMO}", activa = porque == null,
                                    ) {
                                        viewModel.cambiarDisenos { it.guardarNuevo() }
                                        aviso = "Diseño guardado"
                                        yEnfocar(CartelesEnUso.guardados.activo)
                                    }
                                }
                            }
                        }
                    } else if (subnivel == Subnivel.NOMBRE_DISENO) {
                        item(key = "nombre-diseno") {
                            val actual = CartelesEnUso.guardados.puesto?.nombre.orEmpty()
                            var nombre by remember { mutableStateOf(TextFieldValue(actual, TextRange(actual.length))) }
                            fun guardar() {
                                viewModel.cambiarDisenos { it.renombrar(nombre.text) }
                                salir()
                                volverA = CartelesEnUso.guardados.activo
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                CampoTexto(
                                    nombre, {
                                        // Dictado o pegado puede llegar de golpe: se queda lo que quepa.
                                        val cabe = CartelesGuardados.recortar(it.text)
                                        nombre = when {
                                            cabe == it.text -> it
                                            // Ya estaba lleno: una letra en medio no empuja fuera la última.
                                            nombre.text.length >= CartelesGuardados.LARGO_NOMBRE -> nombre
                                            else -> TextFieldValue(cabe, TextRange(minOf(it.selection.end, cabe.length)))
                                        }
                                    },
                                    pista = actual, KeyboardType.Text, onHecho = { guardar() }, Modifier.focusRequester(primera),
                                )
                                GrupoAjustes { FilaAjustes("Guardar") { guardar() } }
                            }
                        }
                    } else if (subnivel == Subnivel.MARCAS) {
                        item(key = "marcas") {
                            val o = CartelesEnUso.actual
                            /** Al enfocar una marca, el ejemplo es un título que la lleva. */
                            fun Modifier.con(titulo: EjemploCartel, texto: String) = onFocusChanged { if (it.isFocused) { ejemplo = titulo; detalle = texto } }
                            GrupoAjustes {
                                FilaAjustes(
                                    "Logo de la plataforma", Modifier.focusRequester(primera).con(EjemploCartel.SIN_EMPEZAR, TextosCarteles.PLATAFORMA), marcada = o.plataforma,
                                ) { viewModel.cambiarCarteles { it.copy(plataforma = !it.plataforma) } }
                                FilaAjustes(
                                    "Progreso", Modifier.con(EjemploCartel.A_MEDIAS, TextosCarteles.POR_DONDE_VAS), marcada = o.porDondeVas,
                                ) { viewModel.cambiarCarteles { it.copy(porDondeVas = !it.porDondeVas) } }
                                FilaAjustes(
                                    "En Mi lista", Modifier.con(EjemploCartel.EN_MI_LISTA, TextosCarteles.MI_LISTA), marcada = o.enMiLista,
                                ) { viewModel.cambiarCarteles { it.copy(enMiLista = !it.enMiLista) } }
                                DesplegableCarteles(
                                    "Ya visto", VistoEnCartel.entries.toList(), o.visto, { it.nombre }, Modifier,
                                    explicacion = { TextosCarteles.VISTO }, titulo = EjemploCartel.VISTO,
                                ) { copy(visto = it) }
                            }
                        }
                    } else {
                        val claves = listOf(Subnivel.PLATAFORMAS.name, Subnivel.FILAS_PELICULAS.name, Subnivel.FILAS_SERIES.name, Subnivel.CARTELES.name)
                        item(key = Subnivel.PLATAFORMAS.name) {
                            GrupoAjustes {
                                FilaAjustes(
                                    "Plataformas", Modifier.foco(Subnivel.PLATAFORMAS.name, Subnivel.PLATAFORMAS.name, claves).explica(Subnivel.PLATAFORMAS.explicacion),
                                    valor = if (e.plataformasActivas == 1) "1 activa" else "${e.plataformasActivas} activas",
                                ) { entrarEn(Subnivel.PLATAFORMAS) }
                                for ((nivel, n) in listOf(Subnivel.FILAS_PELICULAS to e.filasPeliculas, Subnivel.FILAS_SERIES to e.filasSeries)) FilaAjustes(
                                    nivel.titulo, Modifier.foco(nivel.name, Subnivel.PLATAFORMAS.name, claves).explica(nivel.explicacion),
                                    valor = ResumenAjustes.filasVisibles(n),
                                ) { entrarEn(nivel) }
                                FilaAjustes(
                                    "Carteles", Modifier.foco(Subnivel.CARTELES.name, Subnivel.PLATAFORMAS.name, claves).explica(TextosCarteles.CARTELES),
                                    valor = CartelesEnUso.actual.resumenEstilo,
                                ) { ejemplo = EjemploCartel.SIN_EMPEZAR; entrarEn(Subnivel.CARTELES) }
                                val letra = LetraEnUso.tamano
                                DesplegableAjustes(
                                    "Tamaño del texto", TamanoLetra.entries.toList(), letra, { it.nombre }, Modifier,
                                    explicacion = { TextosAjustes.LETRA },
                                ) { viewModel.elegirTamanoLetra(it) }
                                // Solo los que no quedan por debajo del texto; si no hay más que uno, no hay nada que elegir.
                                val tamanos = TamanoDescripcion.entries.filter { it >= letra.sueloDescripcion }
                                if (tamanos.size == 1) FilaAjustes(
                                    "Tamaño de la descripción", Modifier.explica(TextosAjustes.descripcion(letra)), valor = tamanos.single().nombre, activa = false,
                                ) {}
                                else DesplegableAjustes(
                                    "Tamaño de la descripción", tamanos, DescripcionEnUso.tamano, { it.nombre }, Modifier,
                                    explicacion = { TextosAjustes.descripcion(letra) },
                                ) { viewModel.elegirTamanoDescripcion(it) }
                            }
                        }
                    }
                    // Es otra pantalla: aquí no se abre nada.
                    SeccionAjustes.FUENTES -> Unit
                    SeccionAjustes.AVANZADA -> {
                        // Los grupos y su orden son los comunes con Android y Windows (ajustes-comunes.md). Las elecciones de
                        // varias opciones, en una fila con desplegable.
                        val claves = listOf("fuentes-subtitulos", "posicion", "calidad", "anime", "teclado", "cache", "apartados", "primeros-pasos")
                        item(key = "grupo-subtitulos") {
                            GrupoAjustes("Subtítulos", Simbolo.SUBTITULOS) {
                                FilaAjustes(
                                    "Fuentes de subtítulos",
                                    Modifier.foco("fuentes-subtitulos", "fuentes-subtitulos", claves).explica(TextosAjustes.FUENTES_SUBTITULOS),
                                    valor = ResumenAjustes.fuentesSubtitulos(e.fuentesSubtitulos),
                                ) {
                                    volverA = "fuentes-subtitulos"
                                    onAbrirFuentesSubtitulos()
                                }
                                val altura = if (ResumenAjustes.arriba(e.alturaSubtitulos)) AlturaSubtitulos.ARRIBA else AlturaSubtitulos.ABAJO
                                DesplegableAjustes(
                                    "Posición", AlturaSubtitulos.entries.toList(), altura, { it.nombre.replaceFirstChar(Char::uppercase) },
                                    Modifier.foco("posicion", "fuentes-subtitulos", claves),
                                    explicacion = { TextosAjustes.POSICION },
                                ) { volverA = "posicion"; viewModel.elegirAltura(it) }
                            }
                        }
                        item(key = "grupo-reproduccion") {
                            GrupoAjustes("Reproducción", Simbolo.REPRODUCCION) {
                                DesplegableAjustes(
                                    "Calidad automática", CalidadAutomatica.entries.toList(), e.calidad, { it.nombre },
                                    Modifier.foco("calidad", "fuentes-subtitulos", claves),
                                    explicacion = { TextosAjustes.calidad(it ?: e.calidad) },
                                ) { volverA = "calidad"; viewModel.elegirCalidad(it) }
                                DesplegableAjustes(
                                    "Audio del anime", AudioDelAnime.entries.toList(), e.audioAnime, { it.nombre },
                                    Modifier.foco("anime", "fuentes-subtitulos", claves),
                                    explicacion = { TextosAjustes.audioAnime(it ?: e.audioAnime) },
                                ) { volverA = "anime"; viewModel.elegirAudioAnime(it) }
                            }
                        }
                        item(key = "grupo-catalogo") {
                            GrupoAjustes("Catálogo", Simbolo.CATALOGO) {
                                FilaAjustes(
                                    "Ocultar películas sin estreno digital", Modifier.explica(TextosAjustes.SIN_ESTRENO), marcada = catalogo.sinEstrenoDigital,
                                ) { viewModel.alternarSinEstreno() }
                                FilaAjustes(
                                    "Ocultar lo ya visto", Modifier.explica(TextosAjustes.OCULTAR_VISTOS), marcada = catalogo.ocultarVistos,
                                ) { viewModel.alternarOcultarVistos() }
                                FilaAjustes(
                                    "Difuminar los episodios sin ver", Modifier.explica(TextosAjustes.DIFUMINAR_SIN_VER), marcada = e.difuminarSinVer,
                                ) { viewModel.alternarDifuminarSinVer() }
                            }
                        }
                        item(key = "grupo-buscador") {
                            GrupoAjustes("Buscador", Simbolo.TECLADO) {
                                DesplegableAjustes(
                                    "Teclado del buscador", listOf(false, true), e.tecladoAndroid, { if (it) "De Android" else "De BalooTV" },
                                    Modifier.foco("teclado", "fuentes-subtitulos", claves),
                                    explicacion = { TextosAjustes.TECLADO },
                                ) { android -> volverA = "teclado"; if (android != e.tecladoAndroid) viewModel.alternarTecladoAndroid() }
                            }
                        }
                        item(key = "grupo-mantenimiento") {
                            GrupoAjustes("Mantenimiento", Simbolo.AVANZADA) {
                                FilaAjustes("Borrar caché", Modifier.foco("cache", "fuentes-subtitulos", claves).explica(TextosAjustes.CACHE), valor = "Carteles y fichas") {
                                    viewModel.borrarCache { aviso = "Caché borrada" }
                                }
                                val apartados by viewModel.enlacesApartados.collectAsState()
                                FilaAjustes(
                                    "Restablecer enlaces descartados", Modifier.foco("apartados", "fuentes-subtitulos", claves).explica(TextosAjustes.ENLACES_APARTADOS),
                                    valor = ResumenAjustes.enlacesApartados(apartados),
                                ) {
                                    if (apartados == 0) aviso = "No hay enlaces descartados"
                                    else viewModel.olvidarApartados { aviso = "Enlaces descartados restablecidos" }
                                }
                                FilaAjustes(
                                    "Repetir la configuración inicial", Modifier.foco("primeros-pasos", "fuentes-subtitulos", claves).explica(TextosAjustes.PRIMEROS_PASOS),
                                    valor = "Servicio, cuenta y fuentes",
                                ) {
                                    volverA = "primeros-pasos"
                                    onRepetirPrimerosPasos()
                                }
                            }
                        }
                    }
                    SeccionAjustes.ACERCA_DE -> if (subnivel == Subnivel.CREDITOS) {
                        // Solo texto: cada párrafo se puede enfocar para bajar por ellos con el mando, y se aclara con el foco.
                        val textos = listOf(
                            licencia,
                            TEXTO_CODIGO,
                            // TMDB pide su aviso en la app que usa su API (https://www.themoviedb.org/api-terms-of-use).
                            TEXTO_TMDB,
                            TEXTO_TRAKT + "\n" + TEXTO_TRAKT_EN,
                            TEXTO_SIMKL,
                            TEXTO_ANILIST,
                            TEXTO_MDBLIST,
                            TEXTO_SERVICIOS,
                            TEXTO_LETRAS,
                        )
                        items(textos.indices.toList()) { i -> Credito(textos[i], if (i == 0) Modifier.focusRequester(primera) else Modifier) }
                    } else {
                        val claves = listOf("actualizar", Subnivel.CREDITOS.name)
                        val primeraClave = if (actualizacion.activo) "actualizar" else Subnivel.CREDITOS.name
                        item(key = "version") {
                            Column {
                                Cabecera("BalooTV ${e.version}")
                                GrupoAjustes {
                                    if (actualizacion.activo) {
                                        val disponible = (estadoAct as? EstadoActualizacion.Disponible)?.a
                                        val faltaPermiso = (estadoAct as? EstadoActualizacion.FaltaPermiso)?.a
                                        val bajando = estadoAct as? EstadoActualizacion.Bajando
                                        val fallo = estadoAct as? EstadoActualizacion.Fallo
                                        val contexto = androidx.compose.ui.platform.LocalContext.current
                                        FilaAjustes(
                                            when {
                                                disponible != null -> "Actualizar a ${disponible.version}"
                                                faltaPermiso != null -> "Permitir la instalación"
                                                bajando != null -> "Descargando BalooTV ${bajando.a.version}"
                                                fallo != null -> "Reintentar la actualización"
                                                else -> "Buscar actualizaciones"
                                            },
                                            Modifier.foco("actualizar", primeraClave, claves),
                                            valor = when {
                                                faltaPermiso != null -> "Continúa al volver"
                                                bajando != null -> bajando.progreso?.let { "${(it * 100).toInt()} %" }.orEmpty()
                                                fallo != null -> ""
                                                else -> avisoActualizacion
                                            },
                                        ) {
                                            if (disponible != null) actualizacion.actualizar(disponible)
                                            else if (faltaPermiso != null) actualizacion.abrirPermiso(contexto)
                                            else if (fallo != null) actualizacion.actualizar(fallo.a)
                                            else if (bajando != null) Unit
                                            else { avisoActualizacion = ""; actualizacion.comprobar(aunqueAplazada = true) { avisoActualizacion = if (it == null) "Última versión instalada" else "" } }
                                        }
                                    }
                                    FilaAjustes("Créditos y licencias", Modifier.foco(Subnivel.CREDITOS.name, primeraClave, claves)) { entrarEn(Subnivel.CREDITOS) }
                                }
                            }
                        }
                    }
                }
            } }
        }
    } }
}

/** Lo que queda para la explicación hasta el borde de abajo, con su margen, bajo el icono de la app y bajo el ejemplo de Carteles. */
private val BAJO_EL_ICONO = 213.dp
private val BAJO_EL_EJEMPLO = 70.dp

/** La izquierda de Ajustes: el icono de la app, o en Carteles su [ejemplo], y debajo lo que hace lo enfocado y el [aviso] de lo último hecho. */
@Composable
internal fun ColumnaExplicacion(texto: String, aviso: String?, ejemplo: (@Composable () -> Unit)? = null) {
    val tamano = if (ejemplo != null) EscalaTv.PIE_1 else EscalaTv.CUERPO
    Column(
        // En Carteles sube al hueco de al lado del título: caben el cartel grande, su botón y la explicación más larga.
        if (ejemplo != null) Modifier.width(320.dp).wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-24).dp) else Modifier.width(320.dp).padding(top = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (ejemplo != null) 14.dp else 24.dp),
    ) {
        if (ejemplo != null) ejemplo()
        else Image(
            painterResource(R.drawable.balootv_banner_vector),
            contentDescription = "BalooTV",
            modifier = Modifier.size(280.dp, 158.dp).clip(RoundedCornerShape(15.dp)),
        )
        LetraQueCabe(if (ejemplo != null) BAJO_EL_EJEMPLO else BAJO_EL_ICONO) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (ejemplo != null) 14.dp else 24.dp)) {
                Text(texto, color = Color.White.copy(alpha = 0.65f), fontSize = tamano, textAlign = TextAlign.Center)
                aviso?.let { Text(it, color = Color.White, fontSize = tamano, textAlign = TextAlign.Center) }
            }
        }
    }
}

/** Las filas de la avanzada que abren otra pantalla y no están arriba, con el puesto de su grupo en la lista. */
private val GRUPO_AL_VOLVER = mapOf("primeros-pasos" to 4)

/** Un párrafo de los créditos: se puede enfocar (para bajar con el mando) y con el foco se lee en blanco. */
@Composable
private fun Credito(texto: String, modifier: Modifier = Modifier) {
    var enfocado by remember { mutableStateOf(false) }
    Text(
        texto, color = Color.White.copy(alpha = if (enfocado) 1f else ALFA_CREDITOS), fontSize = EscalaTv.PIE_1,
        modifier = modifier.onFocusChanged { enfocado = it.isFocused }.focusable().padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

/** Fila de cristal con borde, blanca y algo más grande al enfocarla: la de los primeros pasos. */
@Composable
internal fun Fila(titulo: String, valor: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(FORMA),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.07f), contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        border = ClickableSurfaceDefaults.border(border = Border(androidx.compose.foundation.BorderStroke(0.5.dp, Color.White.copy(alpha = 0.10f)), shape = FORMA)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.04f),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(titulo, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            if (valor.isNotEmpty()) Text(valor, fontSize = EscalaTv.CUERPO, color = androidx.compose.ui.graphics.Color.Unspecified, modifier = Modifier.padding(start = 12.dp))
        }
    }
}

object TextosSimklAjustes {
    const val SIN_CLAVE = "SIMKL no está disponible en esta versión de BalooTV."
}

/**
 * Las filas de la sección de una cuenta de seguimiento ([servicio]: Trakt o SIMKL). Sin vincular: el aviso si [otro]
 * está vinculado (se desconecta al aprobar este), la fila que pide el código y el código. Vinculada: la cuenta como
 * cabecera y «Desvincular», que pide pulsar dos veces. [usuario] "" = vinculada sin nombre. [caducada]: sin vincular,
 * el texto de que la sesión ha caducado, encima de todo.
 */
private fun LazyListScope.seccionCuenta(
    servicio: String,
    usuario: String?,
    otro: String?,
    paso: PasoCuenta?,
    confirmar: Boolean,
    primera: FocusRequester,
    vincular: () -> Unit,
    desconectar: () -> Unit,
    caducada: String? = null,
) {
    if (usuario == null) {
        // Con clave: si no, «Desvincular» ocupa el hueco de la fila enfocada que se va, recibe el foco antes de que su
        // Surface escuche y no se pinta enfocada.
        item(key = "vincular") {
            val titulo = when {
                paso is PasoCuenta.Fallo -> "Reintentar"
                paso == null -> "Vincular $servicio"
                else -> "Pedir otro código"
            }
            Column {
                caducada?.let { Cabecera(it) }
                otro?.let {
                    Text(
                        "Ahora usas $it y solo se puede usar una cuenta a la vez. Al vincular $servicio, $it se desvincula de este dispositivo y los datos guardados se conservan.",
                        color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO, modifier = Modifier.padding(bottom = 12.dp, start = 24.dp, end = 24.dp),
                    )
                }
                GrupoAjustes { FilaAjustes(titulo, Modifier.focusRequester(primera)) { vincular() } }
                paso?.let { PanelCuenta(servicio, it) }
            }
        }
    } else {
        item(key = "desvincular") {
            Column {
                Cabecera(if (usuario.isBlank()) "Cuenta de $servicio vinculada" else "Cuenta vinculada · $usuario")
                GrupoAjustes {
                    FilaAjustes(if (confirmar) "Pulsa otra vez para desvincular" else "Desvincular", Modifier.focusRequester(primera)) { desconectar() }
                }
            }
        }
    }
}

/** El código de [servicio] (Trakt o SIMKL) para aprobar desde el móvil (o su QR), y luego cómo ha ido. */
@Composable
internal fun PanelCuenta(servicio: String, p: PasoCuenta) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        when (p) {
            PasoCuenta.Pidiendo -> Text("Obteniendo el código de $servicio…", color = Color.White, fontSize = EscalaTv.CUERPO)
            is PasoCuenta.Codigo -> {
                val qr = remember(p.direccion, p.qr) { QrCodeGenerator.generate(p.qr ?: "https://${p.direccion}", 360) }
                Image(qr.asImageBitmap(), contentDescription = "Código QR para vincular $servicio", modifier = Modifier.size(180.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("En el móvil, entra en ${p.direccion} con tu cuenta de $servicio y escribe:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
                    Text(p.codigo, color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold)
                    Text("O escanea el código QR. La cuenta se vincula al aprobarlo.", color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO)
                }
            }
            is PasoCuenta.Hecho -> Text("$servicio vinculado${p.usuario?.let { " como $it" }.orEmpty()}.", color = Color.White, fontSize = EscalaTv.CUERPO)
            is PasoCuenta.Fallo -> Text(p.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
        }
    }
}

/** La página para enviar la clave de MDBList desde el móvil. Escribirla con el mando se puede siempre, así que un fallo aquí no cierra nada. */
@Composable
private fun PanelClaveMdblist(p: PasoClave) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        when (p) {
            PasoClave.Preparando -> Text("Preparando la página para tu clave…", color = Color.White, fontSize = EscalaTv.CUERPO)
            is PasoClave.Pagina -> {
                Image(p.qr.asImageBitmap(), contentDescription = "Código QR para pegar tu clave de MDBList", modifier = Modifier.size(170.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    p.aviso?.let { Text(it, color = Color.White, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold) }
                    Text(if (p.aviso != null) "Vuelve a escanear el código o entra en:" else "Con el móvil en la misma red que este dispositivo, escanea el código o entra en:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
                    Text(p.direccion, color = Color.White, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.SemiBold)
                }
            }
            is PasoClave.SinPagina -> Text(p.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
            PasoClave.Guardada -> Unit
        }
    }
}

/**
 * Cómo va la vinculación: el código de TorBox (o su QR) para aprobar desde el móvil, o el QR de la página donde se
 * pega la clave de Real-Debrid, Premiumize o AllDebrid; y luego cómo ha ido. [qr]: el lado del QR (el primer arranque
 * lo pide más pequeño para que quepa bajo los cuatro servicios); el de TorBox, 10 dp más.
 */
@Composable
internal fun PanelVinculo(v: Vinculacion, qr: Dp = 170.dp) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        when (v) {
            is Vinculacion.Pidiendo -> Text(
                if (v.servicio == Servicio.TORBOX) "Obteniendo el código de TorBox…" else "Preparando la página para tu clave…",
                color = Color.White, fontSize = EscalaTv.CUERPO,
            )
            is Vinculacion.Clave -> {
                Image(v.qr.asImageBitmap(), contentDescription = "Código QR para pegar tu clave de ${v.servicio.nombre}", modifier = Modifier.size(qr))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    v.aviso?.let { Text(it, color = Color.White, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold) }
                    // Con aviso, la instrucción corta: en el primer arranque, con cuatro servicios, la larga no cabía.
                    Text(if (v.aviso != null) "Vuelve a escanear el código o entra en:" else "Con el móvil en la misma red que este dispositivo, escanea el código o entra en:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
                    Text(v.direccion, color = Color.White, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Tu clave está en ${Paginas.dondeClave(v.servicio)}.",
                        color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.PIE_1,
                    )
                }
            }
            is Vinculacion.Codigo -> {
                Image(v.qr.asImageBitmap(), contentDescription = "Código QR para vincular TorBox", modifier = Modifier.size(qr + 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("En el móvil, entra en ${v.paso.direccion} con tu cuenta de TorBox y escribe:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
                    Text(v.paso.codigo, color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold)
                    Text("O escanea el código QR. La cuenta se vincula al aprobarlo.", color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO)
                }
            }
            is Vinculacion.Hecha -> Text(
                "Cuenta de ${v.servicio.nombre} vinculada." +
                    // AllDebrid bloquea la clave la primera vez con cada fuente hasta que se autoriza desde su correo.
                    (if (v.servicio == Servicio.ALLDEBRID) " " + com.nuvio.tv.balootv.cuenta.BloqueoServicio.AL_VINCULAR else ""),
                color = Color.White, fontSize = EscalaTv.CUERPO,
            )
            is Vinculacion.Fallo -> Text(v.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
        }
    }
}
