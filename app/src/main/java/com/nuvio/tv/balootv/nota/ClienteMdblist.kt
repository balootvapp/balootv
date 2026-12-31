package com.nuvio.tv.balootv.nota

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** Los títulos de una petición: todos del mismo tipo y con el mismo id (números de TMDB, o «tt…» de IMDb). */
data class LoteNotas(val serie: Boolean, val deImdb: Boolean, val ids: List<String>)

/** Las notas de un título, de 0 a 100, con sus dos ids (para no volver a pedirlo si sale con el otro). */
data class NotasDeTitulo(val tmdb: String?, val imdb: String?, val notas: Map<WebNota, Float>)

sealed interface RespuestaMdblist {
    /** [restantes]: las peticiones que quedan hoy; [reinicio]: cuándo vuelven a ser todas (ms). Lo que MDBList no conoce no viene. */
    data class Notas(val titulos: List<NotasDeTitulo>, val restantes: Int?, val reinicio: Long?) : RespuestaMdblist
    /** Sin cupo hasta [hasta] (ms). */
    data class Agotado(val hasta: Long) : RespuestaMdblist
    data object ClaveMala : RespuestaMdblist
    /** Sin red o error del servidor. */
    data object Fallo : RespuestaMdblist
}

/**
 * MDBList (api.mdblist.com/docs): las notas de varias webs, con la clave gratuita de cada persona. El plan gratuito da
 * 1.000 peticiones al día (se reinicia a las 00:00 UTC), y una petición admite hasta 200 títulos y cuenta como una. La
 * clave va en la dirección, así que aquí no se registra ninguna dirección ni ningún error.
 */
class ClienteMdblist(
    http: OkHttpClient,
    private val base: String = "https://api.mdblist.com",
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    // Sin seguir redirecciones: la clave no sale de este servidor.
    private val http = http.newBuilder().followRedirects(false).build()

    suspend fun leer(clave: String, lote: LoteNotas): RespuestaMdblist = withContext(Dispatchers.IO) {
        try {
            val url = "$base/${if (lote.deImdb) "imdb" else "tmdb"}/${if (lote.serie) "show" else "movie"}/".toHttpUrl()
                .newBuilder().addQueryParameter("apikey", clave).build()
            val ids = lote.ids.joinToString(",") { if (lote.deImdb) "\"$it\"" else it }
            http.newCall(Request.Builder().url(url).post("{\"ids\":[$ids]}".toRequestBody(JSON)).build()).execute().use(::entender)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            RespuestaMdblist.Fallo
        }
    }

    /** Si [clave] funciona, preguntando por un título. */
    suspend fun comprobar(clave: String): RespuestaMdblist = leer(clave, LoteNotas(serie = false, deImdb = false, ids = listOf("550")))

    private fun entender(r: Response): RespuestaMdblist = when {
        r.code == 401 || r.code == 403 -> RespuestaMdblist.ClaveMala
        r.code == 429 -> {
            val espera = r.header("Retry-After")?.trim()?.toLongOrNull()?.coerceIn(MINIMO_S, MAXIMO_S) ?: SIN_DATO_S
            RespuestaMdblist.Agotado(ahora() + espera * 1000)
        }
        !r.isSuccessful -> RespuestaMdblist.Fallo
        else -> leer(r.body!!.charStream())
            ?.let { RespuestaMdblist.Notas(it, r.header("X-RateLimit-Remaining")?.toIntOrNull(), r.header("X-RateLimit-Reset")?.toLongOrNull()?.times(1000)) }
            ?: RespuestaMdblist.Fallo
    }

    companion object {
        private val JSON = "application/json".toMediaType()
        private const val MINIMO_S = 30L
        private const val MAXIMO_S = 24 * 3600L
        private const val SIN_DATO_S = 15 * 60L

        private val FUENTES = mapOf(
            "imdb" to WebNota.IMDB, "tomatoes" to WebNota.TOMATOES, "tmdb" to WebNota.TMDB, "metacritic" to WebNota.METACRITIC,
            "trakt" to WebNota.TRAKT, "letterboxd" to WebNota.LETTERBOXD,
        )

        /**
         * La lista de títulos, leída de corrido: de cada uno solo interesan sus ids y sus notas. Se usa `score`, que MDBList
         * da siempre de 0 a 100 (`value` va en la escala de cada web, y no siempre en la que se espera). Null si no se entiende.
         */
        fun leer(entrada: Reader): List<NotasDeTitulo>? = runCatching {
            val r = JsonReader(entrada)
            val l = ArrayList<NotasDeTitulo>()
            r.beginArray()
            while (r.hasNext()) {
                var tmdb: String? = null
                var imdb: String? = null
                val notas = LinkedHashMap<WebNota, Float>()
                r.objeto { campo ->
                    when (campo) {
                        "ids" -> objeto { c ->
                            when (c) {
                                "tmdb" -> tmdb = numero()?.toLong()?.toString()
                                "imdb" -> imdb = if (peek() == JsonToken.STRING) nextString().takeIf { it.startsWith("tt") } else { skipValue(); null }
                                else -> skipValue()
                            }
                        }
                        "ratings" -> if (peek() != JsonToken.BEGIN_ARRAY) skipValue() else {
                            beginArray()
                            while (hasNext()) {
                                var web: WebNota? = null
                                var puntos: Float? = null
                                objeto { c ->
                                    when (c) {
                                        "source" -> web = if (peek() == JsonToken.STRING) FUENTES[nextString()] else { skipValue(); null }
                                        "score" -> puntos = numero()?.toFloat()?.takeIf { it > 0f && it <= 100f }
                                        else -> skipValue()
                                    }
                                }
                                val w = web
                                val p = puntos
                                if (w != null && p != null) notas[w] = p
                            }
                            endArray()
                        }
                        else -> skipValue()
                    }
                }
                if (tmdb != null || imdb != null) l += NotasDeTitulo(tmdb, imdb, notas)
            }
            r.endArray()
            l
        }.getOrNull()

        private inline fun JsonReader.objeto(campo: JsonReader.(String) -> Unit) {
            if (peek() != JsonToken.BEGIN_OBJECT) return skipValue()
            beginObject()
            while (hasNext()) campo(nextName())
            endObject()
        }

        private fun JsonReader.numero(): Double? = if (peek() == JsonToken.NUMBER) nextDouble() else { skipValue(); null }
    }
}
