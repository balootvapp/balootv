package com.nuvio.tv.balootv.reproductor

/**
 * Dónde empieza la fuente nueva al cambiar de fuente, a mano desde el panel o sola tras un fallo.
 *
 * Antes se volvía a leer el punto guardado, que se escribe a la vez en otro hilo (y con Trakt sale de lo que dice
 * Trakt): la fuente nueva podía empezar en 0:00 o en un punto viejo. Ahora, si la película ya se estaba viendo, se
 * sigue exactamente donde iba. Si aún no se veía (el enlace falló al arrancar) pero quedaba un punto [pedido] sin
 * aplicar (el de un cambio anterior: se eligió B, B no dio imagen y la app salta sola a C), se sigue en ese. Si no, o
 * si lo que sonaba era un vídeo de aviso corto, se devuelve null y manda lo guardado, como antes.
 */
object CambioFuente {
    /** Lo que dura como mucho un vídeo de aviso (el mismo corte que no guarda el punto de los avisos). */
    const val AVISO_MAX_MS = 120_999L

    fun dondeSeguir(posicionMs: Long?, duracionMs: Long, seVeia: Boolean, pedido: Long? = null): Long? {
        if (!seVeia) return pedido?.takeIf { it > 0L }
        if (posicionMs == null || posicionMs <= 0L) return null
        if (duracionMs in 1..AVISO_MAX_MS) return null
        return posicionMs
    }
}
