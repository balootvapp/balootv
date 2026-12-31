package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.reproductor.Salto
import com.nuvio.tv.balootv.textos.FrasesReproductor

open class FrasesReproductorIngles : FrasesReproductor() {
    // Los controles.
    override val pausa: String get() = "Pause"
    override val reproducir: String get() = "Play"
    override val audioYSubtitulos: String get() = "Audio and subtitles"
    override val cambiarEnlace: String get() = "Change link"
    override val episodios: String get() = "Episodes"
    override val siguienteEpisodio: String get() = "Next episode"
    override val detenerAlAcabar: String get() = "Stop when it ends"
    override val seDetendraAlAcabar: String get() = "Will stop when it ends"
    override val imagen: String get() = "Picture"
    override val reintentar: String get() = "Try again"

    // Saltos y créditos.
    override fun saltar(tipo: Salto.Tipo): String = when (tipo) {
        Salto.Tipo.INTRO -> "Skip intro"
        Salto.Tipo.RESUMEN -> "Skip recap"
        Salto.Tipo.CREDITOS -> "Skip credits"
    }

    /** «Post-credits scene ahead»: la escena puede ser una o varias, así que va delante y sin verbo. */
    override fun avisoEscena(escena: String): String = "$escena ahead. Press Back again to exit"

    // La tarjeta de siguiente episodio y «¿Sigues viendo?».
    override fun episodio(temporada: Int, episodio: Int, titulo: String?): String =
        listOfNotNull(if (temporada == 0) "Special $episodio" else "S$temporada E$episodio", titulo).joinToString(" · ")

    override fun empiezaEn(segundos: Int): String = "Starts in $segundos sec"
    override val aunNoEstrenado: String get() = "Not released yet"
    override val okParaVerlo: String get() = "Press OK to watch"
    override val okParaVerloAhora: String get() = "Press OK to watch now"
    override val siguesViendo: String get() = "Still watching?"
    override fun seDetieneEn(segundos: Int): String = "stops in $segundos sec"
    override val seguirViendo: String get() = "Keep watching"
    override val salir: String get() = "Exit"

    // El panel de audio y subtítulos.
    override val audio: String get() = "Audio"
    override val subtitulos: String get() = "Subtitles"
    override val soloForzados: String get() = "Forced only"
    override val desactivados: String get() = "Off"
    override val subtitulosSinPreguntar: String get() = "Couldn’t check for subtitles"
    override val verOtrosIdiomas: String get() = "Show other languages"
    override val ocultarOtrosIdiomas: String get() = "Hide other languages"
    override val restablecer: String get() = "Reset"
    override val sincronizar: String get() = "Sync"
    override val retrasados: String get() = "Later"
    override val adelantados: String get() = "Earlier"

    // Cómo llena la imagen la pantalla.
    override val imagenAjustar: String get() = "Fit"
    override val imagenRellenar: String get() = "Fill"
    override val imagenEstirar: String get() = "Stretch"

    override fun segundosDeRetraso(signo: String, segundos: Int, centesimas: String): String = "$signo$segundos.$centesimas s"

    // El anime sin subtítulos.
    override fun cabeceraJapones(cabecera: String): String = "$cabecera · Japanese"
    override fun animeSinSubsTexto(esEpisodio: Boolean): String = "You can watch it without subtitles or save it for later."
    override val verSinSubtitulos: String get() = "Watch without subtitles"
    override val ahoraNo: String get() = "Not now"

    // La pausa.
    override val enPausa: String get() = "Paused"
    override val okParaSeguir: String get() = "Press OK to keep watching"

    // Por qué se cambia de enlace.
    override val enlaceSinVideo: String get() = "This link doesn’t contain the video"
    override val enlaceNoResponde: String get() = "This link isn’t responding"
    override val enlaceNoArranca: String get() = "This link won’t start"
    override val enlaceNoFunciona: String get() = "This link doesn’t work"
    override val enlaceNoListo: String get() = "This link isn’t ready yet"
    override val allDebridPideAutorizacion: String get() = "AllDebrid needs your approval"
    override val enlaceDescartado: String get() = "Link hidden"

    override fun probandoElSiguiente(motivo: String, enlace: String): String = "$motivo. Trying the next one: $enlace"
    override fun eligeOtro(motivo: String): String = "$motivo. Choose another"
}
