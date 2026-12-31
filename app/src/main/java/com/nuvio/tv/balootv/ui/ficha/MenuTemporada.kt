package com.nuvio.tv.balootv.ui.ficha

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.acciones.PanelMenu
import com.nuvio.tv.balootv.ui.acciones.VentanaMenu
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.SinEscalaDeLetra
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.core.util.parseEpisodeReleaseLocalDate
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import java.time.LocalDate

/** Lo visto de una temporada entera. */
object TemporadaVista {
    /** Lo visto según el historial y lo terminado según lo reproducido. */
    fun vistos(vistos: Set<Pair<Int, Int>>, progreso: Map<Pair<Int, Int>, WatchProgress>): Set<Pair<Int, Int>> =
        vistos + progreso.filterValues { it.isCompleted() }.keys

    /** Los episodios de [temporada] que ya se han emitido, uno por número. Sin fecha, solo si su fuente dice que está disponible. */
    fun emitidos(episodios: List<Video>, temporada: Int, hoy: LocalDate): List<Video> = episodios.filter { v ->
        val fecha = parseEpisodeReleaseLocalDate(v.released)
        v.season == temporada && v.episode != null && v.available != false && if (fecha == null) v.available == true else !fecha.isAfter(hoy)
    }.distinctBy { it.episode }

    /** Si se ha visto todo lo emitido de [temporada]; null si aún no se ha emitido nada. */
    fun de(episodios: List<Video>, temporada: Int, vistos: Set<Pair<Int, Int>>, hoy: LocalDate): Boolean? =
        emitidos(episodios, temporada, hoy).ifEmpty { return null }.all { (temporada to it.episode!!) in vistos }

    /** Lo que hay que marcar: solo lo emitido que falta, que lo ya visto se contaría dos veces. */
    fun porMarcar(episodios: List<Video>, temporada: Int, vistos: Set<Pair<Int, Int>>, hoy: LocalDate): List<Video> =
        emitidos(episodios, temporada, hoy).filter { (temporada to it.episode!!) !in vistos }

    /** Lo que hay que quitar: todo lo visto de la temporada, con su id si la ficha lo tiene. */
    fun porQuitar(episodios: List<Video>, temporada: Int, vistos: Set<Pair<Int, Int>>): List<Triple<Int, Int, String?>> =
        vistos.filter { it.first == temporada }.sortedBy { it.second }
            .map { (t, e) -> Triple(t, e, episodios.firstOrNull { it.season == t && it.episode == e }?.id) }
}

/** Sobre qué temporada se ha dejado pulsado y si estaba vista: se hace lo que decía la opción aunque el servicio conteste entretanto. */
private data class TemporadaElegida(val temporada: Int, val vista: Boolean, val preguntando: Boolean = false)

/**
 * Las pestañas de temporada con su menú de mantener OK: marcarla entera como vista o como no vista. Son muchos episodios de golpe, así que
 * antes se pregunta. Los mismos pasos que en Samsung y LG.
 */
@Composable
fun PestanasConMenu(
    temporadas: List<Int>,
    elegida: Int,
    anios: Map<Int, String>,
    /** Si se ha visto entera ([TemporadaVista.de]). */
    vista: (Int) -> Boolean?,
    /** Si el servicio ya ha dicho lo visto: antes, lo que no consta puede estarlo. */
    sabido: Boolean,
    conCuenta: () -> Boolean,
    onElegir: (Int) -> Unit,
    /** La temporada, y si queda como vista o como no vista. */
    onMarcar: (Int, Boolean) -> Unit,
) {
    val contexto = LocalContext.current
    var abierta by remember { mutableStateOf<TemporadaElegida?>(null) }
    PestanasTemporada(temporadas, elegida, anios, onMantener = { t ->
        val estaVista = vista(t)
        when {
            estaVista == null -> Toast.makeText(contexto, Frases.ficha.sinEmitir, Toast.LENGTH_SHORT).show()
            !sabido -> Toast.makeText(contexto, Frases.ficha.mirandoLoVisto, Toast.LENGTH_SHORT).show()
            else -> abierta = TemporadaElegida(t, estaVista)
        }
    }, onElegir = onElegir)
    abierta?.let { a ->
        val nombre = if (a.temporada > 0) Frases.ficha.temporada(a.temporada) else Frases.ficha.especiales
        VentanaMenu(onCerrar = { abierta = null }) {
            SinEscalaDeLetra {
                if (!a.preguntando) {
                    PanelMenu(nombre, listOf(if (a.vista) Frases.acciones.marcarComoNoVista else Frases.acciones.marcarComoVista)) { abierta = a.copy(preguntando = true) }
                } else {
                    PanelPregunta(
                        titulo = if (a.vista) Frases.acciones.quitarTemporadaDeLoVisto(a.temporada) else Frases.acciones.marcarTemporadaVista(a.temporada),
                        texto = if (a.vista) Frases.acciones.seBorraLoVistoDeLaTemporada(conCuenta()) else Frases.acciones.seMarcanSusEpisodios(conCuenta()),
                        si = if (a.vista) Frases.acciones.quitar else Frases.acciones.marcar,
                        // Se borra lo apuntado: el foco empieza en Cancelar.
                        enCancelar = a.vista,
                        onSi = { abierta = null; onMarcar(a.temporada, !a.vista) },
                        onCancelar = { abierta = null },
                    )
                }
            }
        }
    }
}

@Composable
internal fun PanelPregunta(titulo: String, texto: String, si: String, enCancelar: Boolean, onSi: () -> Unit, onCancelar: () -> Unit) {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Column(
        Modifier.width(420.dp).background(Color(0xFF1C1C1E), RoundedCornerShape(22.dp)).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(titulo, fontSize = EscalaTv.LLAMADA, fontWeight = FontWeight.Bold, color = Color.White)
        Text(texto, fontSize = EscalaTv.CUERPO, color = Color.White.copy(alpha = 0.75f))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BotonCristal(si, onSi, if (enCancelar) Modifier else Modifier.focusRequester(foco), principal = true)
            BotonCristal(Frases.acciones.cancelar, onCancelar, if (enCancelar) Modifier.focusRequester(foco) else Modifier)
        }
    }
}
