package com.nuvio.tv.balootv.fuentes

/**
 * Cuánto vale una búsqueda de fuentes ya hecha según lo que trajo (idea de ARVIO, `cacheTtlMsFor` y las caducidades
 * `STREAM_RESULT_CACHE_TTL_MS` y hermanas en `StreamRepository.kt`; escrita de nuevo con las cifras de BalooTV):
 *
 * - Enlaces normales: [NORMAL_MS], la de siempre de la caché de búsquedas (los de debrid se resuelven al
 *   reproducir, así que no caducan antes).
 * - Si alguno lleva token o firma en la dirección (`token=`, `expires=`, `signature=`…): [CON_TOKEN_MS], porque
 *   esas direcciones dejan de valer solas al rato.
 * - Sin ningún enlace: [VACIA_MS], muy corta. Evita volver a preguntar al entrar y salir de una ficha, pero un
 *   estreno que aún no tiene enlaces se vuelve a buscar enseguida.
 *
 * La usan la caché de búsquedas (`StreamSearchSessionCache`) y la precarga de la ficha ([PrecargaFuentes]), para
 * que las dos caduquen a la vez.
 */
object CaducidadFuentes {
    const val NORMAL_MS = 15 * 60_000L
    const val CON_TOKEN_MS = 2 * 60_000L
    const val VACIA_MS = 30_000L

    /** Código del error de una búsqueda en la que todas las fuentes contestaron, sin enlaces: se guarda [VACIA_MS]. */
    const val CODIGO_SIN_ENLACES = -204

    private val CON_TOKEN = Regex("""[?&](token|expires|exp|signature|sig|x-amz-signature|x-amz-expires)=""", RegexOption.IGNORE_CASE)

    /** Por las direcciones de los enlaces recibidos (null: enlace sin dirección, p. ej. un torrent). */
    fun de(direcciones: List<String?>): Long = when {
        direcciones.isEmpty() -> VACIA_MS
        direcciones.any { it != null && CON_TOKEN.containsMatchIn(it) } -> CON_TOKEN_MS
        else -> NORMAL_MS
    }
}
