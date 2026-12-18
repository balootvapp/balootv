package com.nuvio.tv.balootv.nota

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.File
import java.util.Locale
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

/*
 * BalooTV: la nota de IMDb en cada cartel, con el ajuste «Nota de IMDb en los carteles» (Ajustes › Catálogo,
 * apagado de fábrica). Los carteles salen de TMDB sin nota, así que hay que pedirla título a título (TMDB → IMDb →
 * Cinemeta, como la de la cabecera). Para que no cueste: solo se pide lo que está en pantalla, con una pausa corta
 * por si se pasa de largo, de dos en dos, fuera del hilo de la interfaz, y se guarda en disco unos días. Stremio la
 * tiene gratis porque sus carteles salen del catálogo de Cinemeta, que ya la trae; los forks de Nuvio la piden a
 * MDBList, que necesita clave.
 */

/** Una nota sabida: la nota (null si el título no tiene) y el día (época Unix, en días) en que se supo. */
data class NotaGuardada(val nota: Float?, val dia: Long)

object ReglaNotasCarteles {
    /** Una nota vale una semana: cambia poco. */
    const val DIAS_NOTA = 7L

    /** «Sin nota» vale dos días: un estreno la tiene a los pocos días. */
    const val DIAS_SIN_NOTA = 2L

    /** Peticiones a la vez, como mucho. */
    const val A_LA_VEZ = 2

    /** Lo que tiene que estar un cartel en pantalla antes de pedir su nota (pasar de largo no pide nada). */
    const val PAUSA_MS = 350L

    /** Más de esto en disco y se quitan las más viejas (unos 60 bytes cada una). */
    const val MAXIMO = 5_000

    fun vigente(g: NotaGuardada, hoy: Long): Boolean = hoy - g.dia < (if (g.nota != null) DIAS_NOTA else DIAS_SIN_NOTA)

    /** La clave de un título: su tipo y su id de IMDb si lo trae (así se ahorra la petición a TMDB), o el suyo. */
    fun clave(id: String, imdbId: String?, tipo: String): Pair<String, String> {
        val serie = tipo.equals("series", ignoreCase = true) || tipo.equals("tv", ignoreCase = true)
        val usado = imdbId?.takeIf { it.startsWith("tt") } ?: id
        return "${if (serie) "series" else "movie"}|$usado" to usado
    }

    /** La nota como se escribe en el cartel: «7,8». */
    fun texto(nota: Float): String = String.format(Locale("es", "ES"), "%.1f", nota)

    fun leer(json: String): Map<String, NotaGuardada> {
        val raiz = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return emptyMap()
        return raiz.entrySet().mapNotNull { (clave, v) ->
            val o = v.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val dia = o.get("d")?.takeIf { it.isJsonPrimitive }?.asLong ?: return@mapNotNull null
            val nota = o.get("n")?.takeIf { it.isJsonPrimitive }?.asFloat?.takeIf { it > 0f }
            clave to NotaGuardada(nota, dia)
        }.toMap()
    }

    /** Las vigentes, y como mucho [MAXIMO] (las más nuevas). */
    fun escribir(notas: Map<String, NotaGuardada>, hoy: Long): String {
        val raiz = JsonObject()
        notas.entries.filter { vigente(it.value, hoy) }.sortedByDescending { it.value.dia }.take(MAXIMO).forEach { (clave, g) ->
            raiz.add(clave, JsonObject().apply {
                g.nota?.let { addProperty("n", it) }
                addProperty("d", g.dia)
            })
        }
        return raiz.toString()
    }
}

/**
 * Las notas de los carteles: en memoria, en disco ([fichero]) y, si no, pedidas a [fuente] (que da la nota, null si
 * el título no tiene, o un fallo, que no se guarda y se vuelve a pedir la próxima vez).
 */
class NotasCarteles(
    private val fuente: suspend (id: String, tipo: String) -> Result<Float?>,
    private val fichero: File?,
    private val hoy: () -> Long = { System.currentTimeMillis() / 86_400_000L },
    private val ambito: CoroutineScope,
    /** Dónde se escribe el fichero (en las pruebas, el reloj de la prueba). */
    private val escritura: CoroutineDispatcher = Dispatchers.IO,
) {
    private val memoria = ConcurrentHashMap<String, NotaGuardada>()
    private val turno = Semaphore(ReglaNotasCarteles.A_LA_VEZ)
    private val disco = Mutex()
    @Volatile private var leido = false
    private var guardado: Job? = null

    /** Lo ya sabido, sin pedir nada: para pintar al momento lo que está en memoria. */
    fun sabida(id: String, imdbId: String?, tipo: String): NotaGuardada? {
        val (clave, _) = ReglaNotasCarteles.clave(id, imdbId, tipo)
        return memoria[clave]?.takeIf { ReglaNotasCarteles.vigente(it, hoy()) }
    }

    /** La nota del título; la pide si no se sabe. Se cancela si el cartel sale de la pantalla mientras espera. */
    suspend fun nota(id: String, imdbId: String?, tipo: String): Float? {
        cargar()
        val (clave, usado) = ReglaNotasCarteles.clave(id, imdbId, tipo)
        memoria[clave]?.takeIf { ReglaNotasCarteles.vigente(it, hoy()) }?.let { return it.nota }
        return turno.withPermit {
            // Mientras esperaba su turno, otro cartel del mismo título pudo traerla.
            memoria[clave]?.takeIf { ReglaNotasCarteles.vigente(it, hoy()) }?.let { return@withPermit it.nota }
            val nota = fuente(usado, tipo).getOrElse { return@withPermit null }
            memoria[clave] = NotaGuardada(nota, hoy())
            guardarLuego()
            nota
        }
    }

    /** Lee el disco una vez (fuera del hilo de la interfaz). La aplicación la llama al encender el ajuste. */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return
            val f = fichero
            if (f != null) {
                val texto = withContext(Dispatchers.IO) { runCatching { f.takeIf { it.exists() }?.readText() }.getOrNull() }
                texto?.let { ReglaNotasCarteles.leer(it) }?.forEach { (k, v) -> memoria.putIfAbsent(k, v) }
            }
            leido = true
        }
    }

    /** Se escribe una vez cada pocos segundos, no con cada nota. */
    private fun guardarLuego() {
        val f = fichero ?: return
        if (guardado?.isActive == true) return
        guardado = ambito.launch(escritura) {
            delay(3_000)
            disco.withLock {
                runCatching {
                    val tmp = File(f.parentFile, f.name + ".tmp")
                    tmp.writeText(ReglaNotasCarteles.escribir(memoria, hoy()))
                    if (!tmp.renameTo(f)) {
                        f.delete()
                        tmp.renameTo(f)
                    }
                }
            }
        }
    }
}

/** El ajuste y las notas, para los carteles: los escribe la aplicación al arrancar (como [com.nuvio.tv.balootv.ui.EnTuLista]). */
object NotaEnCarteles {
    /** Ajustes › Catálogo › «Nota de IMDb en los carteles». Apagado, los carteles no leen ni piden nada más. */
    var activo: Boolean by mutableStateOf(false)

    var notas: NotasCarteles? = null
}
