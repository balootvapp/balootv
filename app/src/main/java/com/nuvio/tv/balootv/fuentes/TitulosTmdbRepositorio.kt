package com.nuvio.tv.balootv.fuentes

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.enClave
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pide a TMDB, por id de IMDb (o `tmdb:N` si la ficha no lo pudo convertir), los títulos de España y México, el original
 * y el inglés, el idioma original, la duración, si ya ha salido en casa y si hay otra película con el mismo título, para el clasificador de
 * idioma, el validador y el techo de bitrate. Guarda la respuesta en memoria por título. Si TMDB falla, devuelve la
 * petición sin títulos: el motor sigue, pero no confirma ningún enlace (no se reproduce nada solo a ciegas).
 */
class TitulosTmdbRepositorio(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
    private val hoy: () -> LocalDate = LocalDate::now,
    private val contenido: suspend () -> IdiomaContenido = { PreferenciasAparato.esperarContenido(); PreferenciasAparato.contenido },
) {
    private data class Datos(
        val titulos: TitulosTmdb,
        val duracionMin: Int?,
        val anime: Boolean,
        val homonimos: Boolean = false,
        val fechasCasa: List<String> = emptyList(),
        val cines: String? = null,
        /** Películas: el día en que se estrenó, según [EstrenoEnCasa.primero]. */
        val primerEstreno: String? = null,
        /** Series: el día en que empezó cada temporada. */
        val temporadas: Map<Int, String> = emptyMap(),
        /** false si la búsqueda de homónimos no contestó: no se guarda, para repetirla la próxima vez. */
        val completo: Boolean = true,
    )

    private val cache = ConcurrentHashMap<String, Datos>()

    /** [imdbId]: `tt…` o `tmdb:N` (lo que da [idDe]). */
    suspend fun peticion(imdbId: String, esSerie: Boolean, anio: Int?, temporada: Int?, episodio: Int?): Peticion {
        val idioma = contenido()
        val clave = "$imdbId|$esSerie${idioma.enClave}"
        val datos = cache[clave] ?: withContext(Dispatchers.IO) { runCatching { pedir(imdbId, esSerie, idioma) }.getOrNull() }
            ?.also { if (it.completo) cache[clave] = it }
        return Peticion(
            titulos = datos?.titulos ?: TitulosTmdb(),
            anio = anio,
            temporada = temporada,
            episodio = episodio,
            duracionMin = datos?.duracionMin,
            anime = datos?.anime ?: Anime.es(emptySet(), null, imdbId),
            homonimos = datos?.homonimos ?: false,
            estrenadaEnCasa = if (esSerie || datos == null) null else EstrenoEnCasa.yaSalio(datos.fechasCasa, datos.cines, hoy()),
            estrenoReciente = EstrenoEnCasa.esReciente(if (esSerie) datos?.temporadas?.get(temporada) else datos?.primerEstreno, hoy()),
        )
    }

    private fun pedir(id: String, esSerie: Boolean, contenido: IdiomaContenido): Datos? {
        val tipo = if (esSerie) "tv" else "movie"
        val tmdbId = if (id.startsWith("tmdb:")) {
            id.removePrefix("tmdb:").toIntOrNull()
        } else {
            val encontrado = json("$base/find/$id?external_source=imdb_id&api_key=$apiKey") ?: return null
            encontrado.getAsJsonArray(if (esSerie) "tv_results" else "movie_results")?.firstOrNull()?.asJsonObject?.get("id")?.asInt
        } ?: return null
        val extra = if (esSerie) "translations" else "translations,release_dates"
        val ficha = json("$base/$tipo/$tmdbId?append_to_response=$extra&api_key=$apiKey") ?: return null
        val campo = if (esSerie) "name" else "title"
        val traducciones = ficha.getAsJsonObject("translations")?.getAsJsonArray("translations")
            ?.map { it.asJsonObject }.orEmpty()
        fun traduccion(pais: String) = traducciones
            .firstOrNull { it.texto("iso_639_1") == "es" && it.texto("iso_3166_1") == pais }
            ?.let { it.getAsJsonObject("data")?.texto(campo).orEmpty() }
        fun titulo(pais: String) = traduccion(pais)?.takeIf { it.isNotBlank() }
        fun codigos(lista: String, codigo: String) = ficha.get(lista)?.takeIf { it.isJsonArray }?.asJsonArray.orEmpty()
            .mapNotNull { it.asJsonObject.texto(codigo) }
        val original = ficha.texto(if (esSerie) "original_name" else "original_title")
        val idiomaOriginal = ficha.texto("original_language")?.takeIf { it.isNotBlank() }
        val duracion = if (esSerie) {
            ficha.getAsJsonArray("episode_run_time")?.firstOrNull()?.asInt
        } else {
            ficha.get("runtime")?.takeIf { !it.isJsonNull }?.asInt
        }
        val titulos = TitulosTmdb(
            es = titulo("ES"),
            mx = titulo("MX"),
            original = original,
            en = ficha.texto(campo),
            idiomaOriginal = idiomaOriginal,
            rodaje = Rodaje.de(
                idiomaOriginal, codigos("spoken_languages", "iso_639_1"), codigos("production_countries", "iso_3166_1"), traduccion("ES"), original,
            ),
        )
        val fechas = if (esSerie) emptyList() else fechas(ficha)
        val homonimos = if (esSerie) false else runCatching { homonimos(tmdbId, titulos, ficha.texto("release_date"), contenido) }.getOrNull()
        return Datos(
            titulos,
            duracion?.takeIf { it > 0 },
            Anime.es(
                generos = ficha.getAsJsonArray("genres")?.mapNotNull { it.asJsonObject.get("id")?.asInt }?.toSet().orEmpty(),
                idiomaOriginal = titulos.idiomaOriginal,
                imdbId = id,
            ),
            // Si la búsqueda no contesta (plazo, 429…), ante la duda hay homónimos: un enlace sin año no se confirma.
            homonimos = homonimos ?: true,
            fechasCasa = fechas.filter { it.first in TIPOS_CASA }.map { it.second },
            // El tipo 1 es el pase en festival: no es estreno en cines y adelantaría la cuenta de 120 días.
            cines = fechas.filter { it.first in TIPOS_CINES }.minOfOrNull { it.second },
            primerEstreno = EstrenoEnCasa.primero(fechas, ficha.texto("release_date")),
            temporadas = if (esSerie) temporadas(ficha) else emptyMap(),
            completo = homonimos != null,
        )
    }

    /** (tipo, día) de las fechas de estreno de todos los países. Tipos de TMDB: 1-3 cines, 4 digital, 5 físico, 6 tele. */
    private fun fechas(ficha: JsonObject): List<Pair<Int, String>> =
        ficha.getAsJsonObject("release_dates")?.getAsJsonArray("results").orEmpty().flatMap { pais ->
            pais.asJsonObject.getAsJsonArray("release_dates").orEmpty().mapNotNull { f ->
                val o = f.asJsonObject
                val dia = o.texto("release_date")?.take(10) ?: return@mapNotNull null
                o.get("type")?.asInt?.let { it to dia }
            }
        }

    private fun temporadas(ficha: JsonObject): Map<Int, String> =
        ficha.getAsJsonArray("seasons").orEmpty().mapNotNull { t ->
            val o = t.asJsonObject
            val numero = o.texto("season_number")?.toIntOrNull() ?: return@mapNotNull null
            o.texto("air_date")?.let { numero to it }
        }.toMap()

    /**
     * ¿Hay otra película con alguno de sus títulos, de otro año y algo conocida? Una búsqueda por título. En latino se busca por el
     * de México, que es el que llevan sus enlaces y que en España puede ser otro; en versión original, por el original.
     */
    private fun homonimos(tmdbId: Int, titulos: TitulosTmdb, estreno: String?, contenido: IdiomaContenido): Boolean? {
        val anio = estreno?.take(4)?.toIntOrNull() ?: return false
        val latino = contenido == IdiomaContenido.LATINO
        val propios = listOfNotNull(titulos.es, titulos.mx.takeIf { latino }, titulos.original, titulos.en).map(::comoPalabras).toSet()
        val doblado = when (contenido) {
            IdiomaContenido.CASTELLANO -> titulos.es
            IdiomaContenido.LATINO -> titulos.mx ?: titulos.es
            IdiomaContenido.VERSION_ORIGINAL -> titulos.original
        }
        return listOfNotNull(doblado, titulos.en).distinct().any { t ->
            val url = "$base/search/movie".toHttpUrl().newBuilder()
                .addQueryParameter("query", t).addQueryParameter("language", (if (latino) RegionContenido.LATINO else RegionContenido.CASTELLANO).idiomaTmdb).addQueryParameter("api_key", apiKey).build()
            (json(url.toString()) ?: return null).getAsJsonArray("results").orEmpty().map { it.asJsonObject }.any { r ->
                val otroAnio = r.texto("release_date")?.take(4)?.toIntOrNull()
                r.get("id")?.asInt != tmdbId && otroAnio != null && kotlin.math.abs(otroAnio - anio) > 1 &&
                    (r.get("vote_count")?.asInt ?: 0) >= VOTOS_HOMONIMO &&
                    (comoPalabras(r.texto("title").orEmpty()) in propios || comoPalabras(r.texto("original_title").orEmpty()) in propios)
            }
        }
    }

    private fun json(url: String): JsonObject? =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            val cuerpo = r.body?.string()
            if (!r.isSuccessful || cuerpo == null) null else JsonParser.parseString(cuerpo).asJsonObject
        }

    private fun JsonObject.texto(campo: String): String? = get(campo)?.takeIf { it.isJsonPrimitive }?.asString

    private fun com.google.gson.JsonArray?.orEmpty(): List<com.google.gson.JsonElement> = this?.toList() ?: emptyList()

    companion object {
        private val TIPOS_CASA = setOf(4, 5, 6)
        private val TIPOS_CINES = setOf(2, 3)

        /** Una película poco conocida con el mismo título no confunde a los addons: hacen falta votos. */
        private const val VOTOS_HOMONIMO = 100

        /** El id que entiende [peticion] a partir del de la ficha: `tt…` sin temporada ni episodio, o `tmdb:N`. */
        fun idDe(contentId: String): String {
            val id = contentId.trim()
            return if (id.startsWith("tmdb:")) "tmdb:" + id.removePrefix("tmdb:").substringBefore(':') else id.substringBefore(':')
        }

        /** Instancia de la app: clave TMDB de compilación y tiempos cortos (no debe retrasar la elección). */
        fun deLaApp(): TitulosTmdbRepositorio = TitulosTmdbRepositorio(
            OkHttpClient.Builder().callTimeout(4, TimeUnit.SECONDS).build(),
            BuildConfig.TMDB_API_KEY,
        )
    }
}

/** ¿Ha salido ya una película en casa (digital, físico o tele en algún país)? */
object EstrenoEnCasa {
    /**
     * Las fichas de TMDB de muchas películas solo traen la fecha de cines (cine español sobre todo): sin ninguna fecha
     * de salida en casa, pasados [DIAS_CINES] días desde el estreno en cines se da por salida. Sin fechas, null.
     */
    const val DIAS_CINES = 120L
    const val DIAS_REEDICION = 730L

    /** Lo que se sigue contando como estreno reciente: el paso por cines y unas semanas más. */
    const val DIAS_RECIENTE = 180L

    /** Tipo de TMDB del pase en un festival. */
    private const val TIPO_FESTIVAL = 1

    /**
     * El primer estreno de una película: la primera fecha de cines, casa o tele. Un pase en un festival no cuenta, porque suele
     * ir meses por delante; tampoco [general], la fecha suelta de la ficha, que puede ser la de ese pase. Mandan si no hay otra
     * o si son de más de [DIAS_REEDICION] días antes: entonces lo que hay después es una reedición.
     * [fechas]: (tipo, día) de todos los países.
     */
    fun primero(fechas: List<Pair<Int, String>>, general: String?): String? {
        fun dia(texto: String?) = texto?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val normal = fechas.filter { it.first != TIPO_FESTIVAL }.mapNotNull { dia(it.second) }.minOrNull()
        val previo = (fechas.filter { it.first == TIPO_FESTIVAL }.map { it.second } + general).mapNotNull(::dia).minOrNull()
        if (normal == null || previo == null) return (normal ?: previo)?.toString()
        return (if (previo.plusDays(DIAS_REEDICION).isAfter(normal)) normal else previo).toString()
    }

    /** ¿Está por estrenar o se estrenó hace poco? [estreno]: lo que da [primero], o el día de la temporada. Sin fecha, no. */
    fun esReciente(estreno: String?, hoy: LocalDate): Boolean {
        val dia = estreno?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return false
        return dia.plusDays(DIAS_RECIENTE).isAfter(hoy)
    }

    fun yaSalio(casa: List<String>, cines: String?, hoy: LocalDate): Boolean? {
        val dias = casa.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        if (dias.any { !it.isAfter(hoy) }) return true
        val estreno = cines?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        // Con fecha de salida en casa y aún por llegar, no ha salido (un estreno con fecha digital aún por llegar). Salvo que lleve
        // años en cines: entonces esa fecha es una reedición (un 4K nuevo de una película de 1980).
        if (dias.isNotEmpty()) return estreno != null && !estreno.plusDays(DIAS_REEDICION).isAfter(hoy)
        if (estreno == null) return null
        return !estreno.plusDays(DIAS_CINES).isAfter(hoy)
    }
}

/** Punto de inyección para la app (Hilt). */
@Singleton
class ProveedorTitulosTmdb @Inject constructor() {
    val repositorio: TitulosTmdbRepositorio by lazy { TitulosTmdbRepositorio.deLaApp() }
}
