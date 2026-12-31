package com.nuvio.tv.balootv.catalogo

import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.time.LocalDate

/** «Lo más visto del mes» de las pestañas Películas y Series (y el de anime); null si no se puede saber. */
fun interface FuenteMasVisto {
    suspend fun delMes(tipo: TipoFila): List<Titulo>?

    /** Lo más visto del mes de anime (series), ya con su ficha; null si no se puede saber. */
    suspend fun animeDelMes(): List<Titulo>? = null

    /** Lo más visto del mes que está en una plataforma del país del contenido ([MasVistoPlataformas]); vacía si no se sabe. */
    suspend fun enPlataforma(tipo: TipoFila, plataforma: Int): List<Titulo> = emptyList()

    /** Va preparando [enPlataforma] por detrás; el trabajo, solo si aún no hay una lista completa. */
    suspend fun prepararPlataformas(tipo: TipoFila): Job? = null

    companion object {
        /** Sin fuente (las pruebas que no la usan): la fila no sale. */
        val NINGUNA = FuenteMasVisto { null }
    }
}

/**
 * Lo más visto del mes de Trakt (la llamada pública que usa el Inicio, sin cuenta), cada título con su ficha de
 * TMDB y pasado por [ReglasPortada.masVisto] (o [ReglasPortada.animeMasVisto] en el de anime). Hay
 * uno por idioma del contenido, que manda en el idioma de las fichas, el [fichero] y el día ([hoy], el de Madrid en castellano). Se
 * guarda un día, como el Inicio: en memoria y en [fichero]. Si Trakt falla o tarda más de [limiteMs] (la pestaña
 * espera a todas sus filas), se queda lo que había aunque sea de otro día.
 *
 * [deTrakt] da los ids de TMDB en el orden de Trakt; [deTraktAnime], lo mismo solo de anime.
 */
class MasVistoMes(
    private val deTrakt: suspend (TipoFila) -> List<Int>?,
    private val tmdb: FuenteTmdb,
    private val fichero: File?,
    private val limiteMs: Long = LIMITE_MS,
    private val deTraktAnime: suspend () -> List<Int>? = { null },
    private val porPlataforma: MasVistoPlataformas? = null,
    private val hoy: () -> LocalDate,
) : FuenteMasVisto {

    /** Las tres listas que se guardan; el nombre es la clave en el fichero. */
    private enum class Lista(val tipo: TipoFila) { PELICULA(TipoFila.PELICULA), SERIE(TipoFila.SERIE), ANIME(TipoFila.SERIE) }

    /** Uno por lista: las películas no esperan a que Trakt conteste las series. */
    private val cerrojos = Lista.entries.associateWith { Mutex() }
    private val archivo = Mutex()
    private val guardado = ConcurrentHashMap<Lista, Pair<LocalDate, List<Titulo>>>()
    private var leido = false

    override suspend fun delMes(tipo: TipoFila): List<Titulo>? = lista(if (tipo == TipoFila.PELICULA) Lista.PELICULA else Lista.SERIE)

    override suspend fun animeDelMes(): List<Titulo>? = lista(Lista.ANIME)

    override suspend fun enPlataforma(tipo: TipoFila, plataforma: Int): List<Titulo> = porPlataforma?.de(tipo, plataforma).orEmpty()

    override suspend fun prepararPlataformas(tipo: TipoFila): Job? = porPlataforma?.preparar(tipo)

    private suspend fun lista(l: Lista): List<Titulo>? = cerrojos.getValue(l).withLock {
        archivo.withLock { if (!leido) { leer(); leido = true } }
        val dia = hoy()
        guardado[l]?.takeIf { it.first == dia }?.let { return@withLock it.second }
        val nuevo = runCatching { withTimeoutOrNull(limiteMs) { pedir(l, dia) } }
            .onFailure { Log.w(TAG, "No se pudo pedir lo más visto", it) }.getOrNull()
        // Una lista vacía de Trakt no pisa la buena de otro día (y se vuelve a preguntar en la siguiente visita).
        if (nuevo.isNullOrEmpty()) return@withLock guardado[l]?.second ?: nuevo
        guardado[l] = dia to nuevo
        archivo.withLock { escribir() }
        nuevo
    }

    private suspend fun pedir(l: Lista, dia: LocalDate): List<Titulo>? = coroutineScope {
        val ids = (if (l == Lista.ANIME) deTraktAnime() else deTrakt(l.tipo))?.distinct() ?: return@coroutineScope null
        val fichas = ids.map { id -> async { tmdb.detalle(l.tipo, id, dia) } }.awaitAll()
        // Si TMDB no da ninguna ficha es que falla: mejor lo de ayer que una fila vacía.
        if (ids.isNotEmpty() && fichas.all { it == null }) return@coroutineScope null
        if (l != Lista.ANIME) return@coroutineScope ReglasPortada.masVisto(l.tipo, fichas.filterNotNull())
        // El anime sin traducción llega con el título japonés: entonces, el inglés.
        ReglasPortada.animeMasVisto(fichas.filterNotNull()).map { t ->
            async {
                if (!TituloEspanol.esJapones(t.nombre)) t
                else t.copy(nombre = TituloEspanol.elegir(t.nombre, tmdb.nombreEnIngles(l.tipo, t.tmdbId)))
            }
        }.awaitAll()
    }

    private suspend fun leer() = withContext(Dispatchers.IO) {
        val f = fichero?.takeIf { it.exists() } ?: return@withContext
        runCatching {
            val o = JsonParser.parseString(f.readText()).asJsonObject
            Lista.entries.forEach { l ->
                val dia = o.get("dia_${l.name}")?.asString?.let(LocalDate::parse) ?: return@forEach
                val lista = o.getAsJsonArray(l.name)?.mapNotNull { TmdbCatalogoJson.deGuardado(it.asJsonObject, l.tipo) } ?: return@forEach
                guardado[l] = dia to lista
            }
        }.onFailure { Log.w(TAG, "No se pudo leer lo más visto guardado", it) }
    }

    private suspend fun escribir() = withContext(Dispatchers.IO) {
        val f = fichero ?: return@withContext
        runCatching {
            val o = JsonObject()
            guardado.forEach { (l, par) ->
                o.addProperty("dia_${l.name}", par.first.toString())
                o.add(l.name, JsonArray().apply { par.second.forEach { add(TmdbCatalogoJson.aGuardado(it)) } })
            }
            Ficheros.reemplazar(f, o.toString())
        }.onFailure { Log.w(TAG, "No se pudo guardar lo más visto", it) }
    }

    companion object {
        private const val TAG = "BalooMasVisto"

        /** Lo que se espera a Trakt y a las fichas antes de quedarse con lo de otro día (o sin la fila). */
        const val LIMITE_MS = 6_000L
    }
}

/** Escribir un fichero de golpe: a uno temporal y después en su sitio, para no dejar uno a medias. */
internal object Ficheros {
    fun reemplazar(f: File, texto: String) {
        val temporal = File(f.parentFile, "${f.name}.tmp")
        temporal.writeText(texto)
        // En Android `renameTo` sustituye; en Windows (las pruebas) no, y hay que quitar el viejo antes.
        if (!temporal.renameTo(f)) { f.delete(); temporal.renameTo(f) }
    }
}
