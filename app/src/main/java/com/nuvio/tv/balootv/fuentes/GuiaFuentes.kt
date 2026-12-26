package com.nuvio.tv.balootv.fuentes

/**
 * La ayuda de la pantalla de fuentes. BalooTV no trae ni recomienda ninguna, y no manda a ninguna web:
 * la explicación vive dentro de la app (primer arranque, Ajustes → Fuentes y la página del móvil).
 */
object GuiaFuentes {
    /** Para quien llega sin ninguna fuente: qué le falta y quién lo pone. Un solo texto (guía de fuentes y ficha sin fuentes). */
    const val SIN_CONTENIDO = "BalooTV no incluye películas ni series. Las fuentes las añades tú."

    val linea: String = "Pega aquí las direcciones de tus fuentes."

    /** Lo mismo en la pantalla de las fuentes de subtítulos. */
    const val lineaSubtitulos: String = "Pega aquí la dirección de una fuente de subtítulos."
}
