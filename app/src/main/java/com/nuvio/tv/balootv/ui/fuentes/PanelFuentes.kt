package com.nuvio.tv.balootv.ui.fuentes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.errores.MensajeError
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.Aviso
import com.nuvio.tv.balootv.fuentes.FilaFuente
import com.nuvio.tv.balootv.fuentes.FilasFuente
import com.nuvio.tv.balootv.fuentes.GrupoFuentes
import com.nuvio.tv.balootv.fuentes.LineaFuente
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.TextoSinEleccion
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.FondoEsmerilado
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.cristal

/**
 * "Cambiar fuente": panel de cristal a la derecha con las fuentes del motor por grupos (regla común, secciones 2 y 4):
 * con castellano seguro, solo eso, arriba la recomendada, después bloques «4K», «1080p» y «Menos de 1080p» y al final
 * «Sin preparar»; sin él, el aviso «No se ha encontrado en castellano» y debajo «En duda» y «Versión original». Cada
 * fila en dos líneas con el tamaño a la derecha. Con castellano seguro y algo en duda, al final la fila plegada «Ver N
 * en duda», que con OK despliega debajo el bloque «En duda» y pasa a «Ocultar en duda»; cada vez que se abre el panel
 * vuelve plegada, y plegada no compone esas filas. Las cabeceras no cogen foco; el foco entra en la que suena o en la
 * recomendada. "Esta no está en castellano" solo desde el reproductor.
 */
@Composable
fun PanelFuentes(
    lineas: List<LineaFuente>,
    buscando: Boolean,
    onElegir: (LineaFuente) -> Unit,
    onNoEsCastellano: (() -> Unit)?,
    modifier: Modifier = Modifier,
    anime: Boolean = false,
    porQueNoEmpieza: String? = null,
    vacio: MensajeError? = null,
    notaCaidas: String? = null,
    /** La imagen que hay detrás (la ficha): el panel la muestra esmerilada. Null en el reproductor (es vídeo). */
    fondo: String? = null,
) {
    val grupos = remember(lineas, anime) { FilasFuente.agrupar(lineas, anime) }
    val sinSeguro = remember(lineas, anime) { FilasFuente.sinCastellanoSeguro(lineas, anime) }
    val plegado = remember(lineas, anime) { FilasFuente.plegado(lineas, anime) }
    // Plegada cada vez que se abre (el panel sale de la composición al cerrarse), salvo si lo que suena está en duda:
    // entonces se abre desplegada y el foco entra en ella, como con cualquier otra que suene.
    val suenaEnDuda = plegado?.filas?.any { it.suena } == true
    var desplegado by remember(suenaEnDuda) { mutableStateOf(suenaEnDuda) }
    val entrada = remember(grupos, plegado) { FilasFuente.foco(grupos + listOfNotNull(plegado)) }
    // Cada elemento de la lista (cabeceras incluidas) con su clave: así se sabe a qué posición bajar para el foco.
    val elementos = remember(grupos, plegado, desplegado) { elementos(grupos, plegado, desplegado) }
    val indiceEntrada = remember(elementos, entrada) {
        elementos.indexOfFirst { it is Elemento.Fila && it.fila === entrada }.coerceAtLeast(0)
    }
    val estado = rememberLazyListState()
    val foco = remember { FocusRequester() }
    val hayLineas = lineas.isNotEmpty()
    LaunchedEffect(hayLineas) {
        if (hayLineas) {
            // Con la que suena abajo, primero se baja hasta ella (si no está compuesta no puede coger el foco).
            runCatching { estado.scrollToItem((indiceEntrada - 1).coerceAtLeast(0)) }
            runCatching { foco.requestFocus() }
        }
    }
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
        val forma = RoundedCornerShape(18.dp)
        val caja = Modifier.align(Alignment.CenterEnd).padding(20.dp).width(450.dp).fillMaxHeight()
        if (fondo != null) FondoEsmerilado(fondo, forma, caja)
        Column(
            caja
                .then(if (fondo != null) Modifier else Modifier.cristal(forma))
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Text("Cambiar fuente", fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.Bold, color = Color.White)
            if (sinSeguro) {
                Text(TextoSinEleccion.NO_ENCONTRADO, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(
                when {
                    sinSeguro -> "Por si quieres probar · 1080p o más"
                    !anime -> "En castellano · 1080p o más"
                    PreferenciasAparato.actual.audioAnime == AudioDelAnime.CASTELLANO -> "Anime · 1080p o más · primero con audio en castellano"
                    else -> "Anime · 1080p o más · primero con subtítulos en castellano"
                },
                fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.6f),
            )
            porQueNoEmpieza?.let { Text(it, fontSize = EscalaTv.PIE_1, color = Color.White) }
            // Arriba, a un paso de la primera fila: con listas largas, abajo quedaba a decenas de pulsaciones.
            if (onNoEsCastellano != null) {
                BotonCristal("Esta no está en castellano", onNoEsCastellano, relleno = PaddingValues(horizontal = 14.dp, vertical = 7.dp))
            }
            when {
                hayLineas -> LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = estado,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(elementos, key = { it.clave }, contentType = { it::class }) { e ->
                        when (e) {
                            is Elemento.Cabecera -> Text(
                                e.texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.padding(start = 9.dp, top = if (e.primera) 0.dp else 10.dp, bottom = 2.dp),
                            )
                            is Elemento.Fila -> FilaFuentePanel(
                                e.fila,
                                recomendada = e.fila.linea.recomendada,
                                onClick = { onElegir(e.fila.linea) },
                                modifier = if (e.fila === entrada) Modifier.focusRequester(foco) else Modifier,
                            )
                            is Elemento.Plegado -> FilaPlegada(e.texto, onClick = { desplegado = !desplegado })
                        }
                    }
                }
                buscando -> Text("Buscando fuentes…", fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                else -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(vacio?.titulo ?: "No hay fuentes en castellano", fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White)
                    vacio?.let { Text(it.texto, fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.7f)) }
                }
            }
            notaCaidas?.takeIf { hayLineas }?.let { Text(it, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f)) }
        }
    }
}

private const val RECOMENDADA = "Recomendada"

/**
 * Los grupos en orden, cada uno con su cabecera, y al final la fila plegada si hay [plegado]; sus filas solo con
 * [desplegado] y sin cabecera propia (la fila plegada hace de cabecera).
 */
private fun elementos(grupos: List<GrupoFuentes>, plegado: GrupoFuentes?, desplegado: Boolean): List<Elemento> {
    val lista = grupos.flatMapIndexed { i, g ->
        listOf(Elemento.Cabecera(g.cabecera ?: RECOMENDADA, primera = i == 0)) + g.filas.map { Elemento.Fila(it, 0) }
    } + listOfNotNull(
        plegado?.let { Elemento.Plegado(if (desplegado) FilasFuente.OCULTAR_EN_DUDA else FilasFuente.verEnDuda(it.filas.size)) },
    )
    // Las de en duda, con su posición dentro del bloque: si llegan fuentes por encima mientras está desplegado, sus
    // claves no cambian y el foco no se pierde.
    return lista.mapIndexed { i, e -> if (e is Elemento.Fila) Elemento.Fila(e.fila, i) else e } +
        plegado?.filas?.takeIf { desplegado }?.mapIndexed { i, f -> Elemento.Fila(f, POSICION_EN_DUDA + i) }.orEmpty()
}

private const val POSICION_EN_DUDA = 1_000_000

/** Lo que va en la lista: una cabecera (no coge foco), una fila o la fila plegada de lo dudoso. */
private sealed interface Elemento {
    val clave: String

    /** La clave no cambia al desplegar: así el foco se queda en ella. */
    data class Plegado(val texto: String) : Elemento {
        override val clave get() = "plegado"
    }

    data class Cabecera(val texto: String, val primera: Boolean) : Elemento {
        override val clave get() = "cabecera|$texto"
    }

    /** [posicion] en la lista: dos filas sin dirección ni hash no deben repetir clave (la lista se caería). */
    class Fila(val fila: FilaFuente, posicion: Int) : Elemento {
        override val clave = "fila|${fila.linea.stream?.url}|${fila.linea.stream?.infoHash}|$posicion"
    }
}

/**
 * Una fuente: arriba lo que se ve y se oye, abajo el tipo de copia (y el servicio, si hay varios) con los avisos, y el
 * tamaño a la derecha. La que suena, en cristal claro (`ELEGIDO`); la recomendada, con un borde fino.
 */
@Composable
private fun FilaFuentePanel(f: FilaFuente, recomendada: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth()
            .then(if (recomendada && !f.suena) Modifier.border(BorderStroke(0.75.dp, Color.White.copy(alpha = 0.3f)), forma) else Modifier),
        shape = ClickableSurfaceDefaults.shape(forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (f.suena) Color.White.copy(alpha = 0.14f) else Color.Transparent,
            contentColor = Color.White.copy(alpha = 0.88f),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    f.linea1, fontSize = EscalaTv.PIE_1, fontWeight = if (f.suena || recomendada) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val gris = LocalContentColor.current.copy(alpha = 0.65f)
                if (f.linea2 != null || f.avisos.isNotEmpty()) {
                    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        f.linea2?.let { Text(it, fontSize = EscalaTv.PIE_2, color = gris, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        f.avisos.forEach { a ->
                            Text(
                                a.texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.Bold,
                                modifier = Modifier.border(BorderStroke(0.75.dp, LocalContentColor.current.copy(alpha = 0.6f)), RoundedCornerShape(7.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
            }
            f.tamano?.let {
                Text(it, fontSize = EscalaTv.PIE_1, color = LocalContentColor.current.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/**
 * «Ver N en duda» / «Ocultar en duda»: una sola línea, más discreta que una fila de fuente (sin tamaño ni segunda línea,
 * letra pequeña y gris como una cabecera), con el foco en blanco como las demás.
 */
@Composable
private fun FilaPlegada(texto: String, onClick: () -> Unit) {
    val forma = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White.copy(alpha = 0.55f),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Text(
            texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

/** "Aún no hay versión en castellano": versión original si la hay, o dejarlo para luego. */
@Composable
fun AvisoSinCastellano(aviso: Aviso, conVersionOriginal: Boolean, onVersionOriginal: () -> Unit, onAhoraNo: () -> Unit, modifier: Modifier = Modifier) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(500.dp).cristal(RoundedCornerShape(20.dp)).padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(aviso.cabecera, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
            Text(aviso.titulo, fontSize = EscalaTv.TITULO_3, fontWeight = FontWeight.Bold, color = Color.White)
            Text(aviso.texto, fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.78f))
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (conVersionOriginal) {
                    BotonCristal(aviso.botonVO, onVersionOriginal, Modifier.focusRequester(foco), detalle = aviso.detalleVO, principal = true)
                    BotonCristal("Ahora no", onAhoraNo)
                } else {
                    BotonCristal("Ahora no", onAhoraNo, Modifier.focusRequester(foco), principal = true)
                }
            }
        }
    }
}
