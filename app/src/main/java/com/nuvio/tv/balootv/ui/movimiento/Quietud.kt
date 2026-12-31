package com.nuvio.tv.balootv.ui.movimiento

import android.os.SystemClock
import kotlinx.coroutines.delay

/** Para el trabajo por detrás que puede esperar: que no compita con el foco mientras se mueve. */
object Quietud {
    /** Sin tocar el mando este rato, se puede trabajar. */
    const val QUIETO_MS = 1_000L

    @Volatile private var ultimaTecla = 0L

    /** Lo avisa [ConRitmo] en cada pulsación. [ahoraMs]: el reloj de los eventos (`uptimeMillis`). */
    fun tecla(ahoraMs: Long) { ultimaTecla = ahoraMs }

    /** Vuelve cuando el mando lleva quieto [QUIETO_MS]. */
    suspend fun esperar() {
        while (true) {
            val falta = ultimaTecla + QUIETO_MS - SystemClock.uptimeMillis()
            if (falta <= 0) return
            delay(falta)
        }
    }
}
