package com.nuvio.tv.balootv.catalogo

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Un cartel de la lista de imágenes de TMDB (`/{tv|movie}/{id}/images`). */
data class ImagenTmdb(val ruta: String, val idioma: String?, val nota: Double, val votos: Int)

/**
 * Qué cartel lleva un anime. Con `language=es-ES`, si no hay cartel en castellano TMDB da el del idioma original (casi
 * siempre en japonés), y así no se reconoce la serie. Primero el mejor en castellano, si no el mejor en inglés; sin
 * ninguno, el de siempre (null).
 */
object ReglaCartel {

    fun elegir(imagenes: List<ImagenTmdb>): String? =
        mejor(imagenes, "es") ?: mejor(imagenes, "en")

    /** El de más nota y, a igual nota, el de más votos. */
    private fun mejor(imagenes: List<ImagenTmdb>, idioma: String): String? =
        imagenes.filter { it.idioma == idioma }
            .maxWithOrNull(compareBy<ImagenTmdb>({ it.nota }, { it.votos }))?.ruta

    /** Los carteles de una respuesta de `images`; null si no se puede leer. */
    fun imagenes(cuerpo: String): List<ImagenTmdb>? = runCatching {
        JsonParser.parseString(cuerpo).asJsonObject.getAsJsonArray("posters")?.mapNotNull { e ->
            val o = e.asJsonObject
            val ruta = o.get("file_path")?.takeIf { !it.isJsonNull }?.asString ?: return@mapNotNull null
            ImagenTmdb(
                ruta,
                o.get("iso_639_1")?.takeIf { !it.isJsonNull }?.asString,
                o.get("vote_average")?.takeIf { !it.isJsonNull }?.asDouble ?: 0.0,
                o.get("vote_count")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
            )
        }.orEmpty()
    }.getOrNull()
}

/**
 * Los carteles elegidos con [ReglaCartel] para los títulos de las filas de Anime: se buscan por detrás, de uno en uno
 * (con el mismo [turno] que el cruce con AniList), y se guardan un día de Madrid. Mientras no se sabe, el cartel de
 * siempre; un fallo de TMDB no se guarda. Lo elegido vale también donde vuelva a salir el título (Buscar, Inicio, Mi
 * lista), y se sigue usando hasta que se renueva al día siguiente.
 */
class CartelesAnime(
    private val tmdb: FuenteTmdb,
    private val carpeta: File?,
    private val hoy: () -> LocalDate,
    private val turno: Semaphore = Semaphore(1),
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    /** Lo elegido de un título: [ruta] null si no hay cartel en castellano ni en inglés (queda el de siempre). */
    private class Elegido(val dia: LocalDate, val ruta: String?)

    private val elegidos = ConcurrentHashMap<String, Elegido>()
    private val pendientes = Channel<List<Titulo>>(Channel.UNLIMITED)
    private val disco = Mutex()
    @Volatile private var leido = false

    init {
        ambito.launch {
            cargar()
            for (lote in pendientes) runCatching { resolver(lote) }.onFailure { Log.w(TAG, "No se pudieron mirar los carteles", it) }
        }
    }

    /** La ruta del cartel elegido de un título, si ya se sabe; null si no (queda el de siempre). Al momento, sin red. */
    fun ruta(tipo: TipoFila, tmdbId: Int): String? = elegidos[clave(tipo, tmdbId)]?.ruta

    /** Que se busquen por detrás los carteles de estos títulos que hoy aún no se han mirado. No espera. */
    fun pedirLuego(titulos: List<Titulo>) {
        if (titulos.isNotEmpty()) pendientes.trySend(titulos)
    }

    /** Busca los que faltan hoy, de uno en uno, y guarda. Público para las pruebas. */
    suspend fun resolver(titulos: List<Titulo>) {
        cargar()
        val dia = hoy()
        var nuevos = 0
        for (t in titulos.distinctBy { clave(it.tipo, it.tmdbId) }) {
            val k = clave(t.tipo, t.tmdbId)
            if (elegidos[k]?.dia == dia) continue
            val imagenes = turno.withPermit { tmdb.carteles(t.tipo, t.tmdbId) } ?: continue // falla: no se guarda
            elegidos[k] = Elegido(dia, ReglaCartel.elegir(imagenes))
            // Se guarda cada poco: si la app se cierra a mitad, lo mirado no se vuelve a pedir hoy.
            if (++nuevos % GUARDAR_CADA == 0) disco.withLock { escribir() }
        }
        if (nuevos % GUARDAR_CADA != 0) disco.withLock { escribir() }
    }

    private fun clave(tipo: TipoFila, id: Int) = "${tipo.name}:$id"

    /** Lee lo guardado (una vez); quien pinta filas lo llama antes, para no enseñar el cartel viejo de lo ya sabido. */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return@withLock
            withContext(Dispatchers.IO) {
                val f = carpeta?.let { File(it, FICHERO) }?.takeIf { it.exists() } ?: return@withContext
                runCatching {
                    val o = JsonParser.parseString(f.readText()).asJsonObject
                    if (o.get("version")?.asInt != VERSION) return@runCatching
                    o.getAsJsonObject("carteles")?.entrySet()?.forEach { (k, v) ->
                        val e = v.asJsonObject
                        elegidos.putIfAbsent(k, Elegido(LocalDate.parse(e.get("dia").asString), e.get("ruta")?.takeIf { !it.isJsonNull }?.asString))
                    }
                }.onFailure { Log.w(TAG, "No se pudo leer lo guardado de los carteles", it) }
            }
            leido = true
        }
    }

    private suspend fun escribir() = withContext(Dispatchers.IO) {
        val f = carpeta?.let { File(it, FICHERO) } ?: return@withContext
        runCatching {
            val o = JsonObject()
            o.addProperty("version", VERSION)
            o.add("carteles", JsonObject().apply {
                elegidos.forEach { (k, e) ->
                    add(k, JsonObject().apply { addProperty("dia", e.dia.toString()); addProperty("ruta", e.ruta) })
                }
            })
            Ficheros.reemplazar(f, o.toString())
        }.onFailure { Log.w(TAG, "No se pudieron guardar los carteles", it) }
    }

    companion object {
        private const val TAG = "BalooCarteles"
        const val FICHERO = "balootv_carteles_anime.json"
        /** Si cambia la regla, se sube: lo guardado con otra versión no se usa y se vuelve a buscar. */
        const val VERSION = 1
        private const val GUARDAR_CADA = 10
    }
}
