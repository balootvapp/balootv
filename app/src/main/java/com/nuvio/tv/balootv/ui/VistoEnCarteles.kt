package com.nuvio.tv.balootv.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.reproductor.RespuestaHttp
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.domain.model.MetaPreview
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/*
 * BalooTV: la marca de «visto» en todos los carteles (Películas, Series, Anime, Inicio, Buscar, Mi lista, la saga
 * y la pantalla de persona). Lo visto se guarda con el id con el que entró (el de IMDb casi siempre en las series, el
 * `tmdb:` en las películas de SIMKL), y los carteles de BalooTV llevan el de TMDB: sin la pareja de ids no casaban.
 * Como [EnTuLista], el conjunto se calcula una vez por cambio y cada cartel solo pregunta si su id está dentro: ninguna
 * petición por cartel. La pareja de cada título visto se pregunta a TMDB una sola vez y se guarda en disco.
 */

/** Las reglas, sin estado: claves, qué hay que preguntar y el formato del disco. */
object ReglaVisto {
    /** La clave de un id con su tipo: el mismo id de TMDB es una película y una serie distintas. */
    fun clave(pelicula: Boolean, id: String): String = (if (pelicula) "p:" else "s:") + id

    /** Prefijos de los ids de anime y su nombre de fuente en ARM. */
    val FUENTES_ANIME = mapOf("kitsu:" to "kitsu", "mal:" to "myanimelist", "anilist:" to "anilist")

    private fun numerico(id: String, prefijo: String): Boolean =
        id.startsWith(prefijo) && id.length > prefijo.length && id.substring(prefijo.length).all(Char::isDigit)

    /** ¿Es un id de anime (Kitsu, MAL o AniList) cuya pareja de TMDB se pregunta a ARM? */
    fun anime(id: String): Boolean = FUENTES_ANIME.keys.any { numerico(id, it) }

    /** Los ids que tienen pareja en TMDB o en IMDb (o, si son de anime, en TMDB por ARM); los demás no se preguntan. */
    fun traducible(id: String): Boolean =
        numerico(id, "tt") || numerico(id, "tmdb:") || anime(id)

    /**
     * Un título sin pareja se guarda con el día en que se preguntó («!20439»), no para siempre: un estreno
     * reciente puede no tenerla aún en TMDB. Pasados [CADUCIDAD_DIAS] se vuelve a preguntar una vez.
     */
    const val CADUCIDAD_DIAS = 3L

    fun sinPareja(hoy: Long): String = "!$hoy"

    /** El otro id de un valor de [pares], o null si es «sin pareja» (el formato viejo, vacío, también). */
    fun pareja(valor: String?): String? = valor?.takeIf { it.isNotEmpty() && !it.startsWith("!") }

    /** ¿Hay que (volver a) preguntar por este valor? Si falta, o si es un «sin pareja» viejo o caducado. */
    fun caducado(valor: String?, hoy: Long): Boolean {
        if (valor == null) return true
        if (pareja(valor) != null) return false
        val dia = valor.removePrefix("!").toLongOrNull() ?: return true
        return hoy - dia >= CADUCIDAD_DIAS || dia > hoy
    }

    /**
     * Las claves de lo visto: cada película vista y cada serie terminada, con su id y con su pareja si se sabe
     * ([pares]: clave → el otro id, o «sin pareja» con su día si TMDB no la tiene).
     */
    fun claves(peliculas: Set<String>, series: Set<String>, pares: Map<String, String>): Set<String> {
        val claves = HashSet<String>((peliculas.size + series.size) * 2)
        fun anadir(pelicula: Boolean, id: String) {
            if (id.isBlank()) return
            val k = clave(pelicula, id)
            claves += k
            pareja(pares[k])?.let { claves += clave(pelicula, it) }
        }
        peliculas.forEach { anadir(true, it) }
        series.forEach { anadir(false, it) }
        return claves
    }

    /**
     * Qué falta preguntar, los de IMDb primero: con Trakt una película vista llega con los dos ids, y al saber la
     * pareja del `tt…` el `tmdb:` queda sabido sin otra pregunta (se vuelve a mirar [pares] antes de cada una).
     */
    fun pendientes(peliculas: Set<String>, series: Set<String>, pares: Map<String, String>, hoy: Long): List<Pair<Boolean, String>> =
        (peliculas.map { true to it } + series.map { false to it })
            .filter { (pelicula, id) -> traducible(id) && caducado(pares[clave(pelicula, id)], hoy) }
            // El anime, al final: va a otro servicio (ARM) y, si está caído, sus fallos no cortan los de TMDB.
            .sortedBy { (_, id) -> if (id.startsWith("tt")) 0 else if (anime(id)) 2 else 1 }

    /**
     * El id de TMDB de una entrada de anime según ARM (`/api/v2/ids`): solo si es del mismo tipo (película con
     * película, serie con serie). Null si ARM no la conoce o no tiene TMDB.
     *
     * Con `themoviedb-season`: si ARM la cuelga de una temporada, el `themoviedb` es el de la serie. Una película solo
     * vale sin temporada (la de Cowboy Bebop lleva el id de la serie y la temporada 0), y una serie no vale en la
     * temporada 0 (un OVA o un especial no es la serie). Sin temporada sí: ARM la deja nula cuando una entrada cubre
     * la serie entera (One Piece); que sea la única lo mira [serieEntera].
     */
    fun tmdbDeArm(pelicula: Boolean, json: String): Int? {
        val o = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val esPelicula = o.get("media")?.takeIf { it.isJsonPrimitive }?.asString.equals("MOVIE", ignoreCase = true)
        if (esPelicula != pelicula) return null
        val temporada = o.get("themoviedb-season")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
        if (pelicula && temporada != null) return null
        if (!pelicula && temporada == 0) return null
        return o.get("themoviedb")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
    }

    /**
     * Si la entrada que da ARM es la que se pidió, o si dice que no tiene ninguna («null»): el [id] de su [fuente]. Averiado,
     * contesta a cualquiera con la de otro título.
     */
    fun esLaPedida(json: String, fuente: String, id: String): Boolean {
        val o = runCatching { JsonParser.parseString(json) }.getOrNull() ?: return false
        return o.isJsonNull || o.isJsonObject && o.asJsonObject.texto(fuente) == id
    }

    /** Lo mismo con la lista de una serie de TMDB: todas sus filas son de [tmdb]. */
    fun sonDeLaPedida(json: String, tmdb: Int): Boolean {
        val lista = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonArray }?.asJsonArray ?: return false
        return lista.all { it.isJsonObject && it.asJsonObject.texto("themoviedb") == "$tmdb" }
    }

    private fun JsonObject.texto(campo: String): String? = get(campo)?.takeIf { it.isJsonPrimitive }?.asString

    /**
     * ¿La entrada de anime es la serie entera de TMDB? ARM (`/api/v2/themoviedb`) da todas las entradas que caen en
     * esa serie; si hay más de una (temporadas o partes en Kitsu y MAL), terminar una no es terminar la serie y no se
     * marca. No cuentan las películas ni los especiales (temporada 0).
     */
    fun serieEntera(json: String): Boolean {
        val lista = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonArray }?.asJsonArray ?: return false
        return lista.count { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@count false
            val media = o.get("media")?.takeIf { it.isJsonPrimitive }?.asString
            val temporada = o.get("themoviedb-season")?.takeIf { it.isJsonPrimitive }?.asString?.toIntOrNull()
            !media.equals("MOVIE", ignoreCase = true) && temporada != 0
        } == 1
    }

    /** ¿Está visto [item]? Por su id (TMDB en los catálogos de BalooTV) o por el de IMDb. */
    fun contiene(claves: Set<String>, item: MetaPreview): Boolean {
        if (claves.isEmpty()) return false
        val pelicula = item.apiType.equals("movie", ignoreCase = true)
        return clave(pelicula, item.id) in claves || item.imdbId?.let { clave(pelicula, it) in claves } == true
    }

    /**
     * Lo guardado. Las parejas de anime de antes de comprobar lo que contesta ARM (sin [REVISION] en el fichero) pueden ser de otro título: se
     * desechan y se vuelven a preguntar.
     */
    fun leer(json: String): Map<String, String> {
        val raiz = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return emptyMap()
        val comprobadas = raiz.has(REVISION)
        return raiz.entrySet().mapNotNull { (k, v) -> v.takeIf { it.isJsonPrimitive }?.asString?.let { k to it } }
            .filter { (k, _) -> k != REVISION && (comprobadas || !anime(k.substringAfter(':'))) }.toMap()
    }

    fun escribir(pares: Map<String, String>): String =
        JsonObject().apply {
            addProperty(REVISION, "1")
            pares.toSortedMap().forEach { (k, v) -> addProperty(k, v) }
        }.toString()

    /** En el fichero, que las parejas de anime que lleva se guardaron ya comprobadas. */
    private const val REVISION = "anime-comprobado"
}

/**
 * La pareja de ids (IMDb ⇄ TMDB) de lo visto: en memoria, en disco ([fichero]) y, si no, preguntada a [fuente] (que da
 * el otro id, null si no hay, o un fallo, que no se guarda y se vuelve a preguntar la próxima vez).
 */
class ParesIds(
    private val fuente: suspend (pelicula: Boolean, id: String) -> Result<String?>,
    private val fichero: File?,
    private val escritura: CoroutineDispatcher = Dispatchers.IO,
    /** Pausa entre pregunta y pregunta: la primera vez pueden ser cientos y la tele va justa. */
    private val pausaMs: Long = PAUSA_MS,
    /** El día de hoy (días desde 1970), para la caducidad de los «sin pareja». */
    private val hoy: () -> Long = { java.time.LocalDate.now().toEpochDay() },
) {
    private val _pares = MutableStateFlow<Map<String, String>>(emptyMap())
    val pares: StateFlow<Map<String, String>> = _pares.asStateFlow()
    private val turno = Mutex()
    private val lectura = Mutex()
    @Volatile private var leido = false
    /** Hay parejas publicadas en una pasada que se cortó antes de llegar al disco. */
    @Volatile private var sinGuardar = false

    /**
     * Pregunta lo que falte de [peliculas] y [series]; los cambios salen por [pares] a tandas, no uno a uno.
     * Devuelve false si paró por fallos seguidos (sin red o TMDB caído), para que quien llama lo reintente más tarde.
     */
    suspend fun completar(peliculas: Set<String>, series: Set<String>): Boolean = turno.withLock {
        cargar()
        val memoria = HashMap(_pares.value)
        var nuevos = 0
        var fallosSeguidos = 0
        var completo = true
        val dia = hoy()
        for ((pelicula, id) in ReglaVisto.pendientes(peliculas, series, memoria, dia)) {
            if (!ReglaVisto.caducado(memoria[ReglaVisto.clave(pelicula, id)], dia)) continue
            val respuesta = fuente(pelicula, id)
            if (respuesta.isFailure) {
                // Sin red o TMDB caído: se deja para la próxima vez en vez de gastar el resto.
                if (++fallosSeguidos >= FALLOS_PARA_PARAR) {
                    completo = false
                    break
                }
                continue
            }
            fallosSeguidos = 0
            val otro = respuesta.getOrNull()
            memoria[ReglaVisto.clave(pelicula, id)] = if (otro.isNullOrEmpty()) ReglaVisto.sinPareja(dia) else otro
            // La vuelta solo entre IMDb y TMDB: la de un anime no vale (el `tmdb:` de la serie no es esa temporada de
            // Kitsu, y taparía la pregunta por su `tt…`).
            if (!otro.isNullOrEmpty() && !ReglaVisto.anime(id)) memoria[ReglaVisto.clave(pelicula, otro)] = id
            if (++nuevos % TANDA == 0) {
                _pares.value = HashMap(memoria)
                sinGuardar = true
            }
            if (pausaMs > 0) delay(pausaMs)
        }
        if (nuevos > 0 || sinGuardar) {
            _pares.value = memoria
            guardar(memoria)
            sinGuardar = false
        }
        completo
    }

    /** Lee el disco una vez; la aplicación la llama al arrancar para que las marcas salgan sin esperar. */
    suspend fun cargar() {
        if (leido) return
        lectura.withLock {
            if (leido) return
            val f = fichero
            if (f != null) {
                val texto = withContext(escritura) { runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull() }
                texto?.let(ReglaVisto::leer)?.takeIf { it.isNotEmpty() }?.let { _pares.value = it }
            }
            leido = true
        }
    }

    private suspend fun guardar(pares: Map<String, String>) {
        val f = fichero ?: return
        withContext(escritura) {
            runCatching {
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(ReglaVisto.escribir(pares))
                if (!tmp.renameTo(f)) {
                    f.delete()
                    tmp.renameTo(f)
                }
            }
        }
    }

    companion object {
        const val PAUSA_MS = 150L
        /** Cada cuántas parejas nuevas se avisa a los carteles (cada aviso los repasa todos). */
        const val TANDA = 25
        const val FALLOS_PARA_PARAR = 3
    }
}

/**
 * La pareja de un id de anime (Kitsu, MAL o AniList) en TMDB, preguntada a ARM, el mismo servicio que ya usan los
 * saltos del anime: una petición, y otra más si es una serie, para ver que esa entrada sea la serie entera.
 * [pedir] da la respuesta o null si no llegó. Lanza [IOException] si hay que volver a probar más tarde, también si contesta con lo de otro
 * título o rechaza un id bueno (400): de eso no se guarda nada.
 */
object ArmVisto {
    const val URL = "https://arm.haglund.dev/api/v2/"

    suspend fun pareja(pelicula: Boolean, id: String, pedir: suspend (String) -> RespuestaHttp?): String? {
        val (prefijo, fuente) = ReglaVisto.FUENTES_ANIME.entries.first { id.startsWith(it.key) }
        val numero = id.removePrefix(prefijo)
        val ids = pedir("${URL}ids?source=$fuente&id=$numero") ?: throw IOException("ARM sin respuesta")
        val tmdb = when (ids.codigo) {
            200 -> {
                val cuerpo = ids.cuerpo.orEmpty()
                if (!ReglaVisto.esLaPedida(cuerpo, fuente, numero)) throw IOException("ARM ajeno")
                ReglaVisto.tmdbDeArm(pelicula, cuerpo)
            }
            404 -> null
            else -> throw IOException("ARM ${ids.codigo}")
        } ?: return null
        if (pelicula) return "tmdb:$tmdb"
        val serie = pedir("${URL}themoviedb?id=$tmdb") ?: throw IOException("ARM sin respuesta")
        return when (serie.codigo) {
            200 -> {
                val cuerpo = serie.cuerpo.orEmpty()
                if (!ReglaVisto.sonDeLaPedida(cuerpo, tmdb)) throw IOException("ARM ajeno")
                "tmdb:$tmdb".takeIf { ReglaVisto.serieEntera(cuerpo) }
            }
            404 -> null
            else -> throw IOException("ARM ${serie.codigo}")
        }
    }
}

/**
 * La pareja de un id, preguntada a TMDB: `/find` para un `tt…`, sus ids externos para un `tmdb:`. Los de anime, a ARM
 * ([ArmVisto]).
 */
class FuenteParesTmdb @Inject constructor(
    private val api: TmdbApi,
    private val tmdb: TmdbService,
    okHttpClient: OkHttpClient,
) {
    private val http = okHttpClient.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()

    private fun pedirArm(url: String): RespuestaHttp? = runCatching {
        val peticion = Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", "BalooTV").build()
        http.newCall(peticion).execute().use { r -> RespuestaHttp(r.code, r.body?.string()) }
    }.getOrNull()

    suspend fun pareja(pelicula: Boolean, id: String): Result<String?> = withContext(Dispatchers.IO) {
        runCatching {
            if (ReglaVisto.anime(id)) {
                ArmVisto.pareja(pelicula, id, ::pedirArm)
            } else if (id.startsWith("tt")) {
                val r = api.findByExternalId(id, tmdb.apiKey())
                when {
                    r.isSuccessful -> r.body()?.let { if (pelicula) it.movieResults else it.tvResults }?.firstOrNull()?.id?.let { "tmdb:$it" }
                    r.code() == 404 -> null
                    else -> throw IOException("TMDB ${r.code()}")
                }
            } else {
                val n = id.removePrefix("tmdb:").toInt()
                val r = if (pelicula) api.getMovieExternalIds(n, tmdb.apiKey()) else api.getTvExternalIds(n, tmdb.apiKey())
                when {
                    r.isSuccessful -> r.body()?.imdbId?.takeIf { ReglaVisto.traducible(it) }
                    r.code() == 404 -> null
                    else -> throw IOException("TMDB ${r.code()}")
                }
            }
        }.onFailure { if (it is CancellationException) throw it }
    }
}

/** Lo visto, para los carteles: lo escribe la aplicación al arrancar (como [EnTuLista]) y lo leen los carteles. */
object VistoEnCarteles {
    var actual: Set<String> by mutableStateOf(emptySet())
}
