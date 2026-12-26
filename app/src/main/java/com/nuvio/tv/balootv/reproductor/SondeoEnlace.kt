package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.cuenta.BloqueoServicio
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Sondeo de un enlace antes de darlo por bueno (idea del sondeo `Range: bytes=0-0` de Cove; escrito sin mirar su
 * código): se pide un solo byte, sin leer el cuerpo, con un tope de conexión corto. Corre en paralelo al reproductor
 * y antes de saltar a la siguiente fuente; solo descarta lo que está muerto sin duda, nunca un enlace lento.
 *
 * - [Veredicto.MUERTO]: el servidor no existe o no acepta la conexión (DNS, conexión rechazada o sin ruta, no conecta
 *   en [CONEXION_MS]), o dice que el fichero no está (404, 410). Ninguna de esas cosas se arregla esperando.
 * - [Veredicto.NO_ES_VIDEO]: contesta bien, pero con algo que no puede ser el vídeo ([noEsVideo]): un fichero de unos
 *   pocos KB, uno ridículo frente al tamaño anunciado, o una página o un texto de error.
 * - [Veredicto.VIVO]: contesta con el fichero (2xx) o con una redirección que acaba en él.
 * - [Veredicto.NO_SE_SABE]: todo lo demás. Un enlace de debrid que tarda en prepararse conecta enseguida y tarda en
 *   contestar: eso es lento, no muerto, y lo atiende el reproductor como siempre. Los errores de la cuenta (401,
 *   403…) y los 5xx, también: el reproductor ya sabe qué hacer con ellos.
 */
object SondeoEnlace {
    const val CONEXION_MS = 2_500L
    const val TOPE_MS = 6_000L

    enum class Veredicto { VIVO, MUERTO, NO_ES_VIDEO, NO_SE_SABE }

    /** Por debajo de esto ningún fichero es una película ni un episodio, diga lo que diga su tipo. */
    const val MINIMO_BYTES = 100L * 1024

    /** Un vídeo corto de aviso no llega a esto; por encima no se descarta nada por tamaño. */
    const val MAXIMO_AVISO_BYTES = 5L * 1024 * 1024

    /** Con menos de una centésima parte de lo anunciado (y por debajo de [MAXIMO_AVISO_BYTES]) no es ese vídeo. */
    private const val PARTE_DE_LO_ANUNCIADO = 100L

    private val TIPO_LISTA = Regex("mpegurl|dash\\+xml|sstr\\+xml", RegexOption.IGNORE_CASE)
    private val CAMINO_LISTA = Regex("""\.(m3u8?|mpd|ism|isml)(/|$)""", RegexOption.IGNORE_CASE)
    private val TIPO_TEXTO = Regex("""^\s*(text/|application/(problem\+)?(json|xml)\b)""", RegexOption.IGNORE_CASE)
    private val CONTENIDO_LISTA = Regex("#EXTM3U|<MPD|<SmoothStreamingMedia")

    /**
     * Si lo que ha contestado el enlace no puede ser el vídeo. [total]: tamaño real del fichero, null si no lo dice;
     * [tipo]: su `Content-Type`; [anunciado]: el tamaño que dijo la fuente; [caminos]: la dirección pedida y la final.
     * Una lista de emisión (HLS, DASH) es un texto de pocos KB y sí se reproduce: nunca se descarta por aquí; si el tipo
     * o el nombre no lo dicen, lo dice [principio], los primeros bytes. Sin tamaño ni tipo que lo digan, no se sabe: false.
     */
    fun noEsVideo(total: Long?, tipo: String?, anunciado: Long?, caminos: List<String>, principio: () -> String?): Boolean {
        if (tipo != null && TIPO_LISTA.containsMatchIn(tipo)) return false
        if (caminos.any { CAMINO_LISTA.containsMatchIn(it.substringBefore('?').substringBefore('#')) }) return false
        val diminuto = total != null && total < MINIMO_BYTES
        val muyPorDebajo = total != null && total < MAXIMO_AVISO_BYTES &&
            anunciado != null && total < anunciado / PARTE_DE_LO_ANUNCIADO
        // Un vídeo grande servido con un tipo de texto por un servidor mal puesto se deja pasar.
        val texto = tipo != null && TIPO_TEXTO.containsMatchIn(tipo) && (total == null || total < MAXIMO_AVISO_BYTES)
        if (!diminuto && !muyPorDebajo && !texto) return false
        val inicio = principio()
        // Sin tamaño, el texto de error se confirma leyéndolo: si no se pudo leer, no se descarta nada.
        if (inicio == null) return total != null
        // Y que sea texto de verdad: un vídeo sin tamaño servido como texto por un servidor mal puesto se deja pasar.
        if (total == null && inicio.any { (it < ' ' && it !in "\t\n\r") || it == '\uFFFD' }) return false
        return !CONTENIDO_LISTA.containsMatchIn(inicio)
    }

    /**
     * El tamaño entero del fichero: el de detrás de la barra de `Content-Range`, o `Content-Length` si llega entero
     * (200). Un 200 de un solo byte es el trozo pedido, de un servidor que contesta mal: no se sabe.
     */
    fun tamanoTotal(codigo: Int, contentRange: String?, contentLength: String?): Long? =
        if (codigo == 206) contentRange?.substringAfterLast('/', "")?.trim()?.toLongOrNull()
        else contentLength?.trim()?.toLongOrNull()?.takeIf { it > 1 }

    /** Lo que dice la respuesta ([codigo]) o el fallo ([error]) del sondeo. */
    fun veredicto(codigo: Int?, error: Throwable?): Veredicto {
        if (error != null) {
            val causa = generateSequence(error) { it.cause }.take(5).toList()
            return when {
                causa.any { it is UnknownHostException || it is ConnectException || it is NoRouteToHostException } -> Veredicto.MUERTO
                // El de conexión dice «connect timed out»; el de lectura («timeout», «Read timed out») es un enlace lento.
                causa.any { it is SocketTimeoutException && it.message?.contains("connect", ignoreCase = true) == true } -> Veredicto.MUERTO
                else -> Veredicto.NO_SE_SABE
            }
        }
        return when (codigo) {
            null -> Veredicto.NO_SE_SABE
            in 200..299 -> Veredicto.VIVO
            404, 410 -> Veredicto.MUERTO
            else -> Veredicto.NO_SE_SABE
        }
    }

    private val cliente: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(CONEXION_MS, TimeUnit.MILLISECONDS)
            .readTimeout(TOPE_MS, TimeUnit.MILLISECONDS)
            .callTimeout(TOPE_MS, TimeUnit.MILLISECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            // Se deja el reintento de conexión de OkHttp: con varias direcciones (o IPv6 roto) prueba las demás, como
            // el reproductor; sin él, un servidor bueno con la primera dirección caída se daría por muerto.
            .build()
    }

    enum class Accion { SALTAR, SONDEAR_SIGUIENTE, NADA }

    /**
     * Qué hacer con el veredicto del enlace que empezaba. [sigueSiendoElActual]: suena todavía ese enlace y no se ha
     * dado ya por fallido; [yaAtendido]: hay un salto o una resolución de enlace en marcha (no se salta dos veces por
     * el mismo fallo). Sin red no se salta ni se descarta nada: un DNS que falla por un corte no es un enlace muerto.
     */
    fun accion(
        v: Veredicto,
        sigueSiendoElActual: Boolean,
        yaAtendido: Boolean,
        primeraImagen: Boolean,
        modoBalooTV: Boolean,
        hayRed: Boolean,
    ): Accion = when {
        v == Veredicto.VIVO -> Accion.NADA
        !sigueSiendoElActual || yaAtendido || primeraImagen || !modoBalooTV -> Accion.NADA
        v == Veredicto.MUERTO || v == Veredicto.NO_ES_VIDEO -> if (hayRed) Accion.SALTAR else Accion.NADA
        else -> Accion.SONDEAR_SIGUIENTE
    }

    /**
     * Sondea [url]. [anunciado]: el tamaño que dijo la fuente, si lo dijo. Bloquea hasta [TOPE_MS] (el doble si hay que
     * leer el principio de algo sospechoso): llamar fuera del hilo principal. Solo http(s).
     */
    fun sondear(url: String, cabeceras: Map<String, String> = emptyMap(), anunciado: Long? = null): Veredicto {
        if (!url.startsWith("http", ignoreCase = true)) return Veredicto.NO_SE_SABE
        fun peticion(direccion: String, rango: String) = runCatching {
            Request.Builder().url(direccion)
                .apply { cabeceras.forEach { (k, v) -> header(k, v) } }
                .header("Range", rango)
                .build()
        }.getOrNull()
        val primera = peticion(url, "bytes=0-0") ?: return Veredicto.NO_SE_SABE
        return try {
            cliente.newCall(primera).execute().use { r ->
                val veredicto = veredicto(r.code, null)
                if (veredicto != Veredicto.VIVO) return@use veredicto
                val final = r.request.url.toString()
                // Los vídeos de aviso conocidos los trata el reproductor, que dice qué pasa con cada uno.
                if (BloqueoServicio.aviso(final) != null) return@use veredicto
                val total = tamanoTotal(r.code, r.header("Content-Range"), r.header("Content-Length"))
                val tipo = r.header("Content-Type")
                val fuera = noEsVideo(total, tipo, anunciado, listOf(url, final)) {
                    runCatching {
                        cliente.newCall(peticion(final, "bytes=0-${PRINCIPIO_BYTES - 1}")!!).execute().use { p ->
                            if (p.isSuccessful) p.peekBody(PRINCIPIO_BYTES).string() else null
                        }
                    }.getOrNull()
                }
                if (fuera) {
                    android.util.Log.w("BalooTV/Salto", "el enlace no trae el vídeo: $total bytes, tipo $tipo, anunciado $anunciado")
                    Veredicto.NO_ES_VIDEO
                } else veredicto
            }
        } catch (e: Exception) {
            veredicto(null, e)
        }
    }

    private const val PRINCIPIO_BYTES = 1024L
}
