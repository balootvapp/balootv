package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.catalogo.Ficheros
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ReglaEspana
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.nota.NotasCarteles
import com.nuvio.tv.balootv.nota.NotasWebs
import com.nuvio.tv.balootv.nota.ReglaNotasCarteles
import com.nuvio.tv.balootv.textos.Frases
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/*
 * BalooTV: lo que a un cartel le falta (cartel sin letras, logotipo, género, año, nota de TMDB) sale de TMDB, título a
 * título, con una sola petición. Como las notas de IMDb (NotasCarteles): solo lo que está en pantalla, con una pausa
 * por si se pasa de largo, de dos en dos, y guardado en disco. Con el cartel de siempre aquí no se entra.
 */

/** Una ficha sabida y el día (época Unix) en que se supo. */
data class FichaGuardada(val ficha: FichaCartel, val dia: Long)

object ReglaFichas {
    /** Los carteles y el género casi no cambian. */
    const val DIAS = 30L

    /** Sin cartel sin letras o sin logotipo, antes: a un estreno se los ponen a los pocos días. */
    const val DIAS_A_MEDIAS = 4L

    /** Para las etiquetas, menos: a una serie le ponen temporada y a un estreno le cambian el día. */
    const val DIAS_FECHAS = 7L

    /** Si las fechas de una ficha vigente aún sirven. */
    fun conFechas(g: FichaGuardada, hoy: Long): Boolean =
        g.ficha.conFechas && (hoy - g.dia < DIAS_FECHAS || ReglaEtiquetas.cerrada(g.ficha, LocalDate.ofEpochDay(hoy)))

    /** Más de esto en disco y se quitan las más viejas (unos 200 bytes cada una). */
    const val MAXIMO = 2_000

    fun vigente(g: FichaGuardada, hoy: Long): Boolean =
        // Y a lo que está por salir le cambian la fecha.
        hoy - g.dia in 0 until (if (g.ficha.limpio != null && g.ficha.logo != null && !ReglaEtiquetas.sinSalir(g.ficha, LocalDate.ofEpochDay(hoy))) DIAS else DIAS_A_MEDIAS)

    fun leer(json: String): Map<String, FichaGuardada> = objeto(json, "fichas") { o ->
        val dia = o.get("d")?.takeIf { it.isJsonPrimitive }?.asLong ?: return@objeto null
        fun t(c: String) = o.get(c)?.takeIf { it.isJsonPrimitive }?.asString
        FichaGuardada(
            FichaCartel(t("g"), t("a"), t("n")?.toFloatOrNull(), t("c"), t("l"), conImagenes = true, imdbId = t("i"),
                t("e"), t("h"), t("t")?.split(',').orEmpty(), conFechas = t("f") != null), dia,
        )
    }

    fun leerLuces(json: String): Map<String, LuzCartel> {
        val o = raiz(json)?.get("luces")?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyMap()
        return o.entrySet().mapNotNull { (k, v) -> v.takeIf { it.isJsonPrimitive }?.asString?.let(LuzCartel::deTexto)?.let { k to it } }.toMap()
    }

    /** Las vigentes, y como mucho [MAXIMO] (las más nuevas), con la luz de sus imágenes. */
    fun escribir(fichas: Map<String, FichaGuardada>, luces: Map<String, LuzCartel>, hoy: Long): String = JsonObject().apply {
        add("fichas", JsonObject().apply {
            fichas.entries.filter { vigente(it.value, hoy) }.sortedByDescending { it.value.dia }.take(MAXIMO).forEach { (clave, g) ->
                add(clave, JsonObject().apply {
                    val f = g.ficha
                    listOf("g" to f.genero, "a" to f.ano, "n" to f.nota?.toString(), "c" to f.limpio, "l" to f.logo, "i" to f.imdbId, "e" to f.estreno, "h" to f.enCasa,
                        "t" to f.temporadas.joinToString(",").ifEmpty { null }, "f" to "1".takeIf { f.conFechas })
                        .forEach { (c, v) -> v?.let { addProperty(c, it) } }
                    addProperty("d", g.dia)
                })
            }
        })
        add("luces", JsonObject().apply { luces.entries.take(MAXIMO).forEach { (k, v) -> addProperty(k, v.aTexto()) } })
    }.toString()

    private fun raiz(json: String) = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject

    private fun <T : Any> objeto(json: String, campo: String, uno: (JsonObject) -> T?): Map<String, T> {
        val o = raiz(json)?.get(campo)?.takeIf { it.isJsonObject }?.asJsonObject ?: return emptyMap()
        return o.entrySet().mapNotNull { (k, v) ->
            v.takeIf { it.isJsonObject }?.asJsonObject?.let { runCatching { uno(it) }.getOrNull() }?.let { k to it }
        }.toMap()
    }
}

/**
 * Las [FichasCarteles] de cada idioma del contenido, que no comparten ni memoria ni fichero. Las de uno siguen en memoria al
 * pasar a otro, así que volver no pide nada, y lo que se pidió antes de cambiar se guarda en las suyas.
 */
class FichasPorContenido(private val crear: (RegionContenido) -> FichasCarteles) {
    private val hechas = ConcurrentHashMap<String, FichasCarteles>()

    fun de(region: RegionContenido): FichasCarteles = hechas.computeIfAbsent(region.enClave) { crear(region) }
}

/**
 * Las fichas de los carteles en un idioma del contenido: en memoria, en disco ([fichero]) y, si no, pedidas a [fuente] (un fallo no se guarda y
 * se vuelve a pedir la próxima vez).
 */
class FichasCarteles(
    private val fuente: suspend (id: String, tipo: String) -> Result<FichaCartel>,
    private val fichero: File?,
    private val hoy: () -> Long = { System.currentTimeMillis() / 86_400_000L },
    private val ambito: CoroutineScope,
    private val escritura: CoroutineDispatcher = Dispatchers.IO,
) {
    private val memoria = ConcurrentHashMap<String, FichaGuardada>()
    private val luces = ConcurrentHashMap<String, LuzCartel>()
    private val turno = Semaphore(ReglaNotasCarteles.A_LA_VEZ)
    private val disco = Mutex()
    @Volatile private var leido = false
    private var guardado: Job? = null

    /** Lo ya sabido, sin pedir nada: para pintar al momento lo que está en memoria. [fechas]: solo si se le miraron. */
    fun sabida(id: String, imdbId: String?, tipo: String, fechas: Boolean = false): FichaCartel? =
        memoria[ReglaNotasCarteles.clave(id, imdbId, tipo).first]?.takeIf { ReglaFichas.vigente(it, hoy()) && (!fechas || ReglaFichas.conFechas(it, hoy())) }?.ficha

    /** La ficha del título; la pide si no se sabe. Null si no se ha podido. Se cancela si el cartel sale de la pantalla. */
    suspend fun ficha(id: String, imdbId: String?, tipo: String, fechas: Boolean = false): FichaCartel? {
        cargar()
        sabida(id, imdbId, tipo, fechas)?.let { return it }
        return turno.withPermit {
            sabida(id, imdbId, tipo, fechas)?.let { return@withPermit it }
            // Mejor con su id de TMDB, que ahorra buscar la pareja del de IMDb.
            val usado = if (id.startsWith("tmdb:")) id else imdbId?.takeIf { it.startsWith("tt") } ?: id
            val f = fuente(usado, tipo).getOrElse { return@withPermit null }
            if (!f.entera) return@withPermit f
            memoria[ReglaNotasCarteles.clave(id, imdbId, tipo).first] = FichaGuardada(f, hoy())
            guardarLuego()
            f
        }
    }

    /** La luz y el color de la imagen [ruta]: se calculan una vez y se guardan. */
    fun luz(ruta: String, calcular: () -> LuzCartel): LuzCartel = luces[ruta] ?: calcular().also { luces[ruta] = it; guardarLuego() }

    /** Lee el disco una vez (fuera del hilo de la interfaz). La aplicación la llama antes de cambiar de estilo. */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return
            fichero?.let { f ->
                withContext(Dispatchers.IO) {
                    runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull()?.let { t ->
                        ReglaFichas.leer(t).forEach { (k, v) -> memoria.putIfAbsent(k, v) }
                        ReglaFichas.leerLuces(t).forEach { (k, v) -> luces.putIfAbsent(k, v) }
                    }
                }
            }
            leido = true
        }
    }

    /** Se escribe una vez cada pocos segundos, no con cada ficha. */
    private fun guardarLuego() {
        val f = fichero ?: return
        synchronized(this) {
            if (guardado?.isActive == true) return
            guardado = ambito.launch(escritura) {
                delay(10_000)
                // Sin haber leído el disco no se escribe: se perdería lo de antes.
                cargar()
                disco.withLock { runCatching { Ficheros.reemplazar(f, ReglaFichas.escribir(memoria, luces, hoy())) } }
            }
        }
    }

    companion object {
        const val FICHERO = "fichas_carteles.json"
    }
}

/**
 * Pide la ficha de un cartel a TMDB. [tmdbDe]: el id de TMDB de uno de IMDb. Con una petición basta en cualquier [region]: de aquí
 * no sale ni el título ni la sinopsis, que son lo que puede faltar en un idioma. En latino, si el logotipo es el de España, se
 * pide además cómo se llama allí ([ReglaEspana]). Si solo falla eso, llega con [FichaCartel.entera] a false.
 */
class ClienteFichas(
    private val http: OkHttpClient,
    private val clave: String,
    private val tmdbDe: suspend (id: String, tipo: String) -> String?,
    private val base: String = "https://api.themoviedb.org/3",
    private val region: RegionContenido = RegionContenido.CASTELLANO,
) {
    suspend fun leer(id: String, tipo: String): Result<FichaCartel> = withContext(Dispatchers.IO) {
        runCatching {
            val serie = tipo.equals("series", ignoreCase = true) || tipo.equals("tv", ignoreCase = true)
            val numero = id.removePrefix("tmdb:").takeIf { id.startsWith("tmdb:") }?.substringBefore(':') ?: tmdbDe(id, tipo) ?: pareja(id, serie)
                // Sin pareja en TMDB (kitsu, un id raro): no hay nada más que saber de él.
                ?: return@runCatching NADA
            val url = "$base/${if (serie) "tv" else "movie"}/$numero?api_key=$clave&language=${region.idiomaTmdb}" +
                "&append_to_response=images,external_ids${if (serie) "" else ",release_dates"}&include_image_language=es,en,null"
            val leida = http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                when {
                    r.code == 404 -> return@runCatching NADA
                    !r.isSuccessful -> throw java.io.IOException("HTTP ${r.code}")
                    else -> r.body?.charStream()?.let { LectorFichaCartel.leer(it, region) } ?: throw java.io.IOException("sin cuerpo")
                }
            }
            if (!leida.dudosa) return@runCatching leida.ficha
            runCatching { enEspana(numero, serie) }.fold(leida::sabiendo) { leida.ficha.copy(entera = false) }
        }
    }

    /** Cómo se llama en España. */
    private fun enEspana(numero: String, serie: Boolean): String? {
        val url = "$base/${if (serie) "tv" else "movie"}/$numero?api_key=$clave&language=${RegionContenido.ESPANA}"
        return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw java.io.IOException("HTTP ${r.code}")
            JsonParser.parseReader(r.body?.charStream() ?: throw java.io.IOException("sin cuerpo")).asJsonObject.get(if (serie) "name" else "title")?.asString
        }
    }

    private companion object {
        /** Lo de un título que TMDB no tiene. */
        val NADA = FichaCartel(conImagenes = true, conFechas = true)
    }

    /**
     * El id de TMDB de uno de IMDb que [tmdbDe] no ha sabido decir: él contesta lo mismo sin pareja que sin red, y aquí
     * un fallo tiene que ser un fallo, o el título se quedaría días sin sus imágenes.
     */
    private fun pareja(id: String, serie: Boolean): String? {
        if (!id.startsWith("tt")) return null
        val url = "$base/find/${id.substringBefore(':')}?api_key=$clave&external_source=imdb_id"
        return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            when {
                r.code == 404 -> null
                !r.isSuccessful -> throw java.io.IOException("HTTP ${r.code}")
                else -> JsonParser.parseReader(r.body?.charStream() ?: throw java.io.IOException("sin cuerpo")).asJsonObject
                    .getAsJsonArray(if (serie) "tv_results" else "movie_results")?.firstOrNull()?.asJsonObject?.get("id")?.asString
            }
        }
    }
}

/** Lo que usan los carteles para componerse: lo escribe la aplicación al arrancar (como `EnTuLista`). */
object DatosCarteles {
    private var fichasDe: ((RegionContenido) -> FichasCarteles)? = null

    /**
     * Las del idioma en que se ve ahora el contenido. Quien las lee al pintar se repinta al cambiar; quien pide algo se queda con
     * las que tenía al empezar. Puestas a mano (en las pruebas y en la demo), son las mismas para todos.
     */
    var fichas: FichasCarteles?
        get() = fichasDe?.invoke(Frases.region)
        set(unas) { fichasDe = unas?.let { u -> { _ -> u } } }

    fun ponerFichas(porContenido: FichasPorContenido) { fichasDe = porContenido::de }

    var notas: NotasCarteles? = null
    var webs: NotasWebs? = null

    /** Cómo está la clave de MDBList: con una puesta, las webs que la piden cuentan. */
    var mdblist: EstadoMdblist by mutableStateOf(EstadoMdblist.SIN_CLAVE)
    val conClave: Boolean by derivedStateOf { mdblist != EstadoMdblist.SIN_CLAVE }
}
