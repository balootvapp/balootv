package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesErrores

open class FrasesErroresLatino : FrasesErrores() {
    override val sinRedTexto: String get() = "Este dispositivo no tiene conexión. Revisa la red y vuelve a intentarlo."
    override val fuentesNoRespondenTexto: String
        get() = "Ninguna fuente respondió. Vuelve atrás y presiona Reproducir en unos minutos."

    override fun fuentesSinResponder(nombres: List<String>): String? = when (nombres.size) {
        0 -> null
        1 -> "${nombres[0]} no respondió. Puede que falten enlaces."
        else -> "${nombres.dropLast(1).joinToString(", ")} y ${nombres.last()} no respondieron. Puede que falten enlaces."
    }

    override val fichaTitulo: String get() = "No se pudo cargar la ficha"
    override val fichaTexto: String get() = "Presiona Atrás y vuelve a abrirla en unos minutos."
    override val catalogoTitulo: String get() = "No se pudo cargar el catálogo"
    override val catalogoTexto: String get() = "Presiona OK para volver a intentarlo."

    // El reproductor.
    override val enlacesSinVideo: String get() = "El servicio responde, pero no envía el video. Prueba más tarde o elige otro enlace."
    override val videoEnPreparacion: String get() = "Video en preparación"
    override val videoNoDisponible: String get() = "Video no disponible"
    override val noPermiteAbrirTexto: String get() = "Puede que haya caducado. Presiona Reintentar o elige otro enlace."
    override val demasiadasSolicitudesTexto: String get() = "Espera un momento y presiona Reintentar."
    override val esperaYReintenta: String get() = "Espera unos minutos y presiona Reintentar, o elige otro enlace."
    override val noPuedeConElVideo: String get() = "Este dispositivo no puede reproducir el video"
    override val reintentaOElige: String get() = "Presiona Reintentar o elige otro enlace."

    // El bloqueo y la espera del servicio.
    override val bloqueoAviso: String
        get() = "AllDebrid te envió un correo para autorizar el acceso. Abre el enlace del correo y vuelve a intentarlo."
    override val bloqueoAlVincular: String
        get() = "La primera vez que una fuente use tu clave, AllDebrid te enviará un correo. " +
            "Abre su enlace para autorizarla."
    override val preparando: String get() = "Tu servicio aún está preparando este video. Espera un minuto y presiona Reintentar."
}
