package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.textos.Frases
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * El retraso de los subtítulos que se ajusta en el panel «Audio y subtítulos» con «Sincronizar»: a la derecha, salen más
 * tarde; a la izquierda, antes. Vale solo para esos subtítulos en ese vídeo ([RetrasosDeVideo], en TrackPreferenceDataStore): el
 * siguiente episodio, u otros subtítulos, empiezan en 0.
 */
object RetrasoSubtitulos {

    /** Un cuarto de segundo por pulsación: con décimas había que pulsar diez veces para mover un segundo. */
    const val PASO_MS = 250

    /** Un minuto a cada lado, como en las demás apps: más ya no es un desfase de subtítulos, es otro montaje de la película. */
    const val MAX_MS = 60_000

    /** El retraso tras pulsar una vez hacia [direccion] (+1 derecha, −1 izquierda) desde [actualMs]. */
    fun paso(actualMs: Int, direccion: Int): Int {
        val redondeado = (actualMs / PASO_MS.toFloat()).roundToInt() * PASO_MS
        return (redondeado + direccion.coerceIn(-1, 1) * PASO_MS).coerceIn(-MAX_MS, MAX_MS)
    }

    /**
     * El retraso que toca con otra [correccion] para que las líneas de alrededor de [posicionMs] sigan donde se dejaron a mano: lo que ya
     * hace la corrección no se hace dos veces. Sin nada puesto a mano, manda ella. Como `retrasoTrasCorregir` de `balootv-web`.
     */
    fun trasCorregir(puesto: RetrasoPuesto?, correccion: CorreccionSubtitulos?, posicionMs: () -> Long): Int {
        if (puesto == null || puesto.ms == 0) return 0
        val antes = puesto.correccion ?: SIN_CORREGIR
        val ahora = correccion ?: SIN_CORREGIR
        if (antes == ahora) return puesto.ms
        val posicion = posicionMs()
        val enElFichero = (posicion - antes.desplazamientoMs) / antes.ritmo
        val cambia = enElFichero * ahora.ritmo + ahora.desplazamientoMs - posicion
        return ((puesto.ms - cambia) / PASO_MS).roundToInt().times(PASO_MS).coerceIn(-MAX_MS, MAX_MS)
    }

    private val SIN_CORREGIR = CorreccionSubtitulos(1.0, 0L)

    /** «0,00 s», «+0,25 s», «−1,50 s». */
    fun texto(ms: Int): String {
        val centesimas = (ms / 10f).roundToInt()
        val signo = when {
            centesimas > 0 -> "+"
            centesimas < 0 -> "−"
            else -> ""
        }
        val absoluto = abs(centesimas)
        return Frases.reproductor.segundosDeRetraso(signo, absoluto / 100, (absoluto % 100).toString().padStart(2, '0'))
    }

    /** El nombre de la fila: dice hacia dónde van los subtítulos, para que el signo no haya que adivinarlo. */
    fun etiqueta(ms: Int): String = when {
        (ms / 10f).roundToInt() > 0 -> Frases.reproductor.retrasados
        (ms / 10f).roundToInt() < 0 -> Frases.reproductor.adelantados
        else -> Frases.reproductor.sincronizar
    }
}
