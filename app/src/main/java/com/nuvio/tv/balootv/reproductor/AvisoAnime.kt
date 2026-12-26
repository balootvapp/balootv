package com.nuvio.tv.balootv.reproductor

data class AvisoAnimeSinSubs(val cabecera: String, val titulo: String, val texto: String)

/**
 * Aviso "No hay subtítulos en castellano" del anime. No ofrece subtítulos latinos: lo latino no se
 * enseña en ninguna app (regla común).
 */
object AvisoAnime {

    fun de(cabecera: String, esEpisodio: Boolean): AvisoAnimeSinSubs {
        val que = if (esEpisodio) "este episodio" else "esta película"
        val la = if (esEpisodio) "lo" else "la"
        return AvisoAnimeSinSubs(
            cabecera = "$cabecera · Japonés",
            titulo = "No hay subtítulos en castellano para $que",
            texto = "Puedes ver$la sin subtítulos o dejar$la para más tarde.",
        )
    }
}
