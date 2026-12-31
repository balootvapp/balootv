package com.nuvio.tv.balootv.catalogo

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ReglaEspana
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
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
import java.util.concurrent.ConcurrentHashMap

/**
 * Los carteles de las listas en latino. TMDB da un solo cartel por título y, si no lo hay de México, el de España, sin decir de dónde es.
 * Cuando allí la película se llama de otra manera, ese cartel dice otro nombre y se cambia por el inglés ([ReglaEspana]).
 *
 * Para saberlo se pide una vez la misma página en castellano y se comparan. Solo si el título es distinto y el cartel el mismo (uno de
 * cada doce) se miran las imágenes de ese título. Lo mirado vale [DIAS] días, así que casi siempre no se pide nada.
 *
 * Todo va por detrás: la fila sale sin esperar. Hasta que llega la página en castellano no se sabe cuáles son los dudosos, así que un título
 * que no se conocía deja su hueco ([de] da null) y sale ya con el bueno, en vez de verse uno y cambiar a otro. Mientras, su cartel se va bajando.
 */
class CartelesLatinos(
    private val tmdb: FuenteTmdb,
    private val fichero: File?,
    private val hoy: () -> Long = { System.currentTimeMillis() / 86_400_000L },
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val region = RegionContenido.LATINO

    /** Para el cartel [de], el que va en su lugar ([ruta], el mismo si vale), y el día en que se miró. */
    private class Mirado(val de: String, val ruta: String, val dia: Long)

    private val mirados = ConcurrentHashMap<String, Mirado>()
    private val enCamino = ConcurrentHashMap<String, CompletableDeferred<Unit>>()

    /** Menos que las cuatro consultas del catálogo: las filas que faltan van delante. */
    private val turnos = Turnos(2)
    private var ultimoTexto: String? = null
    private var busquedas = 0
    private val disco = Mutex()
    @Volatile private var leido = false
    private var guardado: Job? = null

    /**
     * Mira por detrás los carteles de [titulos] que aún no se conocen; vuelve enseguida. [enEspana] da la misma página en castellano y solo se
     * llama si hace falta. Si no contesta, se quedan los suyos y se vuelve a mirar la próxima vez. [texto]: lo que se busca, en Buscar; lo de la
     * última búsqueda pasa delante de lo que quede de las anteriores.
     */
    suspend fun mirar(titulos: List<Titulo>, texto: String? = null, enEspana: suspend () -> List<Titulo>?) {
        cargar()
        val tanda = tandaDe(texto)
        val nuevos = titulos.filter { it.poster != null && vigente(clave(it.tipo, it.tmdbId), it.poster) == null }.mapNotNull { t ->
            val aviso = CompletableDeferred<Unit>()
            if (enCamino.putIfAbsent(clave(t.tipo, t.tmdbId), aviso) == null) t to aviso else null
        }
        if (nuevos.isEmpty()) return
        ambito.launch {
            try {
                val alli = turnos.con(tanda, urge = true) { enEspana() }?.associateBy { clave(it.tipo, it.tmdbId) } ?: return@launch
                coroutineScope {
                    for ((t, aviso) in nuevos) {
                        val suyo = alli[clave(t.tipo, t.tmdbId)]
                        // Con otro cartel que en España, el que lleva no es el de allí.
                        if (suyo != null && (suyo.poster != t.poster || !ReglaEspana.otroNombre(t.campos, suyo.nombre))) acabar(t, t.poster, aviso)
                        else launch { acabar(t, turnos.con(tanda, urge = false) { elegir(t, suyo) }, aviso) }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "No se pudieron mirar los carteles: ${e.javaClass.simpleName}")
            }
            // Pase lo que pase, ninguno se queda esperando.
        }.invokeOnCompletion { nuevos.forEach { (t, aviso) -> soltar(t, aviso) } }
    }

    /** 0 en las filas; en Buscar, una más con cada texto. */
    private fun tandaDe(texto: String?): Int = if (texto == null) 0 else synchronized(turnos) {
        if (texto != ultimoTexto) { ultimoTexto = texto; busquedas++ }
        busquedas
    }

    /** El cartel de [t] según sus imágenes; null si TMDB falla. [enEspana] es null si no salía en la página en castellano. */
    private suspend fun elegir(t: Titulo, enEspana: Titulo?): String? {
        val carteles = tmdb.carteles(t.tipo, t.tmdbId) ?: return null
        val conLetras = ReglaCartel.porVotos(carteles)
        if (conLetras.none { it.ruta == t.poster && region.apartada(it.idioma, it.region) }) return t.poster
        val nombre = (enEspana?.nombre ?: tmdb.nombreEnEspana(t.tipo, t.tmdbId)) ?: return null
        return ReglaEspana.cartel(t.poster, conLetras, region, ReglaEspana.otroNombre(t.campos, nombre))
    }

    private fun acabar(t: Titulo, ruta: String?, aviso: CompletableDeferred<Unit>) {
        if (ruta != null) {
            mirados[clave(t.tipo, t.tmdbId)] = Mirado(t.poster!!, ruta, hoy())
            guardarLuego()
        }
        soltar(t, aviso)
    }

    private fun soltar(t: Titulo, aviso: CompletableDeferred<Unit>) {
        enCamino.remove(clave(t.tipo, t.tmdbId), aviso)
        aviso.complete(Unit)
    }

    /**
     * El cartel de un título de cualquier pantalla, al momento y sin red: el que va en vez de [cartel], el propio [cartel] si vale o no se sabe
     * nada de él, o null si se está mirando ([esperar]).
     */
    fun de(id: String, esSerie: Boolean, cartel: String): String? {
        val clave = claveDe(id, esSerie) ?: return cartel
        val ruta = cartel.substring(cartel.lastIndexOf('/').coerceAtLeast(0))
        vigente(clave, ruta)?.let { return if (it.ruta == ruta) cartel else "${CatalogoBalooTV.IMAGENES}/w342${it.ruta}" }
        return if (enCamino.containsKey(clave)) null else cartel
    }

    /** Espera a que se acabe de mirar, si se está mirando. */
    suspend fun esperar(id: String, esSerie: Boolean) {
        claveDe(id, esSerie)?.let { enCamino[it] }?.await()
    }

    /** El que va en vez de [cartel], esperando a que se mire como mucho [TOPE_MS]; si tarda más, [cartel]. */
    suspend fun resuelto(id: String, esSerie: Boolean, cartel: String): String {
        withTimeoutOrNull(TOPE_MS) { esperar(id, esSerie) }
        return de(id, esSerie, cartel) ?: cartel
    }

    private fun vigente(clave: String, ruta: String?): Mirado? = mirados[clave]?.takeIf { it.de == ruta && sirve(it) }

    private fun sirve(m: Mirado) = hoy() - m.dia in 0 until DIAS

    private fun claveDe(id: String, esSerie: Boolean): String? =
        id.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toIntOrNull()
            ?.let { clave(if (esSerie) TipoFila.SERIE else TipoFila.PELICULA, it) }

    private fun clave(tipo: TipoFila, id: Int) = "${tipo.name}:$id"

    /** Lee lo guardado, una vez. */
    suspend fun cargar() {
        if (leido) return
        disco.withLock {
            if (leido) return
            withContext(Dispatchers.IO) {
                runCatching {
                    val f = fichero?.takeIf { it.exists() } ?: return@runCatching
                    JsonParser.parseString(f.readText()).asJsonObject.entrySet().forEach { (k, v) ->
                        val o = v.asJsonObject
                        val de = o.get("de").asString
                        Mirado(de, o.get("a")?.asString ?: de, o.get("d").asLong).takeIf(::sirve)?.let { mirados.putIfAbsent(k, it) }
                    }
                }.onFailure { Log.w(TAG, "No se pudo leer lo guardado de los carteles", it) }
            }
            leido = true
        }
    }

    /** Se escribe una vez cada pocos segundos, no con cada página. */
    private fun guardarLuego() {
        if (fichero == null) return
        synchronized(this) {
            if (guardado?.isActive == true) return
            guardado = ambito.launch {
                delay(ESPERA_GUARDAR_MS)
                // Desde aquí, lo que se sepa pide otra escritura: esta podría no llevarlo.
                synchronized(this@CartelesLatinos) { guardado = null }
                guardarYa()
            }
        }
    }

    /** Guarda lo mirado, como mucho lo [MAXIMO] más nuevo. */
    internal suspend fun guardarYa() {
        cargar()
        val f = fichero ?: return
        disco.withLock {
            withContext(Dispatchers.IO) {
                runCatching {
                    val o = JsonObject()
                    mirados.entries.filter { sirve(it.value) }.sortedByDescending { it.value.dia }.take(MAXIMO).forEach { (k, m) ->
                        o.add(k, JsonObject().apply { addProperty("de", m.de); if (m.ruta != m.de) addProperty("a", m.ruta); addProperty("d", m.dia) })
                    }
                    Ficheros.reemplazar(f, o.toString())
                }.onFailure { Log.w(TAG, "No se pudieron guardar los carteles", it) }
            }
        }
    }

    companion object {
        private const val TAG = "BalooCarteles"
        const val FICHERO = "balootv_carteles.json"

        /** Los carteles casi no cambian, y si TMDB da otro se vuelve a mirar. */
        const val DIAS = 30L
        const val MAXIMO = 3_000
        private const val ESPERA_GUARDAR_MS = 3_000L

        /** Lo que un cartel espera con su hueco a que se acabe de mirar. Pasado eso, sale el suyo y no se cambia hasta la próxima vez. */
        const val TOPE_MS = 1_500L
    }
}

/**
 * Un semáforo que elige a quién dejar pasar: antes la tanda más nueva y, en la misma, lo que [Espera.urge] (una página resuelve veinte
 * carteles; unas imágenes, uno). A igualdad, por orden de llegada.
 */
internal class Turnos(private var libres: Int) {
    private class Espera(val tanda: Int, val urge: Boolean) { val paso = CompletableDeferred<Unit>() }

    private val cola = ArrayList<Espera>()

    suspend fun <T> con(tanda: Int, urge: Boolean, que: suspend () -> T): T {
        val espera = synchronized(cola) { if (libres > 0) { libres--; null } else Espera(tanda, urge).also(cola::add) }
        try {
            espera?.paso?.await()
        } catch (e: CancellationException) {
            // Si ya le habían dado el paso, lo deja para otro.
            if (!synchronized(cola) { cola.remove(espera) }) soltar()
            throw e
        }
        try { return que() } finally { soltar() }
    }

    private fun soltar() {
        val sigue = synchronized(cola) {
            cola.minWithOrNull(compareBy({ -it.tanda }, { !it.urge }))?.also(cola::remove) ?: run { libres++; null }
        }
        sigue?.paso?.complete(Unit)
    }
}
