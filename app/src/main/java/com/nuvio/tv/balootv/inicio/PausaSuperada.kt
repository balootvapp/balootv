package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.domain.model.WatchProgress

/**
 * Un episodio a medias deja de mandar cuando después se ha visto ese mismo o uno posterior: con el 1 al 6 % de hace semanas y del 4 al 7
 * vistos luego, toca el 8. Si se deja a medias uno anterior después de haber visto los otros (se está volviendo a ver), manda él.
 */
object PausaSuperada {

    /** El último visto de una serie: el que decide cuál es el siguiente episodio. */
    data class Visto(val episodio: Pair<Int, Int>, val cuando: Long)

    fun es(pausa: Pair<Int, Int>, cuando: Long, visto: Visto?): Boolean =
        visto != null && visto.cuando > cuando && POR_ORDEN.compare(visto.episodio, pausa) >= 0

    /** [vistoDe]: el último visto de la serie con ese id, o null si no hay ninguno. Las películas no se tocan. */
    fun sin(pausas: List<WatchProgress>, vistoDe: (String) -> Visto?): List<WatchProgress> = pausas.filterNot { p ->
        val t = p.season
        val e = p.episode
        t != null && e != null && es(t to e, p.lastWatched, vistoDe(p.contentId))
    }

    /** De entre [vistos], el que decide: el más avanzado o, si se sigue por el último visto, el más reciente. Los especiales no cuentan. */
    fun elQueDecide(vistos: Map<Pair<Int, Int>, Long>, porElMasAvanzado: Boolean): Visto? {
        val normales = vistos.entries.filter { it.key.first > 0 }.map { Visto(it.key, it.value) }
        val avance = compareBy(POR_ORDEN, Visto::episodio)
        return normales.maxWithOrNull(if (porElMasAvanzado) avance.thenBy { it.cuando } else compareBy(Visto::cuando).then(avance))
    }

    private val POR_ORDEN = compareBy<Pair<Int, Int>>({ it.first }, { it.second })
}
