package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.acciones.DondeVisto
import com.nuvio.tv.balootv.carteles.FichaCartel
import com.nuvio.tv.balootv.carteles.GenerosCartel
import com.nuvio.tv.balootv.ficha.TextosFicha
import com.nuvio.tv.data.remote.dto.trakt.TraktIdsDto
import com.nuvio.tv.data.remote.dto.trakt.TraktMovieDto
import com.nuvio.tv.data.remote.dto.trakt.TraktShowDto
import com.nuvio.tv.data.remote.dto.trakt.TraktShowProgressResponseDto
import com.nuvio.tv.data.remote.dto.trakt.TraktWatchedShowItemDto
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate

/**
 * Un episodio con la numeración de la ficha (la de Cinemeta): con el que empieza una temporada nueva o el que sale esta semana. [fecha]: el día que
 * dice la ficha, que es el de aquí. TMDB da el del país donde se emite, y lo que sale un domingo por la noche en Estados Unidos aquí es lunes.
 */
@Serializable
data class EpisodioFicha(val temporada: Int, val episodio: Int, @Serializable(with = FechaIso::class) val fecha: LocalDate? = null)

/**
 * Lo que el Inicio guarda en disco y rehace una vez al día. [entrada] va sin [EntradaIdeas.enLista]: Seguir
 * viendo cambia a cada rato y se cruza al dibujar (Mi lista no quita nada de las filas). [enLaFicha]: por [claveTemporada] o
 * [claveEpisodio], cuál es en la ficha.
 */
@Serializable
data class InicioGuardado(
    val refrescadaEn: Long,
    /** El formato de lo guardado: si es de otro, se rehace aunque sea de hoy (la 1 no tenía géneros; la 0, ni logos). */
    val version: Int = 0,
    val entrada: EntradaIdeas,
    val series: List<SerieEstrenos>,
    val enLaFicha: Map<String, EpisodioFicha> = emptyMap(),
    /** La cuenta de Trakt con la que se hizo (su slug); null, sin cuenta: con lo visto en la tele y TMDB. */
    val cuenta: String? = null,
    /** Sin cuenta, la [SinCuenta.huella] de lo visto en la tele con que se hizo: si cambia, se rehace. */
    val huella: String? = null,
    /** Alguna petición falló al hacerlo (sin red): faltan filas, no vale para todo el día y se vuelve a intentar. */
    val incompleta: Boolean = false,
) {
    companion object {
        /**
         * La 3 trae el Inicio sin cuenta; lo guardado antes sin cuenta solo tenía lo más visto. La 4 sabe si quedó a
         * medias: lo guardado antes pudo hacerse sin red y darse por bueno. La 5 trae el próximo episodio de cada serie.
         * La 6, el día en que sale según la ficha. La 7 y la 8 deshacen los días que eran de otro episodio ([EpisodioEnLaFicha]).
         */
        const val VERSION = 8

        fun claveTemporada(titulo: Titulo, temporadaTmdb: Int) = "${titulo.clave}|$temporadaTmdb"

        fun claveEpisodio(e: EpisodioSemana) = claveEpisodio(e.titulo, e.proximo)

        fun claveEpisodio(titulo: Titulo, e: ProximoEpisodio) = "${titulo.clave}|${e.temporada}|${e.episodio}"
    }
}

/**
 * Una fila del Inicio lista para dibujar. [temporadas]: por id de cartel, dónde abrir la ficha (la temporada nueva o el
 * episodio de esta semana). [alEpisodio]: la ficha se abre con el foco en ese episodio y no en Reproducir.
 */
data class FilaInicio(
    val clave: String,
    val rotulo: Escrito,
    val items: List<MetaPreview>,
    val temporadas: Map<String, EpisodioFicha> = emptyMap(),
    val alEpisodio: Boolean = false,
) {
    constructor(clave: String, titulo: String, items: List<MetaPreview>) : this(clave, Escrito.fijo(titulo), items)

    val titulo: String get() = rotulo.texto
}

/** Un título de Seguir viendo: su id (el de la ficha: `tt…` o `tmdb:N`) y si es una serie. */
data class EnCurso(val id: String, val serie: Boolean)

/** Lo que llega de Trakt, en los tipos del Inicio. */
object DeTrakt {
    private val TERMINADAS = setOf("ended", "canceled")

    fun ids(d: TraktIdsDto?): Ids? = d?.takeIf { it.tmdb != null || it.trakt != null }?.let { Ids(it.tmdb, it.imdb, it.trakt) }

    fun pelicula(m: TraktMovieDto?): Titulo? =
        m?.let { ids(it.ids) }?.let { Titulo.minimo(Tipo.PELICULA, it, m.title.orEmpty(), m.year) }

    fun serie(s: TraktShowDto?): Titulo? =
        s?.let { ids(it.ids) }?.let { Titulo.minimo(Tipo.SERIE, it, s.title.orEmpty(), s.year) }

    fun instante(texto: String?): Instant? = texto?.let { runCatching { Instant.parse(it) }.getOrNull() }

    /** Si la serie puede estrenar temporada: ni terminada ni cancelada, y con ids de Trakt y de TMDB. */
    fun puedeEstrenar(s: TraktShowDto?): Boolean =
        s?.status?.lowercase() !in TERMINADAS && s?.ids?.trakt != null && s.ids.tmdb != null

    /**
     * Si la cuenta la sigue: ni está entre las [abandonadas] (su número de Trakt) ni se ha puesto a cero sin ver nada después.
     * Reglas 1 y 4 de `balootv-web\docs\reglas-dejar-de-seguir.md`.
     */
    fun seSigue(v: TraktWatchedShowItemDto, abandonadas: Set<Int>): Boolean {
        if (v.show?.ids?.trakt in abandonadas) return false
        val aCero = instante(v.resetAt) ?: return true
        return instante(v.lastWatchedAt)?.isBefore(aCero) != true
    }

    /** La mayor temporada con algún episodio completado (`progress/watched`); 0 si ninguna. */
    fun ultimaTemporadaVista(p: TraktShowProgressResponseDto?): Int =
        p?.seasons.orEmpty().filter { t -> t.episodes.orEmpty().any { it.completed == true } }.maxOfOrNull { it.number ?: 0 } ?: 0
}

/** Las filas del Inicio de la tele a partir de lo guardado y de lo que está en Seguir viendo ahora. Mi lista no quita nada. */
object FilasInicio {

    /** [sinSeguir]: los números de TMDB de las series que no se siguen, que no salen en las dos filas de estrenos. En las demás, sí. */
    fun de(todo: InicioGuardado, enCurso: List<EnCurso>, hoy: LocalDate, sinSeguir: Set<Int> = emptySet()): List<FilaInicio> {
        val guardado = if (sinSeguir.isEmpty()) todo else todo.copy(series = todo.series.filterNot { it.titulo.ids.tmdb in sinSeguir })
        val porImdb = indiceImdb(guardado)
        val deSeguir = enCurso.mapNotNull { marca(if (it.serie) Tipo.SERIE else Tipo.PELICULA, it.id, null, null, porImdb) }
        // La que en la ficha sale mañana aún no está disponible, aunque donde se emite ya sea su día: va con los episodios de la semana.
        val nueva = TemporadaNueva.calcular(guardado.series, hoy)
            .filterNot { guardado.enLaFicha[InicioGuardado.claveTemporada(it.titulo, it.temporada)]?.fecha?.isAfter(hoy) == true }
        val filas = Ideas.componer(guardado.entrada.copy(enLista = deSeguir), FiltroIdeas.Todo, temporadaNueva = nueva)
        val deIdeas = filas.mapNotNull { fila ->
            val clase = fila.clase
            val temporadas = (clase as? ClaseFila.TemporadaNueva)?.temporadas.orEmpty()
            val enFicha = HashMap<String, EpisodioFicha>()
            val items = fila.titulos.mapNotNull { t ->
                val temporada = temporadas[t.clave] ?: return@mapNotNull meta(t)
                val episodio = guardado.enLaFicha[InicioGuardado.claveTemporada(t, temporada)] ?: EpisodioFicha(temporada, 1)
                meta(t, Frases.ficha.temporada(episodio.temporada))?.also { enFicha[it.id] = episodio }
            }
            items.takeIf { it.isNotEmpty() }?.let { FilaInicio(clave(clase), Escrito { nombre(clase) }, it, enFicha) }
        }
        val semana = episodiosSemana(guardado, nueva, hoy) ?: return deIdeas
        val delante = deIdeas.takeWhile { it.clave == TEMPORADA }
        return delante + semana + deIdeas.drop(delante.size)
    }

    /**
     * «Episodios de esta semana», con el día y el episodio donde los demás carteles llevan el año. No es de [Ideas] porque
     * ese es el contrato con el móvil, que tiene la suya con el calendario de Trakt. Un episodio 1 que ya está en
     * «Temporada nueva disponible» no se repite.
     */
    private fun episodiosSemana(guardado: InicioGuardado, nueva: List<Estreno>, hoy: LocalDate): FilaInicio? {
        val enFicha = HashMap<String, EpisodioFicha>()
        // El día de la ficha manda, también para saber si es de esta semana.
        val series = guardado.series.map { s ->
            val dia = s.proximo?.let { guardado.enLaFicha[InicioGuardado.claveEpisodio(s.titulo, it)]?.fecha } ?: return@map s
            s.copy(proximo = s.proximo.copy(fecha = dia))
        }
        val items = EpisodiosSemana.calcular(series, hoy)
            .filterNot { e -> e.proximo.episodio == 1 && nueva.any { it.titulo.clave == e.titulo.clave && it.temporada == e.proximo.temporada } }
            .mapNotNull { e ->
                val episodio = guardado.enLaFicha[InicioGuardado.claveEpisodio(e)] ?: EpisodioFicha(e.proximo.temporada, e.proximo.episodio)
                val dia = TextosFicha.diaCercano(e.proximo.fecha, hoy)
                // El día va también sobre el cartel, para verlo sin enfocarlo; el episodio, solo en la cabecera.
                meta(e.titulo, Frases.inicio.diaYEpisodio(dia, episodio.temporada, episodio.episodio))?.copy(rotulo = dia)
                    ?.also { enFicha[it.id] = episodio }
            }
        return items.takeIf { it.isNotEmpty() }?.let { FilaInicio(EPISODIOS, Escrito { Frases.inicio.episodiosDeLaSemana }, it, enFicha, alEpisodio = true) }
    }

    /**
     * La fila de temporada (Navidad, Halloween) con las de ideas: la segunda, para no quitarle el sitio a la primera, que
     * es la más de cada uno, o la tercera si la segunda es la de episodios, que va pegada a «Temporada nueva disponible». Sin ideas no sale sola: el Inicio tiene que poder decir que no hay conexión.
     */
    fun conTemporada(ideas: List<FilaInicio>, deTemporada: FilaInicio?): List<FilaInicio> =
        if (deTemporada == null || ideas.isEmpty()) ideas else (if (ideas.getOrNull(1)?.clave == EPISODIOS) 2 else 1).let { ideas.take(it) + deTemporada + ideas.drop(it) }

    /**
     * Las sugerencias del salvapantallas: lo que sale hoy en las filas de ideas (sin cruzar con Mi lista ni Seguir
     * viendo), solo con fondo y sin repetir. Cambian cada día, como las filas.
     */
    fun salvapantallas(guardado: InicioGuardado, hoy: LocalDate, sinSeguir: Set<Int> = emptySet()): List<MetaPreview> =
        de(guardado, emptyList(), hoy, sinSeguir).flatMap { it.items }.filter { it.background != null }.distinctBy { it.id }

    /**
     * Un título de Mi lista o de Seguir viendo como [Marca]. La ficha lo nombra con `tmdb:N`, `trakt:N` o el id de
     * IMDb; las ideas, con TMDB o Trakt: un `tt…` sin más se busca entre los títulos del Inicio por su id de IMDb.
     */
    fun marca(tipo: Tipo, id: String, tmdb: Int?, trakt: Int?, porImdb: Map<Pair<Tipo, String?>, Titulo>): Marca? {
        val deTmdb = tmdb ?: id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.toIntOrNull()
        val deTrakt = trakt ?: id.removePrefix("trakt:").takeIf { id.startsWith("trakt:") }?.toIntOrNull()
        if (deTmdb != null || deTrakt != null) return Marca(tipo, Ids(deTmdb, null, deTrakt))
        return porImdb[tipo to id]?.let { Marca(tipo, it.ids) }
    }

    fun indiceImdb(guardado: InicioGuardado): Map<Pair<Tipo, String?>, Titulo> =
        todos(guardado.entrada).filter { it.ids.imdb != null }.associateBy { it.tipo to it.ids.imdb }

    fun meta(t: Titulo, detalle: String? = null): MetaPreview? {
        val id = t.ids.tmdb?.let { "tmdb:$it" } ?: t.ids.imdb ?: return null
        return MetaPreview(
            id = id,
            type = if (t.tipo == Tipo.PELICULA) ContentType.MOVIE else ContentType.SERIES,
            name = t.titulo,
            poster = t.cartel,
            posterShape = PosterShape.POSTER,
            background = t.fondo,
            logo = t.logo,
            description = t.sinopsis,
            releaseInfo = detalle ?: t.anio?.toString(),
            imdbRating = null,
            genres = t.generos,
            imdbId = t.ids.imdb,
            ficha = FichaCartel(GenerosCartel.deNombres(t.generos), t.anio?.toString()),
        )
    }

    private fun todos(e: EntradaIdeas): List<Titulo> =
        e.paraTi + e.porqueViste.flatMap { it.relacionados } + e.estaSemana + e.esteMes + e.imprescindibles

    private const val TEMPORADA = "ideas:temporada"
    private const val EPISODIOS = "ideas:episodios"

    /** Si es una de las dos filas de lo que estrenan las series que se siguen, que es donde se puede dejar de seguir una. */
    fun esDeEstrenos(clave: String?): Boolean = clave == TEMPORADA || clave == EPISODIOS

    /** Si de la fila [clave] del Inicio se quita lo que se marca como visto con ella en pantalla. */
    fun donde(clave: String): DondeVisto = when {
        esDeEstrenos(clave) -> DondeVisto.NUNCA
        clave == FilaDeTemporada.CLAVE -> DondeVisto.PESTANA
        else -> DondeVisto.IDEAS
    }

    private fun clave(c: ClaseFila): String = when (c) {
        is ClaseFila.TemporadaNueva -> TEMPORADA
        ClaseFila.ParaTi -> "ideas:para-ti"
        is ClaseFila.PorqueViste -> "ideas:porque:${c.titulo.clave}"
        ClaseFila.EstaSemana -> "ideas:semana"
        ClaseFila.EsteMes -> "ideas:mes"
        ClaseFila.Imprescindibles -> "ideas:imprescindibles"
    }

    private fun nombre(c: ClaseFila): String = when (c) {
        is ClaseFila.TemporadaNueva -> Frases.inicio.temporadaNueva
        ClaseFila.ParaTi -> Frases.inicio.paraTi
        is ClaseFila.PorqueViste -> Frases.inicio.porqueViste(c.titulo.titulo)
        ClaseFila.EstaSemana -> Frases.inicio.masVistoSemana
        ClaseFila.EsteMes -> Frases.inicio.masVistoMes
        ClaseFila.Imprescindibles -> Frases.inicio.imprescindibles
    }
}
