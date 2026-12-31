package com.nuvio.tv.balootv.ui.ficha

import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.LineaPiezas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.ui.componentes.Text
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.ficha.TextosFicha
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.componentes.imagenSinVer
import com.nuvio.tv.balootv.ui.componentes.pedirTrasDibujar
import com.nuvio.tv.balootv.ui.componentes.pulsarYMantener
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.nuvio.tv.balootv.ui.acciones.PanelMenu
import com.nuvio.tv.balootv.ui.acciones.VentanaMenu
import com.nuvio.tv.balootv.ui.componentes.SinEscalaDeLetra
import com.nuvio.tv.balootv.ui.componentes.ELEGIDO
import java.time.LocalDate
import kotlinx.coroutines.launch

private val PILDORA = RoundedCornerShape(15.dp)
private val TARJETA = RoundedCornerShape(9.dp)

/** Pestañas de temporada en píldora, con el año de cada una en [anios]; los especiales (temporada 0) al final. Mantener OK, en [PestanasConMenu]. */
@Composable
fun PestanasTemporada(temporadas: List<Int>, elegida: Int, anios: Map<Int, String>, onMantener: (Int) -> Unit = {}, onElegir: (Int) -> Unit) {
    val orden = temporadas.filter { it > 0 } + temporadas.filter { it <= 0 }
    val puesto = orden.indexOf(elegida)
    val foco = remember { FocusRequester() }
    val fila = rememberLazyListState()
    val alcance = rememberCoroutineScope()
    fun entera() = fila.layoutInfo.run { visibleItemsInfo.any { it.index == puesto && it.offset >= viewportStartOffset && it.offset + it.size <= viewportEndOffset } }
    // La que toca ver puede ser la doce y llegar después que la fila.
    LaunchedEffect(puesto) { if (puesto >= 0 && !entera()) fila.scrollToItem(puesto) }
    LazyRow(
        // Se entra siempre por la elegida, que es la de los episodios de debajo: por cercanía el foco caía en otra.
        Modifier.focusProperties {
            onEnter = {
                if (fila.layoutInfo.visibleItemsInfo.any { it.index == puesto }) {
                    runCatching { foco.requestFocus() }
                } else if (puesto >= 0) {
                    cancelFocusChange()
                    alcance.launch { fila.scrollToItem(puesto); foco.pedirTrasDibujar() }
                }
            }
        },
        state = fila, contentPadding = PaddingValues(horizontal = 50.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        items(orden, key = { it }) { t ->
            val activa = t == elegida
            val fuente = remember { MutableInteractionSource() }
            Surface(
                onClick = { onElegir(t) },
                interactionSource = fuente,
                modifier = (if (activa) Modifier.focusRequester(foco) else Modifier).pulsarYMantener(fuente, onClick = { onElegir(t) }, onLongClick = { onMantener(t) }),
                shape = ClickableSurfaceDefaults.shape(PILDORA),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (activa) ELEGIDO else Color.White.copy(alpha = 0.08f),
                    contentColor = Color.White,
                    focusedContainerColor = Color.White, focusedContentColor = Color.Black,
                ),
                border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(0.5.dp, Color.White.copy(alpha = 0.16f)), shape = PILDORA)),
                scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f),
            ) {
                Row(Modifier.padding(horizontal = 13.dp, vertical = 6.dp)) {
                    Text(if (t > 0) Frases.ficha.temporada(t) else Frases.ficha.especiales, fontSize = EscalaTv.PIE_2, fontWeight = if (activa) FontWeight.Bold else FontWeight.SemiBold)
                    anios[t]?.let { Text(" · $it", fontSize = EscalaTv.PIE_2, color = LocalContentColor.current.copy(alpha = 0.55f)) }
                }
            }
        }
    }
}

/** Episodios en tarjetas apaisadas con su progreso; OK reproduce y mantener pulsado abre su menú ([MenuEpisodio]). */
@Composable
fun FilaEpisodios(
    episodios: List<Video>,
    vistos: Set<Pair<Int, Int>>,
    progreso: Map<Pair<Int, Int>, WatchProgress>,
    /** Episodio que recibe el foco: al volver del reproductor o al abrir la ficha en él. */
    idAlVolver: String? = null,
    onVuelto: () -> Unit = {},
    /** Si la cuenta ya ha dicho lo visto: antes, lo que no consta puede estarlo, y marcarlo lo contaría dos veces. */
    sabido: Boolean = true,
    onReproducir: (Video) -> Unit,
    /** Lo elegido en el menú: el episodio, y si queda como visto o como no visto. */
    onMarcarVisto: (Video, Boolean) -> Unit,
) {
    val hoy = remember { LocalDate.now() }
    val contexto = LocalContext.current
    var menu by remember { mutableStateOf<MenuEpisodio?>(null) }
    // Si el episodio que espera el foco cae fuera de la pantalla no está dibujado y no podría cogerlo.
    val lista = rememberLazyListState()
    LaunchedEffect(idAlVolver, episodios) {
        val i = episodios.indexOfFirst { it.id == idAlVolver }
        if (i >= 0 && lista.layoutInfo.visibleItemsInfo.none { it.index == i }) lista.scrollToItem(i)
    }
    LazyRow(Modifier.focusRestorer(), state = lista, contentPadding = PaddingValues(horizontal = 50.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        items(episodios, key = { it.id }) { v ->
            val clave = (v.season ?: 0) to (v.episode ?: 0)
            val visto = clave in vistos
            val p = progreso[clave]
            val fraccion = when {
                visto -> 1f
                p != null && p.duration > 0 -> (p.position.toFloat() / p.duration).coerceIn(0f, 1f)
                else -> 0f
            }
            TarjetaEpisodio(v, TextosFicha.etiquetaEpisodio(v, visto, p), TextosFicha.fechaEpisodio(v.released, hoy), fraccion,
                sinVer = fraccion == 0f, { onReproducir(v) }, {
                    val suyo = MenuEpisodio.de(v, vistos, progreso)
                    if (suyo != null && !suyo.visto && !sabido) Toast.makeText(contexto, Frases.ficha.mirandoLoVisto, Toast.LENGTH_SHORT).show() else menu = suyo
                }, Modifier.devolverFoco(v.id == idAlVolver, onVuelto))
        }
    }
    menu?.let { abierto ->
        VentanaMenu(onCerrar = { menu = null }) {
            // Igual que en los carteles: el menú no crece con «Tamaño del texto».
            SinEscalaDeLetra {
                PanelMenu(abierto.titulo, listOf(abierto.opcion)) {
                    menu = null
                    onMarcarVisto(abierto.video, !abierto.visto)
                }
            }
        }
    }
}

@Composable
private fun TarjetaEpisodio(
    v: Video, etiqueta: List<Pieza>, fecha: List<Pieza>?, fraccion: Float,
    /** Ni visto ni empezado: su imagen va difuminada. */
    sinVer: Boolean,
    onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier,
) {
    val fuente = remember { MutableInteractionSource() }
    Column(Modifier.width(190.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = onClick,
            interactionSource = fuente,
            shape = ClickableSurfaceDefaults.shape(TARJETA),
            colors = ClickableSurfaceDefaults.colors(containerColor = Color(0xFF1C1C1E), focusedContainerColor = Color(0xFF1C1C1E)),
            border = ClickableSurfaceDefaults.border(focusedBorder = Border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)), shape = TARJETA)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.08f),
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).then(modifier).pulsarYMantener(fuente, onClick, onLongClick),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (v.thumbnail != null) {
                    AsyncImage(model = imagenSinVer(v.thumbnail, sinVer), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                if (fraccion > 0f) {
                    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(8.dp).height(3.dp).background(Color.White.copy(alpha = 0.3f), RoundedCornerShape(2.dp))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(fraccion).background(Color.White, RoundedCornerShape(2.dp)))
                    }
                }
            }
        }
        LineaPiezas(etiqueta, Modifier.padding(top = 4.dp), peso = FontWeight.Bold, color = Color.White.copy(alpha = 0.55f))
        Text(v.title, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        fecha?.let { LineaPiezas(it, peso = FontWeight.Medium, color = Color.White.copy(alpha = 0.45f)) }
    }
}
