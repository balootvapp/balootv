package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesLegales

/** El aviso de TMDB y el de Trakt van con las palabras exactas que pide cada uno. */
open class FrasesLegalesIngles : FrasesLegales() {
    override val codigo: String get() = "Source code: github.com/balootvapp/balootv"

    override val tmdb: String
        get() = "This product uses the TMDB API but is not endorsed or certified by TMDB. Details, posters, and backdrops: The Movie Database (TMDB)."

    override val trakt: String get() = "BalooTV uses Trakt but is not endorsed or certified by Trakt."

    override val simkl: String
        get() = "With SIMKL connected, your watch history and your list come from SIMKL (simkl.com), which does not endorse or certify BalooTV."

    override val anilist: String get() = "The Anime rows come from AniList (anilist.co), which does not endorse or certify BalooTV."

    override val mdblist: String
        get() = "The Rotten Tomatoes, Metacritic, Trakt, and Letterboxd ratings on posters are data from MDBList (mdblist.com), requested with each person’s own key. " +
            "Site names and logos belong to their owners. None of them endorse or certify BalooTV."

    override val servicios: String
        get() = "Skipping intros, recaps, and credits: IntroDB (introdb.app, data under the ODbL license) and, for anime, " +
            "AniSkip (aniskip.com), ARM (arm.haglund.dev), and TheIntroDB (theintrodb.org). Episodes, awards, and IMDb rating: Cinemeta, by Stremio (stremio.com). " +
            "External subtitles: OpenSubtitles (opensubtitles.com). Content warnings: api.tiffara.com. " +
            "Most watched: public lists from Trakt and TMDB. Trailers open in YouTube (youtube.com). " +
            "None of them endorse or certify BalooTV."

    override val letras: String
        get() = "Fonts: Inter (rsms.me/inter) and Oswald (The Oswald Project Authors), under the SIL Open Font License 1.1."
}
