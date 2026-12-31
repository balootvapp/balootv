package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesNavegacion
import com.nuvio.tv.balootv.ui.Pestana

open class FrasesNavegacionIngles : FrasesNavegacion() {
    override fun pestana(p: Pestana): String = when (p) {
        Pestana.INICIO -> "Home"
        Pestana.PELICULAS -> "Movies"
        Pestana.SERIES -> "TV shows"
        Pestana.ANIME -> "Anime"
        Pestana.MI_LISTA -> "My list"
    }

    override val buscar: String get() = "Search"
    override val ajustes: String get() = "Settings"

    override fun sinTitulosDe(plataforma: String): String = "No $plataforma titles right now"
    override val noSeHaPodidoCargar: String get() = "Couldn’t load the catalog"

    override val todasLasPlataformas: String get() = "All"

    override val elegido: String get() = "Selected"
    override val vista: String get() = "Watched"
    override val enTuLista: String get() = "In your list"
}
