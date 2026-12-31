package com.nuvio.tv.balootv.reproductor

/**
 * El siguiente episodio pasa solo (la regla común, en `..\docs\saltos-y-final.md` de la raíz de BalooTV): la pastilla de los
 * créditos lleva una línea que se llena en 10 s y, al llenarse, empieza el siguiente. Atrás la cancela y la pastilla se queda.
 *
 * Esta es la cuenta. Solo avanza mientras se ve el vídeo, o con el vídeo terminado, y se queda quieta si se está usando el
 * mando para otra cosa. Mide el tiempo de verdad y no la posición, así que avanzar con la derecha no la llena de golpe.
 */
class CuentaSiguiente(private val duraMs: Long = SaltosYFinal.CUENTA_S * 1_000L) {

    private var pasadoMs = 0L
    private var antesMs: Long? = null
    private var antesPosMs = 0L

    val llena: Boolean get() = pasadoMs >= duraMs

    /** Los segundos que quedan, redondeados hacia arriba: 10 al empezar y 0 solo cuando está llena. */
    val restanteS: Int get() = ((duraMs - pasadoMs + 999L) / 1_000L).toInt()

    /**
     * Un paso de la cuenta en el instante [ahoraMs], con el vídeo en [posMs]. [viendose]: el vídeo corre (ni en pausa ni
     * cargando). [terminado]: ya no queda vídeo. [quieta]: hay un panel o los controles delante. Un salto del vídeo, hacia
     * cualquier lado, vuelve a dar la cuenta entera; llena ya no se vacía.
     */
    fun paso(ahoraMs: Long, posMs: Long, viendose: Boolean, terminado: Boolean, quieta: Boolean) {
        val antes = antesMs
        antesMs = ahoraMs
        val movido = posMs - antesPosMs
        antesPosMs = posMs
        if (antes == null || llena) return
        val tiempo = (ahoraMs - antes).coerceIn(0L, PASO_MAXIMO_MS)
        if (movido < -SALTO_MS || movido > SALTO_MS + tiempo * VELOCIDAD_MAXIMA) {
            pasadoMs = 0L
            return
        }
        if (!quieta && (viendose || terminado)) pasadoMs = (pasadoMs + tiempo).coerceAtMost(duraMs)
    }

    private companion object {
        /** Si el sistema se queda parado, no cuenta más que esto de una vez. */
        const val PASO_MAXIMO_MS = 1_000L

        /** Lo que se mueve la posición sin que nadie salte (ajustes del reloj del vídeo). */
        const val SALTO_MS = 1_500L
        const val VELOCIDAD_MAXIMA = 4
    }
}

object SiguienteSolo {

    enum class AlTerminar {
        /** No hay siguiente episodio: se sale como siempre. */
        SALIR,

        /** Sale la pastilla con su cuenta y pasa solo. */
        PASAR,

        /** «¿Sigues viendo?». */
        PREGUNTAR,

        /** La pastilla se queda esperando un OK. */
        ESPERAR,
    }

    /** Qué hacer cuando el vídeo termina sin un cambio de episodio en marcha. */
    fun alTerminar(haySiguiente: Boolean, encendido: Boolean, cancelado: Boolean, preguntar: Boolean): AlTerminar = when {
        !haySiguiente -> AlTerminar.SALIR
        !encendido || cancelado -> AlTerminar.ESPERAR
        preguntar -> AlTerminar.PREGUNTAR
        else -> AlTerminar.PASAR
    }
}
