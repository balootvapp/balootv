package com.nuvio.tv.balootv.textos

/**
 * Los avisos legales y los créditos de «Créditos y licencias». Al traducir no se retocan sin mirar antes lo que pide cada
 * servicio: varios exigen su aviso con sus palabras.
 */
open class FrasesLegales {
    /** Dónde está el código de BalooTV (GPL-3.0 obliga a ofrecerlo). */
    open val codigo: String get() = "Código: github.com/balootvapp/balootv"

    /** Atribución que exige TMDB. */
    open val tmdb: String
        get() = "Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica. Fichas, carteles y fondos: The Movie Database (TMDB)."

    /** El aviso que Trakt pide a las apps que usan su API. */
    open val trakt: String get() = "BalooTV usa Trakt, pero no está avalada ni certificada por Trakt."

    /** La frase exacta que pide Trakt, en inglés en todos los idiomas. */
    open val traktEnIngles: String get() = "BalooTV uses Trakt but is not endorsed or certified by Trakt."

    /** SIMKL pide decir de dónde vienen sus datos (https://api.simkl.org, reglas de la API: pie o «Acerca de»). */
    open val simkl: String
        get() = "Con SIMKL vinculado, lo visto y tu lista vienen de SIMKL (simkl.com), que no respalda ni certifica BalooTV."

    /** De dónde salen las filas de Anime (su API pública pide nombrarla). */
    open val anilist: String get() = "Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV."

    /** MDBList pide decir de dónde vienen los datos; las webs, cada una con su nombre. */
    open val mdblist: String
        get() = "Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd en los carteles son datos de MDBList (mdblist.com) y se piden con la clave de cada persona. " +
            "Los nombres y logotipos de las webs son de sus dueños. Ninguna respalda ni certifica BalooTV."

    /** Los demás servicios públicos a los que se conecta la app (la lista completa y qué se les envía, en LEGAL.md). */
    open val servicios: String
        get() = "Saltos de intro, resumen y créditos: IntroDB (introdb.app, datos con licencia ODbL) y, en el anime, " +
            "AniSkip (aniskip.com), ARM (arm.haglund.dev) y TheIntroDB (theintrodb.org). Episodios, premios y nota de IMDb: Cinemeta, de Stremio (stremio.com). " +
            "Subtítulos externos: OpenSubtitles (opensubtitles.com). Avisos de contenido: api.tiffara.com. " +
            "Lo más visto: listas públicas de Trakt y TMDB. Los tráileres se abren en YouTube (youtube.com). " +
            "Ninguno respalda ni certifica BalooTV."

    /** Las letras de la app y su licencia (detalle en NOTICE.md). */
    open val letras: String
        get() = "Letras: Inter (rsms.me/inter) y Oswald (The Oswald Project Authors), con licencia SIL Open Font License 1.1."
}
