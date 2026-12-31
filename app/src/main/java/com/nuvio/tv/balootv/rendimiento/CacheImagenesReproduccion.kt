package com.nuvio.tv.balootv.rendimiento

import coil3.memory.MemoryCache

/**
 * Mientras se reproduce, la caché de imágenes en memoria baja a [TOPE_BYTES] para dejar sitio al
 * reproductor; al salir vuelve a su tamaño. Coil suelta las imágenes más antiguas al bajar el máximo;
 * las del disco no se tocan, así que al volver al Inicio se recargan de ahí.
 *
 * Idea de Nuvio + IPTV (`PlaybackImageCache`, commit 384d1c55d), escrita de nuevo.
 */
object CacheImagenesReproduccion {
    const val TOPE_BYTES: Long = 16L * 1024 * 1024

    private val tope = TopeCache(TOPE_BYTES)

    fun entrar(cache: MemoryCache?) {
        if (cache != null) tope.entrar(cache)
    }

    fun salir() = tope.salir()
}

/** La lógica, aparte para probarla con una caché de verdad. */
internal class TopeCache(private val topeBytes: Long) {
    private var cache: MemoryCache? = null
    private var anterior: Long? = null
    private var aplicado: Long? = null
    private var dentro = 0

    @Synchronized
    fun entrar(cache: MemoryCache) {
        dentro++
        if (dentro > 1 && this.cache === cache) return
        this.cache = cache
        val previo = cache.maxSize
        val limite = minOf(previo, topeBytes)
        anterior = previo
        aplicado = limite
        cache.maxSize = limite
    }

    @Synchronized
    fun salir() {
        if (dentro == 0) return
        dentro--
        if (dentro > 0) return
        val cache = cache
        val previo = anterior
        // Si otra parte cambió el máximo mientras tanto (presión de memoria), se respeta.
        if (cache != null && previo != null && cache.maxSize == aplicado) cache.maxSize = previo
        this.cache = null
        anterior = null
        aplicado = null
    }
}
