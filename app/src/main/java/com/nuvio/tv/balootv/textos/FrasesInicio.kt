package com.nuvio.tv.balootv.textos

/** El Inicio: sus filas y las tarjetas de «Seguir viendo». */
open class FrasesInicio {
    open val seguirViendo: String get() = "Seguir viendo"
    open val temporadaNueva: String get() = "Temporada nueva disponible"
    open val episodiosDeLaSemana: String get() = "Episodios de esta semana"
    open val paraTi: String get() = "Para ti"
    open fun porqueViste(titulo: String): String = "Porque viste «$titulo»"
    open val masVistoSemana: String get() = "Lo más visto de la semana"
    open val masVistoMes: String get() = "Lo más visto del mes"
    open val imprescindibles: String get() = "Imprescindibles"

    /** La fila de temporada: [tema] es «Navidad», «Halloween»… */
    open fun peliculasDe(tema: String): String = "Películas de $tema"

    /** Encima de un cartel de «Episodios de esta semana»: el día y qué episodio sale. */
    open fun diaYEpisodio(dia: String, temporada: Int, episodio: Int): String = "$dia · T$temporada E$episodio"

    /** Lo que dice el icono de la tarjeta. */
    open val siguienteEpisodio: String get() = "Siguiente episodio"

    open fun detalleSiguiente(temporada: Int, episodio: Int): String = "T$temporada · E$episodio · Siguiente episodio"

    open val reintentar: String get() = "Reintentar"
    open val noSeHaPodidoQuitar: String get() = "No se ha podido quitar de Seguir viendo"
    open val traktNoHaOcultado: String get() = "Trakt no ha ocultado la serie"
}
