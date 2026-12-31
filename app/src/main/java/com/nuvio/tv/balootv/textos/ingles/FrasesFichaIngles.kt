package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.ficha.Papel
import com.nuvio.tv.balootv.textos.FrasesFicha

open class FrasesFichaIngles : FrasesFicha() {
    override val continuar: String get() = "Resume"
    override val reproducir: String get() = "Play"
    override fun botonEpisodio(accion: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$accion special $episodio" else "$accion S$temporada E$episodio"

    override val anadirFuentes: String get() = "Add sources"
    override val cambiarEnlace: String get() = "Change link"
    override val conElEnlaceElegido: String get() = "With the link you chose"
    override val enMiLista: String get() = "In My list"
    override val miLista: String get() = "My list"
    override val trailer: String get() = "Trailer"
    override val titulosSimilares: String get() = "More like this"

    override fun episodio(numero: Int?): String = "Episode ${numero ?: ""}".trim()

    override fun temporada(numero: Int): String = "Season $numero"

    override val especiales: String get() = "Specials"

    override fun temporadas(cuantas: Int): String = if (cuantas == 1) "1 season" else "$cuantas seasons"

    override val sinEmitir: String get() = "Not aired yet"
    override val mirandoLoVisto: String get() = "Checking what you’ve watched…"

    // Lo que dicen los iconos.
    override val visto: String get() = "Watched"
    override val seEstrenaEl: String get() = "Premieres"
    override val terminaALas: String get() = "Ends at"

    override val escenasDuranteYDespues: String get() = "Mid- and post-credits scenes"
    override val escenaPoscreditos: String get() = "Post-credits scene"
    override val escenaDurante: String get() = "Mid-credits scene"
    override val escenasEnCreditos: String get() = "Credits scenes"
    override val escenaEnCreditos: String get() = "Credits scene"

    override val laSaga: String get() = "The collection"

    override val direccionYReparto: String get() = "Director and cast"

    override fun segundaLinea(papel: Papel): String? = when (papel) {
        Papel.DIRECCION -> "Director"
        Papel.CREACION -> "Creator"
        Papel.INTERPRETE -> null
    }

    override fun titulos(cuantos: Int): String = if (cuantos == 1) "1 title" else "$cuantos titles"

    override val personaSinCargar: String get() = "Couldn’t load this person. Try again in a few minutes."
    override val personaSinTitulos: String get() = "No movies or TV shows for this person."
}
