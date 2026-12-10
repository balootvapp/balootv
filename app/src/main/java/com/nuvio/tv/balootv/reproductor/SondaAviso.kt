package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.cuenta.BloqueoServicio
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * mpv sigue las redirecciones por dentro y no dice adónde acaba un enlace, así que un vídeo de aviso de la fuente se
 * reproduciría como la película. Esta sonda sigue a mano las redirecciones del enlace (sin bajar el vídeo: pide un
 * solo byte y no lee el cuerpo) y dice si acaba en un aviso. Corre en paralelo a mpv y, si falla algo, no dice nada.
 */
class SondaAviso(base: OkHttpClient) {

    private val cliente = base.newBuilder().followRedirects(false).followSslRedirects(false).build()

    /** El aviso al que lleva [url], o null si lleva a otra cosa o no se sabe. Bloquea: llamar fuera del hilo principal. */
    fun aviso(url: String, cabeceras: Map<String, String> = emptyMap()): BloqueoServicio.Aviso? {
        var actual = url.toHttpUrlOrNull() ?: return null
        repeat(MAX_SALTOS) {
            BloqueoServicio.aviso(actual.toString())?.let { return it }
            val peticion = Request.Builder().url(actual).header("Range", "bytes=0-0")
                .apply { cabeceras.forEach { (k, v) -> header(k, v) } }
                .build()
            val siguiente = runCatching {
                cliente.newCall(peticion).execute().use { r ->
                    if (r.isRedirect) r.header("Location")?.let { actual.resolve(it) } else null
                }
            }.getOrNull() ?: return null
            actual = siguiente
        }
        return BloqueoServicio.aviso(actual.toString())
    }

    private companion object {
        const val MAX_SALTOS = 5
    }
}
