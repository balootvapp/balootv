package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.ficha.EscenaCreditos

/**
 * La escena poscréditos en el reproductor de películas (C6; la parte de la ficha es [EscenaCreditos]). No se sabe
 * cuándo empiezan los créditos: si TMDB dice que hay escena, el primer Atrás del último 10 % avisa antes de salir.
 * Sin datos, todo queda como en Nuvio.
 */
object Poscreditos {

    /** Segundos que se ve el aviso. */
    const val AVISO_S = 10

    /** Atrás en el último 10 % de una película con escena según TMDB: avisar antes de salir. */
    fun avisarAlSalir(posMs: Long, duracionMs: Long, tmdb: EscenaCreditos?): Boolean =
        tmdb != null && duracionMs > 0 && posMs >= duracionMs * 0.9

    fun textoAlSalir(tmdb: EscenaCreditos): String =
        "Tiene ${tmdb.texto.replaceFirstChar(Char::lowercase)}. Pulsa Atrás otra vez para salir"
}
