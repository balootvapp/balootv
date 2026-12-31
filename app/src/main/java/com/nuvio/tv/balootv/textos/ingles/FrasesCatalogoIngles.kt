package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesCatalogo

open class FrasesCatalogoIngles : FrasesCatalogo() {
    override val peliculas: String get() = "Movies"
    override val series: String get() = "TV shows"
    override val descripcion: String get() = "Catalog for Spain"
    override val descripcionLatino: String get() = "Catalog for Mexico"
    override val descripcionEstadosUnidos: String get() = "Catalog for the United States"

    override fun tituloDeFila(id: String): String? = when (id) {
        "mas-visto-peliculas", "mas-visto-series" -> "Most watched this month"
        "estrenos-peliculas", "estrenos-series" -> "New releases"
        "cine-espanol" -> "Movies from Spain"
        "series-espanolas" -> "TV shows from Spain"
        "cine-latino" -> "Latin American movies"
        "series-latinas" -> "Latin American TV shows"
        "telenovelas" -> "Telenovelas"
        "imprescindibles-peliculas", "imprescindibles-series", "anime-imprescindibles" -> "Must-see"
        "accion" -> "Action"
        "series-accion" -> "Action & adventure"
        "animacion" -> "Animation"
        "ciencia-ficcion" -> "Science fiction"
        "comedia", "series-comedia" -> "Comedy"
        "series-crimen" -> "Crime"
        "documental", "series-documental" -> "Documentaries"
        "drama", "series-drama" -> "Drama"
        "misterio", "series-misterio" -> "Mystery"
        "romance" -> "Romance"
        "terror" -> "Horror"
        "thriller" -> "Thriller"
        "anime-temporada" -> "This season"
        "anime-mas-visto" -> "Most watched now"
        "anime-peliculas" -> "Anime movies"
        "tema-navidad-peliculas", "tema-navidad-series" -> "Christmas"
        "tema-halloween-peliculas", "tema-halloween-series" -> "Halloween"
        "tema-familia-peliculas", "tema-familia-series" -> "Family time"
        "tema-infantil-peliculas", "tema-infantil-series" -> "Kids"
        "tema-hechos-reales-peliculas", "tema-hechos-reales-series" -> "Based on true stories"
        "tema-superheroes-peliculas", "tema-superheroes-series" -> "Superheroes"
        "tema-clasicos-peliculas", "tema-clasicos-series" -> "Classics"
        "tema-atracos-peliculas" -> "Heists"
        "tema-viajes-tiempo-peliculas", "tema-viajes-tiempo-series" -> "Time travel"
        "tema-deportes-peliculas" -> "Sports"
        else -> null
    }
}
