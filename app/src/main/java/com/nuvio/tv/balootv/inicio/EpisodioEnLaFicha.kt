package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.episodios.NumeracionTmdb
import java.time.LocalDate

/**
 * Cuál es en la ficha (Cinemeta) un episodio de TMDB, y qué día sale allí. Los dos catálogos no siempre reparten igual las
 * temporadas; los casa [NumeracionTmdb], la misma regla que los nombres y las imágenes, y la fecha tiene la última palabra, porque a
 * Anatomía de Grey le salía el T23 E7 con el día del T23 E1. Como en Samsung, LG e iOS (`diaDeAqui`).
 */
object EpisodioEnLaFicha {
    /**
     * De [episodios] (los de la ficha), el que en TMDB es [deTmdb] y en su país sale el [fecha]; [recuento] son los episodios de
     * cada temporada en TMDB. Vale el casado o, si no, el de su mismo número, si sale como mucho un día antes o después.
     * Si no cuadra ninguno, va el casado sin día (manda el de TMDB). Null si la ficha no lo tiene.
     */
    fun de(episodios: List<EpisodioFicha>, recuento: Map<Int, Int>, deTmdb: Pair<Int, Int>, fecha: LocalDate): EpisodioFicha? {
        fun buscar(numero: Pair<Int, Int>?) = episodios.firstOrNull { it.temporada to it.episodio == numero }
        val casado = buscar(NumeracionTmdb.deLaFicha(episodios.map { it.temporada to it.episodio }, recuento.filterValues { it > 0 }, deTmdb))
        val mismoNumero = buscar(deTmdb)
        val cerca = fecha.minusDays(1)..fecha.plusDays(1)
        return listOfNotNull(casado, mismoNumero).firstOrNull { it.fecha != null && it.fecha in cerca }
            ?: (casado ?: mismoNumero)?.copy(fecha = null)
    }
}
