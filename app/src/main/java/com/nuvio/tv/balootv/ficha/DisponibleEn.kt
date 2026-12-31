package com.nuvio.tv.balootv.ficha

import android.content.Context
import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.idioma.RegionContenido
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * En qué plataformas del país de su [contenido] está un título (las de suscripción, `flatrate`, de TMDB): "Disponible en" de la ficha
 * y el logo de los carteles. Lo sabido se guarda [DIAS_VALIDO] días en memoria y en [fichero], para que los carteles
 * no lo vuelvan a preguntar cada vez. Hay uno por idioma del contenido ([en]), sin compartir lo sabido. Como mucho dos consultas a la vez: los logos no pueden frenar las filas.
 */
class DisponibleEn(
    private val http: OkHttpClient,
    private val apiKey: String,
    private val base: String = "https://api.themoviedb.org/3",
    private val fichero: File? = null,
    private val hoy: () -> LocalDate = LocalDate::now,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val contenido: RegionContenido = RegionContenido.CASTELLANO,
) {
    private val otros = ConcurrentHashMap<RegionContenido, DisponibleEn>()

    /** El de [otro] contenido, siempre el mismo: con su país, su fichero y su día. */
    fun en(otro: RegionContenido): DisponibleEn {
        if (otro === contenido) return this
        return otros.computeIfAbsent(otro) {
            DisponibleEn(http, apiKey, base, fichero?.let { File(it.parentFile, otro.fichero(it.name)) }, { LocalDate.now(otro.zona) }, ambito, otro)
        }
    }

    private class Sabido(val dia: LocalDate, val ids: Set<Int>)

    private val memoria = ConcurrentHashMap<String, Sabido>()
    private val enCurso = ConcurrentHashMap<String, Deferred<Set<Int>?>>()
    private val turnos = Semaphore(2)
    private val disco = Mutex()
    @Volatile private var leido = false

    /**
     * Las plataformas de la app en las que está, en su orden; ninguna si no se sabe. Es lo de la ficha abierta: no
     * espera turno detrás de los logos de los carteles.
     */
    suspend fun de(id: String, esSerie: Boolean): List<Plataforma> {
        val ids = proveedores(id, esSerie, conTurno = false).orEmpty()
        return ConfigCatalogo.plataformas(contenido).filter { it.id in ids }
    }

    /** Ya sabido, en memoria (sin preguntar a TMDB ni leer el disco); null si no se sabe todavía. */
    fun sabido(id: String, esSerie: Boolean): Set<Int>? = vigente(clave(id, esSerie))

    /** Ya sabido, en memoria o en disco (sin preguntar a TMDB); null si no se sabe todavía. */
    suspend fun guardado(id: String, esSerie: Boolean): Set<Int>? {
        if (!leido) leer()
        return vigente(clave(id, esSerie))
    }

    /**
     * Los ids de TMDB de las plataformas de suscripción del país; null si TMDB no contesta (no se guarda). La consulta
     * sigue aunque quien la pidió se vaya (un cartel que sale de la pantalla): lo que traiga queda sabido. Dos peticiones
     * del mismo título a la vez comparten consulta.
     */
    suspend fun proveedores(id: String, esSerie: Boolean, conTurno: Boolean = true): Set<Int>? {
        if (!leido) leer()
        val clave = clave(id, esSerie)
        vigente(clave)?.let { return it }
        val pedida = enCurso.computeIfAbsent(clave) {
            ambito.async {
                try {
                    val consulta = { vigente(clave) ?: runCatching { buscar(id, esSerie) }.getOrNull() }
                    (if (conTurno) turnos.withPermit { consulta() } else consulta())
                        ?.also { memoria[clave] = Sabido(hoy(), it); guardarLuego() }
                } finally {
                    enCurso.remove(clave)
                }
            }
        }
        return pedida.await()
    }

    private fun clave(id: String, esSerie: Boolean) = "${if (esSerie) "S" else "P"}|$id"

    private fun vigente(clave: String): Set<Int>? =
        memoria[clave]?.takeIf { it.dia.plusDays(DIAS_VALIDO).isAfter(hoy()) }?.ids

    private fun buscar(id: String, esSerie: Boolean): Set<Int>? {
        val tipo = if (esSerie) "tv" else "movie"
        val tmdbId = when {
            id.startsWith("tmdb:") -> id.removePrefix("tmdb:").substringBefore(':')
            // Si TMDB falla al buscar el id, null (no se guarda); si contesta y no lo tiene, ninguna plataforma.
            id.startsWith("tt") -> (json("$base/find/${id.substringBefore(':')}?external_source=imdb_id&api_key=$apiKey") ?: return null)
                .getAsJsonArray(if (esSerie) "tv_results" else "movie_results")
                ?.firstOrNull()?.asJsonObject?.get("id")?.asString
            else -> return emptySet()
        } ?: return emptySet()
        val respuesta = json("$base/$tipo/$tmdbId/watch/providers?api_key=$apiKey") ?: return null
        return respuesta.getAsJsonObject("results")?.getAsJsonObject(contenido.pais)?.getAsJsonArray("flatrate")
            ?.mapNotNull { it.asJsonObject.get("provider_id")?.asInt }
            ?.toSet()
            .orEmpty()
    }

    private fun json(url: String): JsonObject? =
        http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            val cuerpo = r.body?.string()
            if (!r.isSuccessful || cuerpo == null) null else JsonParser.parseString(cuerpo).asJsonObject
        }

    private suspend fun leer() = disco.withLock {
        if (leido) return@withLock
        val f = fichero
        if (f != null && f.exists()) withContext(Dispatchers.IO) {
            runCatching {
                JsonParser.parseString(f.readText()).asJsonObject.entrySet().forEach { (k, v) ->
                    val o = v.asJsonObject
                    memoria.putIfAbsent(k, Sabido(LocalDate.parse(o.get("dia").asString), o.getAsJsonArray("ids").map { it.asInt }.toSet()))
                }
            }.onFailure { Log.w(TAG, "No se pudo leer lo guardado de las plataformas", it) }
        }
        leido = true
    }

    /** Se guarda en disco un poco después de la última novedad, de una vez (una fila trae muchas seguidas). */
    private fun guardarLuego() {
        if (fichero == null) return
        // Avisos sin acumular: lo que llegue mientras se escribe se guarda en la vuelta siguiente.
        avisos.trySend(Unit)
    }

    private val avisos: Channel<Unit> by lazy {
        Channel<Unit>(Channel.CONFLATED).also { canal ->
            ambito.launch {
                for (aviso in canal) {
                    delay(ESPERA_GUARDAR_MS)
                    escribir(fichero ?: return@launch)
                }
            }
        }
    }

    private suspend fun escribir(f: File) = disco.withLock {
        runCatching {
            val dia = hoy()
            val o = JsonObject()
            memoria.forEach { (k, s) ->
                if (!s.dia.plusDays(DIAS_VALIDO).isAfter(dia)) return@forEach
                o.add(k, JsonObject().apply {
                    addProperty("dia", s.dia.toString())
                    add("ids", JsonArray().apply { s.ids.forEach { add(it) } })
                })
            }
            val temporal = File(f.parentFile, "${f.name}.tmp")
            temporal.writeText(o.toString())
            if (!temporal.renameTo(f)) { f.delete(); temporal.renameTo(f) }
        }.onFailure { Log.w(TAG, "No se pudo guardar lo de las plataformas", it) }
    }

    companion object {
        private const val TAG = "BalooDisponible"
        /** Días que vale lo sabido de un título: los catálogos cambian poco de un día para otro. */
        const val DIAS_VALIDO = 3L
        const val ESPERA_GUARDAR_MS = 2_000L
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ModuloDisponibleEn {
    @Provides
    @Singleton
    fun disponibleEn(@ApplicationContext context: Context): DisponibleEn = DisponibleEn(
        OkHttpClient.Builder()
            .cache(Cache(File(context.cacheDir, "balootv_disponible"), 2L * 1024 * 1024))
            .callTimeout(10, TimeUnit.SECONDS)
            .build(),
        BuildConfig.TMDB_API_KEY,
        fichero = File(context.filesDir, "balootv_disponible.json"),
        hoy = { LocalDate.now(ZoneId.of("Europe/Madrid")) },
    )
}
