package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.ficha.Papel

/** La ficha de película y de serie, y la pantalla de una persona. */
open class FrasesFicha {
    open val continuar: String get() = "Continuar"
    open val reproducir: String get() = "Reproducir"

    /** El botón grande en una serie: [accion] es [continuar] o [reproducir]. */
    open fun botonEpisodio(accion: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$accion especial $episodio" else "$accion T$temporada · E$episodio"

    open val anadirFuentes: String get() = "Añadir fuentes"
    open val cambiarEnlace: String get() = "Cambiar enlace"

    /** Bajo el botón grande, cuando sigue con el que se eligió a mano la vez anterior. */
    open val conElEnlaceElegido: String get() = "Con el enlace que elegiste"
    open val enMiLista: String get() = "En Mi lista"
    open val miLista: String get() = "Mi lista"
    open val trailer: String get() = "Tráiler"
    open val titulosSimilares: String get() = "Títulos similares"

    open fun episodio(numero: Int?): String = "Episodio ${numero ?: ""}".trim()

    open fun temporada(numero: Int): String = "Temporada $numero"

    open val especiales: String get() = "Especiales"

    /** Cuántas temporadas tiene la serie. */
    open fun temporadas(cuantas: Int): String = if (cuantas == 1) "1 temporada" else "$cuantas temporadas"

    // Los avisos al mantener OK en una temporada.
    open val sinEmitir: String get() = "Aún no se ha emitido"
    open val mirandoLoVisto: String get() = "Mirando qué has visto…"

    // Lo que dicen los iconos.
    open val visto: String get() = "Visto"
    open val seEstrenaEl: String get() = "Se estrena el"
    open val terminaALas: String get() = "Termina a las"

    open val escenasDuranteYDespues: String get() = "Escenas durante y después de los créditos"
    open val escenaPoscreditos: String get() = "Escena poscréditos"
    open val escenaDurante: String get() = "Escena durante los créditos"
    open val escenasEnCreditos: String get() = "Escenas en los créditos"
    open val escenaEnCreditos: String get() = "Escena en los créditos"

    open val laSaga: String get() = "La saga"

    open val direccionYReparto: String get() = "Dirección y reparto"

    open fun segundaLinea(papel: Papel): String? = when (papel) {
        Papel.DIRECCION -> "Dirección"
        Papel.CREACION -> "Creación"
        Papel.INTERPRETE -> null
    }

    /** Cuántas películas y series tiene una persona. */
    open fun titulos(cuantos: Int): String = if (cuantos == 1) "1 título" else "$cuantos títulos"

    open val personaSinCargar: String get() = "No se ha podido cargar. Vuelve a intentarlo en unos minutos."
    open val personaSinTitulos: String get() = "No hay películas ni series de esta persona."
}
