package com.nuvio.tv.balootv.ficha

import android.content.Context
import android.util.Log
import com.nuvio.tv.BuildConfig
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.Reader
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Pide a TMDB el reparto de la ficha y la filmografía de una persona. Solo lo usa la ficha: ni el Inicio ni el
 * reproductor piden nada de esto. Una petición por ficha, aparte de la del detalle, para no hacer esperar a la cabecera;
 * lo pedido se guarda en memoria (las últimas fichas y personas) y 6 h en disco.
 */
class ClienteReparto(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
) {
    private val titulos = Recientes<String, List<Persona>>(30)
    private val personas = Recientes<String, List<Obra>>(10)

    /** Lo ya pedido de un título, sin red; null si no se ha pedido aún. */
    fun sabido(tmdbId: Int, esSerie: Boolean): List<Persona>? = titulos[clave(tmdbId, esSerie)]

    /** Quién sale en la fila; null si TMDB falla (no se recuerda), vacía si no hay nadie que enseñar. */
    suspend fun deTitulo(tmdbId: Int, esSerie: Boolean): List<Persona>? {
        val clave = clave(tmdbId, esSerie)
        titulos[clave]?.let { return it }
        val url = if (esSerie) "$base/tv/$tmdbId?language=es-ES&append_to_response=aggregate_credits&api_key=$apiKey"
        else "$base/movie/$tmdbId/credits?language=es-ES&api_key=$apiKey"
        return leer(url) { if (esSerie) Reparto.deSerie(it) else Reparto.dePelicula(it) }?.also { titulos[clave] = it }
    }

    /** Sus películas y series; null si TMDB falla. */
    suspend fun filmografia(personaId: Int, papel: Papel): List<Obra>? {
        val clave = "$personaId|${papel.name}"
        personas[clave]?.let { return it }
        return leer("$base/person/$personaId/combined_credits?language=es-ES&api_key=$apiKey") { Filmografia.de(it, papel) }
            ?.also { personas[clave] = it }
    }

    private fun clave(tmdbId: Int, esSerie: Boolean) = "${if (esSerie) "S" else "P"}|$tmdbId"

    private suspend fun <T> leer(url: String, leer: (Reader) -> T): T? = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                val cuerpo = r.body
                if (!r.isSuccessful || cuerpo == null) null else cuerpo.charStream().use(leer)
            }
        }.onFailure { Log.w(TAG, "TMDB no dio el reparto: ${it.javaClass.simpleName}") }.getOrNull()
    }

    /** Los últimos [tope] pedidos, sincronizado: la ficha y la pantalla de persona piden a la vez. */
    private class Recientes<K, V>(private val tope: Int) {
        private val mapa = object : LinkedHashMap<K, V>(tope, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?) = size > tope
        }
        @Synchronized operator fun get(k: K): V? = mapa[k]
        @Synchronized operator fun set(k: K, v: V) { mapa[k] = v }
    }

    companion object {
        private const val TAG = "BalooReparto"
        internal const val HORAS_CACHE = 6
        /** Tamaño de foto de TMDB más cercano al círculo de la fila (unos 130 px en la tele). */
        const val FOTOS = "https://image.tmdb.org/t/p/w185"
        const val CARTELES = "https://image.tmdb.org/t/p/w342"
        const val FONDOS = "https://image.tmdb.org/t/p/w1280"
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ModuloReparto {
    @Provides
    @Singleton
    fun clienteReparto(@ApplicationContext context: Context): ClienteReparto = ClienteReparto(
        OkHttpClient.Builder()
            .cache(Cache(File(context.cacheDir, "balootv_reparto"), 5L * 1024 * 1024))
            // TMDB pide revalidar enseguida; el reparto cambia poco en unas horas.
            .addNetworkInterceptor { cadena ->
                cadena.proceed(cadena.request()).newBuilder()
                    .removeHeader("Pragma")
                    .header("Cache-Control", "public, max-age=${ClienteReparto.HORAS_CACHE * 3600}")
                    .build()
            }
            .callTimeout(10, TimeUnit.SECONDS)
            .build(),
        BuildConfig.TMDB_API_KEY,
    )
}
