package com.nuvio.tv.balootv.catalogo

import java.time.LocalDate

/** Plataforma de streaming en España, con su id y la ruta de su logo en TMDB. */
data class Plataforma(val id: Int, val nombre: String, val logo: String)

enum class TipoFila { PELICULA, SERIE }

enum class Orden { POPULARIDAD, VALORACION }

/**
 * Géneros que se pueden elegir en el modo avanzado (Ajustes). [deSerie]: los que salen hoy y salen siempre con el
 * modo avanzado apagado; los demás solo si se eligen. La lista es la misma en el móvil (contrato de las dos apps), y su
 * orden es el de las filas de géneros en Películas y en Series.
 */
enum class Genero(val nombre: String, val deSerie: Boolean) {
    ACCION("Acción", false),
    ANIMACION("Animación", true),
    CIENCIA_FICCION("Ciencia ficción", true),
    COMEDIA("Comedia", true),
    CRIMEN("Crimen", true),
    DOCUMENTAL("Documental", false),
    DRAMA("Drama", false),
    MISTERIO("Misterio", false),
    ROMANCE("Romance", false),
    TERROR("Terror", false),
    THRILLER("Thriller", true),
}

/** Pantallas que muestran filas del catálogo. */
enum class Portada { PELICULAS, SERIES, ANIME }

/**
 * Una fila de catálogo. `extra`: parámetros de `discover` propios de la fila (género, país, votos mínimos…).
 * `estrenoDias`: solo lo estrenado (película) o empezado a emitir (serie) en esos últimos días.
 * `votosConPlataforma`: votos mínimos cuando hay una plataforma elegida (ella ya filtra; con los de `extra` se quedaría
 * casi vacía).
 * `temporadaAnime`: series con algún episodio en la temporada de anime en curso ([ReglasPortada.trimestre]) y empezadas
 * hace menos de [ConfigCatalogo.ANOS_TEMPORADA_ANIME] años.
 * `portadas`: en qué pantallas sale, en el orden de [ConfigCatalogo.filas].
 * `sinPlataformas`: nunca se filtra por plataforma (el anime vive sobre todo en Crunchyroll, que no está).
 * `masVisto`: no sale de `discover` sino de lo más visto de Trakt ([FuenteMasVisto]).
 * `aniList`: en la pestaña Anime, la lista de AniList de la que sale la fila; `discover` y Trakt son su respaldo.
 * `sinRepetir`: fila de arriba de su pestaña; no enseña lo que ya sale en las de arriba con esta marca.
 * `genero`: la fila es la de ese género (se quita si en el modo avanzado no se elige); `soloAvanzado`: solo sale si se
 * elige su género en el modo avanzado.
 */
data class Fila(
    val id: String,
    val titulo: String,
    val tipo: TipoFila,
    val orden: Orden,
    val extra: Map<String, String> = emptyMap(),
    val estrenoDias: Int? = null,
    val votosConPlataforma: Int? = null,
    val temporadaAnime: Boolean = false,
    val portadas: Set<Portada> = emptySet(),
    val sinPlataformas: Boolean = false,
    val masVisto: Boolean = false,
    val aniList: ListaAniList? = null,
    val sinRepetir: Boolean = false,
    val genero: Genero? = null,
    val soloAvanzado: Boolean = false,
)

/**
 * Catálogo de BalooTV como código: Películas y Series con las
 * mismas ideas y en el mismo orden (Estrenos, Lo más visto del mes, lo español, Imprescindibles y los géneros al final),
 * pedidas a todo el catálogo y en castellano. Las plataformas solo filtran si se elige una. Anime: la temporada, lo
 * más visto ahora, los imprescindibles y las películas.
 */
object ConfigCatalogo {

    val plataformas = listOf(
        Plataforma(8, "Netflix", "/rK1KljqmbvO9HQa1PBFLILWah72.png"),
        Plataforma(119, "Prime Video", "/gMZdpavHmxFNnLpMHwVxfqeux2g.png"),
        Plataforma(337, "Disney+", "/5eZ872CghnHFLB1j8grszbrx0dx.png"),
        Plataforma(1899, "HBO Max", "/skypuy7SXuugIQeYg0IglmzoKaS.png"),
        Plataforma(350, "Apple TV+", "/9icYBfYFcwgCbky5VdGUIKJ4C5i.png"),
        Plataforma(2241, "Movistar Plus+", "/53JKjrhdG4z8DQ4pfdbHoAgPWeO.png"),
        Plataforma(1773, "SkyShowtime", "/ube1pVpP3FklRkeyQjlDkkC3tL2.png"),
        Plataforma(63, "Filmin", "/pQ3G3Ts5SWjy3Ds4Y6QZWoZFAKJ.png"),
    )

    /** Días hacia atrás de «Estrenos» de películas. */
    const val DIAS_ESTRENO = 90

    /** Días hacia atrás de «Estrenos» de series: tardan más en juntar votos y con 90 se quedaba corta. */
    const val DIAS_ESTRENO_SERIES = 120

    /** Los votos mínimos de cada fila nueva. */
    const val VOTOS_ESTRENOS = 20
    /** En series, con 20 entraba relleno (dramas con 30 votos de mercados sin recorrido aquí). */
    const val VOTOS_ESTRENOS_SERIES = 50
    /** Con una plataforma elegida, que ya filtra: con 50 algunas se quedaban sin la fila. */
    const val VOTOS_ESTRENOS_SERIES_PLATAFORMA = 20
    const val VOTOS_ESPANOLAS = 50
    const val VOTOS_IMPRESCINDIBLES_PELICULAS = 5000
    const val VOTOS_IMPRESCINDIBLES_SERIES = 2000
    const val VOTOS_IMPRESCINDIBLES_ANIME = 1000
    const val VOTOS_PELICULAS_ANIME = 500

    /** «De esta temporada» de anime: fuera las que empezaron hace más (las que no paran nunca y hunden la fila). */
    const val ANOS_TEMPORADA_ANIME = 15L

    private val conVotos = mapOf("vote_count.gte" to "200")
    private val anime = mapOf("with_genres" to "16", "with_original_language" to "ja")
    private val sinInfantil = mapOf("without_genres" to INFANTIL.toString())
    private fun votos(n: Int) = mapOf("vote_count.gte" to n.toString())
    private val espanol = mapOf("with_origin_country" to "ES")
    private val P = Portada.PELICULAS
    private val S = Portada.SERIES
    private val A = Portada.ANIME
    private val PELICULA = TipoFila.PELICULA
    private val SERIE = TipoFila.SERIE
    private val POP = Orden.POPULARIDAD

    val filas = listOf(
        // Películas: las de arriba, lo español, Imprescindibles y los géneros en el orden de [Genero].
        Fila("estrenos-peliculas", "Estrenos", PELICULA, POP, votos(VOTOS_ESTRENOS), estrenoDias = DIAS_ESTRENO, portadas = setOf(P), sinRepetir = true),
        Fila("mas-visto-peliculas", "Lo más visto del mes", PELICULA, POP, portadas = setOf(P), masVisto = true, sinRepetir = true),
        Fila("cine-espanol", "Cine español", PELICULA, POP, espanol + votos(VOTOS_ESPANOLAS), portadas = setOf(P)),
        Fila("imprescindibles-peliculas", "Imprescindibles", PELICULA, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_PELICULAS), portadas = setOf(P)),
        Fila("accion", "Acción", PELICULA, POP, conVotos + ("with_genres" to "28"), portadas = setOf(P), genero = Genero.ACCION, soloAvanzado = true),
        Fila("animacion", "Animación", PELICULA, POP, conVotos + ("with_genres" to "16"), portadas = setOf(P), genero = Genero.ANIMACION),
        Fila("ciencia-ficcion", "Ciencia ficción", PELICULA, POP, conVotos + ("with_genres" to "878"), portadas = setOf(P), genero = Genero.CIENCIA_FICCION),
        Fila("comedia", "Comedia", PELICULA, POP, conVotos + ("with_genres" to "35"), portadas = setOf(P), genero = Genero.COMEDIA),
        Fila("documental", "Documentales", PELICULA, POP, conVotos + ("with_genres" to "99"), portadas = setOf(P), genero = Genero.DOCUMENTAL, soloAvanzado = true),
        Fila("drama", "Drama", PELICULA, POP, conVotos + ("with_genres" to "18"), portadas = setOf(P), genero = Genero.DRAMA, soloAvanzado = true),
        Fila("misterio", "Misterio", PELICULA, POP, conVotos + ("with_genres" to "9648"), portadas = setOf(P), genero = Genero.MISTERIO, soloAvanzado = true),
        Fila("romance", "Romance", PELICULA, POP, conVotos + ("with_genres" to "10749"), portadas = setOf(P), genero = Genero.ROMANCE, soloAvanzado = true),
        Fila("terror", "Terror", PELICULA, POP, conVotos + ("with_genres" to "27"), portadas = setOf(P), genero = Genero.TERROR, soloAvanzado = true),
        Fila("thriller", "Thriller", PELICULA, POP, conVotos + ("with_genres" to "53"), portadas = setOf(P), genero = Genero.THRILLER),
        // Series: lo mismo. Estrenos, sin telenovelas y con más votos y días que en películas.
        Fila("estrenos-series", "Estrenos", SERIE, POP, votos(VOTOS_ESTRENOS_SERIES) + ("without_genres" to SIN_PROGRAMAS_NI_TELENOVELAS),
            estrenoDias = DIAS_ESTRENO_SERIES, votosConPlataforma = VOTOS_ESTRENOS_SERIES_PLATAFORMA, portadas = setOf(S), sinRepetir = true),
        Fila("mas-visto-series", "Lo más visto del mes", SERIE, POP, portadas = setOf(S), masVisto = true, sinRepetir = true),
        Fila("series-espanolas", "Series españolas", SERIE, POP, espanol + votos(VOTOS_ESPANOLAS), portadas = setOf(S)),
        Fila("imprescindibles-series", "Imprescindibles", SERIE, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_SERIES), portadas = setOf(S)),
        Fila("series-accion", "Acción y aventura", SERIE, POP, conVotos + ("with_genres" to "10759"), portadas = setOf(S), genero = Genero.ACCION, soloAvanzado = true),
        Fila("series-comedia", "Comedia", SERIE, POP, conVotos + ("with_genres" to "35"), portadas = setOf(S), genero = Genero.COMEDIA),
        Fila("series-crimen", "Crimen", SERIE, POP, conVotos + ("with_genres" to "80"), portadas = setOf(S), genero = Genero.CRIMEN),
        Fila("series-documental", "Documentales", SERIE, POP, conVotos + ("with_genres" to "99"), portadas = setOf(S), genero = Genero.DOCUMENTAL, soloAvanzado = true),
        Fila("series-drama", "Drama", SERIE, POP, conVotos + ("with_genres" to "18"), portadas = setOf(S), genero = Genero.DRAMA, soloAvanzado = true),
        Fila("series-misterio", "Misterio", SERIE, POP, conVotos + ("with_genres" to "9648"), portadas = setOf(S), genero = Genero.MISTERIO, soloAvanzado = true),
        // Anime: de AniList, con TMDB y Trakt de respaldo (lo que sale si AniList no llega).
        Fila("anime-temporada", "De esta temporada", SERIE, POP, anime + sinInfantil, temporadaAnime = true, portadas = setOf(A),
            sinPlataformas = true, aniList = ListaAniList.TEMPORADA, sinRepetir = true),
        Fila("anime-mas-visto", "Lo más visto ahora", SERIE, POP, portadas = setOf(A), sinPlataformas = true, masVisto = true,
            aniList = ListaAniList.TENDENCIAS, sinRepetir = true),
        Fila("anime-imprescindibles", "Imprescindibles", SERIE, Orden.VALORACION, anime + sinInfantil + votos(VOTOS_IMPRESCINDIBLES_ANIME),
            portadas = setOf(A), sinPlataformas = true, aniList = ListaAniList.IMPRESCINDIBLES),
        Fila("anime-peliculas", "Películas de anime", PELICULA, Orden.VALORACION, anime + votos(VOTOS_PELICULAS_ANIME) + ("with_runtime.gte" to "40"),
            portadas = setOf(A), sinPlataformas = true, aniList = ListaAniList.PELICULAS),
    )

    /** Las filas de [portada] con el modo avanzado apagado: las de siempre. */
    fun filas(portada: Portada): List<Fila> = filas.filter { portada in it.portadas && !it.soloAvanzado }

    /**
     * Las filas de [portada] según el modo avanzado: apagado, las de siempre; encendido, sin las de los géneros que no
     * se han elegido y con las de los géneros nuevos que sí.
     */
    fun filas(portada: Portada, ajustes: AjustesCatalogo): List<Fila> {
        if (!ajustes.avanzado) return filas(portada)
        val elegidos = ajustes.generosElegidos
        return filas.filter { portada in it.portadas && (it.genero == null || it.genero in elegidos) }
    }

    /** Si el modo avanzado pide quitar de las películas lo que solo está en cines. */
    fun sinEstrenoDigital(fila: Fila, ajustes: AjustesCatalogo): Boolean =
        ajustes.avanzado && ajustes.sinEstrenoDigital && fila.tipo == TipoFila.PELICULA

    /**
     * Lo que el modo avanzado añade a la consulta de una fila: sin estreno digital, solo las películas que ya se han
     * estrenado en digital o en disco en algún país (`with_release_type` 4|5 hasta hoy; comprobado con TMDB el
     * 07-12-2026: quita lo que solo está en cines).
     */
    fun parametros(fila: Fila, plataforma: Plataforma?, pagina: Int, hoy: LocalDate, ajustes: AjustesCatalogo): Map<String, String> {
        val p = parametros(fila, plataforma, pagina, hoy)
        if (!sinEstrenoDigital(fila, ajustes)) return p
        return p + mapOf("with_release_type" to "4|5", "release_date.lte" to hoy.toString())
    }

    /** Tertulias, noticias y realities: llenan las series de España y no son lo que se busca aquí. */
    const val SIN_PROGRAMAS = "10763,10764,10767"
    val PROGRAMAS: Set<Int> = SIN_PROGRAMAS.split(',').map { it.toInt() }.toSet()

    /** Lo mismo y, además, las telenovelas (10766): en Estrenos de series colaban culebrones diarios. */
    const val SIN_PROGRAMAS_NI_TELENOVELAS = "10763,10764,10766,10767"

    /** Género infantil de las series de TMDB (fuera del anime: lo de siempre para niños hundía las filas). */
    const val INFANTIL = 10762

    /** Parámetros de `discover/<movie|tv>` para una fila, una plataforma (null = sin filtrar) y una página de TMDB. */
    fun parametros(fila: Fila, plataforma: Plataforma?, pagina: Int, hoy: LocalDate): Map<String, String> {
        val pelicula = fila.tipo == TipoFila.PELICULA
        val p = linkedMapOf("language" to "es-ES", "page" to pagina.toString())
        if (plataforma != null && !fila.sinPlataformas) {
            p["watch_region"] = "ES"
            p["with_watch_monetization_types"] = "flatrate"
            p["with_watch_providers"] = plataforma.id.toString()
        }
        p["sort_by"] = when (fila.orden) {
            Orden.POPULARIDAD -> "popularity.desc"
            Orden.VALORACION -> "vote_average.desc"
        }
        fila.estrenoDias?.let { dias ->
            val campo = if (pelicula) "primary_release_date" else "first_air_date"
            p["$campo.gte"] = hoy.minusDays(dias.toLong()).toString()
            p["$campo.lte"] = hoy.toString()
        }
        if (fila.temporadaAnime) {
            val (desde, hasta) = ReglasPortada.trimestre(hoy)
            p["air_date.gte"] = desde.toString()
            p["air_date.lte"] = hasta.toString()
            p["first_air_date.gte"] = hoy.minusYears(ANOS_TEMPORADA_ANIME).toString()
        }
        if (!pelicula && !fila.sinPlataformas) p["without_genres"] = SIN_PROGRAMAS
        p.putAll(fila.extra)
        if (plataforma != null && !fila.sinPlataformas) fila.votosConPlataforma?.let { p["vote_count.gte"] = it.toString() }
        return p
    }
}

/**
 * Lo que el modo avanzado de Ajustes cambia en el catálogo. Apagado (lo normal) no cambia nada. [generos]: los
 * elegidos; null si nunca se han tocado (entonces, los de serie).
 */
data class AjustesCatalogo(
    val avanzado: Boolean = false,
    val sinEstrenoDigital: Boolean = false,
    val generos: Set<Genero>? = null,
) {
    val generosElegidos: Set<Genero> get() = generos ?: Genero.entries.filter { it.deSerie }.toSet()
}
