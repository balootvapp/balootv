package com.nuvio.tv.balootv.textos

/** Buscar: la barra, el teclado, las secciones de resultados y el dictado. */
open class FrasesBuscar {
    open val queSeBusca: String get() = "Películas, series y anime"
    open val pulsaParaEscribir: String get() = "Pulsa OK para escribir"
    open val borrar: String get() = "Borrar"
    open val espacio: String get() = "Espacio"
    open val dictar: String get() = "Dictar"
    open val borrarTodo: String get() = "Borrar todo"
    open fun sinResultados(texto: String): String = "Sin resultados para «$texto»"

    open val peliculas: String get() = "Películas"
    open val series: String get() = "Series"
    open val anime: String get() = "Anime"

    open val hablaAhora: String get() = "Habla ahora"
    open val faltaElPermiso: String get() = "Falta el permiso del micrófono"
    open val noSeHaEntendido: String get() = "No se ha entendido. Vuelve a intentarlo"
    open val noSeHaPodidoEscuchar: String get() = "No se ha podido escuchar"
}
