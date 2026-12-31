package com.nuvio.tv.balootv.ficha

import android.content.Context
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.catalogo.Ficheros
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.domain.model.ContentType
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Lo que se sabe del logotipo de un título. */
sealed interface LogoSabido {
    data class Con(val url: String) : LogoSabido

    /** TMDB ha contestado y no tiene. */
    data object Sin : LogoSabido

    /** Aún no se ha preguntado o no se ha podido saber (sin red, sin su id de TMDB). */
    data object NoSeSabe : LogoSabido
}

/**
 * El logotipo del título enfocado en la cabecera de Películas, Series, Anime e Inicio: el mismo que la ficha (TMDB, en
 * castellano si lo hay, si no en inglés o sin texto). Se recuerda en memoria y en [fichero] lo sabido, también «no
 * tiene», para que al enfocar esté ya. Un fallo de red no se recuerda: la próxima vez se vuelve a probar. La petición
 * sigue aunque quien la hizo se vaya a otro título, y dos del mismo título comparten una.
 *
 * Cada idioma del contenido lleva los suyos ([DeUnIdioma]), en memoria y en su fichero ([fichero] es el del castellano). Lo que
 * se pidió antes de cambiar se guarda en los de antes y no se da: quien lo esperaba recibe el del idioma nuevo.
 */
@Singleton
class LogosDeTitulo(
    private val idTmdb: suspend (id: String, tipo: String) -> String?,
    private val logo: suspend (idTmdb: String, esSerie: Boolean, region: RegionContenido) -> String?,
    private val fichero: File? = null,
    private val hoy: () -> Long = { System.currentTimeMillis() / 86_400_000L },
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    @Inject constructor(@ApplicationContext contexto: Context, tmdb: TmdbService, metadatos: TmdbMetadataService) : this(
        idTmdb = { id, tipo -> tmdb.ensureTmdbId(id, tipo) },
        logo = { id, serie, region -> metadatos.fetchLogo(id, if (serie) ContentType.SERIES else ContentType.MOVIE, region.idiomaTmdb) },
        fichero = File(contexto.filesDir, "balootv_logos.json"),
    )

    /** [url] vacía: no tiene. [dia], desde 1970, en que se supo. */
    private class Guardado(val url: String, val dia: Long)

    /** Lee ya lo guardado, en segundo plano, para que [sabido] lo tenga cuando se enfoque algo. Vale también para los idiomas que vengan. */
    fun preparar() {
        preparados = true
        actual().preparar()
    }

    /** Lo ya sabido, al momento, sin pedir nada. */
    fun sabido(id: String, tipo: String): LogoSabido = actual().also { if (preparados) it.preparar() }.vigente(clave(id, tipo))

    /** El logotipo de [id]; lo pide si no se sabe. */
    suspend fun de(id: String, tipo: String): LogoSabido {
        PreferenciasAparato.esperarContenido()
        while (true) {
            val suyos = actual()
            val logo = suyos.de(id, tipo)
            if (suyos === actual()) return logo
        }
    }

    private val porIdioma = ConcurrentHashMap<String, DeUnIdioma>()
    @Volatile private var preparados = false

    private fun actual(): DeUnIdioma =
        PreferenciasAparato.region.let { r -> porIdioma.computeIfAbsent(r.enClave) { DeUnIdioma(r) } }

    /** Se escribe ya lo sabido en el idioma de ahora. */
    internal suspend fun guardarYa() = actual().guardarYa()

    private fun Guardado.sabido() = if (url.isEmpty()) LogoSabido.Sin else LogoSabido.Con(url)

    private fun sirve(g: Guardado) = hoy() - g.dia in 0 until (if (g.url.isEmpty()) DIAS_SIN else DIAS)

    private inner class DeUnIdioma(private val region: RegionContenido) {
        private val sabidos = object : LinkedHashMap<String, Guardado>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Guardado>?) = size > MAXIMO
        }
        private val fichero = this@LogosDeTitulo.fichero?.let { File(it.path.dropLast(it.name.length) + region.fichero(it.name)) }
        private val enCurso = ConcurrentHashMap<String, Deferred<LogoSabido>>()
        private val disco = Mutex()
        @Volatile private var leyendo = false
        @Volatile private var leido = fichero == null

        /** Si el fichero está pero no se ha podido leer, no se escribe encima: se perdería lo de antes. */
        @Volatile private var ilegible = false
        private var guardado: Job? = null

        /** Al abrir la app o al llegar a este idioma. */
        fun preparar() {
            if (leido || leyendo) return
            leyendo = true
            ambito.launch { leer() }
        }

        suspend fun de(id: String, tipo: String): LogoSabido {
            leer()
            val clave = clave(id, tipo)
            vigente(clave).let { if (it != LogoSabido.NoSeSabe) return it }
            return enCurso.computeIfAbsent(clave) {
                ambito.async(start = CoroutineStart.LAZY) {
                    try {
                        // Pudo acabar otra igual entre mirar y pedir.
                        vigente(clave).takeIf { it != LogoSabido.NoSeSabe } ?: preguntar(clave, id, tipo)
                    } finally {
                        enCurso.remove(clave)
                    }
                }
            }.await()
        }

        private suspend fun preguntar(clave: String, id: String, tipo: String): LogoSabido {
            val encontrado = try {
                withTimeoutOrNull(TOPE_MS) {
                    idTmdb(id, tipo)?.let { Guardado(logo(it, esSerie(tipo), region).orEmpty(), hoy()) }
                }
            } catch (e: CancellationException) {
                // Puede ser de otro que buscaba el mismo id y se ha ido (TmdbService comparte la petición): eso es un fallo más.
                currentCoroutineContext().ensureActive()
                null
            } catch (e: Exception) {
                null
            } ?: return LogoSabido.NoSeSabe
            synchronized(sabidos) { sabidos[clave] = encontrado }
            guardarLuego()
            return encontrado.sabido()
        }

        fun vigente(clave: String): LogoSabido =
            synchronized(sabidos) { sabidos[clave] }?.takeIf(::sirve)?.sabido() ?: LogoSabido.NoSeSabe

        private suspend fun leer() {
            if (leido) return
            disco.withLock {
                if (leido) return
                val f = fichero ?: return
                val deDisco = withContext(Dispatchers.IO) {
                    val texto = try {
                        if (f.exists()) f.readText() else ""
                    } catch (e: IOException) {
                        ilegible = true
                        ""
                    }
                    interpretar(texto)
                }
                synchronized(sabidos) {
                    // Lo de disco es más viejo que lo que se haya sabido mientras tanto.
                    val nuevos = LinkedHashMap(sabidos)
                    sabidos.clear()
                    sabidos.putAll(deDisco)
                    sabidos.putAll(nuevos)
                }
                leido = true
            }
        }

        /** Lo guardado que aún vale; de un fichero roto, lo que se entienda. */
        private fun interpretar(texto: String): Map<String, Guardado> = runCatching {
            JsonParser.parseString(texto).asJsonObject.entrySet().mapNotNull { (clave, v) ->
                runCatching { v.asJsonObject.let { Guardado(it.get("l")?.asString.orEmpty(), it.get("d").asLong) } }.getOrNull()
                    ?.takeIf(::sirve)?.let { clave to it }
            }.toMap()
        }.getOrDefault(emptyMap())

        /** Se escribe de una vez un poco después, no con cada logotipo. */
        private fun guardarLuego() {
            if (fichero == null) return
            synchronized(this) {
                if (guardado?.isActive == true) return
                guardado = ambito.launch {
                    delay(ESPERA_GUARDAR_MS)
                    // Desde aquí, lo que se sepa pide otra escritura: esta podría no llevarlo.
                    synchronized(this@DeUnIdioma) { guardado = null }
                    guardarYa()
                }
            }
        }

        suspend fun guardarYa() {
            leer()
            val f = fichero?.takeIf { !ilegible } ?: return
            disco.withLock {
                val ahora = synchronized(sabidos) { sabidos.entries.map { it.key to it.value } }
                val texto = JsonObject().apply {
                    ahora.filter { sirve(it.second) }.forEach { (clave, g) ->
                        add(clave, JsonObject().apply { if (g.url.isNotEmpty()) addProperty("l", g.url); addProperty("d", g.dia) })
                    }
                }.toString()
                runCatching { Ficheros.reemplazar(f, texto) }
            }
        }
    }

    private fun clave(id: String, tipo: String) = "${if (esSerie(tipo)) "tv" else "movie"}|$id"
    private fun esSerie(tipo: String) = tipo.equals("series", true) || tipo.equals("tv", true) || tipo.equals("anime", true)

    companion object {
        /** Lo que se recuerda como mucho, en memoria y en disco; lo que lleva más sin usarse se olvida. */
        const val MAXIMO = 1_000

        /** Los logotipos casi no cambian; a un estreno se lo ponen a los pocos días. */
        const val DIAS = 30L
        const val DIAS_SIN = 4L

        /** El cliente de TMDB admite 60 s: demasiado para un logotipo. */
        const val TOPE_MS = 10_000L
        const val ESPERA_GUARDAR_MS = 2_000L
    }
}
