package com.nuvio.tv.balootv.ui.ficha

import com.nuvio.tv.balootv.carteles.FichaCartel
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ficha.ClienteReparto
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.ficha.Obra
import com.nuvio.tv.balootv.ficha.Papel
import com.nuvio.tv.balootv.ficha.Reparto
import com.nuvio.tv.balootv.ficha.TipoObra
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.Cartel
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.FilaEsqueleto
import com.nuvio.tv.balootv.ui.componentes.FilaRejilla
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.huecoFinal
import com.nuvio.tv.balootv.ui.componentes.rememberFilasArriba
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

sealed interface EstadoPersona {
    data object Esperando : EstadoPersona
    data class Lista(val titulos: List<MetaPreview>) : EstadoPersona
    data object SinNada : EstadoPersona
    data object Fallo : EstadoPersona
}

/** Las películas y series de una persona de «Dirección y reparto»; lo visto lo marca cada cartel. */
@HiltViewModel
class PersonaViewModel @Inject constructor(
    guardado: SavedStateHandle,
    private val cliente: ClienteReparto,
    cambioDeContenido: CambioDeContenido,
) : ViewModel() {
    private val id: Int? = guardado.get<Int>("personaId")
    val nombre: String = guardado.get<String>("nombre").orEmpty()
    val papel: Papel = runCatching { Papel.valueOf(guardado.get<String>("papel").orEmpty()) }.getOrDefault(Papel.INTERPRETE)

    private val _estado = MutableStateFlow<EstadoPersona>(EstadoPersona.Esperando)
    val estado: StateFlow<EstadoPersona> = _estado.asStateFlow()

    /** El cartel pulsado, para devolverle el foco al volver de su ficha. */
    val vuelta = VueltaFoco()

    init {
        viewModelScope.launch {
            // Con otro idioma del contenido se vuelve a pedir, y lo que venía de camino no se enseña.
            cambioDeContenido.region.collectLatest {
                _estado.value = EstadoPersona.Esperando
                val obras = id?.let { cliente.filmografia(it, papel) }
                _estado.value = when {
                    obras == null -> EstadoPersona.Fallo
                    obras.isEmpty() -> EstadoPersona.SinNada
                    else -> EstadoPersona.Lista(obras.map(::vista))
                }
            }
        }
    }

    private fun vista(o: Obra) = MetaPreview(
        id = "tmdb:${o.id}",
        type = if (o.tipo == TipoObra.SERIE) ContentType.SERIES else ContentType.MOVIE,
        name = o.titulo,
        poster = ClienteReparto.CARTELES + o.cartel,
        posterShape = PosterShape.POSTER,
        background = o.fondo?.let { ClienteReparto.FONDOS + it },
        logo = null,
        description = null,
        releaseInfo = o.anio,
        imdbRating = null,
        genres = emptyList(),
        ficha = FichaCartel(ano = o.anio),
    )
}

private const val REJILLA = "rejilla"

/**
 * La pantalla de una persona (regla común de las tres apps): su nombre arriba y sus películas y series en la
 * rejilla de carteles de Mi lista, con las marcas de «visto» y «en tu lista». Sin biografía, retrato ni pestañas.
 * Atrás vuelve a la ficha, con el foco en la persona.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PersonaScreen(onVolver: () -> Unit, onAbrir: (MetaPreview) -> Unit, viewModel: PersonaViewModel = hiltViewModel()) {
    BackHandler { onVolver() }
    val estado by viewModel.estado.collectAsStateWithLifecycle()
    RecordarAlSalir(viewModel.vuelta)
    val primero = remember { FocusRequester() }
    // Mientras no hay carteles (esperando, sin nada o sin respuesta), el foco se queda en la cabecera: si no, seguía
    // en el círculo pulsado de la ficha de debajo, que no se ve, y OK abría otra persona encima.
    val sinRejilla = estado !is EstadoPersona.Lista
    val cabecera = remember { FocusRequester() }
    LaunchedEffect(sinRejilla, estado) {
        if (!sinRejilla) return@LaunchedEffect
        // Sin carteles a los que volver (TMDB no contestó al rehacerse la pantalla), la vuelta ya no se cumple.
        val sinVuelta = estado is EstadoPersona.Fallo || estado is EstadoPersona.SinNada
        if (sinVuelta && viewModel.vuelta.activa) viewModel.vuelta.cumplida()
        if (!viewModel.vuelta.activa) runCatching { cabecera.requestFocus() }
    }

    ConRitmo(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(
                Modifier.padding(start = 50.dp, end = 50.dp, top = 44.dp, bottom = 10.dp)
                    .then(if (sinRejilla) Modifier.focusRequester(cabecera).focusable() else Modifier),
            ) {
                Text(viewModel.nombre, fontSize = EscalaTv.TITULO_2, fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                val total = (estado as? EstadoPersona.Lista)?.titulos?.size
                val linea = listOfNotNull(Reparto.segundaLinea(viewModel.papel), total?.let(Frases.ficha::titulos))
                Text(linea.joinToString(" · "), fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.55f))
            }
            when (val e = estado) {
                EstadoPersona.Esperando -> FilaEsqueleto(Modifier.padding(top = 6.dp))
                EstadoPersona.Fallo -> Aviso(Frases.ficha.personaSinCargar)
                EstadoPersona.SinNada -> Aviso(Frases.ficha.personaSinTitulos)
                is EstadoPersona.Lista -> {
                    val tamano = tamanoDeCarteles()
                    val columnas = tamano.columnas
                    val filas = remember(e.titulos, columnas) { e.titulos.chunked(columnas) }
                    val rejilla = rememberLazyListState()
                    LaunchedEffect(e.titulos) {
                        val vuelta = viewModel.vuelta.en(REJILLA)
                        val fila = vuelta?.let { id -> filas.indexOfFirst { f -> f.any { it.id == id } } } ?: -1
                        if (fila >= 0) {
                            // Rehecha tras cerrar Android la app, la rejilla empieza arriba: se baja hasta la
                            // fila del cartel para que exista y le llegue el foco. Si ya se ve, no se mueve.
                            androidx.compose.runtime.withFrameNanos { }
                            if (rejilla.layoutInfo.visibleItemsInfo.none { it.index == fila }) rejilla.scrollToItem(fila)
                        } else {
                            if (vuelta != null) viewModel.vuelta.cumplida()
                            runCatching { primero.requestFocus() }
                        }
                    }
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberFilasArriba()) {
                        LazyColumn(state = rejilla, contentPadding = PaddingValues(top = 6.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            itemsIndexed(filas, key = { _, fila -> fila.joinToString { it.id + it.apiType } }) { i, fila ->
                                FilaRejilla(null, fila, columnas) { item ->
                                    // Con hueco entre el cartel y el nombre: el cartel crece con el foco y lo tapaba.
                                    Column(verticalArrangement = Arrangement.spacedBy(tamano.huecoNombre)) {
                                        val esPrimero = i == 0 && item === fila.first()
                                        Cartel(
                                            item, onFoco = {}, onClick = {
                                                viewModel.vuelta.abrir(REJILLA, it.id)
                                                NavegacionFichas.actual.abrir(it)
                                                onAbrir(it)
                                            },
                                            modifier = (if (esPrimero) Modifier.focusRequester(primero) else Modifier)
                                                .devolverFoco(viewModel.vuelta.en(REJILLA) == item.id, viewModel.vuelta::cumplida),
                                        )
                                        Text(item.name, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White,
                                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            huecoFinal()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Aviso(texto: String) {
    Text(texto, Modifier.fillMaxWidth().padding(start = 50.dp, top = 40.dp), color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO)
}
