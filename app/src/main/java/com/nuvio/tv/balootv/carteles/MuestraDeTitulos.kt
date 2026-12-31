package com.nuvio.tv.balootv.carteles

import com.nuvio.tv.balootv.inicio.FuenteFichas
import com.nuvio.tv.balootv.inicio.Titulo
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * De dónde salen los títulos de muestra ([TitulosDeMuestra]): se piden a TMDB, de tres en tres, y se guardan en [fichero]
 * con la versión de la lista. Lo guardado vale [DIAS] días; caducado y sin conexión, sigue valiendo, y renovarlo no hace esperar
 * más de [PLAZO_RENOVAR_MS]. Hay una por idioma del contenido, con su [fichero] y sus [fichas]. Sin nada guardado y sin conexión no hay títulos, y la vista previa deja su hueco: nunca se inventa uno.
 */
class MuestraDeTitulos(
    private val fichas: FuenteFichas,
    private val fichero: File,
    private val lista: List<TituloDeMuestra> = TitulosDeMuestra.TODOS,
    private val version: Int = TitulosDeMuestra.VERSION,
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    @Serializable
    private data class Guardado(val version: Int, val dia: Long, val titulos: List<Titulo>)

    private val turno = Mutex()

    /**
     * Los títulos de la lista que se saben, en su orden. [hasta]: solo los primeros (los del cartel grande, que no esperan a los
     * demás); entonces lo guardado no se da por renovado.
     */
    suspend fun titulos(hasta: Int = lista.size): List<Titulo> = turno.withLock {
        val estos = lista.take(hasta)
        val entera = estos.size == lista.size
        val guardado = leer()
        val sabidos = guardado?.titulos.orEmpty().associateBy { it.ids.tmdb to it.tipo }
        val fresco = guardado != null && ahora() - guardado.dia in 0 until TimeUnit.DAYS.toMillis(DIAS)
        // Con lo guardado al día solo se pide lo que falte (un título que falló la otra vez).
        val pedir = if (fresco) estos.filter { (it.tmdb to it.tipo) !in sabidos } else estos
        if (pedir.isEmpty()) return@withLock enOrden(sabidos, estos)
        val turnos = Semaphore(A_LA_VEZ)
        val llegados = java.util.concurrent.ConcurrentLinkedQueue<Titulo>()
        suspend fun pedirlos() = coroutineScope {
            // Cada uno por su cuenta: si uno falla, los demás llegan.
            pedir.forEach { t -> launch { turnos.withPermit { runCatching { fichas.ficha(t.tipo, t.tmdb)?.takeIf { it.entera }?.titulo }.getOrNull()?.takeIf { it.ids.tmdb != null }?.let(llegados::add) } } }
        }
        // Renovar lo caducado no hace esperar a lo que ya se tiene: pasado el plazo, vale lo guardado con lo que haya llegado.
        if (estos.all { (it.tmdb to it.tipo) in sabidos }) withTimeoutOrNull(PLAZO_RENOVAR_MS) { pedirlos() } else pedirlos()
        val nuevos = llegados.toList()
        if (nuevos.isEmpty()) return@withLock enOrden(sabidos, estos)
        val juntos = sabidos + nuevos.associateBy { it.ids.tmdb to it.tipo }
        // Con la lista entera pedida y alguno llegado, queda al día: lo que falte se pide solo, por no estar guardado.
        val dia = if (entera && !fresco) ahora() else guardado?.dia ?: ahora()
        escribir(Guardado(version, dia, enOrden(juntos, lista)))
        enOrden(juntos, estos)
    }

    private fun enOrden(sabidos: Map<Pair<Int?, com.nuvio.tv.balootv.inicio.Tipo>, Titulo>, de: List<TituloDeMuestra>): List<Titulo> = de.mapNotNull { sabidos[it.tmdb to it.tipo] }

    private suspend fun leer(): Guardado? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(Guardado.serializer(), fichero.readText()) }.getOrNull()?.takeIf { it.version == version }
    }

    private suspend fun escribir(g: Guardado) = withContext(Dispatchers.IO) {
        runCatching {
            val parte = File(fichero.path + ".parte")
            parte.writeText(json.encodeToString(Guardado.serializer(), g))
            if (!parte.renameTo(fichero)) { fichero.delete(); parte.renameTo(fichero) }
        }
    }

    companion object {
        const val FICHERO = "muestra.json"
        const val DIAS = 30L
        /** Lo más que se espera a renovar lo caducado cuando ya se tiene todo guardado. */
        const val PLAZO_RENOVAR_MS = 4_000L
        private const val A_LA_VEZ = 3
        private val json = Json { ignoreUnknownKeys = true }
    }
}
