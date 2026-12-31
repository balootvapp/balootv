package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.reproductor.IdiomaPista
import com.nuvio.tv.balootv.reproductor.PistasAudio
import com.nuvio.tv.ui.screens.player.TrackInfo

/**
 * Las pistas de audio para ver el contenido en versión original. «Originales» son siempre grupos de
 * [IdiomaPista], el principal delante, y ninguno si no se sabe en qué se rodó: entonces ninguna pista vale más que otra y suena la que el fichero trae por defecto.
 */
internal object AudioOriginal {

    private fun comenta(nombre: String?): Boolean = nombre != null && PistasAudio.COMENTARIO.containsMatchIn(nombre)

    /**
     * Qué pista suena al empezar: la que se dice en el idioma original y no es un comentario ni una audiodescripción. Si ninguna
     * lo dice, la que no declara idioma en un enlace que prometía el original. Rodada en varios, primero el principal.
     */
    fun puesto(idioma: String?, nombre: String?, originales: List<String>, idiomaFuente: Idioma?): Int {
        if (originales.isEmpty() || comenta(nombre)) return 0
        return when (IdiomaPista.grupo(idioma)) {
            originales.first() -> 3
            in originales -> 2
            null -> if (idiomaFuente?.let(REGLAS_DEL_ENLACE) == Veredicto.BUENO) 1 else 0
            else -> 0
        }
    }

    /**
     * Sin saber el original, la pista que el fichero trae por defecto o la primera, que no sea de comentarios. Null si ya suena esa
     * o aún no suena ninguna.
     */
    fun porDefecto(pistas: List<TrackInfo>, actual: Int): Int? {
        if (actual !in pistas.indices) return null
        val valen = pistas.indices.filterNot { pistas[it].esComentario || comenta(pistas[it].name) }
        return (valen.firstOrNull { pistas[it].isDefault } ?: valen.firstOrNull())?.takeIf { it != actual }
    }

    /**
     * Lo que dicen todas las pistas juntas: true si está la original, false si todas dicen su idioma y ninguna lo es, y null si
     * queda alguna que no lo dice, si solo la hay de comentarios o si no se sabe el original. [sinDeclarar]: el inglés que dicen
     * puede ser solo que el fichero no dice ninguno. [comentarios]: los puestos de las que el fichero marca como tales, lo diga o no su nombre.
     */
    fun veredicto(pistas: List<Pair<String?, String?>>, originales: List<String>, sinDeclarar: Boolean, comentarios: Set<Int> = emptySet()): Boolean? {
        if (originales.isEmpty() || pistas.isEmpty() || sinDeclarar) return null
        val grupos = pistas.map { IdiomaPista.grupo(it.first) }
        return when {
            pistas.indices.any { grupos[it] in originales && it !in comentarios && !comenta(pistas[it].second) } -> true
            grupos.any { it == null || it in originales } -> null
            else -> false
        }
    }

    private val REGLAS_DEL_ENLACE: (Idioma) -> Veredicto? = ::veredictoOriginal
}

/** Qué se hace en versión original con un enlace: ahí los nombres de [Idioma] solo llevan el veredicto ([TablaIdioma]). */
internal fun veredictoOriginal(idioma: Idioma): Veredicto? = when (idioma) {
    Idioma.SIN_ESPANOL -> Veredicto.BUENO
    Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.RESERVA
    Idioma.DUDOSO -> Veredicto.EN_DUDA
    Idioma.LATINO -> Veredicto.FUERA
    Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
}
