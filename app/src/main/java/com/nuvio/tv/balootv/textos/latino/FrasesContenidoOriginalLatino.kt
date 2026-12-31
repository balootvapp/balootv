package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenidoOriginal

/** Ver el contenido en versión original con la aplicación en español latino: los subtítulos que valen son los de cualquier español. */
open class FrasesContenidoOriginalLatino : FrasesContenidoOriginal() {
    override val noEncontrado: String get() = "No se encontró en versión original"
    override val bienvenida: String
        get() = "Películas y series en versión original. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y agrega tus fuentes."

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmar("versión original")
        else -> super.porQueNoEmpieza(motivo)
    }

    override fun detalleVersionOriginal(idioma: String?): String =
        if (idioma != null) "$idioma · subtítulos en español" else "Subtítulos en español"

    override val tamanoDeSubtitulos: String
        get() = "Tamaño de la letra de los subtítulos, que son en español. Los títulos filmados en español solo los llevan en las partes en otro idioma."
    override val animePrimeroSubtitulos: String get() = "Anime · 1080p o más · primero con subtítulos en español"
    override val animeConSubtitulos: String get() = "Japonés · subtítulos en español"
    override val noHaySubtitulos: String get() = "No hay subtítulos en español"
    override val noHaySubtitulosCompletos: String get() = "No hay subtítulos completos en español"
    override fun animeSinSubtitulos(esEpisodio: Boolean): String =
        "No hay subtítulos en español para ${if (esEpisodio) "este episodio" else "esta película"}"
    override val ayudaAnimeJapones: String get() = "Con subtítulos en español"

    override val fuentesDeSubtitulos: String get() = deDondeSalenLosSubtitulos("español")
    override val guiaSubtitulos: String get() = guiaDeSubtitulos("español")
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("español latino")
    override val explicacionFuenteDeSubtitulos: String get() = subtitulosExternos("español")
}
