package com.nuvio.tv.balootv.inicio

import kotlinx.serialization.Serializable
import java.time.LocalDate

/**
 * Una serie vista y las fechas de estreno de sus temporadas. [estrenos]: número de temporada de TMDB → fecha del
 * episodio 1, solo las que la tienen. [ultimaTemporadaVista]: la mayor con algún episodio visto; 0 si ninguna.
 */
@Serializable
data class SerieEstrenos(
    val titulo: Titulo,
    val ultimaTemporadaVista: Int,
    val estrenos: Map<Int, @Serializable(with = FechaIso::class) LocalDate>,
    /** El próximo episodio por salir; null si TMDB no lo sabe (o en lo guardado antes de la versión 5). */
    val proximo: ProximoEpisodio? = null,
)

/** Un episodio por salir, con la numeración de TMDB y su fecha de emisión original. */
@Serializable
data class ProximoEpisodio(val temporada: Int, val episodio: Int, @Serializable(with = FechaIso::class) val fecha: LocalDate)

/** El próximo episodio de una serie seguida, para la fila «Episodios de esta semana». */
data class EpisodioSemana(val titulo: Titulo, val proximo: ProximoEpisodio)

/** El estreno de la temporada [temporada] (numeración de TMDB) de una serie. */
@Serializable
data class Estreno(val titulo: Titulo, val temporada: Int, @Serializable(with = FechaIso::class) val fecha: LocalDate)

/**
 * Contrato con el móvil: la fila «Ya está aquí la temporada nueva», igual en el móvil y en la tele. Solo la
 * temporada siguiente a la última vista, estrenada en los últimos [Semillas.VENTANA_DIAS] días contando hoy; lo más
 * reciente primero. Copia de `Estrenos.kt` del móvil, sin los próximos estrenos, que la tele no
 * enseña. Casos en `compartido/temporadas.json`.
 */
object TemporadaNueva {
    fun calcular(series: List<SerieEstrenos>, hoy: LocalDate): List<Estreno> = series.mapNotNull { serie ->
        if (serie.ultimaTemporadaVista <= 0) return@mapNotNull null
        val siguiente = serie.ultimaTemporadaVista + 1
        serie.estrenos[siguiente]?.let { Estreno(serie.titulo, siguiente, it) }
    }.filter { it.fecha in hoy.minusDays(Semillas.VENTANA_DIAS - 1L)..hoy }.sortedByDescending { it.fecha }
}

/**
 * La fila «Episodios de esta semana»: los que salen de hoy a dentro de [DIAS] días, uno por serie, el más cercano primero y
 * [MAXIMO] como mucho. Solo de la última temporada vista o de la siguiente: una serie que se dejó hace años no se está siguiendo.
 */
object EpisodiosSemana {
    const val DIAS = 7L
    const val MAXIMO = 10

    fun calcular(series: List<SerieEstrenos>, hoy: LocalDate): List<EpisodioSemana> = series.mapNotNull { serie ->
        val p = serie.proximo ?: return@mapNotNull null
        val ultima = serie.ultimaTemporadaVista
        if (ultima <= 0 || p.temporada !in ultima..ultima + 1 || p.fecha !in hoy..hoy.plusDays(DIAS)) return@mapNotNull null
        EpisodioSemana(serie.titulo, p)
    }.sortedBy { it.proximo.fecha }.distinctBy { it.titulo.clave }.take(MAXIMO)
}
