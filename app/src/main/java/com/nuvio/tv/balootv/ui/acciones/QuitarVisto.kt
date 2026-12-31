package com.nuvio.tv.balootv.ui.acciones

import com.nuvio.tv.domain.model.MetaPreview

/** Dónde está la fila del cartel que se marca como visto. */
enum class DondeVisto {
    /** Las filas de ideas del Inicio: lo visto, y una serie ya empezada, no es una idea. */
    IDEAS,
    /** Películas, Series, Anime y la fila de temporada del Inicio: según «Ocultar lo ya visto». */
    PESTANA,
    /** «Temporada nueva disponible», «Episodios de esta semana», Buscar, Mi lista, la saga y la persona: ahí lo visto se enseña. */
    NUNCA,
}

/** Los ids de una fila en pantalla, en su orden. */
data class FilaDeIds(val clave: String, val ids: List<String>)

/** A dónde va el foco cuando se quita el cartel que lo tiene. */
sealed interface FocoTrasQuitar {
    /** El cartel enfocado no se quita de su fila. */
    data object SeQueda : FocoTrasQuitar
    data class A(val fila: String, val id: String) : FocoTrasQuitar
    /** No queda ningún cartel: a las pestañas. */
    data object Fuera : FocoTrasQuitar
}

/**
 * Al marcar un título como visto desde el menú de mantener pulsado, su cartel se quita de las filas que no enseñan lo visto, sin
 * esperar a la siguiente carga.
 */
object QuitarVisto {
    /** [terminada]: en una serie, si con el episodio que se marca ya no le queda ninguno. */
    fun seQuita(donde: DondeVisto, esSerie: Boolean, terminada: Boolean, ocultarVistos: Boolean): Boolean = when (donde) {
        DondeVisto.IDEAS -> true
        DondeVisto.PESTANA -> ocultarVistos && (!esSerie || terminada)
        DondeVisto.NUNCA -> false
    }

    /**
     * El cartel que coge el foco al quitar [id] de [fila]: el siguiente de la fila; si era el último, el anterior; si la fila se
     * queda vacía, el primero de la de abajo o, si no hay, de la de arriba. [antes] y [despues]: las filas con y sin lo quitado.
     */
    fun destino(antes: List<FilaDeIds>, despues: List<FilaDeIds>, fila: String?, id: String): FocoTrasQuitar {
        val i = antes.indexOfFirst { it.clave == fila }
        if (i < 0) return FocoTrasQuitar.SeQueda
        val original = antes[i].ids
        val sitio = original.indexOf(id)
        if (sitio < 0) return FocoTrasQuitar.SeQueda
        val vivas = despues.filter { it.ids.isNotEmpty() }.associateBy { it.clave }
        val queda = vivas[fila]?.ids.orEmpty().toSet()
        if (id in queda) return FocoTrasQuitar.SeQueda
        (original.drop(sitio + 1).firstOrNull { it in queda } ?: original.take(sitio).lastOrNull { it in queda })?.let { return FocoTrasQuitar.A(antes[i].clave, it) }
        val otra = antes.drop(i + 1).firstNotNullOfOrNull { vivas[it.clave] } ?: antes.take(i).asReversed().firstNotNullOfOrNull { vivas[it.clave] }
        return otra?.let { FocoTrasQuitar.A(it.clave, it.ids.first()) } ?: FocoTrasQuitar.Fuera
    }

    /** Lo mismo con una sola fila, la de Seguir viendo: con ella vacía, a las pestañas. */
    fun vecino(ids: List<String>, fila: String, id: String): FocoTrasQuitar =
        destino(listOf(FilaDeIds(fila, ids)), listOf(FilaDeIds(fila, ids - id)), fila, id).let { if (it == FocoTrasQuitar.SeQueda) FocoTrasQuitar.Fuera else it }

    /** Los ids con los que se reconoce [id] en [items]: el suyo y, si alguno lo trae, el de IMDb (y al revés). */
    fun ids(items: Iterable<MetaPreview>, id: String): Set<String> = buildSet {
        add(id)
        items.forEach { if (it.id == id || it.imdbId == id) { add(it.id); it.imdbId?.let(::add) } }
    }

    fun queda(item: MetaPreview, vistas: Set<String>): Boolean = item.id !in vistas && item.imdbId?.let { it in vistas } != true

    fun sin(items: List<MetaPreview>, vistas: Set<String>): List<MetaPreview> =
        if (vistas.isEmpty() || items.all { queda(it, vistas) }) items else items.filter { queda(it, vistas) }
}
