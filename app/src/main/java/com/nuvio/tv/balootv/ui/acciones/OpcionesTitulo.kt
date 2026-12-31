package com.nuvio.tv.balootv.ui.acciones

import com.nuvio.tv.balootv.textos.Frases

/** Lo que se puede hacer con un título dejando pulsado sobre él. */
enum class AccionTitulo {
    IR_A_FICHA,
    QUITAR,
    MARCAR_VISTA,
    DESMARCAR_VISTA,
    ANADIR_A_LISTA,
    QUITAR_DE_LISTA,
    DEJAR_DE_SEGUIR,
    VOLVER_A_SEGUIR,
}

/**
 * En qué estado está el título. [vistoEntero] es «no queda nada por marcar»: la película ya vista o la serie sin
 * ningún episodio por ver. [algoVisto] es «hay algo que desmarcar»: la película vista o algún episodio visto.
 */
data class SituacionTitulo(
    val enSeguirViendo: Boolean,
    val vistoEntero: Boolean,
    val algoVisto: Boolean,
    /** null si la cuenta no lo ha dicho: no se ofrece ni añadirla ni quitarla, que sin saberlo podría hacer lo contrario. */
    val enMiLista: Boolean?,
    /**
     * Mi lista va con SIMKL, que tiene cada título en una sola de sus listas: lo ya visto está en «Completados» y
     * no puede estar también en Mi lista. Añadirlo no hacía nada visible.
     */
    val listaUnica: Boolean = false,
    /** El cartel es de «Temporada nueva disponible» o de «Episodios de esta semana». */
    val enEstrenos: Boolean = false,
    /** La serie es de las que se han dejado de seguir. */
    val noSigue: Boolean = false,
)

object OpcionesTitulo {

    /** El aviso cuando se intenta añadir a Mi lista algo ya visto con SIMKL (desde la ficha). */
    val AVISO_LISTA_SIMKL: String get() = Frases.acciones.conSimklLoVistoNo

    /** ¿Se puede añadir a Mi lista? No con SIMKL si ya está visto entero ([SituacionTitulo.listaUnica]). */
    fun sePuedeAnadir(listaUnica: Boolean, vistoEntero: Boolean): Boolean = !(listaUnica && vistoEntero)

    /**
     * Ir a la ficha y quitar solo dentro de Seguir viendo (allí OK reproduce); marcar si queda algo y desmarcar si hay
     * algo visto; la lista, según esté (con SIMKL, lo visto entero no se ofrece añadir). La última, dejar de seguir la serie, solo
     * en las dos filas de estrenos; volver a seguirla, en cualquier cartel suyo.
     */
    fun de(situacion: SituacionTitulo): List<AccionTitulo> = buildList {
        if (situacion.enSeguirViendo) {
            add(AccionTitulo.IR_A_FICHA)
            add(AccionTitulo.QUITAR)
        }
        if (!situacion.vistoEntero) add(AccionTitulo.MARCAR_VISTA)
        if (situacion.algoVisto) add(AccionTitulo.DESMARCAR_VISTA)
        if (situacion.enMiLista == true) {
            add(AccionTitulo.QUITAR_DE_LISTA)
        } else if (situacion.enMiLista == false && sePuedeAnadir(situacion.listaUnica, situacion.vistoEntero)) {
            add(AccionTitulo.ANADIR_A_LISTA)
        }
        if (situacion.noSigue) add(AccionTitulo.VOLVER_A_SEGUIR) else if (situacion.enEstrenos) add(AccionTitulo.DEJAR_DE_SEGUIR)
    }

    /** El texto de cada opción; en una serie, con el episodio que marca o desmarca. */
    fun texto(accion: AccionTitulo, esSerie: Boolean, marcar: Pair<Int, Int>?, desmarcar: Pair<Int, Int>?): String = when (accion) {
        AccionTitulo.IR_A_FICHA -> if (esSerie) Frases.acciones.irALaFichaDeLaSerie else Frases.acciones.irALaFichaDeLaPelicula
        AccionTitulo.QUITAR -> Frases.acciones.quitarDeSeguirViendo
        AccionTitulo.MARCAR_VISTA ->
            if (esSerie && marcar != null) Frases.acciones.marcarEpisodioVisto(marcar.first, marcar.second) else Frases.acciones.marcarComoVista
        AccionTitulo.DESMARCAR_VISTA ->
            if (esSerie && desmarcar != null) Frases.acciones.marcarEpisodioNoVisto(desmarcar.first, desmarcar.second) else Frases.acciones.marcarComoNoVista
        AccionTitulo.ANADIR_A_LISTA -> Frases.acciones.anadirAMiLista
        AccionTitulo.QUITAR_DE_LISTA -> Frases.acciones.quitarDeMiLista
        AccionTitulo.DEJAR_DE_SEGUIR -> Frases.acciones.dejarDeSeguir
        AccionTitulo.VOLVER_A_SEGUIR -> Frases.acciones.volverASeguir
    }
}

object EpisodioQueToca {

    /**
     * El episodio que marca «Marcar como vista» en una carátula: el primero sin ver, sin contar los especiales
     * (temporada 0) salvo que sean lo único que hay. Sin progreso, el 1×1. `null` si ya está todo visto.
     */
    fun de(episodios: List<Pair<Int, Int>>, vistos: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        val ordenados = episodios.distinct().sortedWith(compareBy({ it.first }, { it.second }))
        val reglares = ordenados.filter { it.first > 0 }.ifEmpty { ordenados }
        return reglares.firstOrNull { it !in vistos }
    }

    /**
     * El episodio que desmarca «Marcar como no visto»: el último visto, sin contar los especiales salvo que sean lo
     * único visto. `null` si no hay nada visto.
     */
    fun ultimoVisto(vistos: Set<Pair<Int, Int>>): Pair<Int, Int>? {
        val reglares = vistos.filter { it.first > 0 }.ifEmpty { vistos }
        return reglares.maxWithOrNull(compareBy({ it.first }, { it.second }))
    }
}
