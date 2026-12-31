package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesHistorial

open class FrasesHistorialIngles : FrasesHistorial() {
    override val historial: String get() = "History"
    override val todo: String get() = "All"
    override val peliculas: String get() = "Movies"
    override val series: String get() = "TV shows"
    override val buscar: String get() = "Search your history"
    override val vacio: String get() = "When you mark something as watched, it will appear here."
    override val nadaPorAqui: String get() = "Nothing here"
    override fun nadaCon(texto: String): String = "Nothing matching “$texto” in your history"
    override val sinPeliculas: String get() = "You haven’t watched any movies yet"
    override val sinSeries: String get() = "You haven’t watched any TV shows yet"
    override val descargando: String get() = "Downloading your history…"
    override val vinculaTrakt: String get() = "Connect Trakt in Settings to see everything you’ve watched."
    override val sinRed: String get() = "No connection. When you’re back online, everything you’ve watched will be here."
    override val sinConexion: String get() = "No connection · showing the last saved version"
    override fun noContesta(codigo: Int?): String =
        if (codigo == null) "Trakt isn’t responding. Try again later." else "Trakt returned an error ($codigo). Try again later."
    override fun episodios(cuantos: Int): String = if (cuantos == 1) "1 episode" else "$cuantos episodes"
    override val marcarNoVistos: String get() = "Mark as unwatched"
    override fun noQuitado(varios: Boolean): String =
        if (varios) "Couldn’t mark them as unwatched. They’re still in your history." else "Couldn’t mark it as unwatched. It’s still in your history."
}
