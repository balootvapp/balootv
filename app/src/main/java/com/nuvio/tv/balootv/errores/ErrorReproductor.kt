package com.nuvio.tv.balootv.errores

import com.nuvio.tv.balootv.cuenta.BloqueoServicio
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Catalogo
import com.nuvio.tv.balootv.textos.Frases

/**
 * Lo que enseña la pantalla de error del reproductor. El reproductor heredado pone en el error el texto de la
 * excepción («java.io.IOException: … UnknownHostException … [ERROR_CODE_IO_NETWORK_CONNECTION_FAILED]», sin red
 * al pulsar «Continuar»): aquí se cambia por dos frases claras y con salida. Los textos
 * propios de BalooTV pasan tal cual, con su título; si se pusieron en otro idioma, en el de ahora.
 *
 * Es la única puerta: todos los caminos del reproductor acaban en la misma pantalla, así que ninguno enseña un
 * texto técnico aunque se añada otro sitio que ponga el error.
 */
object ErrorReproductor {

    val SIN_OTRA_FUENTE: String get() = Frases.contenido.sinOtroEnlace

    /** Lo mismo, según se rodara la obra en español o no: entonces, buscando latino, no falta «el latino». */
    fun sinOtraFuente(rodadaEnEspanol: Boolean): String =
        if (rodadaEnEspanol) Frases.contenido.sinOtroEnlaceRodadaEnEspanol else SIN_OTRA_FUENTE

    val FUENTE_FALLA: String get() = Frases.errores.enlaceFalla

    /** Todos los enlaces probados contestan, pero con un fichero de unos KB o un error en vez del vídeo. */
    val ENLACES_SIN_VIDEO: String get() = Frases.errores.enlacesSinVideo

    private val NO_SE_PUEDE: String get() = Frases.errores.noSePuedeReproducir

    /** Los textos propios que ponen los caminos de BalooTV en el error del reproductor, con su título. */
    private enum class Propio(val texto: (Catalogo, IdiomaContenido) -> String, val mensaje: () -> MensajeError) {
        SIN_RED({ c, _ -> c.errores.sinRedTexto }, { MensajesError.SIN_RED }),
        BLOQUEO({ c, _ -> c.errores.bloqueoAviso }, { MensajesError.BLOQUEO }),
        PREPARANDO({ c, _ -> c.errores.preparando }, { MensajeError(Frases.errores.videoEnPreparacion, BloqueoServicio.PREPARANDO) }),
        SIN_OTRA({ c, contenido -> c.contenido(contenido).sinOtroEnlace }, { MensajeError(NO_SE_PUEDE, SIN_OTRA_FUENTE) }),
        SIN_OTRA_RODADA(
            { c, contenido -> c.contenido(contenido).sinOtroEnlaceRodadaEnEspanol }, { MensajeError(NO_SE_PUEDE, sinOtraFuente(rodadaEnEspanol = true)) },
        ),
        FALLA({ c, _ -> c.errores.enlaceFalla }, { MensajeError(NO_SE_PUEDE, FUENTE_FALLA) }),
        SIN_VIDEO({ c, _ -> c.errores.enlacesSinVideo }, { MensajeError(Frases.errores.videoNoDisponible, ENLACES_SIN_VIDEO) }),
    }

    /** Cuál es [texto], se haya puesto en el idioma que se haya puesto; null si no es de los propios. */
    private fun propio(texto: String): Propio? = Propio.entries.firstOrNull { p ->
        Frases.usados.any { c -> IdiomaContenido.CON_REGLAS.any { p.texto(c, it) == texto } }
    }

    /** Si [texto] es el aviso de que AllDebrid pide autorización. */
    fun esBloqueo(texto: String?): Boolean = texto != null && propio(texto) == Propio.BLOQUEO

    private val RED = Regex(
        "UnknownHost|Unable to resolve host|ConnectException|NoRouteToHost|SocketTimeout|timed? ?out|" +
            "Connection (reset|refused|closed)|failed to connect|NETWORK_CONNECTION|ERROR_CODE_TIMEOUT|" +
            "No address associated",
        RegexOption.IGNORE_CASE,
    )
    private val HTTP = Regex("""\bHTTP (\d{3})\b""")
    private val FORMATO = Regex(
        "DECOD|codec|PARSING|Unrecognized|UNSUPPORTED|EXCEEDS_CAPABILITIES|VC-?1|libmpv|DRM",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [texto]: lo que quedó en el error del reproductor; [hayRed]: si la tele tiene internet ahora. Sin red, sea cual
     * sea el error, se dice eso: es lo único que el usuario puede arreglar y lo más probable.
     */
    fun mensaje(texto: String, hayRed: Boolean): MensajeError {
        propio(texto)?.let { return it.mensaje() }
        if (!hayRed) return MensajesError.SIN_RED
        val codigo = HTTP.find(texto)?.groupValues?.get(1)?.toIntOrNull()
        val frases = Frases.errores
        return when {
            codigo == 401 || codigo == 403 -> MensajeError(frases.noPermiteAbrirTitulo, frases.noPermiteAbrirTexto)
            codigo == 404 || codigo == 410 -> MensajeError(frases.yaNoExisteTitulo, frases.eligeOtroEnlace)
            codigo == 429 -> MensajeError(frases.demasiadasSolicitudesTitulo, frases.demasiadasSolicitudesTexto)
            codigo != null && codigo >= 500 -> MensajeError(frases.fuenteNoFunciona, frases.esperaYReintenta)
            RED.containsMatchIn(texto) -> MensajeError(frases.fuenteNoResponde, frases.esperaYReintenta)
            FORMATO.containsMatchIn(texto) -> MensajeError(frases.noPuedeConElVideo, frases.eligeOtroEnlace)
            else -> MensajeError(NO_SE_PUEDE, frases.reintentaOElige)
        }
    }

    /** ¿Es [texto] un fallo de red? Con la tele sin internet no tiene sentido reintentar ni cambiar de motor. */
    fun esDeRed(texto: String?): Boolean = texto != null && RED.containsMatchIn(texto)
}
