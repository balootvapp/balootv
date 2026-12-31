package com.nuvio.tv.balootv.reproductor

/**
 * Una fuente que ya ha cargado bastante vídeo y no saca la primera imagen está rota aunque el reproductor no dé
 * error: un decodificador que acepta el flujo y no devuelve nada deja la pantalla en «Iniciando transmisión…» para
 * siempre, con la posición en el sitio de partida. Pasado [ESPERA_MS] con al menos [CARGADO_MIN_MS] por delante se
 * da por fallo de la fuente. Con poco cargado se sigue esperando: eso es red lenta, no una fuente rota.
 *
 * Una pausa antes de la primera imagen no cuenta: la primera imagen sale también en pausa. Con la imagen ya fuera,
 * lo que se quede quieto lo atiende [VigilanteAtascos].
 */
object ArranqueAtascado {
    const val ESPERA_MS = 25_000L
    const val CARGADO_MIN_MS = 10_000L
    const val SONDEO_MS = 1_000L
    /** Pasados los primeros minutos sin decidir, se deja de vigilar. */
    const val TOPE_MS = 180_000L

    /** [DEJAR]: ya arrancó o ya hay un error que lo atiende; no hay nada más que vigilar. */
    enum class Veredicto { ESPERAR, ATASCADO, DEJAR }

    /** [transcurridoMs]: desde que empezó a cargar esta fuente. [cargadoMs]: lo cargado por delante de la posición. */
    fun evaluar(
        transcurridoMs: Long,
        primeraImagen: Boolean,
        cargadoMs: Long,
        hayError: Boolean,
    ): Veredicto = when {
        hayError || primeraImagen -> Veredicto.DEJAR
        transcurridoMs < ESPERA_MS -> Veredicto.ESPERAR
        cargadoMs >= CARGADO_MIN_MS -> Veredicto.ATASCADO
        transcurridoMs >= TOPE_MS -> Veredicto.DEJAR
        else -> Veredicto.ESPERAR
    }
}
