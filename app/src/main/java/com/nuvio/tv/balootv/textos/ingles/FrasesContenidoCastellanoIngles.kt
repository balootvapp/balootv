package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenido

/**
 * Ver el contenido en castellano con la aplicación en inglés, donde se llama «Spanish (Spain)» (`docs/voz.md`). Las variantes de
 * obra rodada en español no se escriben, porque en castellano remiten a las de siempre, que ya son estas.
 */
open class FrasesContenidoCastellanoIngles : FrasesContenido() {
    override val nombreAudio: String get() = ESPANA

    // El aviso de que no está en el idioma pedido.
    override val noEncontrado: String get() = "Not found in $ESPANA"
    override val soloHayVersionEnLatino: String get() = "Only available in $LATINOAMERICA"
    override val soloDoblajeLatino: String get() = "Your sources only have a dub in $LATINOAMERICA, not in $ESPANA."
    override val trasElEstreno: String get() = TRAS_EL_ESTRENO
    override fun sinAudio(reciente: Boolean): String = sinAudioEn(ESPANA, reciente)

    override val verEnVersionOriginal: String get() = "Watch in original version"
    override fun detalleVersionOriginal(idioma: String?): String = originalConSubtitulos(idioma, ESPANA)

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO ->
            "No link confirms $ESPANA. “Unconfirmed” links may be in $ESPANA, in $LATINOAMERICA, or only have subtitles."
        Motivo.SIN_CASTELLANO -> ELIGE_ORIGINAL
        Motivo.SOLO_LATINO -> "There’s only a dub in $LATINOAMERICA, which isn’t shown. $ELIGE_ORIGINAL"
        Motivo.SOLO_NO_CACHEADO -> sinPrepararEn(ESPANA)
        Motivo.SIN_CALIDAD -> sinCalidadEn(ESPANA)
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmarEn(ESPANA)
        Motivo.AUN_EN_CINES -> EN_CINES
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Still in theaters"
        Motivo.SOLO_LATINO -> "Only in $LATAM"
        Motivo.SIN_CASTELLANO -> "No $ESPANA audio"
        Motivo.SIN_CALIDAD -> "$ESPANA only below 1080p"
        Motivo.SOLO_NO_CACHEADO -> "$ESPANA not ready yet"
        Motivo.SOLO_DUDOSO -> "Not found in $ESPANA"
        Motivo.SOLO_SIN_CONFIRMAR -> "Unconfirmed links"
    }

    override val bienvenida: String get() = bienvenidaEn(ESPANA)

    // Ajustes.
    override val alPulsar: String get() = alPulsarEn(ESPANA)
    override val tamanoDeSubtitulos: String get() = tamanoDeSubtitulosEn(ESPANA)
    override val fuentesDeSubtitulos: String get() = fuentesDeSubtitulosEn(ESPANA)
    override val enlacesApartados: String get() = enlacesOcultos(noEstaEnElIdioma)

    // La lista de enlaces y el reproductor.
    override val sinEnlacesTitulo: String get() = "No links in $ESPANA"
    override fun sinEnlacesTexto(reciente: Boolean): String = sinEnlacesEn(ESPANA, reciente)
    override val sinOtroEnlace: String get() = "No other link in $ESPANA works."
    override val cabeceraPanel: String get() = "In $ESPANA · 1080p or higher"
    override val noEstaEnElIdioma: String get() = "Not in $ESPANA"
    override val animePrimeroAudio: String get() = "Anime · 1080p or higher · $ESPANA audio first"
    override val animePrimeroSubtitulos: String get() = "Anime · 1080p or higher · $ESPANA subtitles first"
    override val animeConSubtitulos: String get() = "Japanese · $ESPANA subtitles"
    override val animeConDoblaje: String get() = "Japanese and $ESPANA"

    override val buscando: String get() = "Finding links in $ESPANA…"
    override val noHaySubtitulos: String get() = "No $ESPANA subtitles"
    override val noHaySubtitulosCompletos: String get() = "No full $ESPANA subtitles"
    override fun hayPeroNoValen(n: Int, pero: String): String = "${if (n == 1) "There’s 1" else "There are $n"} in Spanish, but $pero"
    override fun animeSinSubtitulos(esEpisodio: Boolean): String = "$noHaySubtitulos for ${episodioOPelicula(esEpisodio)}"

    // Por qué se cambia de enlace.
    override val enlaceEnOtroIdioma: String get() = "This link isn’t in $ESPANA"
    override val descartadoPorElIdioma: String get() = "Hidden for not being in $ESPANA"

    // «Audio del anime».
    override val animeDoblado: String get() = ESPANA
    override val ayudaAnimeJapones: String get() = "With $ESPANA subtitles"
    override val ayudaAnimeDoblado: String get() = AYUDA_ANIME_DOBLADO

    // Las pantallas de fuentes.
    override val guiaSubtitulos: String get() = guiaDeSubtitulosEn(ESPANA)
    override val ordenSubtitulos: String get() = ordenDeSubtitulosEn(ESPANA)
    override val explicacionFuenteDeEnlaces: String get() = fuenteDeEnlacesEn(ESPANA)
    override val explicacionFuenteDeSubtitulos: String get() = fuenteDeSubtitulosEn(ESPANA)
}

// Cómo se llama cada español en una frase; LATAM, donde el nombre entero no cabe.
internal const val ESPANA = "Spanish (Spain)"
internal const val LATINOAMERICA = "Spanish (Latin America)"
internal const val LATAM = "Spanish (LatAm)"

// Lo que se dice igual para los dos contenidos salvo el idioma que se busca, que es el dato.
internal const val TRAS_EL_ESTRENO = "It’s usually available a few weeks after release."
internal const val ELIGE_ORIGINAL = "You can choose a link in the original version."
internal const val EN_CINES = "This movie is only in theaters. These links may be for another movie or a recording made in a theater."
internal const val AYUDA_ANIME_DOBLADO = "Dubbed if there’s a dub and, if not, in Japanese with subtitles"

private fun siEsReciente(reciente: Boolean) = if (reciente) " $TRAS_EL_ESTRENO" else ""

internal fun episodioOPelicula(esEpisodio: Boolean): String = if (esEpisodio) "this episode" else "this movie"

internal fun sinAudioEn(idioma: String, reciente: Boolean): String =
    "Your sources have no audio in $idioma at 1080p or higher." + siEsReciente(reciente)

internal fun sinEnlacesEn(idioma: String, reciente: Boolean): String =
    "Nothing in $idioma at 1080p or higher for this title." + siEsReciente(reciente)

internal fun originalConSubtitulos(idioma: String?, subtitulos: String): String =
    if (idioma != null) "$idioma · $subtitulos subtitles" else "$subtitulos subtitles"

internal fun sinPrepararEn(idioma: String): String =
    "There are 1080p links in $idioma, but no service has them ready. “Not ready yet” links take a few minutes to become available."

internal fun sinCalidadEn(idioma: String): String =
    "There are only unconfirmed links in $idioma below 1080p, which aren’t shown."

internal fun sinConfirmarEn(idioma: String): String =
    "There are links in $idioma, but their names don’t confirm that they’re for this title. Check the title and year before choosing one."

internal fun bienvenidaEn(idioma: String): String =
    "Movies and TV shows in $idioma. In three steps, connect your service if your sources need it, connect Trakt or SIMKL if you use one, and add your sources."

internal fun alPulsarEn(idioma: String): String =
    "Automatic plays the best link in $idioma and, if it fails, the next one. Always ask shows the links so you can choose."

internal fun tamanoDeSubtitulosEn(idioma: String): String = "Text size of the subtitles, which are always in $idioma."

internal fun fuentesDeSubtitulosEn(idioma: String): String =
    "Where subtitles come from when the video doesn’t include them in $idioma. BalooTV includes one source, and you can add others."

/** [noEsta]: el botón con el que se quitaron, escrito igual. */
internal fun enlacesOcultos(noEsta: String): String =
    "Shows the links you hid with “Wrong title” or “$noEsta” again. Links hidden automatically or in earlier versions stay hidden."

internal fun guiaDeSubtitulosEn(idioma: String): String =
    "When the video doesn’t include subtitles in $idioma, BalooTV looks for them in these sources. " +
        "To add one, scan the code with your phone and paste the address from its website " +
        "(it ends in manifest.json). Some ask you to get a free key on their website first. " +
        "Only the subtitles from these sources are used, and at least one always stays."

internal fun ordenDeSubtitulosEn(idioma: String): String =
    "They’re checked in this order. Between two subtitles of the same quality, the one higher up is chosen. " +
        "Subtitles in $idioma and those that match the video always come first."

internal fun fuenteDeEnlacesEn(idioma: String): String =
    "Offers links. BalooTV sorts them and only chooses the ones in $idioma."

internal fun fuenteDeSubtitulosEn(idioma: String): String =
    "External subtitles for when the video doesn’t include them in $idioma."
