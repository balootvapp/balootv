package com.nuvio.tv.balootv.textos

/** El historial: todo lo visto en Trakt, por meses. */
open class FrasesHistorial {
    open val historial: String get() = "Historial"
    open val todo: String get() = "Todo"
    open val peliculas: String get() = "Películas"
    open val series: String get() = "Series"
    open val buscar: String get() = "Buscar en tu historial"
    open val vacio: String get() = "Cuando marques algo como visto, aparecerá aquí."
    open val nadaPorAqui: String get() = "Nada por aquí"
    open fun nadaCon(texto: String): String = "Nada con «$texto» en tu historial"
    open val sinPeliculas: String get() = "Todavía no has visto ninguna película"
    open val sinSeries: String get() = "Todavía no has visto ninguna serie"
    open val descargando: String get() = "Descargando tu historial…"
    open val vinculaTrakt: String get() = "Vincula Trakt en Ajustes para ver todo lo que has visto."

    /** Sin conexión y sin nada guardado. */
    open val sinRed: String get() = "Sin conexión. Cuando vuelva la red, aquí tendrás todo lo que has visto."

    /** Encima de lo guardado, cuando no se ha podido poner al día. */
    open val sinConexion: String get() = "Sin conexión · lo que había la última vez"
    open fun noContesta(codigo: Int?): String =
        if (codigo == null) "Trakt no responde. Vuelve a intentarlo más tarde." else "Trakt ha respondido con un error ($codigo). Vuelve a intentarlo más tarde."

    open fun episodios(cuantos: Int): String = if (cuantos == 1) "1 episodio" else "$cuantos episodios"

    /** En el menú de una fila con varios episodios. */
    open val marcarNoVistos: String get() = "Marcar como no vistos"

    /** Trakt no ha querido quitarlo. Detrás del título. */
    open fun noQuitado(varios: Boolean): String =
        if (varios) "No se han podido marcar como no vistos. Siguen en tu historial." else "No se ha podido marcar como no visto. Sigue en tu historial."
}
