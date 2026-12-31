package com.nuvio.tv.balootv.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.historial.EntradaHistorial
import com.nuvio.tv.balootv.historial.EpisodioVisto
import com.nuvio.tv.balootv.historial.EstadoHistorial
import com.nuvio.tv.balootv.historial.FilaHistorial
import com.nuvio.tv.balootv.historial.Historial
import com.nuvio.tv.balootv.historial.HistorialViewModel
import com.nuvio.tv.balootv.historial.MesHistorial
import com.nuvio.tv.balootv.historial.Renglon
import com.nuvio.tv.balootv.inicio.FilasInicio
import com.nuvio.tv.balootv.inicio.FiltroIdeas
import com.nuvio.tv.balootv.inicio.Titulo
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.acciones.AccionesViewModel
import com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar
import com.nuvio.tv.balootv.ui.acciones.ObjetivoAccion
import com.nuvio.tv.balootv.ui.acciones.PanelMenu
import com.nuvio.tv.balootv.ui.acciones.VentanaMenu
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.pasarFocoYQuitar
import com.nuvio.tv.balootv.ui.componentes.pedirTrasDibujar
import com.nuvio.tv.balootv.ui.componentes.pulsarYMantener
import com.nuvio.tv.balootv.ui.ficha.NavegacionFichas
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import com.nuvio.tv.domain.model.MetaPreview
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val RENGLON = RoundedCornerShape(11.dp)
private val CARTEL = RoundedCornerShape(5.dp)
private val ANCHO_CARTEL = 32.dp
private val MARGEN = 50.dp
private const val LISTA = "historial"

/** Sobre qué se ha mantenido OK: la línea, el título y las veces que se desmarcarían. */
internal data class MenuHistorial(val renglon: String, val nombre: String, val titulo: Titulo, val ids: List<Long>)

private enum class AccionHistorial { QUITAR, FICHA, ANADIR, QUITAR_DE_LISTA }

/**
 * Todo lo visto en Trakt por meses, con su filtro y un buscador, y las reglas del Historial del móvil. Los episodios de una serie el
 * mismo día van en una fila que OK despliega; en lo demás, OK abre la ficha. OK mantenido abre el menú, con «Marcar como no visto» de esa vez.
 */
@Composable
fun HistorialScreen(onAbrir: (MetaPreview) -> Unit, viewModel: HistorialViewModel = hiltViewModel()) {
    val estado by viewModel.estado.collectAsState()
    val filtro by viewModel.filtro.collectAsState()
    val busqueda by viewModel.busqueda.collectAsState()
    val abiertas by viewModel.abiertas.collectAsState()
    val enLaTele by viewModel.enLaTele.collectAsState()
    val enMiLista by viewModel.enMiLista.collectAsState()
    val acciones: AccionesViewModel = hiltViewModel()
    val contexto = LocalContext.current
    LaunchedEffect(acciones) { acciones.avisos.collect { Toast.makeText(contexto, it, Toast.LENGTH_SHORT).show() } }
    RecordarAlSalir(viewModel.vuelta)
    LaunchedEffect(viewModel) { viewModel.alEntrar() }
    ContenidoHistorial(
        estado, filtro, busqueda, abiertas, enLaTele, viewModel.vuelta,
        onFiltro = viewModel::elegir, onBuscar = viewModel::buscar, onDesplegar = viewModel::desplegar, onReintentar = viewModel::reintentar,
        onNumerar = viewModel::numerar, onQuitar = viewModel::quitar,
        onAbrir = { NavegacionFichas.actual.abrir(it); onAbrir(it) },
        enMiLista = { t -> enMiLista?.takeIf { it.clave == FilasInicio.meta(t)?.id }?.esta },
        onMenu = { t -> FilasInicio.meta(t)?.let { viewModel.mirarMiLista(it.id, HistorialViewModel.tipoDe(t)) } },
        onLista = { t, poner -> FilasInicio.meta(t)?.let { m -> ObjetivoAccion.de(m).let { if (poner) acciones.anadirALista(it) else acciones.quitarDeLista(it) } } },
    )
}

@Composable
internal fun ContenidoHistorial(
    estado: EstadoHistorial, filtro: FiltroIdeas, busqueda: String, abiertas: Set<String>, enLaTele: Map<Long, EpisodioVisto>, vuelta: VueltaFoco,
    onFiltro: (FiltroIdeas) -> Unit, onBuscar: (String) -> Unit, onDesplegar: (String) -> Unit, onReintentar: () -> Unit,
    onNumerar: (List<EntradaHistorial>) -> Unit, onQuitar: (List<Long>) -> Unit, onAbrir: (MetaPreview) -> Unit,
    /** Si el título está en Mi lista; null si no se sabe, y entonces no se ofrece nada. */
    enMiLista: (Titulo) -> Boolean?, onMenu: (Titulo) -> Unit, onLista: (Titulo, Boolean) -> Unit,
) {
    val pildora = remember { FocusRequester() }
    var hayFoco by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<MenuHistorial?>(null) }
    val alcance = rememberCoroutineScope()
    val meses = (estado as? EstadoHistorial.Datos)?.meses.orEmpty()
    LaunchedEffect(Unit) {
        if (!vuelta.activa) pildora.pedirTrasDibujar()
        // Al volver de una ficha, si lo que se abrió ya no está, el foco va a los filtros.
        delay(ESPERA_FOCO_MS)
        if (!hayFoco) {
            vuelta.cumplida()
            runCatching { pildora.requestFocus() }
        }
    }

    ConRitmo(Modifier.fillMaxSize().onFocusChanged { hayFoco = it.hasFocus }) {
        ConLetraElegida {
            Column(Modifier.fillMaxSize().padding(top = 24.dp)) {
                Text(Frases.historial.historial, Modifier.padding(horizontal = MARGEN), fontSize = EscalaTv.TITULO_3, fontWeight = FontWeight.Bold, color = Color.White)
                Cabecera(filtro, busqueda, pildora, onFiltro, onBuscar)
                when (estado) {
                    EstadoHistorial.SinTrakt -> Aviso(Frases.historial.vinculaTrakt)
                    EstadoHistorial.Cargando -> Aviso(Frases.historial.descargando)
                    EstadoHistorial.Vacio -> Aviso(Frases.historial.vacio)
                    is EstadoHistorial.Error -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Aviso(estado.escrito.texto)
                        Box(Modifier.fillMaxWidth().padding(top = 16.dp), contentAlignment = Alignment.Center) { PildoraFiltro(Frases.cuentas.reintentar, false, onClick = onReintentar) }
                    }
                    is EstadoHistorial.Datos -> {
                        estado.aviso?.let {
                            Text(it.texto, Modifier.padding(horizontal = MARGEN, vertical = 4.dp), fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f))
                        }
                        if (meses.isEmpty()) Aviso(sinResultados(filtro, busqueda))
                        else ListaHistorial(
                            meses, abiertas, enLaTele, vuelta, onNumerar,
                            onAbrir = { clave, titulo -> FilasInicio.meta(titulo)?.let { vuelta.abrir(LISTA, clave); onAbrir(it) } },
                            onDesplegar = onDesplegar,
                            onMenu = { menu = it; onMenu(it.titulo) },
                        )
                    }
                }
            }
        }
    }

    menu?.let { abierto ->
        val opciones = buildList {
            add(AccionHistorial.QUITAR)
            if (FilasInicio.meta(abierto.titulo) != null) {
                add(AccionHistorial.FICHA)
                enMiLista(abierto.titulo)?.let { add(if (it) AccionHistorial.QUITAR_DE_LISTA else AccionHistorial.ANADIR) }
            }
        }
        VentanaMenu(onCerrar = { menu = null }) {
            PanelMenu(abierto.nombre, opciones.map { textoDe(it, abierto) }) { puesto ->
                menu = null
                when (opciones[puesto]) {
                    AccionHistorial.QUITAR -> {
                        val destino = Historial.focoTras(
                            Historial.renglones(meses, abiertas), Historial.renglones(Historial.sin(meses, abierto.ids.toSet()), abiertas), abierto.renglon,
                        )
                        alcance.launch {
                            pasarFocoYQuitar(
                                vuelta, if (destino == null) FocoTrasQuitar.Fuera else FocoTrasQuitar.A(LISTA, destino),
                                quitar = { onQuitar(abierto.ids) }, sinNada = { pildora.pedirTrasDibujar() },
                            )
                        }
                    }
                    AccionHistorial.FICHA -> FilasInicio.meta(abierto.titulo)?.let { vuelta.abrir(LISTA, abierto.renglon); onAbrir(it) }
                    AccionHistorial.ANADIR -> onLista(abierto.titulo, true)
                    AccionHistorial.QUITAR_DE_LISTA -> onLista(abierto.titulo, false)
                }
            }
        }
    }
}

private fun textoDe(accion: AccionHistorial, menu: MenuHistorial): String = when (accion) {
    AccionHistorial.QUITAR -> if (menu.ids.size == 1) Frases.acciones.marcarComoNoVisto else Frases.historial.marcarNoVistos
    AccionHistorial.FICHA ->
        if (HistorialViewModel.tipoDe(menu.titulo) == "movie") Frases.acciones.irALaFichaDeLaPelicula else Frases.acciones.irALaFichaDeLaSerie
    AccionHistorial.ANADIR -> Frases.acciones.anadirAMiLista
    AccionHistorial.QUITAR_DE_LISTA -> Frases.acciones.quitarDeMiLista
}

private fun sinResultados(filtro: FiltroIdeas, busqueda: String): String = when {
    busqueda.isNotBlank() -> Frases.historial.nadaCon(busqueda.trim())
    filtro == FiltroIdeas.Peliculas -> Frases.historial.sinPeliculas
    filtro == FiltroIdeas.Series -> Frases.historial.sinSeries
    else -> Frases.historial.nadaPorAqui
}

/** Los filtros y, a la derecha, el buscador, que se escribe con el teclado de Android. */
@Composable
private fun Cabecera(filtro: FiltroIdeas, busqueda: String, pildora: FocusRequester, onFiltro: (FiltroIdeas) -> Unit, onBuscar: (String) -> Unit) {
    var editando by remember { mutableStateOf(false) }
    val barra = remember { FocusRequester() }
    val foco = LocalFocusManager.current
    Row(
        Modifier.fillMaxWidth().padding(horizontal = MARGEN, vertical = 8.dp)
            // Al subir desde la lista se cae en el filtro puesto.
            .focusProperties { onEnter = { if (requestedFocusDirection == FocusDirection.Up) runCatching { pildora.requestFocus() } } }
            .focusGroup(),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        FiltroIdeas.entries.forEach { f ->
            PildoraFiltro(nombreDe(f), f == filtro, if (f == filtro) Modifier.focusRequester(pildora) else Modifier) { onFiltro(f) }
        }
        Box(Modifier.weight(1f))
        val campo = Modifier.width(270.dp).focusRequester(barra)
        if (editando) {
            CampoAndroid(
                busqueda, onBuscar, onFin = { editando = false },
                // «Buscar» cierra el teclado y pasa a la lista, que ya está filtrada.
                onBuscar = { foco.moveFocus(FocusDirection.Down) },
                modifier = campo, vacio = Frases.historial.buscar,
            )
        } else {
            Barra(busqueda, campo, vacio = Frases.historial.buscar) { editando = true }
        }
    }
}

private fun nombreDe(f: FiltroIdeas): String = when (f) {
    FiltroIdeas.Todo -> Frases.historial.todo
    FiltroIdeas.Peliculas -> Frases.historial.peliculas
    FiltroIdeas.Series -> Frases.historial.series
}

@Composable
private fun ListaHistorial(
    meses: List<MesHistorial>, abiertas: Set<String>, enLaTele: Map<Long, EpisodioVisto>, vuelta: VueltaFoco,
    onNumerar: (List<EntradaHistorial>) -> Unit, onAbrir: (String, Titulo) -> Unit, onDesplegar: (String) -> Unit, onMenu: (MenuHistorial) -> Unit,
) {
    val renglones = remember(meses, abiertas) { Historial.renglones(meses, abiertas) }
    val lista = rememberLazyListState()
    var conFoco by remember { mutableStateOf(false) }
    // Con otro filtro u otra búsqueda, desde arriba. Al volver de una ficha se queda donde estaba, y también si llega algo nuevo (un
    // mes más) con el foco en la lista: el filtro solo se cambia con el foco fuera de ella.
    var primera by remember { mutableStateOf(renglones.first().clave) }
    LaunchedEffect(renglones.first().clave) {
        if (renglones.first().clave != primera && !vuelta.activa && !conFoco) lista.requestScrollToItem(0)
        primera = renglones.first().clave
    }
    LazyColumn(
        Modifier.onFocusChanged { conFoco = it.hasFocus }, state = lista,
        contentPadding = PaddingValues(start = MARGEN, end = MARGEN, top = 2.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        items(renglones, key = { it.clave }, contentType = { it::class }) { r ->
            val vuelve = Modifier.devolverFoco(vuelta.en(LISTA) == r.clave, vuelta::cumplida, vuelta::alPonerse)
            when (r) {
                is Renglon.Mes -> Text(
                    Frases.formatos.mesYAnio(r.mes.monthValue, r.mes.year), Modifier.padding(start = 10.dp, top = 12.dp, bottom = 4.dp),
                    fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
                )
                is Renglon.Fila -> {
                    val fila = r.fila
                    val una = fila.entradas.singleOrNull()
                    if (una != null) LaunchedEffect(una.id) { onNumerar(listOf(una)) }
                    val episodio = una?.episodio?.let { enLaTele[una.id] ?: it }
                    val nombre = fila.titulo.titulo
                    val cuando = if (una != null) diaYHora(una.vistoEn) else diaYMes((fila as FilaHistorial.Episodios).dia)
                    Linea(
                        cartel = fila.titulo.cartel,
                        principal = if (una == null) "$nombre · ${Frases.historial.episodios(fila.entradas.size)}" else nombre,
                        episodio = episodio?.let(::lineaEpisodio), cuando = cuando,
                        modifier = vuelve, desplegada = r.abierta.takeIf { una == null },
                        onClick = { if (una == null) onDesplegar(r.clave) else onAbrir(r.clave, fila.titulo) },
                        onMantener = {
                            val deQue = when {
                                una == null -> "$nombre · ${Frases.historial.episodios(fila.entradas.size)}"
                                episodio == null -> nombre
                                else -> "$nombre · ${Frases.formatos.codigoEpisodio(episodio.temporada, episodio.numero)}"
                            }
                            onMenu(MenuHistorial(r.clave, deQue, fila.titulo, fila.entradas.map { it.id }))
                        },
                    )
                }
                is Renglon.Episodio -> {
                    val e = r.entrada
                    LaunchedEffect(e.id) { onNumerar(listOf(e)) }
                    val episodio = enLaTele[e.id] ?: e.episodio!!
                    LineaDeEpisodio(
                        lineaEpisodio(episodio), hora(e.vistoEn), vuelve,
                        onClick = { onAbrir(r.clave, e.titulo) },
                        onMantener = {
                            onMenu(MenuHistorial(r.clave, "${e.titulo.titulo} · ${Frases.formatos.codigoEpisodio(episodio.temporada, episodio.numero)}", e.titulo, listOf(e.id)))
                        },
                    )
                }
            }
        }
    }
}

/** Una fila: el cartel pequeño, el título y debajo qué episodio y cuándo. [desplegada]: null si no se despliega. */
@Composable
internal fun Linea(cartel: String?, principal: String, episodio: String?, cuando: String, modifier: Modifier, desplegada: Boolean?, onClick: () -> Unit, onMantener: () -> Unit) =
    Pulsable(modifier, onClick, onMantener) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(ANCHO_CARTEL, ANCHO_CARTEL * 1.5f).clip(CARTEL).background(Color.White.copy(alpha = 0.1f))) {
                if (cartel != null) AsyncImage(cartel, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(principal, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row {
                    val gris = LocalContentColor.current.copy(alpha = 0.6f)
                    // Si no cabe se corta el nombre del episodio, y no la fecha.
                    if (episodio != null) Text(episodio, Modifier.weight(1f, fill = false), fontSize = EscalaTv.PIE_1, color = gris, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(if (episodio != null) " · $cuando" else cuando, fontSize = EscalaTv.PIE_1, color = gris, maxLines = 1)
                }
            }
            if (desplegada != null) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp.conLetra()).rotate(if (desplegada) 180f else 0f))
            }
        }
    }

@Composable
private fun LineaDeEpisodio(texto: String, hora: String, modifier: Modifier, onClick: () -> Unit, onMantener: () -> Unit) =
    Pulsable(modifier.padding(start = ANCHO_CARTEL + 12.dp), onClick, onMantener) {
        Row(
            Modifier.height(30.dp.conLetra()).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(texto, Modifier.weight(1f), fontSize = EscalaTv.PIE_1, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(hora, fontSize = EscalaTv.PIE_1, color = LocalContentColor.current.copy(alpha = 0.6f), maxLines = 1)
        }
    }

@Composable
private fun Pulsable(modifier: Modifier, onClick: () -> Unit, onMantener: () -> Unit, contenido: @Composable () -> Unit) {
    val fuente = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick, interactionSource = fuente,
        modifier = modifier.fillMaxWidth().pulsarYMantener(fuente, onClick, onMantener),
        shape = ClickableSurfaceDefaults.shape(RENGLON),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent, contentColor = Color.White,
            focusedContainerColor = Color.White, focusedContentColor = Color.Black,
        ),
        // La fila ocupa la pantalla entera: si creciera como un botón se saldría de los márgenes.
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
    ) { contenido() }
}

private val zona: ZoneId get() = Frases.region.zona
private fun diaYMes(dia: LocalDate): String = Frases.formatos.diaMes(dia.dayOfMonth, dia.monthValue)
private fun hora(cuando: Instant): String = Frases.formatos.hora.format(cuando.atZone(zona))
private fun diaYHora(cuando: Instant): String = "${diaYMes(cuando.atZone(zona).toLocalDate())} · ${hora(cuando)}"

/** El código del episodio y su nombre, si lo tiene. */
private fun lineaEpisodio(e: EpisodioVisto): String =
    listOfNotNull(Frases.formatos.codigoEpisodio(e.temporada, e.numero), e.nombre?.takeIf { it.isNotBlank() }).joinToString(" · ")

private const val ESPERA_FOCO_MS = 700L
