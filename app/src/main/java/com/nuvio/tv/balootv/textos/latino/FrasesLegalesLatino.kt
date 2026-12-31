package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesLegales

/** Solo cambian cartel, nota y web. Lo que declara cada aviso es lo mismo, palabra por palabra. */
open class FrasesLegalesLatino : FrasesLegales() {
    override val tmdb: String
        get() = "Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica. Fichas, pósteres y fondos: The Movie Database (TMDB)."

    override val mdblist: String
        get() = "Las calificaciones de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los pósteres son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. " +
            "Los nombres y logotipos de los sitios son de sus dueños. Ninguno respalda ni certifica BalooTV."

    override val servicios: String
        get() = "Saltos de intro, resumen y créditos: IntroDB (introdb.app, datos con licencia ODbL) y, en el anime, " +
            "AniSkip (aniskip.com), ARM (arm.haglund.dev) y TheIntroDB (theintrodb.org). Episodios, premios y calificación de IMDb: Cinemeta, de Stremio (stremio.com). " +
            "Subtítulos externos: OpenSubtitles (opensubtitles.com). Avisos de contenido: api.tiffara.com. " +
            "Lo más visto: listas públicas de Trakt y TMDB. Los tráileres se abren en YouTube (youtube.com). " +
            "Ninguno respalda ni certifica BalooTV."
}
