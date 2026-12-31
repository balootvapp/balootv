package com.nuvio.tv.ui.screens.ambient

import com.nuvio.tv.balootv.ficha.TextosFicha

data class AmbientSlide(
    val id: String,
    val title: String,
    val backdropUrl: String,
    val logoUrl: String?,
    /** BalooTV: los géneros como vienen de TMDB. */
    val generosTmdb: List<String>
) {
    /** Como en la ficha, «Acción, aventura», en el idioma de ahora; null sin géneros. */
    val generos: String? get() = TextosFicha.generos(generosTmdb)
}
