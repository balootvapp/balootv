package com.nuvio.tv.balootv.errores

import com.nuvio.tv.balootv.cuenta.BloqueoServicio

/**
 * Lo que enseña la pantalla de error del reproductor. El reproductor heredado pone en el error el texto de la
 * excepción («java.io.IOException: … UnknownHostException … [ERROR_CODE_IO_NETWORK_CONNECTION_FAILED]», visto el
 * 07-12-2026 sin red al pulsar «Continuar»): aquí se cambia por dos frases en castellano y con salida. Los textos
 * propios de BalooTV pasan tal cual, con su título.
 *
 * Es la única puerta: todos los caminos del reproductor acaban en la misma pantalla, así que ninguno enseña un
 * texto técnico aunque se añada otro sitio que ponga el error.
 */
object ErrorReproductor {

    const val SIN_OTRA_FUENTE = "No hay otra fuente en castellano que funcione."
    const val FUENTE_FALLA = "Esa fuente falla. Elige otra."

    private const val NO_SE_PUEDE = "No se puede reproducir"

    /** Los textos propios que ponen los caminos de BalooTV en el error del reproductor, con su título. */
    private val PROPIOS: Map<String, String> = mapOf(
        MensajesError.SIN_RED.texto to MensajesError.SIN_RED.titulo,
        BloqueoServicio.AVISO to BloqueoServicio.TITULO,
        BloqueoServicio.PREPARANDO to "Aún no está listo",
        SIN_OTRA_FUENTE to NO_SE_PUEDE,
        FUENTE_FALLA to NO_SE_PUEDE,
    )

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
        PROPIOS[texto]?.let { return MensajeError(it, texto) }
        if (!hayRed) return MensajesError.SIN_RED
        val codigo = HTTP.find(texto)?.groupValues?.get(1)?.toIntOrNull()
        return when {
            codigo == 401 || codigo == 403 -> MensajeError(
                "La fuente no deja abrir este enlace",
                "Puede que haya caducado. Pulsa Reintentar o elige otra fuente.",
            )
            codigo == 404 || codigo == 410 -> MensajeError("Ese enlace ya no existe", "Elige otra fuente.")
            codigo == 429 -> MensajeError("Demasiadas peticiones seguidas", "Espera un momento y pulsa Reintentar.")
            codigo != null && codigo >= 500 -> MensajeError(
                "La fuente falla ahora mismo",
                "Suele ser pasajero. Pulsa Reintentar dentro de un momento o elige otra fuente.",
            )
            RED.containsMatchIn(texto) -> MensajeError(
                "La fuente no contesta",
                "Suele ser pasajero. Pulsa Reintentar dentro de un momento o elige otra fuente.",
            )
            FORMATO.containsMatchIn(texto) -> MensajeError("La tele no puede abrir este vídeo", "Elige otra fuente.")
            else -> MensajeError(NO_SE_PUEDE, "Pulsa Reintentar o elige otra fuente.")
        }
    }

    /** ¿Es [texto] un fallo de red? Con la tele sin internet no tiene sentido reintentar ni cambiar de motor. */
    fun esDeRed(texto: String?): Boolean = texto != null && RED.containsMatchIn(texto)
}
