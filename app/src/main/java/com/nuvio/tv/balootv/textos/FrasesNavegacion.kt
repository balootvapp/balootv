package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.ui.Pestana

/** La barra de pestañas, las portadas y lo que comparten sus componentes. */
open class FrasesNavegacion {
    open fun pestana(p: Pestana): String = when (p) {
        Pestana.INICIO -> "Inicio"
        Pestana.PELICULAS -> "Películas"
        Pestana.SERIES -> "Series"
        Pestana.ANIME -> "Anime"
        Pestana.MI_LISTA -> "Mi lista"
    }

    open val buscar: String get() = "Buscar"
    open val ajustes: String get() = "Ajustes"

    open fun sinTitulosDe(plataforma: String): String = "No hay títulos de $plataforma en este momento"
    open val noSeHaPodidoCargar: String get() = "No se ha podido cargar el catálogo"

    /** El chip que quita el filtro por plataforma. */
    open val todasLasPlataformas: String get() = "Todas"

    /** Lo que dicen los iconos: la opción elegida de un desplegable y las marcas de un cartel. */
    open val elegido: String get() = "Elegido"
    open val vista: String get() = "Vista"
    open val enTuLista: String get() = "En tu lista"
}
