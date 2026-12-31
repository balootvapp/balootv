package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.textos.FrasesMiLista
import com.nuvio.tv.balootv.ui.FiltroMiLista

open class FrasesMiListaIngles : FrasesMiLista() {
    override fun filtro(f: FiltroMiLista): String = when (f) {
        FiltroMiLista.TODO -> "All"
        FiltroMiLista.PELICULAS -> "Movies"
        FiltroMiLista.SERIES -> "TV shows"
        FiltroMiLista.ANIME -> "Anime"
    }

    override val miLista: String get() = "My list"
    override val recomendadas: String get() = "Recommended"
    override val listaSinNombre: String get() = "List"

    override fun vacia(filtro: FiltroMiLista, conCuenta: Boolean): String = when (filtro) {
        FiltroMiLista.PELICULAS -> "No movies in your list."
        FiltroMiLista.SERIES -> "No TV shows in your list."
        FiltroMiLista.ANIME -> "No anime in your list."
        FiltroMiLista.TODO ->
            if (conCuenta) "Your list is empty. Open a title and press “+” to add it."
            else "Your list is empty. Open a movie or TV show and press “My list” to save it here."
    }

    override fun tuListaDe(servicio: String, total: Int): String = "Your $servicio list · ${Frases.ficha.titulos(total)}"
    override fun guardadaAqui(total: Int): String = "Saved on this device · ${Frases.ficha.titulos(total)}"
}
