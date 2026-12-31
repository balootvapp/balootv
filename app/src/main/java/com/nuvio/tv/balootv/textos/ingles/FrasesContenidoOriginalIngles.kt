package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenidoOriginal

/** Ver el contenido en versión original con la aplicación en inglés, con los subtítulos también en inglés. */
open class FrasesContenidoOriginalIngles : FrasesContenidoOriginal() {
    override val nombreAudio: String get() = "Original version"
    override val otrosIdiomas: String get() = "Other languages"
    override fun verMasEnlaces(n: Int): String =
        if (n == 1) "Show 1 more link, unconfirmed or in another language" else "Show $n more links, unconfirmed or in other languages"
    override val ocultarMasEnlaces: String get() = "Hide links that are unconfirmed or in other languages"

    // El aviso de que no está en versión original.
    override val noEncontrado: String get() = "Not found in $ORIGINAL"
    override val soloHayVersionEnLatino: String get() = "Only available in other languages"
    override val soloDoblajeLatino: String get() = "Your sources only have dubs, not $ORIGINAL."
    override val trasElEstreno: String get() = TRAS_EL_ESTRENO
    override fun sinAudio(reciente: Boolean): String = sinAudioEn(ORIGINAL, reciente)

    override val verEnVersionOriginal: String get() = "Watch in original version"
    override fun detalleVersionOriginal(idioma: String?): String = originalConSubtitulos(idioma, INGLES)

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO -> "No link confirms $ORIGINAL. “Unconfirmed” links may be dubbed."
        Motivo.SIN_CASTELLANO -> "No link is in $ORIGINAL."
        Motivo.SOLO_LATINO -> "There are only dubs. You can choose one of those links."
        Motivo.SOLO_NO_CACHEADO -> sinPrepararEn(ORIGINAL)
        Motivo.SIN_CALIDAD -> sinCalidadEn(ORIGINAL)
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmarEn(ORIGINAL)
        Motivo.AUN_EN_CINES -> EN_CINES
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Still in theaters"
        Motivo.SOLO_LATINO -> "Only in other languages"
        Motivo.SIN_CASTELLANO -> "No original version"
        Motivo.SIN_CALIDAD -> "Original version only below 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Original version not ready yet"
        Motivo.SOLO_DUDOSO -> "Not found in $ORIGINAL"
        Motivo.SOLO_SIN_CONFIRMAR -> "Unconfirmed links"
    }

    override val bienvenida: String get() = bienvenidaEn("their original version")

    // Ajustes.
    override val alPulsar: String get() = alPulsarEn(ORIGINAL)
    override val tamanoDeSubtitulos: String
        get() = "Text size of the subtitles, which are in $INGLES. Titles filmed in $INGLES only have them for parts in other languages."
    override val fuentesDeSubtitulos: String get() = fuentesDeSubtitulosEn(INGLES)
    override val enlacesApartados: String get() = enlacesOcultos(noEstaEnElIdioma)

    // La lista de enlaces y el reproductor.
    override val sinEnlacesTitulo: String get() = "No links in $ORIGINAL"
    override fun sinEnlacesTexto(reciente: Boolean): String = sinEnlacesEn(ORIGINAL, reciente)
    override val sinOtroEnlace: String get() = "No other link in $ORIGINAL works."
    override val cabeceraPanel: String get() = "In $ORIGINAL · 1080p or higher"
    override val noEstaEnElIdioma: String get() = "Not in $ORIGINAL"
    override val animePrimeroAudio: String get() = "Anime · 1080p or higher · in Japanese"
    override val animePrimeroSubtitulos: String get() = "Anime · 1080p or higher · $INGLES subtitles first"
    override val animeConSubtitulos: String get() = "Japanese · $INGLES subtitles"
    override val animeConDoblaje: String get() = "Japanese"

    override val buscando: String get() = "Finding $ORIGINAL…"
    override val noHaySubtitulos: String get() = "No $INGLES subtitles"
    override val noHaySubtitulosCompletos: String get() = "No full $INGLES subtitles"
    override fun hayPeroNoValen(n: Int, pero: String): String = "${if (n == 1) "There’s 1" else "There are $n"} in $INGLES, but $pero"
    override fun animeSinSubtitulos(esEpisodio: Boolean): String = "$noHaySubtitulos for ${episodioOPelicula(esEpisodio)}"

    // Por qué se cambia de enlace.
    override val enlaceEnOtroIdioma: String get() = "This link isn’t in $ORIGINAL"
    override val descartadoPorElIdioma: String get() = "Hidden for not being in $ORIGINAL"

    // «Audio del anime», que en versión original no se elige.
    override val animeDoblado: String get() = INGLES
    override val ayudaAnimeJapones: String get() = "With $INGLES subtitles"
    override val ayudaAnimeDoblado: String get() = AYUDA_ANIME_DOBLADO

    // Las pantallas de fuentes.
    override val guiaSubtitulos: String get() = guiaDeSubtitulosEn(INGLES)
    override val ordenSubtitulos: String get() = ordenDeSubtitulosEn(INGLES)
    override val explicacionFuenteDeEnlaces: String get() = fuenteDeEnlacesEn(ORIGINAL)
    override val explicacionFuenteDeSubtitulos: String get() = fuenteDeSubtitulosEn(INGLES)

    private companion object {
        const val ORIGINAL = "the original version"
        const val INGLES = "English"
    }
}
