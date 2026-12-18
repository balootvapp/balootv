package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.fuentes.Paginas
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import com.nuvio.tv.balootv.catalogo.Genero
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.FilaPanel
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

/** Los demás servicios públicos a los que se conecta la app (la lista completa y qué se les envía, en LEGAL.md). */
const val TEXTO_SERVICIOS = "Saltos de intro, resumen y créditos: IntroDB (introdb.app, datos con licencia ODbL) y, en el anime, " +
    "AniSkip (aniskip.com) y ARM (arm.haglund.dev). Episodios y nota de IMDb: Cinemeta, de Stremio (stremio.com). " +
    "Subtítulos de fuera: OpenSubtitles (opensubtitles.com). Avisos de contenido: api.tiffara.com. " +
    "Ninguno respalda ni certifica BalooTV."

/** El punto más claro del fondo de Ajustes: contra él se mide el contraste (ContrasteTest). */
internal val FONDO_CLARO = Color(0xFF1F2B2E)
internal val FONDO = Brush.radialGradient(listOf(FONDO_CLARO, Color(0xFF0D1012), Color.Black), radius = 1400f)

/** Opacidad de la licencia y los créditos de «Créditos y licencias»: llega a 4,5:1 sobre [FONDO_CLARO] (ContrasteTest). */
internal const val ALFA_CREDITOS = 0.5f
private val FORMA = RoundedCornerShape(10.dp)

/** El tamaño de las filas de Ajustes: la letra de cuerpo y más aire que en los paneles del reproductor. */
private val RELLENO_FILA = PaddingValues(horizontal = 16.dp, vertical = 11.dp)

/** La marca de lo elegido: el mismo icono de «visto» que en el resto de la app. */
private val ELEGIDA = Pieza.Icono(Simbolo.VISTO, "Elegido")

/** Fila de Ajustes con el componente de la casa ([FilaPanel]) a su tamaño. */
@Composable
private fun FilaAjustes(
    texto: String,
    modifier: Modifier = Modifier,
    valor: String? = null,
    icono: Simbolo? = null,
    elegida: Boolean = false,
    marcada: Boolean = false,
    onClick: () -> Unit,
) = FilaPanel(
    texto, elegida, onClick, modifier, icono = icono, valor = valor?.takeIf { it.isNotEmpty() },
    marca = ELEGIDA.takeIf { marcada }, tamanoTexto = EscalaTv.CUERPO, relleno = RELLENO_FILA,
)

/** Texto de cabecera dentro de una sección: lo que se lee pero no se pulsa (la cuenta conectada, la versión, un grupo). */
@Composable
private fun Cabecera(texto: String, arriba: Dp = 14.dp, color: Color = Color.White.copy(alpha = 0.65f), tamano: androidx.compose.ui.unit.TextUnit = EscalaTv.PIE_1) {
    Text(texto, color = color, fontSize = tamano, modifier = Modifier.padding(top = arriba, bottom = 4.dp, start = 16.dp, end = 16.dp))
}

/**
 * Ajustes de BalooTV: el icono y la explicación de lo enfocado a la izquierda; las siete filas a la derecha. Al entrar
 * en una fila, su detalle sustituye a la lista (y a veces un nivel más: una cuenta, las plataformas, los créditos);
 * Atrás vuelve y el foco cae en la fila de la que se salió.
 */
@Composable
fun AjustesBalooTVScreen(
    onAbrirFuentes: () -> Unit,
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
    val notaEnCarteles by viewModel.notaEnCarteles.collectAsState()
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
    /** Para que el foco vuelva a donde estaba: el último servicio abierto y la última flecha pulsada (subir o bajar). */
    var ultimoServicio by remember { mutableStateOf<Servicio?>(null) }
    var ultimaFlecha by remember { mutableStateOf<AccionServicio?>(null) }
    val primera = remember { FocusRequester() }
    val licencia = stringResource(R.string.about_gpl_attribution)

    /** Sale del nivel más interno: el foco, a la fila de la que se entró. */
    fun salir() {
        when {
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
    // También al conectar Trakt o SIMKL: la fila enfocada («Pedir otro código») desaparece y la que queda es
    // «Desconectar». Y al mover un servicio: «Subir» o «Bajar» puede desaparecer.
    LaunchedEffect(abierta, subnivel, servicioAbierto, entrada != null, entrada?.usuarioTrakt, entrada?.usuarioSimkl, entrada?.servicios?.orden) {
        if (entrada != null) runCatching { primera.requestFocus() }
    }

    // El aviso de lo último hecho («SIMKL desconectado»…) se va al entrar en otra sección o en un nivel más: si no,
    // seguía ahí al volver a vincular, con la cuenta ya conectada. Al salir de un nivel se queda (es lo que se acaba
    // de hacer).
    LaunchedEffect(abierta, subnivel) {
        detalle = null
        if (subnivel != null || (abierta != null && volverA == null)) aviso = null
    }

    /** El que recibe el foco en este nivel: el de clave [volverA] si está, si no [primeraClave]. */
    fun Modifier.foco(clave: String, primeraClave: String, claves: Collection<String>): Modifier =
        if (clave == (volverA?.takeIf { it in claves } ?: primeraClave)) focusRequester(primera) else this

    /** Al enfocar una fila de un grupo, su explicación a la izquierda. */
    fun Modifier.explica(texto: String?): Modifier = onFocusChanged { if (it.isFocused) detalle = texto }

    Box(Modifier.fillMaxSize().background(Color.Black).background(FONDO)) {
        Text(
            subnivel?.titulo ?: servicioAbierto?.nombre ?: abierta?.titulo ?: "Ajustes",
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 32.dp),
            color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold,
        )
        Row(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 100.dp)) {
            Column(
                Modifier.width(320.dp).padding(top = 25.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Image(
                    painterResource(R.drawable.balootv_banner_vector),
                    contentDescription = "BalooTV",
                    modifier = Modifier.size(280.dp, 158.dp).clip(RoundedCornerShape(15.dp)),
                )
                Text(
                    detalle ?: subnivel?.explicacion ?: (abierta ?: enfocada).explicacion,
                    color = Color.White.copy(alpha = 0.65f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center,
                )
                aviso?.let { Text(it, color = Color.White, fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center) }
            }
            Spacer(Modifier.width(44.dp))
            val e = entrada ?: return@Row
            // El margen deja sitio a la fila enfocada, que crece un poco y no debe cortarse.
            LazyColumn(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                when (abierta) {
                    null -> items(ResumenAjustes.filas(e), key = { it.seccion }) { f ->
                        FilaAjustes(
                            f.seccion.titulo,
                            (if (f.seccion == ultimaAbierta) Modifier.focusRequester(primera) else Modifier)
                                .onFocusChanged { if (it.isFocused) enfocada = f.seccion },
                            valor = f.valor, icono = f.seccion.simbolo,
                        ) {
                            ultimaAbierta = f.seccion
                            when (f.seccion) {
                                SeccionAjustes.FUENTES -> onAbrirFuentes()
                                SeccionAjustes.TECLADO -> viewModel.alternarTecladoAndroid()
                                else -> { abierta = f.seccion; volverA = null; ultimoServicio = null }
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
                                else viewModel.desconectarTrakt { if (subnivel == Subnivel.TRAKT) salir(); aviso = "Trakt desconectado" }
                            },
                        )
                        Subnivel.SIMKL -> {
                            if (e.simklCaducada && e.usuarioSimkl == null) item(key = "caducada") {
                                Cabecera(com.nuvio.tv.balootv.simkl.TextosSimkl.SESION_CADUCADA, arriba = 0.dp, color = Color.White, tamano = EscalaTv.CUERPO)
                            }
                            seccionCuenta(
                                "SIMKL", e.usuarioSimkl, otro = "Trakt".takeIf { e.usuarioTrakt != null }, vinculacionSimkl, confirmarDesconexion, primera,
                                vincular = viewModel::vincularSimkl,
                                desconectar = {
                                    if (!confirmarDesconexion) confirmarDesconexion = true
                                    else viewModel.desconectarSimkl { if (subnivel == Subnivel.SIMKL) salir(); aviso = "SIMKL desconectado" }
                                },
                            )
                        }
                        else -> {
                            val filas = ResumenAjustes.filasCuenta(e)
                            val claves = filas.map { it.subnivel.name }
                            items(filas, key = { it.subnivel.name }) { f ->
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
                    SeccionAjustes.SERVICIOS -> {
                        val s = servicioAbierto
                        if (s == null) {
                            // Los cuatro, con su puesto y su estado; al pulsar uno, sus acciones.
                            val filas = ResumenAjustes.filasServicios(e.servicios, e.estados)
                            val foco = filas.firstOrNull { it.servicio == ultimoServicio } ?: filas.first()
                            items(filas, key = { it.servicio.id }) { f ->
                                FilaAjustes(f.servicio.nombre, if (f == foco) Modifier.focusRequester(primera) else Modifier, valor = f.valor) {
                                    servicioAbierto = f.servicio
                                    ultimoServicio = f.servicio
                                    ultimaFlecha = null
                                    confirmarQuitar = false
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
                            items(acciones, key = { it.name }) { a ->
                                val (titulo, valor) = when (a) {
                                    AccionServicio.VINCULAR -> "Vincular" to ResumenAjustes.comoSeVincula(s, null)
                                    AccionServicio.CAMBIAR_CLAVE -> "Cambiar la clave" to ResumenAjustes.comoSeVincula(s, null)
                                    AccionServicio.SUBIR -> "Subir" to "Pasa a ser el ${puesto - 1}.º"
                                    AccionServicio.BAJAR -> "Bajar" to "Pasa a ser el ${puesto + 1}.º"
                                    AccionServicio.QUITAR -> (if (confirmarQuitar) "Pulsa otra vez para quitarlo" else "Quitar") to
                                        (if (e.servicios.activos.size == 1) "Te quedas sin servicio" else "Sus fuentes dejan de usarse")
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
                                            aviso = "${s.nombre} quitado"
                                        }
                                    }
                                }
                            }
                            vinculacion?.takeIf { it.servicio == s }?.let { v -> item { PanelVinculo(v) } }
                        }
                    }
                    SeccionAjustes.REPRODUCCION -> {
                        val claves = listOf("automatico")
                        val manual = e.modo == StreamAutoPlayMode.MANUAL
                        item(key = "al-pulsar") { Cabecera("Al pulsar Reproducir", arriba = 0.dp) }
                        item(key = "automatico") {
                            FilaAjustes("Automático", Modifier.foco("automatico", "automatico", claves).explica(TextosAjustes.AL_PULSAR), elegida = !manual, marcada = !manual) { viewModel.elegirModo(false) }
                        }
                        item(key = "manual") {
                            FilaAjustes("Preguntarme siempre", Modifier.explica(TextosAjustes.AL_PULSAR), elegida = manual, marcada = manual) { viewModel.elegirModo(true) }
                        }
                        item(key = "calidad") { Cabecera("Calidad automática") }
                        items(CalidadAutomatica.entries.toList(), key = { "calidad-" + it.name }) { c ->
                            val sí = e.calidad == c
                            FilaAjustes(c.nombre, Modifier.explica(TextosAjustes.calidad(c)), elegida = sí, marcada = sí) { viewModel.elegirCalidad(c) }
                        }
                        item(key = "audio-anime") { Cabecera("Audio del anime") }
                        items(AudioDelAnime.entries.toList(), key = { "anime-" + it.name }) { a ->
                            val sí = e.audioAnime == a
                            FilaAjustes(a.nombre, Modifier.explica(TextosAjustes.audioAnime(a)), elegida = sí, marcada = sí) { viewModel.elegirAudioAnime(a) }
                        }
                        item(key = "subtitulos") { Cabecera("Subtítulos") }
                        items(TamanoSubtitulos.entries.toList(), key = { it.name }) { t ->
                            val sí = e.tamanoSubtitulos == t.valor
                            FilaAjustes("Tamaño ${t.nombre.lowercase()}", Modifier.explica(TextosAjustes.SUBTITULOS), elegida = sí, marcada = sí) { viewModel.elegirTamano(t) }
                        }
                        items(AlturaSubtitulos.entries.toList(), key = { it.name }) { a ->
                            val sí = ResumenAjustes.arriba(e.alturaSubtitulos) == (a == AlturaSubtitulos.ARRIBA)
                            FilaAjustes("Posición: ${a.nombre}", Modifier.explica(TextosAjustes.SUBTITULOS), elegida = sí, marcada = sí) { viewModel.elegirAltura(a) }
                        }
                    }
                    SeccionAjustes.CATALOGO -> if (subnivel == Subnivel.PLATAFORMAS) {
                        items(plataformas, key = { it.first.id }) { (p, activa) ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                FilaAjustes(
                                    p.nombre, (if (p == plataformas.first().first) Modifier.focusRequester(primera) else Modifier).weight(1f), marcada = activa,
                                ) { viewModel.alternarPlataforma(p) }
                                if (activa) FilaAjustes("Subir", Modifier.width(120.dp)) { viewModel.subirPlataforma(p) }
                            }
                        }
                    } else {
                        val claves = listOf(Subnivel.PLATAFORMAS.name, "sin-estreno")
                        item(key = Subnivel.PLATAFORMAS.name) {
                            FilaAjustes(
                                "Plataformas", Modifier.foco(Subnivel.PLATAFORMAS.name, Subnivel.PLATAFORMAS.name, claves).explica(Subnivel.PLATAFORMAS.explicacion),
                                valor = if (e.plataformasActivas == 1) "1 activa" else "${e.plataformasActivas} activas",
                            ) { entrarEn(Subnivel.PLATAFORMAS) }
                        }
                        item(key = "sin-estreno") {
                            FilaAjustes(
                                "Ocultar películas sin estreno digital", Modifier.explica(TextosAjustes.SIN_ESTRENO), marcada = catalogo.sinEstrenoDigital,
                            ) { viewModel.alternarSinEstreno() }
                        }
                        item(key = "nota-carteles") {
                            FilaAjustes(
                                "Nota de IMDb en los carteles", Modifier.explica(TextosAjustes.NOTA_CARTELES), marcada = notaEnCarteles,
                            ) { viewModel.alternarNotaEnCarteles() }
                        }
                        item(key = "generos") { Cabecera("Géneros en Películas y Series") }
                        items(Genero.entries.toList(), key = { it.name }) { g ->
                            FilaAjustes(g.nombre, Modifier.explica(TextosAjustes.GENEROS), marcada = g in catalogo.generosElegidos) { viewModel.alternarGenero(g) }
                        }
                    }
                    // Se cambia en la lista principal, sin abrir nada.
                    SeccionAjustes.TECLADO, SeccionAjustes.FUENTES -> Unit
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
                            TEXTO_SERVICIOS,
                        )
                        items(textos.indices.toList()) { i -> Credito(textos[i], if (i == 0) Modifier.focusRequester(primera) else Modifier) }
                    } else {
                        val claves = listOf("actualizar", "cache", "primeros-pasos", Subnivel.CREDITOS.name)
                        val primeraClave = if (actualizacion.activo) "actualizar" else "cache"
                        item(key = "version") { Cabecera("BalooTV ${e.version}", arriba = 0.dp, color = Color.White, tamano = EscalaTv.CUERPO) }
                        if (actualizacion.activo) item(key = "actualizar") {
                            val disponible = (estadoAct as? EstadoActualizacion.Disponible)?.a
                            val faltaPermiso = (estadoAct as? EstadoActualizacion.FaltaPermiso)?.a
                            val bajando = estadoAct as? EstadoActualizacion.Bajando
                            val fallo = estadoAct as? EstadoActualizacion.Fallo
                            val contexto = androidx.compose.ui.platform.LocalContext.current
                            FilaAjustes(
                                when {
                                    disponible != null -> "Actualizar a ${disponible.version}"
                                    faltaPermiso != null -> "Dar permiso para instalar"
                                    bajando != null -> "Bajando BalooTV ${bajando.a.version}"
                                    fallo != null -> "Reintentar la actualización"
                                    else -> "Buscar actualizaciones"
                                },
                                Modifier.foco("actualizar", primeraClave, claves),
                                valor = when {
                                    faltaPermiso != null -> "Al volver, sigue sola"
                                    bajando != null -> bajando.progreso?.let { "${(it * 100).toInt()} %" }.orEmpty()
                                    fallo != null -> ""
                                    else -> avisoActualizacion
                                },
                            ) {
                                if (disponible != null) actualizacion.actualizar(disponible)
                                else if (faltaPermiso != null) actualizacion.abrirPermiso(contexto)
                                else if (fallo != null) actualizacion.actualizar(fallo.a)
                                else if (bajando != null) Unit
                                else { avisoActualizacion = ""; actualizacion.comprobar(aunqueAplazada = true) { avisoActualizacion = if (it == null) "Tienes la última" else "" } }
                            }
                        }
                        item(key = "cache") {
                            FilaAjustes("Borrar caché", Modifier.foco("cache", primeraClave, claves), valor = "Carteles y fichas") { viewModel.borrarCache { aviso = "Caché borrada" } }
                        }
                        item(key = "primeros-pasos") {
                            FilaAjustes("Repetir los primeros pasos", Modifier.foco("primeros-pasos", primeraClave, claves), valor = "Servicio, cuenta y fuentes") {
                                volverA = "primeros-pasos"
                                onRepetirPrimerosPasos()
                            }
                        }
                        item(key = Subnivel.CREDITOS.name) {
                            FilaAjustes("Créditos y licencias", Modifier.foco(Subnivel.CREDITOS.name, primeraClave, claves)) { entrarEn(Subnivel.CREDITOS) }
                        }
                    }
                }
            }
        }
    }
}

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
    const val SIN_CLAVE = "Esta versión de BalooTV se compiló sin la clave de SIMKL. Quien la compila tiene que poner la suya."
}

/**
 * Las filas de la sección de una cuenta de seguimiento ([servicio]: Trakt o SIMKL). Sin vincular: el aviso si [otro]
 * está vinculado (se desconecta al aprobar este), la fila que pide el código y el código. Vinculada: la cuenta como
 * cabecera y «Desconectar», que pide pulsar dos veces. [usuario] "" = vinculada sin nombre.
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
) {
    if (usuario == null) {
        otro?.let {
            item(key = "aviso") {
                Text(
                    "Ahora usas $it. Se usa un servicio a la vez: al aprobar $servicio, $it se desconecta en esta tele. Lo que la tele tiene guardado se queda.",
                    color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO, modifier = Modifier.padding(bottom = 8.dp, start = 16.dp, end = 16.dp),
                )
            }
        }
        // Con clave: si no, «Desconectar» ocupa el hueco de la fila enfocada que se va, recibe el foco antes de que su
        // Surface escuche y no se pinta enfocada.
        item(key = "vincular") {
            val titulo = when {
                paso is PasoCuenta.Fallo -> "Volver a intentarlo"
                paso == null -> "Vincular $servicio"
                else -> "Pedir otro código"
            }
            FilaAjustes(titulo, Modifier.focusRequester(primera)) { vincular() }
        }
        paso?.let { p -> item(key = "panel") { PanelCuenta(servicio, p) } }
    } else {
        item(key = "cuenta") {
            Cabecera(if (usuario.isBlank()) "Conectada a $servicio" else "Conectada como $usuario", arriba = 0.dp, color = Color.White, tamano = EscalaTv.CUERPO)
        }
        item(key = "desconectar") {
            FilaAjustes(if (confirmar) "Pulsa otra vez para desconectar" else "Desconectar", Modifier.focusRequester(primera)) { desconectar() }
        }
    }
}

/** El código de [servicio] (Trakt o SIMKL) para aprobar desde el móvil (o su QR), y luego cómo ha ido. */
@Composable
internal fun PanelCuenta(servicio: String, p: PasoCuenta) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, start = 4.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
        when (p) {
            PasoCuenta.Pidiendo -> Text("Pidiendo un código a $servicio…", color = Color.White, fontSize = EscalaTv.CUERPO)
            is PasoCuenta.Codigo -> {
                val qr = remember(p.direccion, p.qr) { QrCodeGenerator.generate(p.qr ?: "https://${p.direccion}", 360) }
                Image(qr.asImageBitmap(), contentDescription = "Código QR para vincular $servicio", modifier = Modifier.size(180.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("En el móvil, entra en ${p.direccion} con tu cuenta de $servicio y escribe:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
                    Text(p.codigo, color = Color.White, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.SemiBold)
                    Text("O escanea el código QR. La tele se vincula sola al aprobarlo.", color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO)
                }
            }
            is PasoCuenta.Hecho -> Text("Listo: $servicio conectado${p.usuario?.let { " como $it" }.orEmpty()}.", color = Color.White, fontSize = EscalaTv.CUERPO)
            is PasoCuenta.Fallo -> Text(p.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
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
                if (v.servicio == Servicio.TORBOX) "Pidiendo un código a TorBox…" else "Preparando la página para tu clave…",
                color = Color.White, fontSize = EscalaTv.CUERPO,
            )
            is Vinculacion.Clave -> {
                Image(v.qr.asImageBitmap(), contentDescription = "Código QR para pegar tu clave de ${v.servicio.nombre}", modifier = Modifier.size(qr))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    v.aviso?.let { Text(it, color = Color.White, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold) }
                    // Con aviso, la instrucción corta: en el primer arranque, con cuatro servicios, la larga no cabía.
                    Text(if (v.aviso != null) "Vuelve a escanear el código o entra en:" else "Escanea el código con el móvil, en la misma red que la tele, o entra en:", color = Color.White.copy(alpha = 0.75f), fontSize = EscalaTv.CUERPO)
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
                    Text("O escanea el código QR. La tele se vincula sola al aprobarlo.", color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO)
                }
            }
            is Vinculacion.Hecha -> Text(
                "Listo: BalooTV ya usa tu cuenta de ${v.servicio.nombre}." +
                    // AllDebrid bloquea la clave la primera vez con cada fuente hasta que se autoriza desde su correo.
                    (if (v.servicio == Servicio.ALLDEBRID) " " + com.nuvio.tv.balootv.cuenta.BloqueoServicio.AL_VINCULAR else ""),
                color = Color.White, fontSize = EscalaTv.CUERPO,
            )
            is Vinculacion.Fallo -> Text(v.motivo, color = Color.White, fontSize = EscalaTv.CUERPO)
        }
    }
}
