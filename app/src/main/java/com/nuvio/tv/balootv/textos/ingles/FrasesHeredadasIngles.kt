package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesHeredadas

/**
 * El recurso en inglés (`values/strings.xml`) es el de Nuvio. Aquí van los que no siguen el glosario; los que ya valen quedan en
 * null y siguen con su recurso, que son [apartadoVideo], [belica], [suspense] y [thriller].
 */
open class FrasesHeredadasIngles : FrasesHeredadas() {
    override val atrasParaCerrar: String get() = "Press Back to close"
    override val atrasParaSalir: String get() = "Press Back again to exit"
    override val anadidoAMiLista: String get() = "Added to My list"
    override val sinAnadirAMiLista: String get() = "Couldn’t add it to My list"
    override val sinAnadirALaLista: String get() = "Couldn’t add it to the list"
    override val sinActualizarMiLista: String get() = "Couldn’t update My list"
    override val sinActualizarElEpisodio: String get() = "Couldn’t update the episode status"

    // Al preparar un enlace y en el reproductor.
    override val preparandoElVideo: String get() = "Preparing the video…"
    override val preparandoYoutube: String get() = "Preparing the YouTube video…"
    override val youtubeSinAbrir: String get() = "Couldn’t open this YouTube video."
    override val enlaceCaducado: String get() = "This link expired. Finding others…"
    override val enlaceCaducadoAlReproducir: String get() = "\n\nThe link expired. Choose another."
    override val enlaceRetirado: String get() = "\n\nThe link expired or no longer exists. Choose another."
    override val comprobandoElFormato: String get() = "Checking the format…"
    override val servicioSinPreparar: String
        get() = "Your service couldn’t prepare this link. Choose another or check your account in Settings › Services."
    override fun contenidoNoValido(codigo: String): String =
        "The link doesn’t contain a valid video. It may have expired.\n\nChoose another link. [$codigo]"
    override fun formatoNoAdmitido(codigo: String): String =
        "This device may not support the video format. Choose another link. [$codigo]"

    // Lo que dice Trakt de Mi lista y de las listas.
    override val traktHaFallado: String get() = "The Trakt request failed"
    override val sinCrearLaLista: String get() = "Couldn’t create the list"
    override val sinActualizarLaLista: String get() = "Couldn’t update the list"
    override val sinEliminarLaLista: String get() = "Couldn’t delete the list"
    override val sinOrdenarLasListas: String get() = "Couldn’t reorder the lists"
    override val sinPeliculasDeMiLista: String get() = "Couldn’t get the movies in My list"
    override val sinSeriesDeMiLista: String get() = "Couldn’t get the TV shows in My list"
    override val sinListasDeTrakt: String get() = "Couldn’t get your Trakt lists"
    override val sinTitulosDeLaLista: String get() = "Couldn’t get the titles in the list"
    override val sinQuitarDeMiLista: String get() = "Couldn’t remove it from My list"
    override val sinQuitarDeLaLista: String get() = "Couldn’t remove it from the list"
    override val traktCaducado: String get() = "Your Trakt session expired. Connect the account again"
    override val traktSinMasListas: String get() = "Your Trakt account has reached its list limit"
}
