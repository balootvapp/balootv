package com.nuvio.tv.balootv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.MetaPreview

/**
 * Qué títulos están ya en Mi lista, para marcarlos en los carteles de Inicio, Películas, Series y Buscar.
 *
 * Se calcula una vez cada vez que cambia la biblioteca de la cuenta (Trakt o SIMKL) y los carteles solo preguntan si
 * su título está en el conjunto ([contiene]): nunca una consulta por cartel. Cuenta lo que enseña Mi lista: la lista
 * de seguimiento (en SIMKL, «Pendientes») y las listas personales. Sin cuenta vinculada no se marca nada: la
 * biblioteca de la tele no es una lista que se elija.
 */
object EnTuLista {
    /** Las claves de lo que hay en Mi lista ahora; la escribe la aplicación al arrancar y la leen los carteles. */
    var actual: Set<String> by mutableStateOf(emptySet())

    /** Las claves de [entradas] que están en alguna lista de Mi lista, con su tipo: el mismo id de TMDB es una película y una serie distintas. */
    fun claves(modo: LibrarySourceMode, entradas: List<LibraryEntry>, pestanas: List<LibraryListTab>): Set<String> {
        if (modo == LibrarySourceMode.LOCAL) return emptySet()
        val listas = pestanas.filter { it.type == LibraryListTab.Type.WATCHLIST || it.type == LibraryListTab.Type.PERSONAL }
            .map { it.key }.toSet()
        if (listas.isEmpty()) return emptySet()
        return entradas.filter { e -> e.listKeys.any(listas::contains) }.flatMapTo(HashSet()) { e ->
            val pelicula = e.type.equals("movie", ignoreCase = true)
            listOfNotNull(e.id, e.imdbId, e.tmdbId?.let { "tmdb:$it" }).filter { it.isNotBlank() }.map { clave(pelicula, it) }
        }
    }

    /** ¿Está [item] en [claves]? Por su id (TMDB en los catálogos de BalooTV) o por el de IMDb. */
    fun contiene(claves: Set<String>, item: MetaPreview): Boolean {
        if (claves.isEmpty()) return false
        val pelicula = item.apiType.equals("movie", ignoreCase = true)
        return clave(pelicula, item.id) in claves || item.imdbId?.let { clave(pelicula, it) in claves } == true
    }

    private fun clave(pelicula: Boolean, id: String) = (if (pelicula) "p:" else "s:") + id
}
