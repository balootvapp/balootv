package com.nuvio.tv.balootv.catalogo

import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.ui.movimiento.Quietud
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * «Lo más visto del mes» de cada plataforma. Trakt no lo sabe por plataforma: se coge su lista del mes, más larga
 * ([CUANTOS]), y de cada título se mira dónde está en el país del contenido ([donde], lo mismo que el logo de los carteles) y su ficha.
 *
 * Son cientos de consultas, así que se hacen por detrás y una vez al día por tipo: de [A_LA_VEZ] en [A_LA_VEZ], paradas
 * mientras se mueve el foco ([quietud]) y aprovechando lo ya sabido (dónde está cada título, tres días; su ficha,
 * [DIAS_FICHA]). Lo hecho se guarda en [fichero]; mientras se renueva, o si Trakt falla, vale lo anterior.
 */
class MasVistoPlataformas(
    /** Los ids de TMDB de una página (desde 1) de lo más visto del mes de Trakt, de [POR_PAGINA]; null si falla. */
    private val deTrakt: suspend (TipoFila, Int) -> List<Int?>?,
    /** Los ids de las plataformas donde está un título en el país del contenido; null si no se sabe. */
    private val donde: suspend (TipoFila, Int) -> Set<Int>?,
    private val tmdb: FuenteTmdb,
    private val fichero: File?,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    private val quietud: suspend () -> Unit = Quietud::esperar,
    /** Las que se ofrecen con ese contenido. */
    private val plataformas: List<Plataforma> = ConfigCatalogo.plataformas,
    private val hoy: () -> LocalDate,
) {
    private val nuestras = plataformas.map { it.id }.toSet()

    /** Un título de la lista con las plataformas de la app en las que está y el día en que se pidió su ficha. */
    private class Puesto(val titulo: Titulo, val plataformas: Set<Int>, val dia: LocalDate)
    private class Lista(val dia: LocalDate, val puestos: List<Puesto>)

    private val listas = ConcurrentHashMap<TipoFila, Lista>()
    /** Lo que se va sabiendo de la lista que se está haciendo, por su puesto; solo se enseña si no hay otra. */
    private val aMedias = ConcurrentHashMap<TipoFila, ConcurrentHashMap<Int, Puesto>>()
    private val trabajos = HashMap<TipoFila, Job>()
    private val disco = Mutex()
    @Volatile private var leido = false
    /** Cuántas filas están esperando: con alguna, se trabaja aunque se acabe de tocar el mando. */
    private val prisa = AtomicInteger()

    /**
     * Pone en marcha por detrás la lista de hoy, si falta. Devuelve el trabajo solo si todavía no hay ninguna lista
     * completa que enseñar (ni de otro día): al acabar, lo que se haya enseñado se puede completar.
     */
    suspend fun preparar(tipo: TipoFila): Job? {
        leer()
        val trabajo = synchronized(trabajos) {
            trabajos[tipo]?.takeIf { it.isActive }
                ?: if (listas[tipo]?.dia == hoy()) null else ambito.launch { hacer(tipo) }.also { trabajos[tipo] = it }
        }
        return trabajo?.takeIf { !listas.containsKey(tipo) }
    }

    /** Lo más visto del mes en la plataforma [plataforma], en el orden de Trakt; la primera vez, lo que dé tiempo en [ESPERA_MS]. */
    suspend fun de(tipo: TipoFila, plataforma: Int): List<Titulo> {
        val trabajo = preparar(tipo) ?: return listas[tipo]?.puestos.orEmpty().en(tipo, plataforma)
        prisa.incrementAndGet()
        try {
            withTimeoutOrNull(ESPERA_MS) {
                while (trabajo.isActive && sabidos(tipo).en(tipo, plataforma).size < BASTANTES) delay(100)
            }
        } finally {
            prisa.decrementAndGet()
        }
        return (listas[tipo]?.puestos ?: sabidos(tipo)).en(tipo, plataforma)
    }

    private fun sabidos(tipo: TipoFila): List<Puesto> = aMedias[tipo]?.entries.orEmpty().sortedBy { it.key }.map { it.value }

    /** Los de una plataforma, con las reglas de siempre. Se quitan aquí y no al guardar, para no pedir su ficha cada día. */
    private fun List<Puesto>.en(tipo: TipoFila, plataforma: Int): List<Titulo> =
        ReglasPortada.masVisto(tipo, filter { plataforma in it.plataformas }.map { it.titulo })

    private suspend fun hacer(tipo: TipoFila) {
        try {
            val dia = hoy()
            val ids = ranking(tipo) ?: return
            val antes = listas[tipo]?.puestos.orEmpty().associateBy { it.titulo.tmdbId }
            val puestos = ConcurrentHashMap<Int, Puesto>()
            aMedias[tipo] = puestos
            val siguiente = AtomicInteger()
            val fallos = AtomicInteger()
            coroutineScope {
                repeat(A_LA_VEZ) {
                    launch {
                        while (true) {
                            val i = siguiente.getAndIncrement()
                            val id = ids.getOrNull(i) ?: break
                            if (prisa.get() == 0) quietud()
                            val sitios = donde(tipo, id)
                            if (sitios == null) { fallos.incrementAndGet(); continue }
                            val enNuestras = sitios.intersect(nuestras)
                            if (enNuestras.isEmpty()) continue
                            val sabida = antes[id]?.takeIf { it.dia.plusDays(DIAS_FICHA).isAfter(dia) }
                            val titulo = sabida?.titulo ?: tmdb.detalle(tipo, id, dia)
                            if (titulo == null) { fallos.incrementAndGet(); continue }
                            // Con el cartel a medias, solo hasta mañana.
                            puestos[i] = Puesto(titulo, enNuestras, sabida?.dia ?: if (titulo.cartelSinMirar) dia.minusDays(DIAS_FICHA) else dia)
                        }
                    }
                }
            }
            // Con muchos huecos (se ha ido la red) no se da por hecha: en la próxima visita sigue, casi todo ya sabido.
            if (fallos.get() > ids.size / 10) return
            val lista = Lista(dia, sabidos(tipo))
            if (lista.puestos.isEmpty()) return
            listas[tipo] = lista
            aMedias.remove(tipo)
            escribir()
            Log.i(TAG, "Lo más visto por plataforma, $tipo: " +
                plataformas.joinToString { p -> "${p.nombre} ${lista.puestos.en(tipo, p.id).size}" })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo hacer lo más visto por plataforma", e)
        }
    }

    /** Los [CUANTOS] primeros de Trakt, página a página; null si alguna falla o no hay ninguno. */
    private suspend fun ranking(tipo: TipoFila): List<Int>? {
        val ids = ArrayList<Int>()
        for (pagina in 1..PAGINAS) {
            val p = deTrakt(tipo, pagina) ?: return null
            ids += p.filterNotNull()
            if (p.size < POR_PAGINA) break
        }
        return ids.distinct().takeIf { it.isNotEmpty() }
    }

    private suspend fun leer() {
        if (leido) return
        disco.withLock {
            if (leido) return
            withContext(Dispatchers.IO) {
                val f = fichero?.takeIf { it.exists() } ?: return@withContext
                runCatching {
                    val o = JsonParser.parseString(f.readText()).asJsonObject
                    TipoFila.entries.forEach { tipo ->
                        val l = o.getAsJsonObject(tipo.name) ?: return@forEach
                        listas[tipo] = Lista(LocalDate.parse(l.get("dia").asString), l.getAsJsonArray("titulos").mapNotNull { e ->
                            val p = e.asJsonObject
                            TmdbCatalogoJson.deGuardado(p, tipo)?.let { t ->
                                Puesto(t, p.getAsJsonArray("plataformas").mapTo(HashSet()) { it.asInt }, LocalDate.parse(p.get("ficha").asString))
                            }
                        })
                    }
                }.onFailure { Log.w(TAG, "No se pudo leer lo más visto por plataforma", it) }
            }
            leido = true
        }
    }

    private suspend fun escribir() = disco.withLock {
        val f = fichero ?: return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                val o = JsonObject()
                listas.forEach { (tipo, l) ->
                    o.add(tipo.name, JsonObject().apply {
                        addProperty("dia", l.dia.toString())
                        add("titulos", JsonArray().apply {
                            l.puestos.forEach { p ->
                                add(TmdbCatalogoJson.aGuardado(p.titulo).apply {
                                    add("plataformas", JsonArray().apply { p.plataformas.forEach { add(it) } })
                                    addProperty("ficha", p.dia.toString())
                                })
                            }
                        })
                    })
                }
                Ficheros.reemplazar(f, o.toString())
            }.onFailure { Log.w(TAG, "No se pudo guardar lo más visto por plataforma", it) }
        }
    }

    companion object {
        private const val TAG = "BalooMasVisto"
        /** Lo que se le pide a Trakt por página (admite hasta 250) y cuántas páginas. */
        const val POR_PAGINA = 150
        const val PAGINAS = 2
        const val CUANTOS = POR_PAGINA * PAGINAS
        const val A_LA_VEZ = 2
        /** Días que vale la ficha de un título (nombre, cartel, sinopsis): cambia poco. */
        const val DIAS_FICHA = 7L
        /** La primera vez, lo que la pestaña espera por esta fila, y los títulos con los que ya no espera más. */
        const val ESPERA_MS = 2_500L
        const val BASTANTES = 10
    }
}
