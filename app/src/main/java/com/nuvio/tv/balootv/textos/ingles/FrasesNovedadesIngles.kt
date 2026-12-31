package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesNovedades

open class FrasesNovedadesIngles : FrasesNovedades() {
    override fun cabecera(version: String): String = "What’s new in BalooTV $version"
    override val siguiente: String get() = "Next"
    override val entendido: String get() = "Got it"

    // La 1.4.0.
    override val plataformasTitulo: String get() = "Now available on iOS, Samsung, and LG"
    override val plataformasLinea: String get() = "See how to install BalooTV on each one at balootv.com."

    override val idiomasTitulo: String get() = "Choose your languages"
    override val idiomasLinea: String get() = "In Settings › Language, one for the app and another for the content."

    override val personajeTitulo: String get() = "The character each actor plays"
    override val personajeLinea: String get() = "On the details page, it appears under each name."

    override val dejarTitulo: String get() = "Unfollow a show"
    override val dejarLinea: String get() = "Press and hold OK on it in “Episodes this week”, on Home."

    override val subtitulosTitulo: String get() = "Subtitles that fix themselves"
    override val subtitulosLinea: String get() = "External subtitles that run early or late are adjusted when playback starts."

    override val historialTitulo: String get() = "History"
    override val historialLinea: String get() = "Everything you’ve watched, by month, in My list › History. With your Trakt account."
}
