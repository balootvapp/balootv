package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesInicio

open class FrasesInicioIngles : FrasesInicio() {
    override val seguirViendo: String get() = "Continue watching"
    override val temporadaNueva: String get() = "New season available"
    override val episodiosDeLaSemana: String get() = "Episodes this week"
    override val paraTi: String get() = "For you"
    override fun porqueViste(titulo: String): String = "Because you watched “$titulo”"
    override val masVistoSemana: String get() = "Most watched this week"
    override val masVistoMes: String get() = "Most watched this month"
    override val imprescindibles: String get() = "Must-see"

    /** «Christmas movies». */
    override fun peliculasDe(tema: String): String = "$tema movies"

    override fun diaYEpisodio(dia: String, temporada: Int, episodio: Int): String = "$dia · S$temporada E$episodio"

    override val siguienteEpisodio: String get() = "Next episode"

    override fun detalleSiguiente(temporada: Int, episodio: Int): String = "S$temporada E$episodio · Next episode"

    override val reintentar: String get() = "Try again"
    override val noSeHaPodidoQuitar: String get() = "Couldn’t remove it from Continue watching"
    override val traktNoHaOcultado: String get() = "Trakt didn’t hide the show"
}
