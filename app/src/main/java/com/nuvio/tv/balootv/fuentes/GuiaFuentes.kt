package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.textos.Frases

/**
 * La ayuda de la pantalla de fuentes. BalooTV no trae ni recomienda ninguna, y no manda a ninguna web:
 * la explicación vive dentro de la app (primer arranque, Ajustes → Fuentes y la página del móvil).
 */
object GuiaFuentes {
    /** Para quien llega sin ninguna fuente: qué le falta y quién lo pone. Un solo texto (guía de fuentes y ficha sin fuentes). */
    val SIN_CONTENIDO: String get() = Frases.fuentes.sinContenido

    val linea: String get() = Frases.fuentes.pegaTusFuentes

    /** Lo mismo en la pantalla de las fuentes de subtítulos. */
    val lineaSubtitulos: String get() = Frases.fuentes.pegaFuenteDeSubtitulos
}
