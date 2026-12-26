package com.nuvio.tv.balootv.ui.cabecera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.os.Build
import android.os.SystemClock
import android.util.Log
import coil3.Image
import coil3.SingletonImageLoader
import coil3.asImage
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.size.Precision
import coil3.size.Scale
import coil3.toBitmap
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Singleton
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/** Las imágenes de los logotipos de la cabecera. Aparte para probar sin Coil lo que decide cuándo se enseñan. */
interface ImagenesDeLogo {
    /** Si se puede pintar ya. Solo mira la memoria. */
    fun enMemoria(url: String): Boolean

    /** La trae a la memoria. Falso si no se ha podido. Sigue aunque quien la pidió se vaya. */
    suspend fun cargar(url: String): Boolean

    /** Si al traerla se ha visto que no se leería en la cabecera de ninguna manera: sale el nombre ([TratoLogo.NOMBRE]). */
    fun ilegible(url: String): Boolean

    companion object {
        /** El sitio del logotipo en la cabecera. */
        const val ANCHO_DP = 260
        const val ALTO_DP = 40
    }
}

/**
 * La petición de un logotipo y su sitio en la memoria, uno solo para traerlo por adelantado y para pintarlo: con otra clave,
 * lo traído no serviría.
 */
object PeticionLogo {
    fun clave(url: String) = MemoryCache.Key("logo-cabecera|$url")

    /** Sin memoria de la GPU, que hay que leer sus píxeles, y sin guardarla: la guarda [ImagenesDeLogoCoil], ya legible. */
    fun de(contexto: Context, url: String): ImageRequest {
        val densidad = contexto.resources.displayMetrics.density
        return ImageRequest.Builder(contexto)
            .data(url)
            .size((ImagenesDeLogo.ANCHO_DP * densidad).roundToInt(), (ImagenesDeLogo.ALTO_DP * densidad).roundToInt())
            .scale(Scale.FIT)
            .precision(Precision.INEXACT)
            .allowHardware(false)
            .allowRgb565(false)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .build()
    }

    /** La imagen, si está en memoria: para pintarla en el mismo fotograma en que cambia el título. */
    fun enMemoria(contexto: Context, url: String): Image? =
        SingletonImageLoader.get(contexto).memoryCache?.get(clave(url))?.image
}

class ImagenesDeLogoCoil(
    private val contexto: Context,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : ImagenesDeLogo {
    private val enCurso = ConcurrentHashMap<String, Deferred<Boolean>>()

    override fun enMemoria(url: String): Boolean = PeticionLogo.enMemoria(contexto, url) != null

    /** Los que no se leerían, los últimos [TOPE_ILEGIBLES]. No va a disco: tras reiniciar se miran otra vez al traerlos. */
    private val ilegibles = Collections.synchronizedMap(object : LinkedHashMap<String, Unit>() {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Unit>?) = size > TOPE_ILEGIBLES
    })

    override fun ilegible(url: String): Boolean = ilegibles.containsKey(url)

    override suspend fun cargar(url: String): Boolean = enCurso.computeIfAbsent(url) {
        ambito.async(start = CoroutineStart.LAZY) {
            try {
                val coil = SingletonImageLoader.get(contexto)
                val r = coil.execute(PeticionLogo.de(contexto, url)) as? SuccessResult ?: return@async false
                val empieza = SystemClock.elapsedRealtimeNanos()
                val imagen = r.image.toBitmap()
                val trato = TratoLogo.de(muestra(imagen))
                if (trato == TratoLogo.NOMBRE) ilegibles[url] = Unit
                else coil.memoryCache?.set(PeticionLogo.clave(url), MemoryCache.Value(aLaGpu(if (trato == TratoLogo.EN_BLANCO) enBlanco(imagen) else imagen).asImage()))
                Log.i("BalooTV/Medida", "logotipo trato=$trato us=${(SystemClock.elapsedRealtimeNanos() - empieza) / 1000}")
                true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                enCurso.remove(url)
            }
        }
    }.await()

    private fun muestra(b: Bitmap): IntArray {
        val w = TratoLogo.ANCHO_MUESTRA
        val h = (w * b.height / b.width.toFloat()).roundToInt().coerceIn(1, 2 * w)
        val chica = Bitmap.createScaledBitmap(b, w, h, true)
        return IntArray(w * h).also { chica.getPixels(it, 0, w, 0, 0, w, h) }
    }

    private fun enBlanco(b: Bitmap): Bitmap = Bitmap.createBitmap(b.width, b.height, Bitmap.Config.ARGB_8888).also {
        Canvas(it).drawBitmap(b, 0f, 0f, Paint().apply { colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN) })
    }

    /** Como lo haría Coil: así pintarlo no sube nada a la GPU en el hilo de la interfaz. */
    private fun aLaGpu(b: Bitmap): Bitmap = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) b else b.copy(Bitmap.Config.HARDWARE, false) ?: b

    private companion object {
        const val TOPE_ILEGIBLES = 1_000
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ModuloImagenesDeLogo {
    @Provides
    @Singleton
    fun imagenes(@ApplicationContext contexto: Context): ImagenesDeLogo = ImagenesDeLogoCoil(contexto)
}
