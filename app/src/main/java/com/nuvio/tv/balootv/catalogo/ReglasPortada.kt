package com.nuvio.tv.balootv.catalogo

import java.time.LocalDate

/**
 * Las reglas de Películas y Series: todo en castellano, sin anime
 * ni programas en las series y sin repetidos hacia abajo en las filas de arriba.
 */
object ReglasPortada {

    /**
     * Un título con cartel y ficha en castellano. TMDB, en `es-ES`, deja la sinopsis vacía cuando no tiene la traducción
     * (y el título en el idioma original): sin sinopsis no sale. En latino se mira después de buscar en otros idiomas lo que falte.
     */
    fun enCastellano(t: Titulo): Boolean = !t.poster.isNullOrBlank() && !t.sinopsis.isNullOrBlank() && t.nombre.isNotBlank()

    /** Animación japonesa: lo mismo con lo que se piden las filas de la pestaña Anime (género 16 e idioma `ja`). */
    fun esAnime(t: Titulo): Boolean = 16 in t.generos && t.idiomaOriginal == "ja"

    /** Tertulias, noticias y realities (los géneros que las filas de series quitan en `discover`). */
    fun esPrograma(t: Titulo): Boolean = t.generos.any { it in ConfigCatalogo.PROGRAMAS }

    /** Series para niños (el género infantil de TMDB). */
    fun esInfantil(t: Titulo): Boolean = ConfigCatalogo.INFANTIL in t.generos

    /** «Lo más visto del mes» de Trakt ya con su ficha de TMDB: en castellano y, en series, sin anime ni programas. */
    fun masVisto(tipo: TipoFila, titulos: List<Titulo>): List<Titulo> = titulos
        .filter { enCastellano(it) && (tipo == TipoFila.PELICULA || (!esAnime(it) && !esPrograma(it))) }
        .distinctBy { it.tmdbId }

    /** Lo más visto de anime de Trakt ya con su ficha de TMDB: anime de verdad, no infantil y en castellano. */
    fun animeMasVisto(titulos: List<Titulo>): List<Titulo> = titulos
        .filter { enCastellano(it) && esAnime(it) && !esInfantil(it) }
        .distinctBy { it.tmdbId }

    /**
     * La temporada de anime en curso: el trimestre natural de [hoy] (invierno ene–mar, primavera abr–jun, verano jul–sep
     * y otoño oct–dic), del primer al último día.
     */
    fun trimestre(hoy: LocalDate): Pair<LocalDate, LocalDate> {
        val desde = LocalDate.of(hoy.year, (hoy.monthValue - 1) / 3 * 3 + 1, 1)
        return desde to desde.plusMonths(3).minusDays(1)
    }

    /**
     * Una serie de la ficha que está en la temporada de anime en curso: con algún episodio (el último emitido o el
     * siguiente) dentro de [trimestre] y empezada hace menos de [ConfigCatalogo.ANOS_TEMPORADA_ANIME] años.
     */
    fun enTemporada(t: Titulo, hoy: LocalDate): Boolean {
        val (desde, hasta) = trimestre(hoy)
        fun dentro(dia: String?) = dia?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
            ?.let { !it.isBefore(desde) && !it.isAfter(hasta) } == true
        val empezo = t.fecha?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() } ?: return false
        return !empezo.isBefore(hoy.minusYears(ConfigCatalogo.ANOS_TEMPORADA_ANIME)) && (dentro(t.ultimaEmision) || dentro(t.proximaEmision))
    }

    /**
     * «De esta temporada» sin AniList: primero lo más visto de anime de Trakt que está en la temporada, en su orden, y
     * detrás lo de `discover` (ya pedido para la temporada), sin repetir.
     */
    fun temporadaAnime(deTrakt: List<Titulo>?, deTmdb: List<Titulo>, hoy: LocalDate): List<Titulo> =
        (deTrakt.orEmpty().filter { enTemporada(it, hoy) } + deTmdb).distinctBy { it.tmdbId }

    /**
     * Sin repetidos hacia abajo: en las filas con `sinRepetir`, en su orden, cada una quita lo que ya enseñan las de
     * arriba con esa marca; luego todas se quedan en [maximo]. Lo que cuenta es lo que se enseña (tras recortar), así que
     * lo que no cupo arriba puede salir abajo. Las demás filas no se tocan. Las de [enteras] (listas cerradas) no se
     * recortan.
     */
    fun sinRepetidos(filas: List<Pair<Fila, List<Titulo>>>, maximo: Int, enteras: Set<String> = emptySet()): List<Pair<Fila, List<Titulo>>> {
        val mostrados = HashSet<String>()
        return filas.map { (fila, titulos) ->
            val tope = if (fila.id in enteras) Int.MAX_VALUE else maximo
            if (!fila.sinRepetir) return@map fila to titulos.take(tope)
            val libres = titulos.filter { clave(it) !in mostrados }.take(tope)
            libres.forEach { mostrados += clave(it) }
            fila to libres
        }
    }

    private fun clave(t: Titulo) = "${t.tipo}:${t.tmdbId}"
}
