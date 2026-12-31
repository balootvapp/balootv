package com.nuvio.tv.balootv.catalogo

import android.content.Context
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ReglaEspana
import com.nuvio.tv.balootv.idioma.ReglaFalta
import com.nuvio.tv.balootv.idioma.conVueltas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/** Lo que el catálogo necesita de TMDB; en las pruebas se sustituye por uno falso. */
interface FuenteTmdb {
    suspend fun descubrir(tipo: TipoFila, parametros: Map<String, String>): List<Titulo>?
    suspend fun buscar(tipo: TipoFila, texto: String, pagina: Int): List<Titulo>?

    /**
     * La ficha de un título en el idioma del contenido (con su estreno digital en las películas); null si TMDB falla, también
     * al pedir en otro idioma lo que falte: quien la guarda no debe quedarse con una a medias. Si lo único que falla es saber cómo se llama
     * en España, llega con el cartel que da TMDB.
     */
    suspend fun detalle(tipo: TipoFila, tmdbId: Int, hoy: LocalDate): Titulo? = null

    /** El título en inglés (para el anime sin traducción); null si TMDB falla. */
    suspend fun nombreEnIngles(tipo: TipoFila, tmdbId: Int): String? = null

    /** Cómo se llama en España (el original si no está traducido); null si TMDB falla. */
    suspend fun nombreEnEspana(tipo: TipoFila, tmdbId: Int): String? = null

    /** Lo que da [buscar] en castellano, tal cual, para comparar los carteles en latino ([CartelesLatinos]); null si TMDB falla. */
    suspend fun buscarEnEspana(tipo: TipoFila, texto: String, pagina: Int): List<Titulo>? = null

    /** Los carteles en español y en inglés de un título; null si TMDB falla. */
    suspend fun carteles(tipo: TipoFila, tmdbId: Int): List<ImagenTmdb>? = null
}

/**
 * Pide a TMDB las filas (`discover`) y las búsquedas (`search`) del catálogo. Devuelve null si TMDB falla:
 * quien llama decide qué hacer con una fila que no ha llegado. Como mucho 4 consultas a la vez, para no
 * ahogar la CPU de la tele mientras el Inicio se dibuja. Las búsquedas y las fichas van en el idioma de [region]; las filas, en
 * el que traigan sus parámetros. La caché va por dirección, así que cada idioma tiene lo suyo.
 */
class ClienteTmdbCatalogo(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
    private val region: RegionContenido = RegionContenido.CASTELLANO,
    private val turnos: Semaphore = Semaphore(4),
) : FuenteTmdb {

    /** Este mismo, con su caché y sus turnos, para el contenido de [region]. */
    fun en(region: RegionContenido): ClienteTmdbCatalogo = ClienteTmdbCatalogo(http, apiKey, base, region, turnos)

    override suspend fun descubrir(tipo: TipoFila, parametros: Map<String, String>): List<Titulo>? =
        pedir("discover/${ruta(tipo)}", parametros, tipo)

    override suspend fun buscar(tipo: TipoFila, texto: String, pagina: Int): List<Titulo>? {
        if (texto.isBlank()) return emptyList()
        val primera = buscar(tipo, texto, pagina, region.idiomaTmdb) ?: return null
        // Aquí solo se ven el cartel y el nombre: por una sinopsis que falte no se vuelve a pedir, y sin cartel no sale.
        return conLoQueFalta(region, primera, { !it.cartel.isNullOrBlank() && ReglaFalta.titulo(it) }) { buscar(tipo, texto, pagina, it) }
    }

    override suspend fun buscarEnEspana(tipo: TipoFila, texto: String, pagina: Int): List<Titulo>? = buscar(tipo, texto, pagina, RegionContenido.ESPANA)

    private suspend fun buscar(tipo: TipoFila, texto: String, pagina: Int, idioma: String): List<Titulo>? =
        pedir("search/${ruta(tipo)}", mapOf("query" to texto.trim(), "language" to idioma, "page" to pagina.toString()), tipo)

    override suspend fun detalle(tipo: TipoFila, tmdbId: Int, hoy: LocalDate): Titulo? {
        // En latino la primera respuesta trae también sus carteles, para saber si el que da es el de España.
        val conCarteles = region.vueltas.isNotEmpty()
        val cuerpo = cuerpoDeDetalle(tipo, tmdbId, region.idiomaTmdb, conCarteles) ?: return null
        val primero = leerDetalle(cuerpo, tipo, hoy) ?: return null
        val vueltas = conVueltas(region, primero, { hasta -> ReglaFalta.juntar(hasta.map { it.campos })?.let(ReglaFalta::algo) == true }) { idioma ->
            cuerpoDeDetalle(tipo, tmdbId, idioma)?.let { leerDetalle(it, tipo, hoy) }
        }
        if (!vueltas.completo) return null
        val titulo = (if (vueltas.porOrden.size == 1) primero else ReglaFalta.juntar(vueltas.porOrden.map { it.campos })?.let(primero::con)) ?: return null
        val carteles = if (conCarteles) ReglaCartel.porVotos(TmdbCatalogoJson.cartelesDeLaFicha(cuerpo)) else emptyList()
        if (!ReglaEspana.hayQueMirar(primero.campos, emptyList(), titulo.poster, carteles, region)) return titulo
        val enEspana = vueltas.enEspana?.nombre ?: nombreEnEspana(tipo, tmdbId) ?: return titulo.copy(cartelSinMirar = true)
        return titulo.copy(poster = ReglaEspana.cartel(titulo.poster, carteles, region, ReglaEspana.otroNombre(primero.campos, enEspana)))
    }

    private suspend fun cuerpoDeDetalle(tipo: TipoFila, tmdbId: Int, idioma: String, conCarteles: Boolean = false): String? {
        val ademas = listOfNotNull("release_dates".takeIf { tipo == TipoFila.PELICULA }, "images".takeIf { conCarteles })
        val parametros = mapOf("language" to idioma) +
            (if (ademas.isNotEmpty()) mapOf("append_to_response" to ademas.joinToString(",")) else emptyMap()) +
            (if (conCarteles) mapOf("include_image_language" to "es,en") else emptyMap())
        return pedirCuerpo("${ruta(tipo)}/$tmdbId", parametros)
    }

    private fun leerDetalle(cuerpo: String, tipo: TipoFila, hoy: LocalDate): Titulo? = runCatching { TmdbCatalogoJson.detalle(cuerpo, tipo, hoy) }.getOrNull()

    override suspend fun nombreEnIngles(tipo: TipoFila, tmdbId: Int): String? = nombreEn("en-US", tipo, tmdbId)

    override suspend fun nombreEnEspana(tipo: TipoFila, tmdbId: Int): String? = nombreEn(RegionContenido.ESPANA, tipo, tmdbId)

    private suspend fun nombreEn(idioma: String, tipo: TipoFila, tmdbId: Int): String? =
        pedirCuerpo("${ruta(tipo)}/$tmdbId", mapOf("language" to idioma))
            ?.let { runCatching { TmdbCatalogoJson.detalle(it, tipo, LocalDate.MIN)?.nombre }.getOrNull() }

    override suspend fun carteles(tipo: TipoFila, tmdbId: Int): List<ImagenTmdb>? =
        pedirCuerpo("${ruta(tipo)}/$tmdbId/images", mapOf("include_image_language" to "es,en"))?.let { ReglaCartel.imagenes(it) }

    private fun ruta(tipo: TipoFila) = if (tipo == TipoFila.SERIE) "tv" else "movie"

    private suspend fun pedir(camino: String, parametros: Map<String, String>, tipo: TipoFila): List<Titulo>? =
        pedirCuerpo(camino, parametros)?.let { runCatching { TmdbCatalogoJson.titulos(it, tipo) }.getOrNull() }

    private suspend fun pedirCuerpo(camino: String, parametros: Map<String, String>): String? =
        turnos.withPermit {
            withContext(Dispatchers.IO) {
                runCatching {
                    val url = "$base/$camino".toHttpUrl().newBuilder().apply {
                        parametros.forEach { (k, v) -> addQueryParameter(k, v) }
                        addQueryParameter("api_key", apiKey)
                    }.build()
                    http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                        val cuerpo = r.body?.string()
                        if (!r.isSuccessful || cuerpo == null) null else cuerpo
                    }
                }.getOrNull()
            }
        }

    companion object {
        private const val HORAS_CACHE = 6

        /**
         * Cliente de la app: caché propia en disco de 20 MB y respuestas guardadas 6 h aunque TMDB diga
         * otra cosa, para que volver a abrir la app el mismo día no repita consultas.
         */
        fun deLaApp(context: Context): ClienteTmdbCatalogo {
            val http = OkHttpClient.Builder()
                .cache(Cache(File(context.cacheDir, "balootv_tmdb"), 20L * 1024 * 1024))
                .addNetworkInterceptor { cadena ->
                    cadena.proceed(cadena.request()).newBuilder()
                        .removeHeader("Pragma")
                        .header("Cache-Control", "public, max-age=${HORAS_CACHE * 3600}")
                        .build()
                }
                .callTimeout(8, TimeUnit.SECONDS)
                .build()
            return ClienteTmdbCatalogo(http, BuildConfig.TMDB_API_KEY)
        }
    }
}
