package com.nuvio.tv.balootv.reproductor

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * El retraso de los subtítulos que se ajusta en el panel «Audio y subtítulos» con «Sincronizar»: a la derecha, salen más
 * tarde; a la izquierda, antes. Vale solo para ese vídeo: se guarda por vídeo con lo que ya había
 * (TrackPreferenceDataStore) y el siguiente episodio empieza en 0.
 */
object RetrasoSubtitulos {

    /** Un cuarto de segundo por pulsación: con décimas había que pulsar diez veces para mover un segundo. */
    const val PASO_MS = 250

    /** Más que esto ya no es un desfase de subtítulos, es otro montaje de la película. */
    const val MAX_MS = 10_000

    /** El retraso tras pulsar una vez hacia [direccion] (+1 derecha, −1 izquierda) desde [actualMs]. */
    fun paso(actualMs: Int, direccion: Int): Int {
        val redondeado = (actualMs / PASO_MS.toFloat()).roundToInt() * PASO_MS
        return (redondeado + direccion.coerceIn(-1, 1) * PASO_MS).coerceIn(-MAX_MS, MAX_MS)
    }

    /** «0,00 s», «+0,25 s», «−1,50 s». */
    fun texto(ms: Int): String {
        val centesimas = (ms / 10f).roundToInt()
        val signo = when {
            centesimas > 0 -> "+"
            centesimas < 0 -> "−"
            else -> ""
        }
        val absoluto = abs(centesimas)
        return "$signo${absoluto / 100},${(absoluto % 100).toString().padStart(2, '0')} s"
    }

    /** El nombre de la fila: dice hacia dónde van los subtítulos, para que el signo no haya que adivinarlo. */
    fun etiqueta(ms: Int): String = when {
        (ms / 10f).roundToInt() > 0 -> "Retrasados"
        (ms / 10f).roundToInt() < 0 -> "Adelantados"
        else -> "Sincronizar"
    }
}
