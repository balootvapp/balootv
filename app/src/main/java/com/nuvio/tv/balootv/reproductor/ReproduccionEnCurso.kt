package com.nuvio.tv.balootv.reproductor

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/**
 * Si hay un vídeo abierto en el reproductor de la tele, o se cerró hace menos de [MARGEN_MS]. Lo mira la subida única a
 * SIMKL para no escribir a la vez que el reproductor: SIMKL deja una escritura de scrobble por usuario a la vez, y la que
 * choca puede perder el «paró» o el «terminó» de lo que se está viendo. El margen cubre el «paró» que se manda al salir,
 * con sus reintentos.
 */
class ReproduccionEnCurso(private val reloj: () -> Long = System::currentTimeMillis) {
    private val abiertos = MutableStateFlow(0)
    @Volatile private var cerradoEn = Long.MIN_VALUE / 2

    fun abrir() = abiertos.update { it + 1 }

    fun cerrar() {
        cerradoEn = reloj()
        abiertos.update { (it - 1).coerceAtLeast(0) }
    }

    fun ocupada(): Boolean = abiertos.value > 0 || reloj() - cerradoEn < MARGEN_MS

    /** Vuelve cuando no hay nada abierto y ha pasado el margen desde el último cierre. */
    suspend fun esperarLibre(esperar: suspend (Long) -> Unit = { delay(it) }) {
        while (true) {
            abiertos.first { it == 0 }
            val falta = cerradoEn + MARGEN_MS - reloj()
            if (falta <= 0 && abiertos.value == 0) return
            if (falta > 0) esperar(falta)
        }
    }

    companion object {
        const val MARGEN_MS = 60_000L

        /** El de la app: lo abren y cierran las pantallas del reproductor. */
        val app = ReproduccionEnCurso()
    }
}
