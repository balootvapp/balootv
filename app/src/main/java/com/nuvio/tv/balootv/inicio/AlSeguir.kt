package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.fuentes.TextoNoReproducible
import com.nuvio.tv.domain.model.Addon

/** Qué pasa al pulsar un título de «Seguir viendo». */
internal sealed interface AlSeguir {
    /** A buscar sus enlaces y verlo. */
    data object Ver : AlSeguir
    /** No hay ninguna fuente: a añadirlas, como el botón de la ficha. */
    data object AnadirFuentes : AlSeguir
    /** Hay fuentes, pero ninguna admite este título. */
    data class Aviso(val texto: String) : AlSeguir

    companion object {
        /**
         * [admitido]: si alguna de [fuentes] da enlaces de [videoId]. [sabidas] false, recién abierta la app: aún no se han leído y
         * parecería que no hay ninguna. Se sigue, para no mandar a añadirlas a quien ya las tiene.
         */
        fun de(sabidas: Boolean, admitido: Boolean, fuentes: List<Addon>, videoId: String): AlSeguir = when {
            admitido || !sabidas -> Ver
            GestorFuentes.sinFuentes(fuentes) -> AnadirFuentes
            else -> Aviso(TextoNoReproducible.de(videoId, fuentes))
        }
    }
}
