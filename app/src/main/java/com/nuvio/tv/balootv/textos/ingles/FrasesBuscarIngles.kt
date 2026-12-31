package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesBuscar

open class FrasesBuscarIngles : FrasesBuscar() {
    override val queSeBusca: String get() = "Movies, TV shows, and anime"
    override val pulsaParaEscribir: String get() = "Press OK to type"
    override val borrar: String get() = "Delete"
    override val espacio: String get() = "Space"
    override val dictar: String get() = "Dictate"
    override val borrarTodo: String get() = "Clear"
    override fun sinResultados(texto: String): String = "No results for “$texto”"

    override val peliculas: String get() = "Movies"
    override val series: String get() = "TV shows"
    override val anime: String get() = "Anime"

    override val hablaAhora: String get() = "Speak now"
    override val faltaElPermiso: String get() = "Microphone permission needed"
    override val noSeHaEntendido: String get() = "Didn’t catch that. Try again"
    override val noSeHaPodidoEscuchar: String get() = "Couldn’t listen"
}
