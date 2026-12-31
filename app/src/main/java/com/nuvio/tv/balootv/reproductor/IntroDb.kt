package com.nuvio.tv.balootv.reproductor

import android.util.Log
import com.nuvio.tv.data.remote.api.IntroDbApi
import com.nuvio.tv.data.remote.api.IntroDbSegment
import com.nuvio.tv.data.remote.api.IntroDbSegmentsResponse
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** La respuesta de IntroDB en los tramos de BalooTV. Un tramo sin tiempos o al revés se ignora. */
internal fun IntroDbSegmentsResponse.aSaltos(): Saltos = Saltos(
    intro = intro.aTramo(),
    resumen = recap.aTramo(),
    creditos = outro.aTramo(),
    escena = postCredits.aTramo(),
)

private fun IntroDbSegment?.aTramo(): Tramo? {
    if (this == null) return null
    val desde = startMs ?: startSec?.takeIf { it.isFinite() }?.let { (it * 1_000).toLong() } ?: return null
    val hasta = endMs ?: endSec?.takeIf { it.isFinite() }?.let { (it * 1_000).toLong() } ?: return null
    if (desde < 0 || hasta <= desde) return null
    return Tramo(desde, hasta)
}

/**
 * Pide a IntroDB los tramos de un episodio o una película. Si no contesta en [ESPERA_MS], falla o no sabe nada, son
 * [Saltos.NINGUNO]: no sale ningún botón y el final va por la duración. La reproducción nunca lo espera (se pide
 * aparte). [tmdbAImdb] pasa un id de TMDB de película a IMDb, que es lo que entiende IntroDB.
 */
class ClienteIntroDb(
    private val api: IntroDbApi,
    private val tmdbAImdb: suspend (Int) -> String?,
) {
    private val cache = ConcurrentHashMap<String, Saltos>()

    suspend fun saltos(ids: List<String?>, pelicula: Boolean, temporada: Int?, episodio: Int?): Saltos {
        val limpios = ids.filterNotNull().filter { it.isNotBlank() }.distinct()
        if (!pelicula && (temporada == null || episodio == null)) return Saltos.NINGUNO
        return withTimeoutOrNull(ESPERA_MS) {
            val imdb = imdbDe(limpios) ?: if (pelicula) tmdbDe(limpios)?.let { tmdbAImdb(it) } else null
            if (imdb == null) return@withTimeoutOrNull Saltos.NINGUNO
            val clave = if (pelicula) "peli:$imdb" else "$imdb:$temporada:$episodio"
            cache[clave] ?: pedir(imdb, pelicula, temporada, episodio)?.also { cache[clave] = it } ?: Saltos.NINGUNO
        } ?: Saltos.NINGUNO
    }

    /** Null si no se pudo saber (error o sin red); así no se guarda en la caché y se pide otra vez la próxima. */
    private suspend fun pedir(imdb: String, pelicula: Boolean, temporada: Int?, episodio: Int?): Saltos? = try {
        val r = if (pelicula) api.getSegments(imdb, isMovie = true) else api.getSegments(imdb, temporada, episodio)
        val cuerpo = r.body()
        when {
            r.isSuccessful && cuerpo != null -> cuerpo.aSaltos()
            r.code() == 404 -> Saltos.NINGUNO
            else -> null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d("IntroDb", "Sin datos de IntroDB: ${e.javaClass.simpleName}")
        null
    }

    companion object {
        const val URL = "https://api.introdb.app/"

        /** Lo más que se espera a IntroDB (el plan: 2,5 s). */
        const val ESPERA_MS = 2_500L

        private val IMDB = Regex("tt[0-9]+")

        /** El id de IMDb de «tt0903747» o «tt0903747:1:2». */
        fun imdbDe(ids: List<String>): String? =
            ids.firstNotNullOfOrNull { id -> id.substringBefore(':').takeIf { IMDB.matches(it) } }

        /** El número de «tmdb:603». */
        fun tmdbDe(ids: List<String>): Int? = ids.firstNotNullOfOrNull { id ->
            val partes = id.split(':')
            if (partes.size >= 2 && partes[0] == "tmdb") partes[1].toIntOrNull() else null
        }
    }
}
