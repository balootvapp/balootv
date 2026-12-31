package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases

/** Lo que va en la lista de «Cambiar enlace»: una cabecera (no coge foco), una fila o la fila plegada de lo dudoso. */
sealed interface ElementoPanel {
    val clave: String

    /** La clave no cambia al desplegar: así el foco se queda en ella. */
    data class Plegado(val texto: String) : ElementoPanel {
        override val clave get() = "plegado"
    }

    data class Cabecera(val texto: String, val primera: Boolean) : ElementoPanel {
        override val clave get() = "cabecera|$texto"
    }

    class Fila(val fila: FilaFuente, override val clave: String) : ElementoPanel
}

/**
 * La lista de «Cambiar enlace» mientras siguen llegando enlaces: qué lleva, con qué claves y dónde
 * queda el foco tras cada tanda. Lógica pura: la pinta `PanelFuentes`.
 */
object ListaPanel {

    private val RECOMENDADA: String get() = Frases.fuentes.recomendado

    /**
     * Los grupos en orden, cada uno con su cabecera, y al final la fila plegada si hay [plegado]; sus filas solo con
     * [desplegado] y sin cabecera propia (la fila plegada hace de cabecera). La clave de una fila es la de su enlace,
     * esté donde esté: con la posición dentro, cada tanda cambiaba las claves y el foco se perdía.
     */
    fun elementos(
        grupos: List<GrupoFuentes>, plegado: GrupoFuentes?, desplegado: Boolean, contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): List<ElementoPanel> {
        val vistas = HashMap<String, Int>()
        fun fila(f: FilaFuente): ElementoPanel {
            val clave = clave(f.linea)
            val vez = vistas.merge(clave, 1, Int::plus)!!
            // Dos filas con el mismo enlace (o sin dirección ni hash) no deben repetir clave: la lista se caería.
            return ElementoPanel.Fila(f, if (vez == 1) clave else "$clave|$vez")
        }
        return grupos.flatMapIndexed { i, g ->
            listOf(ElementoPanel.Cabecera(g.cabecera ?: RECOMENDADA, primera = i == 0)) + g.filas.map(::fila)
        } + listOfNotNull(
            plegado?.let { ElementoPanel.Plegado(if (desplegado) FilasFuente.ocultarPlegado(contenido) else FilasFuente.verPlegado(it.filas.size, contenido)) },
        ) + plegado?.filas?.takeIf { desplegado }?.map(::fila).orEmpty()
    }

    fun clave(l: LineaFuente): String = l.stream.let { "fila|${it?.url}|${it?.getEffectiveInfoHash()}|${it?.getEffectiveFileIdx()}|${it?.addonName}" }

    /**
     * Dónde se ancla la lista al entrar una tanda: (elemento, desplazamiento) para `requestScrollToItem`. [indice] es el
     * de la fila que debe tener el foco y [altura], a la que ya estaba en pantalla con el foco puesto (null si no lo
     * tenía o no se veía). Si no se ha [movido] y es la primera, el principio de la lista; si ya tenía el foco, se queda
     * a su altura, entera dentro de [ultima] (la más baja en la que cabe); si no, arriba, con el elemento anterior encima.
     */
    fun ancla(indice: Int, altura: Int?, ultima: Int, movido: Boolean): Pair<Int, Int> = when {
        !movido && indice <= 1 -> 0 to 0
        altura != null -> indice to -altura.coerceIn(0, ultima.coerceAtLeast(0))
        else -> (indice - 1).coerceAtLeast(0) to 0
    }

    /**
     * La clave que debe tener el foco con la lista [ahora]. Sin haber movido el foco ([movido]), la fila de [entrada].
     * Si se ha movido, la que lo tenía ([conFoco]); si ese enlace ya no sale, la fila que lo sustituye por leerse igual
     * o, si no la hay, la que ha quedado más cerca de su sitio en la lista [antes]. Null si no hay que tocarlo (el foco
     * está fuera de la lista, en los botones de arriba).
     */
    fun destino(
        antes: List<ElementoPanel>,
        ahora: List<ElementoPanel>,
        entrada: FilaFuente?,
        conFoco: String?,
        movido: Boolean,
        anime: Boolean = false,
    ): String? {
        if (!movido) return ahora.firstOrNull { it is ElementoPanel.Fila && it.fila === entrada }?.clave
        if (conFoco == null || ahora.any { it.clave == conFoco }) return conFoco
        val indice = antes.indexOfFirst { it.clave == conFoco }
        val filas = ahora.withIndex().filter { it.value !is ElementoPanel.Cabecera }
        val vieja = (antes.getOrNull(indice) as? ElementoPanel.Fila)?.fila?.linea
        val gemela = vieja?.let { v -> filas.firstOrNull { (_, e) -> e is ElementoPanel.Fila && FilasFuente.seLeenIgual(e.fila.linea, v, anime) } }
        return (gemela ?: filas.minByOrNull { kotlin.math.abs(it.index - indice) })?.value?.clave
    }
}
