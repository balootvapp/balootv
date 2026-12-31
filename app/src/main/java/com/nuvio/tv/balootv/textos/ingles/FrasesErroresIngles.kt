package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesErrores

open class FrasesErroresIngles : FrasesErrores() {
    override val sinRedTitulo: String get() = "No internet connection"
    override val sinRedTexto: String get() = "This device is offline. Check your network and try again."

    override val fuentesNoRespondenTitulo: String get() = "Your sources aren’t responding"
    override val fuentesNoRespondenTexto: String
        get() = "None of your sources responded. Go back and press Play in a few minutes."

    override fun fuentesSinResponder(nombres: List<String>): String? = when (nombres.size) {
        0 -> null
        1 -> "${nombres[0]} didn’t respond. Some links may be missing."
        2 -> "${nombres[0]} and ${nombres[1]} didn’t respond. Some links may be missing."
        else -> "${nombres.dropLast(1).joinToString(", ")}, and ${nombres.last()} didn’t respond. Some links may be missing."
    }

    override val fichaTitulo: String get() = "Couldn’t load the details"
    override val fichaTexto: String get() = "Press Back and open them again in a few minutes."
    override val catalogoTitulo: String get() = "Couldn’t load the catalog"
    override val catalogoTexto: String get() = "Press OK to try again."

    // El reproductor.
    override val enlaceFalla: String get() = "This link doesn’t work. Choose another."
    override val enlacesSinVideo: String get() = "The service responds but isn’t sending the video. Try later or choose another link."
    override val noSePuedeReproducir: String get() = "Can’t play this"
    override val videoEnPreparacion: String get() = "Video not ready yet"
    override val videoNoDisponible: String get() = "Video unavailable"
    override val noPermiteAbrirTitulo: String get() = "The source won’t open this link"
    override val noPermiteAbrirTexto: String get() = "It may have expired. Press Try again or choose another link."
    override val yaNoExisteTitulo: String get() = "This link no longer exists"
    override val eligeOtroEnlace: String get() = "Choose another link."
    override val demasiadasSolicitudesTitulo: String get() = "Too many requests in a row"
    override val demasiadasSolicitudesTexto: String get() = "Wait a moment and press Try again."
    override val fuenteNoFunciona: String get() = "The source isn’t working right now"
    override val fuenteNoResponde: String get() = "The source isn’t responding"
    override val esperaYReintenta: String get() = "Wait a few minutes and press Try again, or choose another link."
    override val noPuedeConElVideo: String get() = "This device can’t play the video"
    override val reintentaOElige: String get() = "Press Try again or choose another link."

    // El bloqueo y la espera del servicio.
    override val bloqueoTitulo: String get() = "AllDebrid needs your approval"
    override val bloqueoAviso: String
        get() = "AllDebrid sent you an email to approve access. Open the link in the email and try again."
    override val bloqueoAlVincular: String
        get() = "The first time a source uses your key, AllDebrid will send you an email. " +
            "Open its link to approve the source."
    override val preparando: String get() = "Your service is still preparing this video. Wait a minute and press Try again."
}
