package com.nuvio.tv.balootv.medida

import android.util.Log
import coil3.intercept.Interceptor
import coil3.request.ImageResult
import coil3.request.SuccessResult

/**
 * Solo para medir (rama experimental de rendimiento): con la marca `imagenes` puesta al arrancar ([FuenteCaida]),
 * deja en el registro (`BalooTV/Imagen`) cada imagen que se pide: el tamaño pedido a TMDB (o el servidor, si no es
 * de TMDB), el tamaño en que se pinta, de dónde salió y cuánto tardó. Sin direcciones completas. Sin la marca no hace
 * nada más que leer un booleano.
 */
class RegistroImagenes : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        if (!FuenteCaida.imagenes) return chain.proceed()
        val inicio = System.nanoTime()
        val resultado = chain.proceed()
        val dato = chain.request.data.toString()
        val origen = TMDB.find(dato)?.groupValues?.get(1) ?: runCatching { java.net.URI(dato).host }.getOrNull() ?: "?"
        val fuente = (resultado as? SuccessResult)?.dataSource?.name ?: "error"
        val ms = (System.nanoTime() - inicio) / 1_000_000
        Log.i("BalooTV/Imagen", "pedida=$origen destino=${chain.size} fuente=$fuente ms=$ms")
        return resultado
    }

    private companion object {
        val TMDB = Regex("""image\.tmdb\.org/t/p/([a-z0-9]+)/""")
    }
}
