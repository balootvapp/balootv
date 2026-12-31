package com.nuvio.tv.balootv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.acciones.ObjetivoAccion
import com.nuvio.tv.balootv.ui.acciones.CambioVisto
import com.nuvio.tv.balootv.ui.acciones.rememberMenuTitulo
import com.nuvio.tv.balootv.ui.componentes.pasarFocoYQuitar
import com.nuvio.tv.balootv.ui.componentes.pedirTrasDibujar
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.catalogo.tituloDeAhora
import com.nuvio.tv.balootv.ui.componentes.CabeceraEnfocada
import com.nuvio.tv.balootv.ui.componentes.ChipsPlataforma
import com.nuvio.tv.balootv.ui.componentes.FilaCarteles
import com.nuvio.tv.balootv.ui.componentes.FilaEsqueleto
import com.nuvio.tv.balootv.ui.componentes.FondoEnfocado
import com.nuvio.tv.domain.model.MetaPreview
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.CompositionLocalProvider
import com.nuvio.tv.balootv.ui.componentes.FilaNormal
import com.nuvio.tv.balootv.ui.componentes.rememberFilasArriba
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.RecordarAlSalir
import com.nuvio.tv.balootv.ui.movimiento.ConRitmo

/**
 * Portada de Películas, Series o Anime: barra de pestañas, filtro por plataforma (no en
 * Anime), la información del título enfocado con su nota IMDb y las filas de carteles.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PortadaScreen(
    onIr: (String) -> Unit,
    onAbrir: (MetaPreview) -> Unit,
    viewModel: PortadaViewModel = hiltViewModel(),
) {
    val estado by viewModel.estado.collectAsState()
    val focoBarra = remember { FocusRequester() }
    // Al marcar como visto un cartel que aquí no se enseña ya visto: el foco pasa al siguiente y el cartel se quita.
    val alcance = rememberCoroutineScope()
    val filaDelMenu = remember { arrayOfNulls<String>(1) }
    val abrirMenu = rememberMenuTitulo(onVisto = { cambio ->
        when (cambio) {
            is CambioVisto.Marcada -> cambio.objetivo.let { o ->
                val foco = viewModel.alMarcarVisto(o.id, o.esSerie, cambio.terminada, filaDelMenu[0])
                alcance.launch { pasarFocoYQuitar(viewModel.vuelta, foco, viewModel::quitarVisto, { viewModel.quedaPorQuitar }) { focoBarra.pedirTrasDibujar() } }
            }
            is CambioVisto.Devuelta -> viewModel.devolverVisto(cambio.objetivo.id)
        }
    })
    val pestana = when (estado.portada) {
        Portada.PELICULAS -> Pestana.PELICULAS
        Portada.SERIES -> Pestana.SERIES
        Portada.ANIME -> Pestana.ANIME
    }
    RecordarAlSalir(viewModel.vuelta)
    LifecycleResumeEffect(viewModel) {
        viewModel.alVolver()
        onPauseOrDispose { viewModel.alSalir() }
    }
    LaunchedEffect(Unit) { if (!viewModel.vuelta.activa) runCatching { focoBarra.requestFocus() } }

    ConRitmo(Modifier.fillMaxSize()) {
        FondoEnfocado(estado.fondo)
        Column(Modifier.fillMaxSize()) {
            BarraPestanas(actual = pestana, onIr = onIr, foco = focoBarra)
            if (estado.ofreceFiltro) {
                ChipsPlataforma(estado.plataformas, estado.plataforma, viewModel::elegirPlataforma)
            }
            CabeceraEnfocada(estado.enfocado, estado.nota, estado.hueco, viewModel::recuperarLogo, Modifier.padding(top = 4.dp))
            when {
                // Mientras llega el catálogo, el sitio de sus filas (sin foco: el foco sigue en las pestañas).
                // Las filas se miden enteras y se recortan abajo: si no, la última se aplastaba al alto que quedaba.
                estado.cargando && estado.filas.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
                    Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        repeat(3) { FilaEsqueleto() }
                    }
                }
                estado.filas.isEmpty() -> Text(
                    if (estado.plataforma != null) Frases.navegacion.sinTitulosDe(estado.plataforma!!.nombre) else Frases.navegacion.noSeHaPodidoCargar,
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 40.dp),
                    color = Color.White.copy(alpha = 0.6f), fontSize = EscalaTv.CUERPO,
                )
                else -> {
                    val normal = LocalBringIntoViewSpec.current
                    CompositionLocalProvider(LocalBringIntoViewSpec provides rememberFilasArriba()) {
                        @OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
                        val estadoFilas = androidx.compose.foundation.lazy.rememberLazyListState(prefetchStrategy = remember { PrecargaSiguienteFila() })
                        // Con el foco arriba se ve siempre la primera fila: al aparecer otra encima o cambiar el orden, la
                        // lista se quedaba en la que era primera y la nueva no se veía. Al volver de una ficha, no: el foco va
                        // a un cartel que puede estar más abajo, y su fila tiene que seguir puesta.
                        val focoEnFilas = remember { booleanArrayOf(false) }
                        LaunchedEffect(estado.filas.first().catalogId, estado.tanda) {
                            if (!focoEnFilas[0] && !viewModel.vuelta.activa) estadoFilas.scrollToItem(0)
                        }
                        LazyColumn(
                            Modifier.onFocusChanged { focoEnFilas[0] = it.hasFocus },
                            state = estadoFilas,
                            contentPadding = PaddingValues(bottom = 40.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(estado.filas, key = { it.catalogId }) { fila ->
                                FilaNormal(normal) {
                                    FilaCarteles(
                                        fila.tituloDeAhora(), fila.items, viewModel::enfocar,
                                        onClick = { viewModel.vuelta.abrir(fila.catalogId, it.id); onAbrir(it) },
                                        onMantener = { filaDelMenu[0] = fila.catalogId; abrirMenu(ObjetivoAccion.de(it)) },
                                        vuelta = viewModel.vuelta, claveVuelta = fila.catalogId,
                                        onCercaDelFinal = { viewModel.cercaDelFinal(fila.catalogId) }, tanda = estado.tanda,
                                        onVecinos = { items, i -> viewModel.cerca(fila.catalogId, items, i) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
