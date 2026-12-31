package com.nuvio.tv.balootv.ficha

import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.data.remote.api.TmdbCollectionPart
import java.time.LocalDate

/**
 * La saga de la ficha de película (contrato C5, igual en el móvil; casos en compartido/sagas.json): las partes de la
 * colección de TMDB ya estrenadas (la de hoy cuenta), por fecha de estreno y, si empatan, por id. La película abierta
 * va en su sitio y las partes sin cartel se quedan. Con menos de dos no hay fila.
 */
object Saga {
    fun partes(partes: List<TmdbCollectionPart>, hoy: LocalDate): List<TmdbCollectionPart> {
        val estrenadas = partes
            .mapNotNull { p -> estreno(p.releaseDate)?.takeIf { !it.isAfter(hoy) }?.let { p to it } }
            .sortedWith(compareBy({ it.second }, { it.first.id }))
            .map { it.first }
        return if (estrenadas.size >= 2) estrenadas else emptyList()
    }

    /** El nombre de la colección como llega de TMDB, sin los espacios de más que a veces trae («Xxx (Yyy)  - Colección»). */
    fun titulo(nombre: String?): String = nombre?.trim()?.replace(ESPACIOS, " ")?.takeIf { it.isNotEmpty() } ?: Frases.ficha.laSaga

    private val ESPACIOS = Regex("\\s+")

    private fun estreno(fecha: String?): LocalDate? =
        fecha?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
}
