package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido

/** Qué se hace antes con cada respuesta de las fuentes: dejar que empiece la elegida o preparar la lista. */
internal enum class OrdenDeFuentes {
    /** La elegida y la lista, a la vez. */
    TODO,

    /** La elegida empieza ya y la lista se prepara después. */
    EMPEZAR_ANTES,

    /** Aún no hay elegida, nadie ve la lista y faltan fuentes: no se prepara. */
    SIN_LISTA;

    companion object {
        /**
         * Solo la versión original se adelanta: es la única cuya lista está sin calcular al elegir. [pendiente]: aún no ha empezado nada.
         * [tapada]: la pantalla de carga está delante de la lista.
         */
        fun de(contenido: IdiomaContenido, pendiente: Boolean, hayElegida: Boolean, estanTodas: Boolean, tapada: Boolean): OrdenDeFuentes = when {
            contenido != IdiomaContenido.VERSION_ORIGINAL || !pendiente -> TODO
            hayElegida -> EMPEZAR_ANTES
            !estanTodas && tapada -> SIN_LISTA
            else -> TODO
        }
    }
}
