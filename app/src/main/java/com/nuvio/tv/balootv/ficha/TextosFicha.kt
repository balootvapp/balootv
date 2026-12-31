package com.nuvio.tv.balootv.ficha

import com.nuvio.tv.balootv.fuentes.Formato
import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.fuentes.TextoSinEleccion
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.iconos.conSeparadores
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.textos.FrasesGeneros
import com.nuvio.tv.core.util.parseEpisodeReleaseLocalDate
import com.nuvio.tv.domain.model.NextToWatch
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/**
 * Botón grande de la ficha: "Continuar T2 · E3" arriba y, debajo, cuánto queda o dura y a qué hora termina
 *. [detalle] es la frase entera.
 */
data class TextoBoton(val titulo: String, val termina: TerminaALas.Partes?) {
    val detalle: String? get() = termina?.texto
}

/** Los textos de la ficha de película y de serie. */
object TextosFicha {

    /**
     * [video] es el episodio que arrancaría Reproducir (null en películas); [progreso], lo visto de él; [duracionMin], lo
     * que dura la película o ese episodio según TMDB.
     */
    fun boton(n: NextToWatch?, video: Video?, progreso: WatchProgress?, duracionMin: Int?, ahora: LocalTime): TextoBoton {
        val posicion = progreso?.let(::posicionReanudable)
        val reanudar = posicion != null && (video == null || n == null || n.isResume)
        val termina = if (reanudar) TerminaALas.partesEmpezado(posicion!!, progreso!!.duration, ahora) else TerminaALas.partesSinEmpezar(duracionMin, ahora)
        val accion = if (reanudar) Frases.ficha.continuar else Frases.ficha.reproducir
        val titulo = if (video == null) accion else Frases.ficha.botonEpisodio(accion, video.season ?: 1, video.episode ?: 1)
        return TextoBoton(titulo, termina)
    }

    /**
     * Encima del título del episodio: "Episodio 4" y, detrás, el ✓ si está visto, lo que queda si está a medias (la
     * barra ya dice que es lo que queda) o lo que dura. Sin mayúsculas.
     */
    fun etiquetaEpisodio(v: Video, visto: Boolean, progreso: WatchProgress?): List<Pieza> {
        val numero = Pieza.Texto(Frases.ficha.episodio(v.episode))
        val quedan = progreso?.let(::posicionReanudable)?.let { ((progreso.duration - it + 59_999) / 60_000).toInt() }
        val detras = when {
            visto -> Pieza.Icono(Simbolo.VISTO, Frases.ficha.visto)
            quedan != null -> Pieza.Texto(TerminaALas.duracion(quedan))
            v.runtime != null && v.runtime > 0 -> Pieza.Texto(TerminaALas.duracion(v.runtime))
            else -> null
        }
        return conSeparadores(listOf(numero), listOfNotNull(detras))
    }

    /**
     * Fecha de estreno bajo el título del episodio: "8 ene 2021", "Hoy" o, sin emitir, el calendario y "6 nov" (como el
     * móvil); null si no se sabe.
     */
    fun fechaEpisodio(estreno: String?, hoy: LocalDate): List<Pieza>? {
        val fecha = parseEpisodeReleaseLocalDate(estreno) ?: return null
        val diaMes = diaMes(fecha)
        return when {
            fecha == hoy -> listOf(Pieza.Texto(Frases.formatos.hoy))
            fecha.isBefore(hoy) -> listOf(Pieza.Texto(diaMesAnio(fecha)))
            fecha.year == hoy.year -> listOf(Pieza.Icono(Simbolo.SALE, Frases.ficha.seEstrenaEl), Pieza.Texto(diaMes))
            else -> listOf(Pieza.Icono(Simbolo.SALE, Frases.ficha.seEstrenaEl), Pieza.Texto(diaMesAnio(fecha)))
        }
    }

    private fun diaMes(fecha: LocalDate) = Frases.formatos.diaMes(fecha.dayOfMonth, fecha.monthValue)

    private fun diaMesAnio(fecha: LocalDate) = Frases.formatos.diaMesAnio(fecha.dayOfMonth, fecha.monthValue, fecha.year)

    /** El día de algo que sale en la próxima semana: "Hoy", "Mañana", "Jueves"; dentro de siete días o más, "30 dic", que con el nombre parecería hoy. */
    fun diaCercano(fecha: LocalDate, hoy: LocalDate): String = when (fecha.toEpochDay() - hoy.toEpochDay()) {
        0L -> Frases.formatos.hoy
        1L -> Frases.formatos.manana
        in 2L..6L -> Frases.formatos.dias[fecha.dayOfWeek.value - 1]
        else -> diaMes(fecha)
    }

    /** Año de cada temporada (el de su primer episodio) para las pestañas; los especiales mezclan años y no lo llevan. */
    fun aniosTemporada(videos: List<Video>): Map<Int, String> = videos
        .filter { (it.season ?: 0) > 0 }
        .mapNotNull { v -> parseEpisodeReleaseLocalDate(v.released)?.let { v.season!! to it } }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, fechas) -> fechas.min().year.toString() }

    /**
     * Año, géneros y temporadas. La escena en los créditos (C6) va detrás en su icono, y la duración bajo el botón, con
     * la hora a la que termina.
     */
    fun meta(anio: String?, generos: List<String>, temporadas: Int?): String = listOfNotNull(
        anio?.takeIf { it.isNotBlank() },
        generos(generos),
        temporadas?.takeIf { it > 0 }?.let(Frases.ficha::temporadas),
    ).joinToString(" · ")

    /**
     * Los dos primeros géneros de TMDB, en castellano y empezando en minúscula salvo el primero: "Acción, aventura",
     * "Ciencia ficción y fantasía, película de TV". El móvil los escribe igual (contrato C9, `compartido/generos.json`)
     * y el salvapantallas los pone bajo el título. Null sin géneros.
     */
    fun generos(generos: List<String>): String? = generos.take(2).takeIf { it.isNotEmpty() }
        ?.mapIndexed { i, g ->
            val es = traducirGenero(g)
            val local = Frases.formatos.local
            when {
                i == 0 -> es.replaceFirstChar { it.titlecase(local) }
                // «TV movie» empieza por unas siglas y se queda como está.
                es.getOrNull(1)?.isUpperCase() == true -> es
                else -> es.replaceFirstChar { it.lowercase(local) }
            }
        }
        ?.joinToString(", ")

    /** C9: TMDB deja en inglés varios géneros de series en es-ES y, si cae al inglés, también los de películas. */
    val TRADUCCION_GENEROS: Map<String, String> get() = traduccionGeneros(Frases.generos)

    /** La misma tabla con los nombres de [generos]. */
    fun traduccionGeneros(generos: FrasesGeneros): Map<String, String> = NOMBRE_DE_GENERO.mapValues { it.value(generos) }

    /** El nombre de TMDB en inglés y cuál es en el catálogo. */
    private val NOMBRE_DE_GENERO: Map<String, (FrasesGeneros) -> String> = mapOf(
        "Action & Adventure" to FrasesGeneros::accionYAventura,
        "Sci-Fi & Fantasy" to FrasesGeneros::cienciaFiccionYFantasia,
        "War & Politics" to FrasesGeneros::belicaYPolitica,
        "Kids" to FrasesGeneros::infantil,
        "News" to FrasesGeneros::noticias,
        "Reality" to FrasesGeneros::reality,
        "Soap" to FrasesGeneros::telenovela,
        "Talk" to FrasesGeneros::entrevistas,
        "Action" to FrasesGeneros::accion,
        "Adventure" to FrasesGeneros::aventura,
        "Animation" to FrasesGeneros::animacion,
        "Comedy" to FrasesGeneros::comedia,
        "Crime" to FrasesGeneros::crimen,
        "Documentary" to FrasesGeneros::documental,
        "Drama" to FrasesGeneros::drama,
        "Family" to FrasesGeneros::familia,
        "Fantasy" to FrasesGeneros::fantasia,
        "History" to FrasesGeneros::historia,
        "Horror" to FrasesGeneros::terror,
        "Music" to FrasesGeneros::musica,
        "Mystery" to FrasesGeneros::misterio,
        "Romance" to FrasesGeneros::romance,
        "Science Fiction" to FrasesGeneros::cienciaFiccion,
        "TV Movie" to FrasesGeneros::peliculaDeTv,
        "Thriller" to FrasesGeneros::suspense,
        "War" to FrasesGeneros::belica,
        "Western" to FrasesGeneros::western,
    )
    /** En inglés y en castellano, que es como los da TMDB también en español de México («Bélica», «Suspense»). */
    private val GENERO_POR_CLAVE = FrasesGeneros().let { castellano -> NOMBRE_DE_GENERO.values.associateBy { it(castellano).lowercase(Locale.ROOT) } } +
        NOMBRE_DE_GENERO.mapKeys { it.key.lowercase(Locale.ROOT) }

    /** [genero], como venga de TMDB, en el idioma de la aplicación; uno que no se conoce se deja igual. */
    fun traducirGenero(genero: String): String =
        genero.trim().let { GENERO_POR_CLAVE[it.lowercase(Locale.ROOT)]?.invoke(Frases.generos) ?: it }

    /**
     * Lo de debajo del botón: lo que dura o queda, la bandera con la hora de fin y la fuente ya elegida en insignias,
     * sin el códec (solo sale en «Cambiar enlace»): "2 h 9 min · ⚑ 19:55 · [4K] [HDR10] · 🔊 Castellano".
     */
    /** Bajo el botón cuando no hay ninguna fuente instalada: el botón lleva a añadirlas. */
    val SIN_FUENTES: String get() = com.nuvio.tv.balootv.fuentes.GuiaFuentes.SIN_CONTENIDO

    fun detalle(boton: TextoBoton, formato: Formato?, motivo: Motivo? = null, rodadaEnEspanol: Boolean = false, elegido: Boolean = false): List<Pieza> {
        val termina = boton.termina
        return conSeparadores(
            listOfNotNull(termina?.let { Pieza.Texto(it.medida) }),
            termina?.hora?.let { listOf(Pieza.Icono(Simbolo.TERMINA, Frases.ficha.terminaALas), Pieza.Texto(it)) }.orEmpty(),
            // Lo que elegiría la app no es lo que va a sonar: sigue con el que se eligió a mano.
            if (elegido && (formato != null || motivo != null)) listOf(Pieza.Texto(Frases.ficha.conElEnlaceElegido)) else emptyList(),
            if (elegido) emptyList() else formato?.insignias.orEmpty(),
            if (elegido) emptyList() else formato?.sonido(conCodec = false).orEmpty(),
            // Sin fuente que arranque sola, el porqué: «Aún en cines», «Solo en latino»…
            if (!elegido && formato == null && motivo != null) listOf(Pieza.Texto(TextoSinEleccion.corto(motivo, rodadaEnEspanol))) else emptyList(),
        )
    }

    /** Duración en minutos desde el texto de los metadatos ("116 min", "1h 56m", "2h", "45"). */
    fun minutos(texto: String?): Int? {
        val t = texto?.lowercase() ?: return null
        val horas = Regex("""(\d+)\s*h""").find(t)?.groupValues?.get(1)?.toInt()
        val mins = Regex("""(\d+)\s*m""").find(t)?.groupValues?.get(1)?.toInt()
        if (horas != null || mins != null) return (horas ?: 0) * 60 + (mins ?: 0)
        return Regex("""^\s*(\d+)\s*$""").find(t)?.groupValues?.get(1)?.toInt()
    }

    /**
     * Dónde va si el reproductor lo reanuda: con lo visto entre el 2 % y el 90 % (`WatchProgress.isInProgress`, la
     * misma regla que el reproductor); null si no, que entonces empieza de cero.
     */
    private fun posicionReanudable(p: WatchProgress): Long? {
        if (p.duration <= 0 || !p.isInProgress()) return null
        // Trakt trae el porcentaje y no la posición.
        val posicion = if (p.position > 0) p.position else (p.duration * p.progressPercentage).toLong()
        return posicion.takeIf { it > 0 }
    }
}
