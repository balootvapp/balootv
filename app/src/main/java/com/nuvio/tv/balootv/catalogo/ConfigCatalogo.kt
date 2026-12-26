package com.nuvio.tv.balootv.catalogo

import java.time.LocalDate

/** Plataforma de streaming en España, con su id y la ruta de su logo en TMDB. */
data class Plataforma(val id: Int, val nombre: String, val logo: String)

enum class TipoFila { PELICULA, SERIE }

enum class Orden { POPULARIDAD, VALORACION }

/**
 * Los géneros con fila en Películas o en Series. [deSerie]: los que salen mientras no se toquen Ajustes › Catálogo ›
 * Filas; los demás, solo si se encienden allí. Su orden es el de fábrica de las filas de géneros.
 */
enum class Genero(val deSerie: Boolean) {
    ACCION(false),
    ANIMACION(true),
    CIENCIA_FICCION(true),
    COMEDIA(true),
    CRIMEN(true),
    DOCUMENTAL(false),
    DRAMA(false),
    MISTERIO(false),
    ROMANCE(false),
    TERROR(false),
    THRILLER(true),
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
 * `genero`: la fila es la de ese género; de fábrica sale si es de los de serie ([Genero.deSerie]).
 * `encendida`: false en una fila que de fábrica no sale y se enciende en Ajustes › Catálogo › Filas.
 * `tematica`: es un tema ([Temas]); en Ajustes va en su propio grupo.
 * `temporada`: solo sale esos días del año, si está encendida.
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
    val encendida: Boolean = true,
    val tematica: Boolean = false,
    val temporada: Temporada? = null,
) {
    /** Si sale mientras no se toque ([FilasElegidas]). */
    val deFabrica: Boolean get() = encendida && genero?.deSerie != false

    /** Si [dia] es de los suyos: siempre, menos en las de temporada. */
    fun toca(dia: LocalDate): Boolean = temporada?.contains(dia) != false
}

/**
 * Catálogo de BalooTV como código: Películas y Series con las
 * mismas ideas y en el mismo orden de fábrica (Lo más visto del mes, Estrenos, lo español, Imprescindibles y los géneros al final),
 * pedidas a todo el catálogo y en castellano. Las plataformas solo filtran si se elige una. Anime: la temporada, lo
 * más visto ahora, los imprescindibles y las películas. Las temáticas ([Temas]) se suman a Películas y Series: las de
 * temporada, detrás de lo más visto y solo en sus días; las demás, al final y apagadas hasta que se enciendan.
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

    private fun temas(lista: List<Fila>, portada: Portada) = lista.filter { portada in it.portadas }.toTypedArray()

    val filas = listOf(
        // Películas: las de arriba, lo español, Imprescindibles y los géneros en el orden de [Genero].
        Fila("mas-visto-peliculas", "Lo más visto del mes", PELICULA, POP, portadas = setOf(P), masVisto = true, sinRepetir = true),
        *temas(Temas.deTemporada, P),
        Fila("estrenos-peliculas", "Estrenos", PELICULA, POP, votos(VOTOS_ESTRENOS), estrenoDias = DIAS_ESTRENO, portadas = setOf(P), sinRepetir = true),
        Fila("cine-espanol", "Cine español", PELICULA, POP, espanol + votos(VOTOS_ESPANOLAS), portadas = setOf(P)),
        Fila("imprescindibles-peliculas", "Imprescindibles", PELICULA, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_PELICULAS), portadas = setOf(P)),
        Fila("accion", "Acción", PELICULA, POP, conVotos + ("with_genres" to "28"), portadas = setOf(P), genero = Genero.ACCION),
        Fila("animacion", "Animación", PELICULA, POP, conVotos + ("with_genres" to "16"), portadas = setOf(P), genero = Genero.ANIMACION),
        Fila("ciencia-ficcion", "Ciencia ficción", PELICULA, POP, conVotos + ("with_genres" to "878"), portadas = setOf(P), genero = Genero.CIENCIA_FICCION),
        Fila("comedia", "Comedia", PELICULA, POP, conVotos + ("with_genres" to "35"), portadas = setOf(P), genero = Genero.COMEDIA),
        Fila("documental", "Documentales", PELICULA, POP, conVotos + ("with_genres" to "99"), portadas = setOf(P), genero = Genero.DOCUMENTAL),
        Fila("drama", "Drama", PELICULA, POP, conVotos + ("with_genres" to "18"), portadas = setOf(P), genero = Genero.DRAMA),
        Fila("misterio", "Misterio", PELICULA, POP, conVotos + ("with_genres" to "9648"), portadas = setOf(P), genero = Genero.MISTERIO),
        Fila("romance", "Romance", PELICULA, POP, conVotos + ("with_genres" to "10749"), portadas = setOf(P), genero = Genero.ROMANCE),
        Fila("terror", "Terror", PELICULA, POP, conVotos + ("with_genres" to "27"), portadas = setOf(P), genero = Genero.TERROR),
        Fila("thriller", "Thriller", PELICULA, POP, conVotos + ("with_genres" to "53"), portadas = setOf(P), genero = Genero.THRILLER),
        *temas(Temas.fijas, P),
        // Series: lo mismo. Estrenos, sin telenovelas y con más votos y días que en películas.
        Fila("mas-visto-series", "Lo más visto del mes", SERIE, POP, portadas = setOf(S), masVisto = true, sinRepetir = true),
        *temas(Temas.deTemporada, S),
        Fila("estrenos-series", "Estrenos", SERIE, POP, votos(VOTOS_ESTRENOS_SERIES) + ("without_genres" to SIN_PROGRAMAS_NI_TELENOVELAS),
            estrenoDias = DIAS_ESTRENO_SERIES, votosConPlataforma = VOTOS_ESTRENOS_SERIES_PLATAFORMA, portadas = setOf(S), sinRepetir = true),
        Fila("series-espanolas", "Series españolas", SERIE, POP, espanol + votos(VOTOS_ESPANOLAS), portadas = setOf(S)),
        Fila("imprescindibles-series", "Imprescindibles", SERIE, Orden.VALORACION, votos(VOTOS_IMPRESCINDIBLES_SERIES), portadas = setOf(S)),
        Fila("series-accion", "Acción y aventura", SERIE, POP, conVotos + ("with_genres" to "10759"), portadas = setOf(S), genero = Genero.ACCION),
        Fila("series-comedia", "Comedia", SERIE, POP, conVotos + ("with_genres" to "35"), portadas = setOf(S), genero = Genero.COMEDIA),
        Fila("series-crimen", "Crimen", SERIE, POP, conVotos + ("with_genres" to "80"), portadas = setOf(S), genero = Genero.CRIMEN),
        Fila("series-documental", "Documentales", SERIE, POP, conVotos + ("with_genres" to "99"), portadas = setOf(S), genero = Genero.DOCUMENTAL),
        Fila("series-drama", "Drama", SERIE, POP, conVotos + ("with_genres" to "18"), portadas = setOf(S), genero = Genero.DRAMA),
        Fila("series-misterio", "Misterio", SERIE, POP, conVotos + ("with_genres" to "9648"), portadas = setOf(S), genero = Genero.MISTERIO),
        *temas(Temas.fijas, S),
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

    /** Todas las filas de [portada] en el orden de fábrica, también las que de fábrica no salen. */
    fun todas(portada: Portada): List<Fila> = filas.filter { portada in it.portadas }

    /** Las filas de [portada] que salen el día [hoy], en el orden elegido en Ajustes › Catálogo. */
    fun filas(portada: Portada, hoy: LocalDate, ajustes: AjustesCatalogo = AjustesCatalogo()): List<Fila> {
        val elegidas = ajustes.de(portada)
        return elegidas.ordenadas(todas(portada)).filter { elegidas.visible(it) && it.toca(hoy) }
    }

    /** Si Ajustes › Catálogo pide quitar de las películas lo que solo está en cines. */
    fun sinEstrenoDigital(fila: Fila, ajustes: AjustesCatalogo): Boolean =
        ajustes.sinEstrenoDigital && fila.tipo == TipoFila.PELICULA

    /**
     * Lo que Ajustes (Catálogo y su grupo en la avanzada) añade a la consulta de una fila: sin estreno digital, solo las películas que ya se han
     * estrenado en digital o en disco en algún país (`with_release_type` 4|5 hasta hoy; comprobado con TMDB:
     * quita lo que solo está en cines).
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

/** Lo que Ajustes › Catálogo cambia en el catálogo; sin tocar, nada. [filas]: solo las pestañas que se han tocado. */
data class AjustesCatalogo(
    val sinEstrenoDigital: Boolean = false,
    val filas: Map<Portada, FilasElegidas> = emptyMap(),
    /** Configuración avanzada › «Ocultar lo ya visto»: fuera de las pestañas las películas vistas y las series terminadas. */
    val ocultarVistos: Boolean = false,
) {
    fun de(portada: Portada): FilasElegidas = filas[portada] ?: FilasElegidas()

    fun con(portada: Portada, elegidas: FilasElegidas): AjustesCatalogo =
        copy(filas = if (elegidas.deFabrica) filas - portada else filas + (portada to elegidas))
}
