package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.ui.FiltroMiLista

/** Mi lista: sus filtros, sus filas y lo que dice cuando está vacía. */
open class FrasesMiLista {
    open fun filtro(f: FiltroMiLista): String = when (f) {
        FiltroMiLista.TODO -> "Todo"
        FiltroMiLista.PELICULAS -> "Películas"
        FiltroMiLista.SERIES -> "Series"
        FiltroMiLista.ANIME -> "Anime"
    }

    /** El título de la rejilla cuando hay más filas. */
    open val miLista: String get() = "Mi lista"

    /** La fila de lo recomendado. No es el nombre con el que se busca la lista en Trakt, que no cambia. */
    open val recomendadas: String get() = "Recomendadas"

    /** El nombre de una lista personal que no lo tiene. */
    open val listaSinNombre: String get() = "Lista"

    open fun vacia(filtro: FiltroMiLista, conCuenta: Boolean): String = when (filtro) {
        FiltroMiLista.PELICULAS -> "No hay películas en tu lista."
        FiltroMiLista.SERIES -> "No hay series en tu lista."
        FiltroMiLista.ANIME -> "No hay anime en tu lista."
        FiltroMiLista.TODO ->
            if (conCuenta) "Tu lista está vacía. Añade títulos desde su ficha con «+»."
            else "Tu lista está vacía. Abre una película o una serie y pulsa «Mi lista» para guardarla aquí."
    }

    open fun tuListaDe(servicio: String, total: Int): String = "Tu lista de $servicio · ${Frases.ficha.titulos(total)}"
    open fun guardadaAqui(total: Int): String = "Guardada en este dispositivo · ${Frases.ficha.titulos(total)}"
}
