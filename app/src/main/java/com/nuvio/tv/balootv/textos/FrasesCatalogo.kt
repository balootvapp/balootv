package com.nuvio.tv.balootv.textos

/** El catálogo: los títulos de sus filas (por el id de cada una) y lo que dice de sí mismo. */
open class FrasesCatalogo {
    open val peliculas: String get() = "Películas"
    open val series: String get() = "Series"
    open val descripcion: String get() = "Catálogo de España"

    /** Lo mismo cuando el contenido se ve en latino, sea cual sea el idioma de la aplicación. */
    open val descripcionLatino: String get() = "Catálogo de México"

    /** En versión original con la aplicación en inglés. */
    open val descripcionEstadosUnidos: String get() = "Catálogo de Estados Unidos"

    /** El título de la fila [id] de `ConfigCatalogo`, temáticas incluidas; null si no es una fila del catálogo. */
    open fun tituloDeFila(id: String): String? = when (id) {
        "mas-visto-peliculas", "mas-visto-series" -> "Lo más visto del mes"
        "estrenos-peliculas", "estrenos-series" -> "Estrenos"
        "cine-espanol" -> "Cine español"
        "series-espanolas" -> "Series españolas"
        "cine-latino" -> "Cine latinoamericano"
        "series-latinas" -> "Series latinoamericanas"
        "telenovelas" -> "Telenovelas"
        "imprescindibles-peliculas", "imprescindibles-series", "anime-imprescindibles" -> "Imprescindibles"
        "accion" -> "Acción"
        "series-accion" -> "Acción y aventura"
        "animacion" -> "Animación"
        "ciencia-ficcion" -> "Ciencia ficción"
        "comedia", "series-comedia" -> "Comedia"
        "series-crimen" -> "Crimen"
        "documental", "series-documental" -> "Documentales"
        "drama", "series-drama" -> "Drama"
        "misterio", "series-misterio" -> "Misterio"
        "romance" -> "Romance"
        "terror" -> "Terror"
        "thriller" -> "Thriller"
        "anime-temporada" -> "De esta temporada"
        "anime-mas-visto" -> "Lo más visto ahora"
        "anime-peliculas" -> "Películas de anime"
        "tema-navidad-peliculas", "tema-navidad-series" -> "Navidad"
        "tema-halloween-peliculas", "tema-halloween-series" -> "Halloween"
        "tema-familia-peliculas", "tema-familia-series" -> "Para ver en familia"
        "tema-infantil-peliculas", "tema-infantil-series" -> "Infantil"
        "tema-hechos-reales-peliculas", "tema-hechos-reales-series" -> "Basadas en hechos reales"
        "tema-superheroes-peliculas", "tema-superheroes-series" -> "Superhéroes"
        "tema-clasicos-peliculas", "tema-clasicos-series" -> "Clásicos"
        "tema-atracos-peliculas" -> "Robos y atracos"
        "tema-viajes-tiempo-peliculas", "tema-viajes-tiempo-series" -> "Viajes en el tiempo"
        "tema-deportes-peliculas" -> "Deportes"
        else -> null
    }
}
