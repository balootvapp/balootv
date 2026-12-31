package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesAcciones

open class FrasesAccionesIngles : FrasesAcciones() {
    override val irALaFichaDeLaSerie: String get() = "Go to show details"
    override val irALaFichaDeLaPelicula: String get() = "Go to movie details"
    override val quitarDeSeguirViendo: String get() = "Remove from Continue watching"
    override val marcarComoVista: String get() = "Mark as watched"
    override val marcarComoNoVista: String get() = "Mark as unwatched"
    override fun marcarEpisodioVisto(temporada: Int, episodio: Int): String =
        if (temporada == 0) "Mark special $episodio as watched" else "Mark S$temporada E$episodio as watched"
    override fun marcarEpisodioNoVisto(temporada: Int, episodio: Int): String =
        if (temporada == 0) "Mark special $episodio as unwatched" else "Mark S$temporada E$episodio as unwatched"
    override val marcarComoVisto: String get() = "Mark as watched"
    override val marcarComoNoVisto: String get() = "Mark as unwatched"
    override val anadirAMiLista: String get() = "Add to My list"
    override val quitarDeMiLista: String get() = "Remove from My list"

    override val conSimklLoVistoNo: String get() = "With SIMKL, titles you’ve watched can’t be in My list"
    override val noSeSabeQueEpisodio: String get() = "The next episode is unknown"
    override val noHayEpisodioVisto: String get() = "No watched episodes"
    override val quitalaDesdeLaFicha: String get() = "Remove it from its details: the service asks you to confirm"

    override fun marcadaVista(nombre: String): String = "$nombre: marked as watched"
    override fun episodioMarcadoVisto(nombre: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$nombre: special $episodio marked as watched" else "$nombre: S$temporada E$episodio marked as watched"
    override fun marcadaNoVista(nombre: String): String = "$nombre: marked as unwatched"
    override fun episodioMarcadoNoVisto(nombre: String, temporada: Int, episodio: Int): String =
        if (temporada == 0) "$nombre: special $episodio marked as unwatched" else "$nombre: S$temporada E$episodio marked as unwatched"
    override fun anadida(nombre: String): String = "$nombre: added to My list"
    override fun quitada(nombre: String): String = "$nombre: removed from My list"

    override val volverAMirarLoVisto: String get() = "Check your account again"
    override val noSeHaPodidoMarcarVista: String get() = "Couldn’t mark it as watched"
    override val noSeHaPodidoMarcarNoVista: String get() = "Couldn’t mark it as unwatched"
    override val noSeHaPodidoAnadir: String get() = "Couldn’t add it to My list"
    override val noSeHaPodidoQuitar: String get() = "Couldn’t remove it from My list"

    override val dejarDeSeguir: String get() = "Unfollow"
    override val volverASeguir: String get() = "Follow again"
    override fun yaNoLaSigues(nombre: String): String = "$nombre: you no longer follow it. To follow it again, go to Settings › Catalog"
    override fun laSiguesOtraVez(nombre: String): String = "$nombre: you follow it again"
    override val noSeHaPodidoGuardar: String get() = "Couldn’t save it. Try again."

    override fun marcarTemporadaVista(temporada: Int): String =
        if (temporada > 0) "Mark season $temporada as watched?" else "Mark the specials as watched?"
    override fun seMarcanSusEpisodios(conCuenta: Boolean): String =
        if (conCuenta) "Marks all aired episodes as watched in your account." else "Marks all aired episodes as watched."
    override val marcar: String get() = "Mark"
    override fun quitarTemporadaDeLoVisto(temporada: Int): String =
        if (temporada > 0) "Remove season $temporada from your watch history?" else "Remove the specials from your watch history?"
    override fun seBorraLoVistoDeLaTemporada(conCuenta: Boolean): String =
        if (conCuenta) "Deletes the watch history of all its episodes from your account and this device, with their dates. This can’t be undone."
        else "Deletes the watch history of all its episodes, with their dates. This can’t be undone."
    override val quitar: String get() = "Remove"
    override val cancelar: String get() = "Cancel"
    override val temporadaMarcadaVista: String get() = "Marked as watched"
    override val temporadaMarcadaNoVista: String get() = "Marked as unwatched"
}
