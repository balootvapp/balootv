package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.textos.Frases

data class AvisoAnimeSinSubs(val cabecera: String, val titulo: String, val texto: String)

/**
 * Aviso "No hay subtítulos en castellano" del anime, o en el idioma que se busque. Buscando castellano no ofrece los latinos,
 * que no se enseñan (regla común); buscando latino vale cualquier español, así que solo sale si no hay ninguno. En versión original son los
 * del idioma de la aplicación.
 */
object AvisoAnime {

    fun de(cabecera: String, esEpisodio: Boolean): AvisoAnimeSinSubs = AvisoAnimeSinSubs(
        cabecera = Frases.reproductor.cabeceraJapones(cabecera),
        titulo = Frases.contenido.animeSinSubtitulos(esEpisodio),
        texto = Frases.reproductor.animeSinSubsTexto(esEpisodio),
    )
}
