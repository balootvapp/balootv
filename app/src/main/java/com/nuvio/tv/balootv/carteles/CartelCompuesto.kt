package com.nuvio.tv.balootv.carteles

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.ImageFetchResult
import coil3.key.Keyer
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.Options
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.toBitmap
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.enClave
import com.nuvio.tv.balootv.textos.Frases
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Un cartel para componer a [ancho] píxeles; es lo que se le pide a Coil en vez de una dirección. [idiomas]: ver [idiomasDe]. Van
 * aquí porque algo de lo escrito (la etiqueta, el género abreviado) no se sabe hasta pintarlo.
 */
data class CartelAPintar(val contenido: ContenidoCartel, val ancho: Int, val idiomas: String = idiomasDe(contenido)) {
    val clave: String get() = "${contenido.clave}|$ancho$idiomas"

    companion object {
        /** El del contenido y, si el cartel lleva escrito algo de la app, el de la aplicación. Vacío con los dos en castellano. */
        fun idiomasDe(c: ContenidoCartel): String =
            Frases.region.enClave + if (c.conTextoDeLaApp) Frases.idioma.enClave else ""
    }
}

/**
 * Hace la imagen de un cartel con estilo: baja su imagen y su logotipo por la caché de siempre, lo pinta todo junto
 * ([PintorCartel]) y entrega una sola imagen, que Coil guarda en memoria como cualquier otra.
 */
class CartelCompuesto(private val dato: CartelAPintar, private val opciones: Options, private val coil: ImageLoader) : Fetcher {

    override suspend fun fetch(): FetchResult = coroutineScope {
        val fichas = DatosCarteles.fichas
        val c = dato.contenido
        val alto = dato.ancho * 3 / 2
        val imagen = c.imagen?.let { async { leer(it, dato.ancho, alto) } }
        val logo = c.logo?.let { async { runCatching { leer(it, dato.ancho, dato.ancho) }.getOrNull() } }
        val fondo = imagen?.await()
        val letras = logo?.await()
        val hecho = turno.withPermit {
            withContext(Dispatchers.Default) {
                val pintor = pintor(opciones.context)
                val luz = when {
                    fondo == null -> LuzCartel.SIN_IMAGEN
                    else -> fichas?.luz(c.imagen.orEmpty()) { pintor.luzDe(fondo) } ?: pintor.luzDe(fondo)
                }
                val pintado = pintor.pintar(c, fondo, letras, luz, dato.ancho, alto)
                // En la app siempre; en el PC, donde se saca sin GPU, la petición dice que no.
                if (opciones.allowHardware) aLaGpu(pintado) else pintado
            }
        }
        // Con el logotipo que no ha llegado sale el nombre escrito, pero no se guarda: la próxima vez se vuelve a probar.
        ImageFetchResult(hecho.asImage(shareable = c.logo == null || letras != null), isSampled = false, dataSource = DataSource.DISK)
    }

    /** Solo para componer: ni en memoria de la GPU (hay que leer sus píxeles) ni en la caché de memoria. */
    private suspend fun leer(direccion: String, ancho: Int, alto: Int): Bitmap {
        val r = coil.execute(
            ImageRequest.Builder(opciones.context).data(direccion).size(ancho, alto)
                .allowHardware(false).allowRgb565(false).memoryCachePolicy(CachePolicy.DISABLED).build(),
        )
        return when (r) {
            is SuccessResult -> r.image.toBitmap()
            is ErrorResult -> throw r.throwable
        }
    }

    private fun aLaGpu(b: Bitmap): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return b
        return b.copy(Bitmap.Config.HARDWARE, false)?.also { b.recycle() } ?: b
    }

    class Factoria : Fetcher.Factory<CartelAPintar> {
        override fun create(data: CartelAPintar, options: Options, imageLoader: ImageLoader): Fetcher =
            CartelCompuesto(data, options, imageLoader)
    }

    class Clave : Keyer<CartelAPintar> {
        override fun key(data: CartelAPintar, options: Options): String = data.clave
    }

    private companion object {
        /** Dos a la vez, como las decodificaciones: el resto de los núcleos, para la interfaz. */
        val turno = Semaphore(2)
        @Volatile private var hecho: PintorCartel? = null
        fun pintor(c: Context): PintorCartel = hecho ?: synchronized(this) { hecho ?: PintorCartel(c.applicationContext).also { hecho = it } }
    }
}
