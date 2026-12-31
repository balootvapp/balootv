package com.nuvio.tv.balootv.inicio

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.idioma.CamposTmdb
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ImagenConLetras
import com.nuvio.tv.balootv.idioma.ReglaEspana
import com.nuvio.tv.balootv.idioma.ReglaFalta
import com.nuvio.tv.balootv.idioma.conVueltas
import com.nuvio.tv.balootv.idioma.legible
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.concurrent.TimeUnit

/**
 * La ficha de TMDB (`es-ES`, o la de la región pedida) de un título del Inicio, como la lee el móvil (`TmdbDtos.aTitulo` y `aEmision`): nombre,
 * cartel w342, fondo w1280 (el del catálogo; el móvil usa w780) y sinopsis; en las series, además, el estreno de cada
 * temporada (sin la 0; si el próximo episodio es el 1 de una temporada, su fecha manda) y cuántos episodios tiene cada una.
 * El logo, w500 y elegido como en la ficha (`TmdbMetadataService`): en castellano, si no en inglés, si no sin idioma. Los
 * géneros, en castellano y en el orden de TMDB, como los de la ficha. En latino, el logo y el cartel de España solo valen si allí se
 * llama igual ([ReglaEspana]).
 */
data class FichaTmdb(
    val titulo: Titulo,
    val estrenos: Map<Int, LocalDate> = emptyMap(),
    val episodiosPorTemporada: Map<Int, Int> = emptyMap(),
    /** Animación japonesa, con la misma regla que la pestaña Anime (género 16 e idioma original `ja`). */
    val anime: Boolean = false,
    /** El próximo episodio por salir, con la numeración de TMDB; el día en que sale sigue siendo él. */
    val proximo: ProximoEpisodio? = null,
    /** False si algo que faltaba en el idioma del contenido no se ha podido pedir en otro: vale para enseñarla, no para guardarla. */
    val entera: Boolean = true,
) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        fun de(cuerpo: String, tipo: Tipo, region: RegionContenido = RegionContenido.CASTELLANO): FichaTmdb? =
            de(listOf(cuerpo), tipo, region)

        /**
         * [cuerpos]: el mismo título en el idioma de [region] y en los de vuelta que hayan hecho falta. [enEspana]: el de España, si ha hecho
         * falta mirar su nombre ([hayQueMirarEspana]).
         */
        fun de(cuerpos: List<String>, tipo: Tipo, region: RegionContenido, enEspana: String? = null): FichaTmdb? {
            val detalles = cuerpos.mapNotNull(::detalle)
            val d = detalles.firstOrNull() ?: return null
            val id = d.id ?: return null
            val junto = if (detalles.size > 1) ReglaFalta.juntar(detalles.map(::campos)) else null
            val otroNombre = enEspana?.let(::detalle)?.let { ReglaEspana.otroNombre(campos(d), it.title ?: it.name) } == true
            val cartel = (junto?.cartel ?: d.posterPath).let { c ->
                if (otroNombre) ReglaEspana.cartel(c, carteles(cuerpos.first()), region, otroNombre = true) else c
            }
            val titulo = Titulo(
                tipo = tipo,
                ids = Ids(id),
                titulo = junto?.titulo ?: d.title ?: d.name ?: d.originalTitle ?: d.originalName ?: "",
                anio = (d.releaseDate ?: d.firstAirDate)?.take(4)?.toIntOrNull(),
                cartel = imagen("w342", cartel),
                fondo = imagen("w1280", d.backdropPath),
                sinopsis = (junto?.sinopsis ?: d.overview)?.takeIf { it.isNotBlank() },
                logo = imagen("w500", ReglaEspana.mejor(logos(d), region, otroNombre)),
                generos = d.genres.orEmpty().mapNotNull { it.name?.trim()?.takeIf(String::isNotEmpty) },
            )
            val temporadas = d.seasons.orEmpty().filter { (it.numero ?: 0) > 0 }
            val proximo = d.proximo?.takeIf { it.episodio == 1 && it.temporada != null }
            val estrenos = temporadas.mapNotNull { t -> fecha(t.fecha)?.let { t.numero!! to it } }.toMap() +
                listOfNotNull(proximo?.let { p -> fecha(p.fecha)?.let { p.temporada!! to it } })
            val anime = d.genres.orEmpty().any { it.id == GENERO_ANIMACION } && d.idiomaOriginal == "ja"
            val siguiente = d.proximo?.let { p ->
                ProximoEpisodio(p.temporada ?: return@let null, p.episodio ?: return@let null, fecha(p.fecha) ?: return@let null)
            }
            return FichaTmdb(titulo, estrenos, temporadas.associate { it.numero!! to (it.episodios ?: 0) }, anime, siguiente)
        }

        /** Si el logotipo o el cartel son los de España y hay que saber cómo se llama allí. */
        internal fun hayQueMirarEspana(cuerpos: List<String>, region: RegionContenido): Boolean {
            if (region.vueltas.isEmpty()) return false
            val detalles = cuerpos.mapNotNull(::detalle)
            val d = detalles.firstOrNull() ?: return false
            return ReglaEspana.hayQueMirar(campos(d), logos(d), ReglaFalta.juntar(detalles.map(::campos))?.cartel, carteles(cuerpos.first()), region)
        }

        /** Si a lo juntado de [cuerpos] le falta algo y hay que volver a pedirlo en el siguiente idioma. */
        internal fun falta(cuerpos: List<String>): Boolean =
            ReglaFalta.juntar(cuerpos.mapNotNull(::detalle).map(::campos))?.let(ReglaFalta::algo) == true

        private fun detalle(cuerpo: String): DetalleTmdb? = runCatching { json.decodeFromString(DetalleTmdb.serializer(), cuerpo) }.getOrNull()

        private fun campos(d: DetalleTmdb) =
            CamposTmdb(legible(d.title ?: d.name), d.originalTitle ?: d.originalName, d.idiomaOriginal, d.overview, d.posterPath)

        private fun logos(d: DetalleTmdb): List<ImagenConLetras> = d.images?.logos.orEmpty().filter { it.idioma in IDIOMAS_LOGO }.map(::conLetras)

        /** Los carteles, aparte: solo hacen falta en latino, y son muchos para leerlos siempre. */
        private fun carteles(cuerpo: String): List<ImagenConLetras> =
            runCatching { json.decodeFromString(CartelesTmdb.serializer(), cuerpo) }.getOrNull()?.images?.posters.orEmpty().map(::conLetras)

        private fun conLetras(i: ImagenTmdb) = ImagenConLetras(i.ruta, i.idioma, i.region)

        private val IDIOMAS_LOGO = setOf("es", "en", null)

        private const val GENERO_ANIMACION = 16

        private fun imagen(tamano: String, ruta: String?) = ruta?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/$tamano$it" }

        private fun fecha(texto: String?): LocalDate? = try {
            texto?.takeIf { it.isNotBlank() }?.let(LocalDate::parse)
        } catch (_: DateTimeParseException) {
            null
        }
    }
}

const val IMAGENES = "https://image.tmdb.org/t/p"

@Serializable
private data class DetalleTmdb(
    val id: Int? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    val seasons: List<TemporadaTmdb>? = null,
    @SerialName("next_episode_to_air") val proximo: EpisodioTmdb? = null,
    val images: ImagenesTmdb? = null,
    val genres: List<GeneroTmdb>? = null,
    @SerialName("original_language") val idiomaOriginal: String? = null,
)

/** De la misma respuesta, solo sus carteles. */
@Serializable
private data class CartelesTmdb(val images: Imagenes? = null) {
    @Serializable
    data class Imagenes(val posters: List<ImagenTmdb>? = null)
}

@Serializable
private data class GeneroTmdb(val id: Int? = null, val name: String? = null)

@Serializable
private data class ImagenesTmdb(val logos: List<ImagenTmdb>? = null)

@Serializable
private data class ImagenTmdb(
    @SerialName("iso_639_1") val idioma: String? = null,
    @SerialName("iso_3166_1") val region: String? = null,
    @SerialName("file_path") val ruta: String? = null,
)

@Serializable
private data class TemporadaTmdb(
    @SerialName("season_number") val numero: Int? = null,
    @SerialName("air_date") val fecha: String? = null,
    @SerialName("episode_count") val episodios: Int? = null,
)

@Serializable
private data class EpisodioTmdb(
    @SerialName("season_number") val temporada: Int? = null,
    @SerialName("episode_number") val episodio: Int? = null,
    @SerialName("air_date") val fecha: String? = null,
)

/**
 * Una página de resultados de TMDB (`trending`, `discover`, `recommendations`…) como títulos mínimos del Inicio, en su
 * orden: sin cartel, para adultos o con menos de [votosMinimos] votos, fuera (las recomendaciones de un estreno traen
 * rarezas de los años 50). El nombre en castellano y las imágenes los pone luego la ficha.
 */
object ListaTmdb {
    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Votos que pide una recomendación para salir: lo bastante conocida como para tenerla en castellano. Con 200, las de
     * un estreno de 2026 seguían trayendo «Mr. Arkadin» (1955); las series tienen menos votos que las películas.
     */
    fun votosRecomendacion(tipo: Tipo): Int = if (tipo == Tipo.PELICULA) 1000 else 300

    fun de(cuerpo: String, tipo: Tipo, votosMinimos: Int = 0): List<Titulo>? {
        val p = runCatching { json.decodeFromString(PaginaTmdb.serializer(), cuerpo) }.getOrNull() ?: return null
        return p.results.orEmpty().mapNotNull { r ->
            val id = r.id ?: return@mapNotNull null
            if (r.adult == true || r.posterPath.isNullOrBlank() || (r.votos ?: 0) < votosMinimos) return@mapNotNull null
            Titulo(
                tipo = tipo,
                ids = Ids(id),
                titulo = r.title ?: r.name ?: r.originalTitle ?: r.originalName ?: return@mapNotNull null,
                anio = (r.releaseDate ?: r.firstAirDate)?.take(4)?.toIntOrNull(),
                cartel = "$IMAGENES/w342${r.posterPath}",
                fondo = r.backdropPath?.takeIf { it.isNotBlank() }?.let { "$IMAGENES/w1280$it" },
                sinopsis = r.overview?.takeIf { it.isNotBlank() },
            )
        }
    }
}

@Serializable
private data class PaginaTmdb(val results: List<ResultadoTmdb>? = null)

@Serializable
private data class ResultadoTmdb(
    val id: Int? = null,
    val adult: Boolean? = null,
    val title: String? = null,
    val name: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("original_name") val originalName: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("first_air_date") val firstAirDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    @SerialName("backdrop_path") val backdropPath: String? = null,
    val overview: String? = null,
    @SerialName("vote_count") val votos: Int? = null,
)

/** Las fichas de TMDB del Inicio. null si TMDB falla o no tiene el título. */
interface FuenteFichas {
    suspend fun ficha(tipo: Tipo, tmdbId: Int): FichaTmdb?

    /** Una lista de TMDB ([ruta] sin la base, p. ej. `trending/movie/week`); null si TMDB falla. */
    suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String> = emptyMap(), votosMinimos: Int = 0): List<Titulo>? = null
}

/**
 * Pide a TMDB `movie|tv/{id}` en el idioma de [region] con sus logos, como mucho 4 a la vez para no ahogar la tele mientras dibuja. Caché
 * propia en disco de 10 MB y respuestas guardadas 24 h: el Inicio se rehace una vez al día.
 */
class ClienteTmdbInicio(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
    private val region: RegionContenido = RegionContenido.CASTELLANO,
    private val turnos: Semaphore = Semaphore(4),
) : FuenteFichas {

    /** Este mismo, con su caché y sus turnos, para el contenido de [region]. */
    fun en(region: RegionContenido): ClienteTmdbInicio = ClienteTmdbInicio(http, apiKey, base, region, turnos)

    override suspend fun ficha(tipo: Tipo, tmdbId: Int): FichaTmdb? = turnos.withPermit {
        withContext(Dispatchers.IO) {
            runCatching {
                val primero = detalle(tipo, tmdbId, region.idiomaTmdb) ?: return@runCatching null
                val vueltas = conVueltas(region, primero, FichaTmdb::falta) { idioma -> detalle(tipo, tmdbId, idioma) }
                val mirar = FichaTmdb.hayQueMirarEspana(vueltas.porOrden, region)
                val enEspana = if (mirar) vueltas.enEspana ?: detalle(tipo, tmdbId, RegionContenido.ESPANA, conImagenes = false) else null
                FichaTmdb.de(vueltas.porOrden, tipo, region, enEspana)?.copy(entera = vueltas.completo && (!mirar || enEspana != null))
            }.getOrNull()
        }
    }

    private fun detalle(tipo: Tipo, tmdbId: Int, idioma: String, conImagenes: Boolean = true): String? {
        val url = "$base/${tipo.tmdb}/$tmdbId".toHttpUrl().newBuilder()
            .addQueryParameter("language", idioma)
            .apply {
                if (!conImagenes) return@apply
                addQueryParameter("append_to_response", "images")
                addQueryParameter("include_image_language", "es,en,null")
            }
            .addQueryParameter("api_key", apiKey)
            .build()
        return http.newCall(Request.Builder().url(url).build()).execute().use { r -> r.body?.string()?.takeIf { r.isSuccessful } }
    }

    override suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String>, votosMinimos: Int): List<Titulo>? = turnos.withPermit {
        withContext(Dispatchers.IO) {
            runCatching {
                val url = "$base/$ruta".toHttpUrl().newBuilder()
                    .addQueryParameter("language", region.idiomaTmdb)
                    .apply { parametros.forEach { (k, v) -> addQueryParameter(k, v) } }
                    .addQueryParameter("api_key", apiKey)
                    .build()
                http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                    val cuerpo = r.body?.string()
                    if (!r.isSuccessful || cuerpo == null) null else ListaTmdb.de(cuerpo, tipo, votosMinimos)
                }
            }.getOrNull()
        }
    }

    companion object {
        private const val HORAS_CACHE = 24

        @Volatile
        private var unico: ClienteTmdbInicio? = null

        /** Uno para toda la app (el Inicio y Mi lista): dos cachés de OkHttp en la misma carpeta se pisan. */
        fun deLaApp(context: Context): ClienteTmdbInicio = unico ?: synchronized(this) {
            unico ?: crear(context.applicationContext).also { unico = it }
        }

        private fun crear(context: Context): ClienteTmdbInicio {
            val http = OkHttpClient.Builder()
                .cache(Cache(File(context.cacheDir, "balootv_tmdb_inicio"), 10L * 1024 * 1024))
                .addNetworkInterceptor { cadena ->
                    cadena.proceed(cadena.request()).newBuilder()
                        .removeHeader("Pragma")
                        .header("Cache-Control", "public, max-age=${HORAS_CACHE * 3600}")
                        .build()
                }
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            return ClienteTmdbInicio(http, BuildConfig.TMDB_API_KEY)
        }
    }
}
