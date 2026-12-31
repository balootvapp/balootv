package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenidoLatino

/**
 * Ver el contenido en español latino con la aplicación en inglés. Los subtítulos se dicen «Spanish» a secas, porque sin los latinos valen
 * los de España.
 */
open class FrasesContenidoLatinoIngles : FrasesContenidoLatino() {
    override val nombreAudio: String get() = LATAM

    // El aviso de que no está en el idioma pedido. Aquí el otro español es el de España.
    override val noEncontrado: String get() = "Not found in $LATINOAMERICA"
    override val soloHayVersionEnLatino: String get() = "Only available in $ESPANA"
    override val soloDoblajeLatino: String get() = "Your sources only have a dub in $ESPANA, not in $LATINOAMERICA."
    override val trasElEstreno: String get() = TRAS_EL_ESTRENO
    override fun sinAudio(reciente: Boolean): String = sinAudioEn(LATINOAMERICA, reciente)

    // Lo mismo de una obra rodada en español, donde vale cualquier audio español.
    override val noEncontradoRodadaEnEspanol: String get() = "Not found in $ESPANOL"
    override fun sinAudioRodadaEnEspanol(reciente: Boolean): String = sinAudioEn(ESPANOL, reciente)
    override val sinEnlacesTituloRodadaEnEspanol: String get() = "No links in $ESPANOL"
    override fun sinEnlacesTextoRodadaEnEspanol(reciente: Boolean): String = sinEnlacesEn(ESPANOL, reciente)
    override val cabeceraPanelRodadaEnEspanol: String get() = "In $ESPANOL · 1080p or higher"
    override val sinOtroEnlaceRodadaEnEspanol: String get() = "No other link in $ESPANOL works."
    override val noEstaEnElIdiomaRodadaEnEspanol: String get() = "Not in $ESPANOL"
    override val buscandoRodadaEnEspanol: String get() = "Finding links in $ESPANOL…"
    override val enlaceEnOtroIdiomaRodadaEnEspanol: String get() = "This link isn’t in $ESPANOL"
    override val descartadoPorElIdiomaRodadaEnEspanol: String get() = "Hidden for not being in $ESPANOL"

    override fun porQueNoEmpiezaRodadaEnEspanol(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO -> "No link confirms $ESPANOL. “Unconfirmed” links may be in another language or only have subtitles."
        Motivo.SOLO_NO_CACHEADO -> sinPrepararEn(ESPANOL)
        Motivo.SIN_CALIDAD -> sinCalidadEn(ESPANOL)
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmarEn(ESPANOL)
        Motivo.SIN_CASTELLANO, Motivo.SOLO_LATINO, Motivo.AUN_EN_CINES -> porQueNoEmpieza(motivo)
    }

    override fun porQueNoEmpiezaCortoRodadaEnEspanol(motivo: Motivo): String = when (motivo) {
        Motivo.SIN_CASTELLANO -> "No $ESPANOL audio"
        Motivo.SIN_CALIDAD -> "$ESPANOL only below 1080p"
        Motivo.SOLO_NO_CACHEADO -> "$ESPANOL not ready yet"
        Motivo.SOLO_DUDOSO -> "Not found in $ESPANOL"
        Motivo.SOLO_LATINO, Motivo.AUN_EN_CINES, Motivo.SOLO_SIN_CONFIRMAR -> porQueNoEmpiezaCorto(motivo)
    }

    override val verEnVersionOriginal: String get() = "Watch in original version"
    override fun detalleVersionOriginal(idioma: String?): String = originalConSubtitulos(idioma, ESPANOL)

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO ->
            "No link confirms $LATINOAMERICA. “Unconfirmed” links may be in $LATINOAMERICA, in $ESPANA, or only have subtitles."
        Motivo.SIN_CASTELLANO -> ELIGE_ORIGINAL
        Motivo.SOLO_LATINO -> "There’s only a dub in $ESPANA. You can choose one of those links."
        Motivo.SOLO_NO_CACHEADO -> sinPrepararEn(LATINOAMERICA)
        Motivo.SIN_CALIDAD -> sinCalidadEn(LATINOAMERICA)
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmarEn(LATINOAMERICA)
        Motivo.AUN_EN_CINES -> EN_CINES
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Still in theaters"
        Motivo.SOLO_LATINO -> "Only in $ESPANA"
        Motivo.SIN_CASTELLANO -> "No $LATAM audio"
        Motivo.SIN_CALIDAD -> "$LATAM only below 1080p"
        Motivo.SOLO_NO_CACHEADO -> "$LATAM not ready yet"
        Motivo.SOLO_DUDOSO -> "Not found in $LATAM"
        Motivo.SOLO_SIN_CONFIRMAR -> "Unconfirmed links"
    }

    override val bienvenida: String get() = bienvenidaEn(LATINOAMERICA)

    // Ajustes.
    override val alPulsar: String get() = alPulsarEn(LATINOAMERICA)
    override val tamanoDeSubtitulos: String get() = tamanoDeSubtitulosEn(ESPANOL)
    override val fuentesDeSubtitulos: String get() = fuentesDeSubtitulosEn(ESPANOL)
    override val enlacesApartados: String get() = enlacesOcultos(noEstaEnElIdioma)

    // La lista de enlaces y el reproductor.
    override val sinEnlacesTitulo: String get() = "No links in $LATINOAMERICA"
    override fun sinEnlacesTexto(reciente: Boolean): String = sinEnlacesEn(LATINOAMERICA, reciente)
    override val sinOtroEnlace: String get() = "No other link in $LATINOAMERICA works."
    override val cabeceraPanel: String get() = "In $LATINOAMERICA · 1080p or higher"
    override val noEstaEnElIdioma: String get() = "Not in $LATAM"
    override val animePrimeroAudio: String get() = "Anime · 1080p or higher · $LATAM audio first"
    override val animePrimeroSubtitulos: String get() = "Anime · 1080p or higher · $ESPANOL subtitles first"
    override val animeConSubtitulos: String get() = "Japanese · $ESPANOL subtitles"
    override val animeConDoblaje: String get() = "Japanese and $LATAM"

    override val buscando: String get() = "Finding links in $LATINOAMERICA…"
    override val noHaySubtitulos: String get() = "No $ESPANOL subtitles"
    override val noHaySubtitulosCompletos: String get() = "No full $ESPANOL subtitles"
    override fun hayPeroNoValen(n: Int, pero: String): String = "${if (n == 1) "There’s 1" else "There are $n"} in $ESPANOL, but $pero"
    override fun animeSinSubtitulos(esEpisodio: Boolean): String = "$noHaySubtitulos for ${episodioOPelicula(esEpisodio)}"

    // Por qué se cambia de enlace.
    override val enlaceEnOtroIdioma: String get() = "This link isn’t in $LATINOAMERICA"
    override val descartadoPorElIdioma: String get() = "Hidden for not being in $LATINOAMERICA"

    // «Audio del anime».
    override val animeDoblado: String get() = LATAM
    override val ayudaAnimeJapones: String get() = "With $ESPANOL subtitles"
    override val ayudaAnimeDoblado: String get() = AYUDA_ANIME_DOBLADO

    // Las pantallas de fuentes.
    override val guiaSubtitulos: String get() = guiaDeSubtitulosEn(ESPANOL)
    override val ordenSubtitulos: String get() = ordenDeSubtitulosEn(LATINOAMERICA)
    override val explicacionFuenteDeEnlaces: String get() = fuenteDeEnlacesEn(LATINOAMERICA)
    override val explicacionFuenteDeSubtitulos: String get() = fuenteDeSubtitulosEn(ESPANOL)

    private companion object {
        const val ESPANOL = "Spanish"
    }
}
