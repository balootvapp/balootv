package com.nuvio.tv.balootv.episodios

import kotlin.math.abs

/**
 * Pasa la numeración de episodios de la ficha (la de Cinemeta) a la de TMDB: para pedirle a TMDB los textos en castellano y las
 * imágenes, y para saber cuál es en la ficha un episodio que TMDB dice que sale. Casi siempre es la misma; donde TMDB reparte los
 * episodios en otras temporadas (DAN DA DAN: Cinemeta 12 + 12 + 1, TMDB una de 24), se casan por posición. Es la regla de Samsung, LG e
 * iOS (`balootv-web\src\motor\catalogo\numeracion.ts`, `6d97f63`), con sus mismos casos en `NumeracionTmdbTest`.
 */
object NumeracionTmdb {

    /** Lo más que puede cambiar una temporada de un catálogo a otro sin ser otro reparto: finales dobles y alguno que solo cuenta uno. */
    private const val OTRO_RECUENTO = 3

    /**
     * Cada episodio de [episodios] (temporada, número) con el suyo de TMDB, a partir de cuántos episodios tiene cada
     * temporada en TMDB ([recuentoTmdb]). Las temporadas que cuadran casan por número; las demás, entre ellas por posición, o por
     * número si solo cambia el recuento ([soloRecuento]). Así un piloto doble en una temporada no descoloca las otras. Los especiales
     * (temporada 0) y lo que TMDB no tiene se quedan fuera.
     */
    fun traducir(episodios: List<Pair<Int, Int>>, recuentoTmdb: Map<Int, Int>): Map<Pair<Int, Int>, Pair<Int, Int>> {
        val normales = episodios.filter { it.first > 0 }.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        val recuento = recuentoTmdb.filter { (t, cuantos) -> t > 0 && cuantos > 0 }.toSortedMap()
        if (normales.isEmpty() || recuento.isEmpty()) return emptyMap()
        val propio = normales.groupingBy { it.first }.eachCount()
        val cambiaElRecuento = soloRecuento(propio, recuento)
        fun igual(t: Int) = t in cambiaElRecuento || propio[t] == recuento[t]
        val deTmdb = recuento.filterKeys { !igual(it) }.flatMap { (t, cuantos) -> (1..cuantos).map { t to it } }
        return buildMap {
            normales.filter { igual(it.first) && (it.first !in cambiaElRecuento || it.second <= recuento.getValue(it.first)) }.forEach { put(it, it) }
            normales.filterNot { igual(it.first) }.zip(deTmdb).forEach { (suyo, alli) -> put(suyo, alli) }
        }
    }

    /** Al revés que [traducir]: el episodio de [episodios] que en TMDB es [deTmdb]; null si la ficha no lo tiene. */
    fun deLaFicha(episodios: List<Pair<Int, Int>>, recuentoTmdb: Map<Int, Int>, deTmdb: Pair<Int, Int>): Pair<Int, Int>? =
        traducir(episodios, recuentoTmdb).entries.firstOrNull { it.value == deTmdb }?.key

    /**
     * Las temporadas en las que solo cambia cuántos episodios cuenta cada catálogo: un final doble, o los que uno ya anuncia y el otro no.
     * No es otro reparto, y por posición cada diferencia descolocaría todas las de detrás. Tienen que llamarse igual en los dos y
     * cambiar en pocos; a la última, que puede estar en emisión, le pueden faltar los que sean. Se miran por tramos seguidos: si entre
     * las de un tramo suman lo mismo, lo que le falta a una lo tiene la de al lado, y eso sí es otro reparto.
     */
    private fun soloRecuento(propio: Map<Int, Int>, recuento: Map<Int, Int>): Set<Int> {
        if (propio.keys != recuento.keys) return emptySet()
        val temporadas = recuento.keys.sorted()
        val deMas = temporadas.map { propio.getValue(it) - recuento.getValue(it) }
        // Si no cuadra ninguna, no hay de qué fiarse.
        if (0 !in deMas) return emptySet()
        val salida = mutableSetOf<Int>()
        var i = 0
        while (i < temporadas.size) {
            var fin = i
            while (fin < temporadas.size && deMas[fin] != 0) fin++
            val tramo = i until fin
            val pocos = tramo.all { it == temporadas.lastIndex || abs(deMas[it]) <= OTRO_RECUENTO }
            if (pocos && tramo.sumOf { deMas[it] } != 0) tramo.mapTo(salida) { temporadas[it] }
            i = fin + 1
        }
        return salida
    }
}
