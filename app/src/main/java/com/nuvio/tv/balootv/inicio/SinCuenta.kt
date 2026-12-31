package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.simkl.SeguidasSimkl
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate

/**
 * Un título visto en la tele, sin cuenta: su id de la ficha (`tt…` o `tmdb:N`), cuándo se vio por última vez y, en
 * las series, la mayor temporada con algún episodio terminado (0 si ninguna).
 */
data class VistoLocal(val tipo: Tipo, val id: String, val nombre: String, val vistoEn: Instant, val ultimaTemporada: Int = 0)

/**
 * El Inicio sin cuenta conectada: las mismas filas que con Trakt, hechas con lo visto en la tele y con TMDB. Con
 * Trakt conectado nada de esto se usa, salvo [masVisto], que es igual con cuenta y sin ella.
 */
object SinCuenta {
    /** Las series vistas más recientes en las que se mira si hay temporada nueva: una petición a TMDB por serie. */
    const val SERIES_A_MIRAR = 15

    /** Los títulos vistos más recientes que se traducen a TMDB (un `tt…` cuesta una petición). */
    const val A_RESOLVER = 30

    /**
     * De las series vistas, las [SERIES_A_MIRAR] más recientes que se siguen. Las que se han dejado de seguir no quitan sitio, y las de
     * en medio van también, para que al volver a seguir una salga al momento.
     */
    fun <T> aMirar(series: List<T>, sinSeguir: Set<Int>, tmdb: (T) -> Int?): List<T> {
        var seguidas = 0
        return series.takeWhile { s -> tmdb(s) in sinSeguir || seguidas++ < SERIES_A_MIRAR }
    }

    /** Los títulos vistos (además de las semillas) de cuyas recomendaciones sale «Para ti». */
    const val FUENTES_PARA_TI = 6

    /**
     * Lo visto en la tele, el último primero: películas vistas (marcadas o terminadas) y series con algún episodio
     * terminado. Lo que se está viendo a medias no cuenta.
     */
    fun vistos(marcados: List<WatchedItem>, progreso: List<WatchProgress>): List<VistoLocal> {
        data class Visto(val tipo: Tipo, val id: String, val nombre: String, val cuando: Long, val temporada: Int?)
        val todos = marcados.mapNotNull { m ->
            val tipo = tipo(m.contentType) ?: return@mapNotNull null
            if (tipo == Tipo.PELICULA && (m.season != null || m.episode != null)) return@mapNotNull null
            Visto(tipo, m.contentId, m.title, m.watchedAt, m.season)
        } + progreso.filter { it.isCompleted() }.mapNotNull { p ->
            val tipo = tipo(p.contentType) ?: return@mapNotNull null
            if (tipo == Tipo.SERIE && p.season == null) return@mapNotNull null
            Visto(tipo, p.contentId, p.name, p.lastWatched, p.season)
        }
        return todos.filter { it.id.isNotBlank() && (it.tipo == Tipo.PELICULA || it.temporada != null) }
            .groupBy { it.tipo to it.id }
            .map { (clave, vs) ->
                VistoLocal(
                    tipo = clave.first, id = clave.second,
                    nombre = vs.maxBy { it.cuando }.nombre.ifBlank { vs.firstNotNullOfOrNull { v -> v.nombre.ifBlank { null } }.orEmpty() },
                    vistoEn = Instant.ofEpochMilli(vs.maxOf { it.cuando }),
                    ultimaTemporada = if (clave.first == Tipo.SERIE) vs.maxOf { it.temporada ?: 0 } else 0,
                )
            }
            .sortedByDescending { it.vistoEn }
    }

    /**
     * Lo que, si cambia, obliga a rehacer el Inicio: qué títulos se han visto y hasta qué temporada (no cada episodio
     * ni cuándo, para no rehacerlo a cada rato). Con SIMKL, también cuáles no se siguen.
     */
    fun huella(vistos: List<VistoLocal>, seguidas: SeguidasSimkl? = null): String {
        val texto = vistos.map { "${it.tipo.name}|${it.id}|${it.ultimaTemporada}${if (it.tipo == Tipo.PELICULA || seSigue(it, null, seguidas)) "" else "|no"}" }.sorted().joinToString("\n")
        return MessageDigest.getInstance("SHA-256").digest(texto.toByteArray()).take(12).joinToString("") { "%02x".format(it) }
    }

    /** Si la serie [v] cuenta para la temporada nueva y los episodios de la semana. Sin cuenta ([seguidas] a null), todas. [ids], los que da TMDB. */
    fun seSigue(v: VistoLocal, ids: Ids?, seguidas: SeguidasSimkl?): Boolean =
        seguidas == null || seguidas.sigue(listOfNotNull(v.id, ids?.imdb, ids?.tmdb?.let { "tmdb:$it" }), v.vistoEn.toEpochMilli())

    /** El id de TMDB si la ficha lo nombra con él (`tmdb:N`); un `tt…` hay que traducirlo. */
    fun tmdbDe(id: String): Int? = id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.substringBefore(':')?.toIntOrNull()

    fun imdbDe(id: String): String? = id.substringBefore(':').takeIf { it.startsWith("tt") }

    /** Los títulos vistos de cuyas recomendaciones sale «Para ti»: los más recientes que no son semilla de hoy. */
    fun fuentesParaTi(vistos: List<VistoFechado>, semillas: List<Titulo>): List<Titulo> {
        val deHoy = semillas.mapTo(HashSet()) { it.clave }
        return vistos.sortedByDescending { it.vistoEn }.map { it.titulo }.filter { it.clave !in deHoy }
            .distinctBy { it.clave }.take(FUENTES_PARA_TI)
    }

    /**
     * «Para ti» sin cuenta: las recomendaciones de TMDB de [deFuentes] intercaladas (la primera de cada una, luego la
     * segunda…) y, detrás, las de las semillas a partir de la que ya no cabe en «Porque viste», para no quitarle
     * títulos a esa fila. En el orden del día por id de TMDB, como el de Trakt.
     */
    fun paraTi(deFuentes: List<List<Titulo>>, deSemillas: List<List<Titulo>>, hoy: LocalDate): List<Titulo> {
        val delDia = Ideas.ordenDelDia(intercalar(deFuentes).distinctBy { it.clave }, hoy, Ids::tmdb)
        val resto = intercalar(deSemillas.map { it.drop(Ideas.MAXIMO_POR_FILA) }).distinctBy { it.clave }
        return (delDia + Ideas.ordenDelDia(resto, hoy, Ids::tmdb)).distinctBy { it.clave }
    }

    /**
     * «Lo que se está viendo esta semana» y «Lo más visto del mes»: lo de Trakt, con cuenta o sin ella (son llamadas
     * públicas: antes, sin cuenta salía otra cosa de TMDB con ese nombre); si Trakt falla o no da nada, lo de TMDB.
     */
    suspend fun masVisto(
        deTrakt: suspend () -> List<Titulo>,
        deTmdb: suspend () -> List<Titulo>,
        limiteMs: Long = LIMITE_TRAKT_MS,
    ): List<Titulo> {
        val trakt = try {
            withTimeoutOrNull(limiteMs) { deTrakt() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        return trakt.orEmpty().ifEmpty { deTmdb() }
    }

    /** Lo que el Inicio espera a Trakt antes de tirar de TMDB (puede tardar mucho en contestar). */
    const val LIMITE_TRAKT_MS = 8_000L

    /** Películas y luego series, como Trakt da lo más visto. */
    fun juntar(peliculas: List<Titulo>?, series: List<Titulo>?): List<Titulo> = peliculas.orEmpty() + series.orEmpty()

    private fun intercalar(listas: List<List<Titulo>>): List<Titulo> {
        val n = listas.maxOfOrNull { it.size } ?: 0
        return (0 until n).flatMap { i -> listas.mapNotNull { it.getOrNull(i) } }
    }

    private fun tipo(contentType: String): Tipo? = when (contentType.lowercase()) {
        "movie", "film" -> Tipo.PELICULA
        "series", "tv", "show" -> Tipo.SERIE
        else -> null
    }
}
