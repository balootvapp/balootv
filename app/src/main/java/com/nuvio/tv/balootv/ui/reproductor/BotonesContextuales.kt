package com.nuvio.tv.balootv.ui.reproductor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.reproductor.AccionesContextuales
import com.nuvio.tv.balootv.reproductor.Poscreditos
import com.nuvio.tv.balootv.reproductor.Salto
import com.nuvio.tv.balootv.reproductor.SaltosYFinal
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.Icono
import com.nuvio.tv.balootv.ui.componentes.tamanoIcono
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.CristalBorde
import com.nuvio.tv.balootv.ui.componentes.imagenSinVer
import com.nuvio.tv.balootv.ui.componentes.CristalFondo
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.LineaPiezas
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.pedirTrasDibujar
import com.nuvio.tv.ui.screens.player.NextEpisodeInfo
import com.nuvio.tv.ui.screens.player.PostPlayMode
import kotlinx.coroutines.delay

private val FORMA_TARJETA = RoundedCornerShape(16.dp)
private val FORMA_BOTON = RoundedCornerShape(17.dp)
private const val PASO_MS = 100L
private val ALTO_LINEA = 3.dp

/**
 * «Saltar intro», «Saltar resumen» o «Saltar créditos», como las acciones contextuales de tvOS: aparece sola
 * con el foco, abajo a la derecha (sin pisar el título), y se va a los 10 s; con los controles a la vista vuelve
 * encima de ellos mientras dure el tramo. OK salta (también lo garantiza el reproductor aunque el foco no haya
 * llegado).
 */
@Composable
fun BotonSaltar(
    salto: Salto?,
    descartado: Boolean,
    controlesVisibles: Boolean,
    reproduciendo: Boolean,
    puedeEnfocar: Boolean,
    foco: FocusRequester,
    focoAbajo: FocusRequester?,
    onSaltar: () -> Unit,
    onVisible: (Boolean) -> Unit,
    onEnfocado: () -> Unit,
    modifier: Modifier = Modifier,
) = ConLetraElegida {
    var ultimo by remember { mutableStateOf(salto) }
    if (salto != null) ultimo = salto
    var ocultoSolo by remember { mutableStateOf(false) }
    var transcurrido by remember { mutableFloatStateOf(0f) }

    // Tramo nuevo, o se ha salido de él (al rebobinar antes de la intro vuelve a aparecer solo).
    LaunchedEffect(salto?.desdeMs, salto?.tipo, salto == null) {
        ocultoSolo = false
        transcurrido = 0f
    }
    // Cuenta los 10 s solo mientras se ve el vídeo con los controles ocultos; cargando o en pausa se queda quieta.
    LaunchedEffect(salto != null, descartado, ocultoSolo, controlesVisibles, reproduciendo) {
        if (salto != null && !descartado && !ocultoSolo && !controlesVisibles && reproduciendo) {
            // Reloj real, no una animación: la tele tiene las animaciones del sistema a 0,5x.
            while (transcurrido < 1f) {
                delay(PASO_MS)
                transcurrido = (transcurrido + PASO_MS.toFloat() / SaltosYFinal.BOTON_VISIBLE_MS).coerceAtMost(1f)
            }
            ocultoSolo = true
        }
    }
    val visible = SaltosYFinal.botonVisible(
        hayTramo = salto != null, descartado = descartado, ocultoSolo = ocultoSolo, controlesVisibles = controlesVisibles,
    )
    LaunchedEffect(visible) { onVisible(visible) }
    LaunchedEffect(visible, controlesVisibles, puedeEnfocar) {
        if (visible && !controlesVisibles && puedeEnfocar) foco.pedirTrasDibujar()
    }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(220)) + slideInHorizontally(tween(260)) { it / 4 },
        exit = fadeOut(tween(160)) + slideOutHorizontally(tween(200)) { it / 4 },
        modifier = modifier,
    ) {
        var enfocado by remember { mutableStateOf(false) }
        Surface(
            onClick = onSaltar,
            modifier = Modifier
                .focusRequester(foco)
                .focusProperties {
                    canFocus = puedeEnfocar
                    focoAbajo?.let { down = it }
                }
                .onFocusChanged {
                    enfocado = it.isFocused
                    if (it.isFocused) onEnfocado()
                },
            shape = ClickableSurfaceDefaults.shape(FORMA_BOTON),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = CristalFondo, contentColor = Color.White,
                focusedContainerColor = Color.White, focusedContentColor = Color.Black,
            ),
            border = ClickableSurfaceDefaults.border(border = Border(BorderStroke(0.5.dp, CristalBorde), shape = FORMA_BOTON)),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        ) {
            Box {
                Row(
                    Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icono(Simbolo.SIGUIENTE, tamanoIcono(EscalaTv.CUERPO))
                    Text(ultimo?.tipo?.texto ?: "", fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.SemiBold)
                }
                // Lo que queda antes de irse, en una línea fina al pie del botón.
                if (!controlesVisibles) {
                    Box(Modifier.matchParentSize(), contentAlignment = Alignment.BottomStart) {
                        Box(
                            Modifier
                                .fillMaxWidth(1f - transcurrido)
                                .height(2.dp)
                                .background(if (enfocado) Color.Black.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.45f))
                        )
                    }
                }
            }
        }
    }
}

/**
 * La pastilla de los créditos: el siguiente episodio en castellano con su imagen, «T1 · E2 · título» y una línea que se
 * llena en [AccionesContextuales.CUENTA_ATRAS_S] s y entonces pasa solo. OK lo pone ya; Atrás quita la línea y la pastilla
 * se queda esperando un OK, como con el ajuste apagado. En «¿Sigues viendo?» ofrece seguir o salir.
 */
@Composable
fun TarjetaSiguienteEpisodio(
    modo: PostPlayMode?,
    controlesVisibles: Boolean,
    foco: FocusRequester,
    focoAbajo: FocusRequester?,
    onReproducir: () -> Unit,
    onSeguirViendo: () -> Unit,
    onSalir: () -> Unit,
    modifier: Modifier = Modifier,
    /** La serie se rodó en español: buscando latino vale cualquiera, y así se dice. */
    rodadaEnEspanol: Boolean = false,
) = ConLetraElegida {
    var ultimo by remember { mutableStateOf(modo) }
    if (modo != null) ultimo = modo
    AnimatedVisibility(
        visible = modo != null,
        enter = fadeIn(tween(220)) + slideInHorizontally(tween(280)) { it / 3 },
        exit = fadeOut(tween(160)) + slideOutHorizontally(tween(220)) { it / 3 },
        modifier = modifier,
    ) {
        when (val m = ultimo) {
            is PostPlayMode.AutoPlay -> CuerpoSiguiente(m, controlesVisibles, foco, focoAbajo, rodadaEnEspanol, onReproducir)
            is PostPlayMode.StillWatching -> CuerpoSigues(m, foco, onSeguirViendo, onSalir)
            null -> Unit
        }
    }
}

@Composable
private fun CuerpoSiguiente(
    modo: PostPlayMode.AutoPlay,
    controlesVisibles: Boolean,
    foco: FocusRequester,
    focoAbajo: FocusRequester?,
    rodadaEnEspanol: Boolean,
    onReproducir: () -> Unit,
) {
    val ep = modo.nextEpisode
    val estrenado = ep.sePuedeVer
    // También al irse los controles: la pastilla puede quedarse todos los créditos y el foco vuelve a ella.
    LaunchedEffect(controlesVisibles) { if (!controlesVisibles) foco.pedirTrasDibujar() }
    var enfocado by remember { mutableStateOf(false) }
    Surface(
        onClick = { if (estrenado) onReproducir() },
        modifier = Modifier
            .width(430.dp)
            .focusRequester(foco)
            .focusProperties { focoAbajo?.let { down = it } }
            .onFocusChanged { enfocado = it.isFocused },
        shape = ClickableSurfaceDefaults.shape(FORMA_TARJETA),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = CristalFondo, contentColor = Color.White,
            focusedContainerColor = CristalFondo, focusedContentColor = Color.White,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(0.5.dp, CristalBorde), shape = FORMA_TARJETA),
            focusedBorder = Border(BorderStroke(2.dp, Color.White.copy(alpha = 0.95f)), shape = FORMA_TARJETA),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Column {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Miniatura(ep)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    // «Siguiente episodio» es su icono, con la temporada y el episodio.
                    LineaPiezas(
                        listOfNotNull(
                            Pieza.Icono(Simbolo.SIGUIENTE, Frases.reproductor.siguienteEpisodio),
                            if (ep.isOtherType) null else Pieza.Texto(AccionesContextuales.episodio(ep.season, ep.episode, null)),
                        ),
                        peso = FontWeight.Bold, color = Color.White.copy(alpha = 0.6f),
                    )
                    Text(
                        if (ep.isOtherType) ep.title else ep.title.trim().ifEmpty { AccionesContextuales.episodio(ep.season, ep.episode, null) },
                        fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    val estado = if (estrenado) AccionesContextuales.estado(modo.searching, modo.countdownSec, rodadaEnEspanol) else Frases.reproductor.aunNoEstrenado
                    Text(estado ?: if (enfocado) Frases.reproductor.okParaVerloAhora else Frases.reproductor.okParaVerlo, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.7f))
                }
            }
            // Sin cuenta queda su hueco, para que la pastilla no cambie de alto al cancelar.
            if (modo.countdownSec != null) LineaDeAvance(modo.countdownSec) else Box(Modifier.height(ALTO_LINEA))
        }
    }
}

/**
 * La línea que se llena mientras queda cuenta, sin saltos entre un segundo y el siguiente. Con el reloj de fotogramas, no
 * con una animación (la tele tiene las animaciones del sistema a 0,5x), y solo se estira al pintar: ni recompone ni mide.
 */
@Composable
private fun LineaDeAvance(restante: Int) {
    val objetivo = AccionesContextuales.avance(restante)
    val lleno = remember { mutableFloatStateOf(AccionesContextuales.avance(restante + 1)) }
    LaunchedEffect(objetivo) {
        // La cuenta ha vuelto a empezar: la línea también.
        if (objetivo < lleno.floatValue) lleno.floatValue = AccionesContextuales.avance(restante + 1)
        val desde = lleno.floatValue
        val inicio = withFrameNanos { it }
        do {
            val t = ((withFrameNanos { it } - inicio) / 1_000_000_000f).coerceAtMost(1f)
            lleno.floatValue = desde + (objetivo - desde) * t
        } while (t < 1f)
    }
    Box(Modifier.fillMaxWidth().height(ALTO_LINEA).background(Color.White.copy(alpha = 0.12f))) {
        Box(
            Modifier.fillMaxWidth().fillMaxHeight()
                .graphicsLayer { scaleX = lleno.floatValue; transformOrigin = TransformOrigin(0f, 0.5f) }
                .background(Color.White)
        )
    }
}

@Composable
private fun Miniatura(ep: NextEpisodeInfo) {
    Box(Modifier.size(128.dp, 72.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.08f))) {
        if (!ep.thumbnail.isNullOrBlank()) {
            // El siguiente episodio aún no se ha visto: su imagen va difuminada para que no destripe nada.
            AsyncImage(model = imagenSinVer(ep.thumbnail, sinVer = true), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().fillMaxHeight())
        }
    }
}

@Composable
private fun CuerpoSigues(
    modo: PostPlayMode.StillWatching,
    foco: FocusRequester,
    onSeguirViendo: () -> Unit,
    onSalir: () -> Unit,
) {
    LaunchedEffect(Unit) { foco.pedirTrasDibujar() }
    Column(
        Modifier.width(430.dp).clip(FORMA_TARJETA).background(CristalFondo).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(Frases.reproductor.siguesViendo, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.Bold, color = Color.White)
        Text(
            listOfNotNull(
                AccionesContextuales.episodio(modo.nextEpisode.season, modo.nextEpisode.episode, modo.nextEpisode.title),
                modo.countdownSec?.let(Frases.reproductor::seDetieneEn),
            ).joinToString(" · "),
            fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.7f), maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonCristal(Frases.reproductor.seguirViendo, onSeguirViendo, Modifier.focusRequester(foco), principal = true)
            BotonCristal(Frases.reproductor.salir, onSalir)
        }
    }
}

/**
 * Aviso de la escena poscréditos (C6): «Tiene escena poscréditos. Pulsa Atrás otra vez para salir». Arriba al centro,
 * como el de la fuente, durante [Poscreditos.AVISO_S] s de reloj real.
 */
@Composable
fun AvisoPoscreditos(texto: String?, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var ultimo by remember { mutableStateOf(texto) }
    LaunchedEffect(texto) {
        visible = false
        if (texto == null) return@LaunchedEffect
        ultimo = texto
        visible = true
        delay(Poscreditos.AVISO_S * 1_000L)
        visible = false
    }
    AnimatedVisibility(visible = visible, enter = fadeIn(tween(220)), exit = fadeOut(tween(200)), modifier = modifier) {
        ultimo?.let { AvisoFuente(it, icono = Simbolo.ESCENA) }
    }
}
