package com.nuvio.tv.balootv.textos

/** El menú de cada título (OK mantenido) y sus avisos. [nombre]: el del título. */
open class FrasesAcciones {
    open val irALaFichaDeLaSerie: String get() = "Ir a la ficha de la serie"
    open val irALaFichaDeLaPelicula: String get() = "Ir a la ficha de la película"
    open val quitarDeSeguirViendo: String get() = "Quitar de Seguir viendo"
    open val marcarComoVista: String get() = "Marcar como vista"
    open val marcarComoNoVista: String get() = "Marcar como no vista"
    open fun marcarEpisodioVisto(temporada: Int, episodio: Int): String =
        if (temporada == 0) "Marcar el especial $episodio como visto" else "Marcar T$temporada · E$episodio como visto"
    open fun marcarEpisodioNoVisto(temporada: Int, episodio: Int): String =
        if (temporada == 0) "Marcar el especial $episodio como no visto" else "Marcar T$temporada · E$episodio como no visto"
    /** En el menú de un episodio, que ya lleva su nombre arriba. */
    open val marcarComoVisto: String get() = "Marcar como visto"
    open val marcarComoNoVisto: String get() = "Marcar como no visto"
    open val anadirAMiLista: String get() = "Añadir a Mi lista"
    open val quitarDeMiLista: String get() = "Quitar de Mi lista"

    open val conSimklLoVistoNo: String get() = "Con SIMKL, lo que has visto no puede estar en Mi lista"
    open val noSeSabeQueEpisodio: String get() = "No se sabe qué episodio toca"
    open val noHayEpisodioVisto: String get() = "No hay ningún episodio visto"
    open val quitalaDesdeLaFicha: String get() = "Quítala desde la ficha: el servicio pide confirmación"

    open fun marcadaVista(nombre: String): String = "$nombre: marcada como vista"
    open fun episodioMarcadoVisto(nombre: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$nombre: especial $episodio marcado como visto" else "$nombre: T$temporada · E$episodio marcado como visto"
    open fun marcadaNoVista(nombre: String): String = "$nombre: marcada como no vista"
    open fun episodioMarcadoNoVisto(nombre: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$nombre: especial $episodio marcado como no visto" else "$nombre: T$temporada · E$episodio marcado como no visto"
    open fun anadida(nombre: String): String = "$nombre: añadida a Mi lista"
    open fun quitada(nombre: String): String = "$nombre: quitada de Mi lista"

    /** En el sitio de «Marcar como vista», si la cuenta no ha contestado. */
    open val volverAMirarLoVisto: String get() = "Volver a mirar si está en tu cuenta"
    open val noSeHaPodidoMarcarVista: String get() = "No se ha podido marcar como vista"
    open val noSeHaPodidoMarcarNoVista: String get() = "No se ha podido marcar como no vista"
    open val noSeHaPodidoAnadir: String get() = "No se ha podido añadir a Mi lista"
    open val noSeHaPodidoQuitar: String get() = "No se ha podido quitar de Mi lista"

    // Dejar de seguir una serie.
    open val dejarDeSeguir: String get() = "Dejar de seguir"
    open val volverASeguir: String get() = "Volver a seguir"
    open fun yaNoLaSigues(nombre: String): String = "$nombre: ya no la sigues. Para volver a seguirla, ve a Ajustes › Catálogo"
    open fun laSiguesOtraVez(nombre: String): String = "$nombre: la sigues otra vez"
    open val noSeHaPodidoGuardar: String get() = "No se ha podido guardar. Vuelve a intentarlo."

    // Marcar una temporada entera ([temporada] 0, los especiales). Se pregunta antes.
    open fun marcarTemporadaVista(temporada: Int): String =
        if (temporada > 0) "¿Marcar la temporada $temporada como vista?" else "¿Marcar la temporada de especiales como vista?"
    open fun seMarcanSusEpisodios(conCuenta: Boolean): String =
        if (conCuenta) "Se marcan vistos en tu cuenta todos sus episodios emitidos." else "Se marcan vistos todos sus episodios emitidos."
    open val marcar: String get() = "Marcar"
    open fun quitarTemporadaDeLoVisto(temporada: Int): String =
        if (temporada > 0) "¿Quitar la temporada $temporada de lo visto?" else "¿Quitar la temporada de especiales de lo visto?"
    open fun seBorraLoVistoDeLaTemporada(conCuenta: Boolean): String =
        if (conCuenta) "Se borra de tu cuenta y de aquí lo visto de todos sus episodios, con sus fechas. No se puede deshacer."
        else "Se borra lo visto de todos sus episodios, con sus fechas. No se puede deshacer."
    open val quitar: String get() = "Quitar"
    open val cancelar: String get() = "Cancelar"
    open val temporadaMarcadaVista: String get() = "Marcada como vista"
    open val temporadaMarcadaNoVista: String get() = "Marcada como no vista"
}
