package com.nuvio.tv.balootv.textos

/** Lo que se dice cuando algo falla: un título, un texto y siempre una salida. */
open class FrasesErrores {
    open val sinRedTitulo: String get() = "Sin conexión a internet"
    open val sinRedTexto: String get() = "Este dispositivo no tiene conexión. Comprueba la red y vuelve a intentarlo."

    open val fuentesNoRespondenTitulo: String get() = "Las fuentes no responden"
    open val fuentesNoRespondenTexto: String
        get() = "Ninguna fuente ha respondido. Vuelve atrás y pulsa Reproducir en unos minutos."

    /** Las fuentes que no han contestado, por su nombre; sin ninguna, nada. */
    open fun fuentesSinResponder(nombres: List<String>): String? = when (nombres.size) {
        0 -> null
        1 -> "${nombres[0]} no ha respondido. Puede que falten enlaces."
        else -> "${nombres.dropLast(1).joinToString(", ")} y ${nombres.last()} no han respondido. Puede que falten enlaces."
    }

    open val fichaTitulo: String get() = "No se ha podido cargar la ficha"
    open val fichaTexto: String get() = "Pulsa Atrás y vuelve a abrirla en unos minutos."
    open val catalogoTitulo: String get() = "No se ha podido cargar el catálogo"
    open val catalogoTexto: String get() = "Pulsa OK para volver a intentarlo."

    // El reproductor.
    open val enlaceFalla: String get() = "Este enlace no funciona. Elige otro."
    open val enlacesSinVideo: String get() = "El servicio responde, pero no envía el vídeo. Prueba más tarde o elige otro enlace."
    open val noSePuedeReproducir: String get() = "No se puede reproducir"
    open val videoEnPreparacion: String get() = "Vídeo en preparación"
    open val videoNoDisponible: String get() = "Vídeo no disponible"
    open val noPermiteAbrirTitulo: String get() = "La fuente no permite abrir este enlace"
    open val noPermiteAbrirTexto: String get() = "Puede que haya caducado. Pulsa Reintentar o elige otro enlace."
    open val yaNoExisteTitulo: String get() = "Este enlace ya no existe"
    open val eligeOtroEnlace: String get() = "Elige otro enlace."
    open val demasiadasSolicitudesTitulo: String get() = "Demasiadas solicitudes seguidas"
    open val demasiadasSolicitudesTexto: String get() = "Espera un momento y pulsa Reintentar."
    open val fuenteNoFunciona: String get() = "La fuente no funciona en este momento"
    open val fuenteNoResponde: String get() = "La fuente no responde"
    open val esperaYReintenta: String get() = "Espera unos minutos y pulsa Reintentar, o elige otro enlace."
    open val noPuedeConElVideo: String get() = "Este dispositivo no puede reproducir el vídeo"
    open val reintentaOElige: String get() = "Pulsa Reintentar o elige otro enlace."

    // El bloqueo y la espera del servicio.
    open val bloqueoTitulo: String get() = "AllDebrid pide autorización"
    open val bloqueoAviso: String
        get() = "AllDebrid te ha enviado un correo para autorizar el acceso. Pulsa el enlace del correo y vuelve a intentarlo."
    open val bloqueoAlVincular: String
        get() = "La primera vez que una fuente use tu clave, AllDebrid te enviará un correo. " +
            "Pulsa su enlace para autorizarla."
    open val preparando: String get() = "Tu servicio aún está preparando este vídeo. Espera un minuto y pulsa Reintentar."
}
