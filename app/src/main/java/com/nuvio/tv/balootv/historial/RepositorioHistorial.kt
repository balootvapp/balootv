package com.nuvio.tv.balootv.historial

import android.content.Context
import com.nuvio.tv.balootv.errores.Red
import com.nuvio.tv.data.local.TraktAuthDataStore
import com.nuvio.tv.data.remote.api.TraktApi
import com.nuvio.tv.data.remote.dto.trakt.TraktHistoryItemDto
import com.nuvio.tv.data.remote.dto.trakt.TraktHistoryRemoveRequestDto
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.data.repository.TraktEpisodeMappingService
import com.nuvio.tv.data.repository.TraktProgressService
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import retrofit2.Response

/** Por qué no se ha podido leer o cambiar el historial. [codigo]: con el que ha contestado Trakt, si ha contestado. */
class FalloHistorial(val sinRed: Boolean, val codigo: Int? = null) : Exception(codigo?.toString())

/** Algo que ya no consta visto en Trakt ninguna otra vez. [cuando]: el momento en que se quitó aquí, que puede ser muy anterior a mandarlo. */
data class Quitado(val entrada: EntradaHistorial, val cuando: Long)

/** Todo lo que consta visto en Trakt, cada vez con su fecha. Guardado en la tele para enseñarlo al momento y sin conexión. */
@Singleton
class RepositorioHistorial(
    private val fichero: File,
    private val cuentaAhora: suspend () -> String?,
    private val conectada: Flow<Boolean>,
    private val hayRed: () -> Boolean,
    private val pagina: suspend (pagina: Int, desde: String?) -> Response<List<TraktHistoryItemDto>>?,
    private val borrar: suspend (ids: List<Long>) -> Response<*>?,
    /** [ultimas]: las que ya no constan vistas ninguna otra vez, una por película o episodio. */
    private val trasQuitar: suspend (ultimas: List<Quitado>) -> Unit,
    private val numeracion: suspend (EntradaHistorial) -> EpisodioVisto?,
    private val ahora: () -> Long,
    /** Cada vez que la tele tiene conexión, también al arrancar con ella. */
    private val conRed: Flow<Unit> = emptyFlow(),
    private val esperas: List<Long> = ESPERAS,
) {
    @Inject constructor(
        @ApplicationContext contexto: Context,
        api: TraktApi,
        sesion: TraktAuthService,
        cuenta: TraktAuthDataStore,
        progreso: WatchProgressRepository,
        deTrakt: TraktProgressService,
        episodios: TraktEpisodeMappingService,
    ) : this(
        fichero = File(contexto.filesDir, HistorialGuardado.FICHERO),
        cuentaAhora = { cuenta.getCurrentState().takeIf { it.isAuthenticated }?.let { it.userSlug ?: it.username ?: "" } },
        conectada = cuenta.isAuthenticated,
        hayRed = { Red.hayConexion(contexto) },
        pagina = { n, desde -> sesion.executeAuthorizedRequest { api.getHistory(it, page = n, startAt = desde) } },
        borrar = { ids -> sesion.executeAuthorizedWriteRequest { api.removeHistory(it, TraktHistoryRemoveRequestDto(ids = ids)) } },
        trasQuitar = { ultimas ->
            olvidar(ultimas, progreso) { numerar(it, episodios) }
            // Lo visto que enseña el resto de la app sale de otra lectura de Trakt: se vuelve a pedir.
            deTrakt.invalidateAndRefresh()
        },
        numeracion = { numerar(it, episodios) },
        ahora = System::currentTimeMillis,
        conRed = Red.alHaber(contexto),
    )

    private val _guardado = MutableStateFlow<HistorialGuardado?>(null)

    /** Lo guardado de la cuenta de ahora; null si no hay nada o aún no se ha leído. */
    val guardado: StateFlow<HistorialGuardado?> = _guardado.asStateFlow()
    val vinculada: Flow<Boolean> = conectada.distinctUntilChanged()
    private val turno = Mutex()

    private val _rechazadas = MutableSharedFlow<Set<Long>>(extraBufferCapacity = 16)

    /** Las veces que Trakt no ha querido quitar, al momento o más tarde: ya han vuelto a [guardado]. */
    val rechazadas: SharedFlow<Set<Long>> = _rechazadas.asSharedFlow()
    private val _porDecir = Channel<List<EntradaHistorial>>(Channel.UNLIMITED)

    /** Lo mismo, para decirlo una sola vez. Espera a que haya quien lo diga: puede pasar antes de abrirse la pantalla. */
    val porDecir: Flow<List<EntradaHistorial>> = _porDecir.receiveAsFlow()

    /** Se ha intentado mandar lo quitado y sigue aquí. */
    private val quedan = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Lo quitado que Trakt aún no sabe: se quitó sin conexión, o no contestaba. Aparte, para poder mandarlo sin leer el historial entero. */
    private val ficheroPorQuitar = File(fichero.path + ".por_quitar")

    /**
     * Enseña lo guardado y pide a Trakt lo nuevo: lo de los últimos [MARGEN] días antes de lo más reciente, y una vez al día todo,
     * para que se vaya lo que se quitó en otro aparato. Si falla, lanza [FalloHistorial] y lo guardado se queda.
     */
    suspend fun actualizar() = turno.withLock {
        val cuenta = cuentaAhora() ?: return@withLock
        _guardado.value = delDisco(cuenta)
        // Lo que se quitó y no pudo mandarse, antes de volver a leer.
        mandar(cuenta)
        val hay = _guardado.value
        val reciente = hay?.veces?.maxOfOrNull { it.vistoEn }
        val nuevo = if (hay == null || reciente == null || ahora() - hay.entero !in 0 until UN_DIA) {
            val empieza = ahora()
            val items = pedir(null)
            withContext(Dispatchers.Default) { HistorialGuardado.de(cuenta, empieza, items) }
        } else {
            val desde = reciente - MARGEN
            val items = pedir(Instant.ofEpochMilli(desde).toString())
            withContext(Dispatchers.Default) { hay.con(items, desde) }
        }
        // Si entretanto se ha cambiado de cuenta, esto ya no es suyo.
        if (cuentaAhora() == cuenta) poner(porQuitar(cuenta)?.let { p -> nuevo.sin(p.veces.mapTo(HashSet()) { it.id }) } ?: nuevo)
    }

    /**
     * Quita esas veces de aquí y de Trakt, todas en una petición. Sin conexión, o si Trakt no contesta, se guardan y se mandan después. Si
     * Trakt dice que no, vuelven y salen en [rechazadas].
     */
    suspend fun quitar(ids: List<Long>) = withContext(NonCancellable) {
        turno.withLock {
            val hay = _guardado.value ?: return@withLock
            val fuera = hay.entradas.map { it.id }.filterTo(HashSet()) { it in ids }
            if (fuera.isEmpty()) return@withLock
            // Apuntado antes de pedirlo: si la app se cierra a mitad, se acaba la próxima vez.
            val suyas = hay.solo(fuera).quitadas(ahora())
            apuntar(porQuitar(hay.cuenta)?.mas(suyas) ?: suyas)
            poner(hay.sin(fuera))
            mandar(hay.cuenta)
        }
        Unit
    }

    /**
     * Manda lo que quedó por quitar cuando vuelve la conexión, y al arrancar. Si hay red y aun así no sale, lo repite unas cuantas veces,
     * cada vez más tarde. No vuelve.
     */
    suspend fun vigilarRed() = merge(conRed.map { esperas }, quedan.map { esperas.drop(1) }).collectLatest { suyas ->
        for (espera in suyas) {
            delay(espera)
            val sigue = turno.withLock {
                val cuenta = cuentaAhora() ?: return@withLock false
                if (porQuitar(cuenta) == null) return@withLock false
                mandar(cuenta, repetir = false)
                porQuitar(cuenta) != null
            }
            // Sin red no hay nada que repetir: ya avisará al volver.
            if (!sigue || !hayRed()) break
        }
    }

    /**
     * Quita de Trakt lo que queda por quitar. Si no contesta o no puede ahora, sigue apuntado, y con [repetir] se prueba luego; si dice que
     * no, vuelve al historial y se avisa.
     */
    private suspend fun mandar(cuenta: String, repetir: Boolean = true) = withContext(NonCancellable) {
        val suyas = porQuitar(cuenta) ?: return@withContext
        val respuesta = runCatching { borrar(suyas.veces.map { it.id }) }.getOrNull()
        if (respuesta == null || !respuesta.isSuccessful && (respuesta.code() in AHORA_NO || respuesta.code() >= 500)) {
            if (repetir) quedan.tryEmit(Unit)
            return@withContext
        }
        apuntar(null)
        val hay = delDisco(cuenta)
        if (!respuesta.isSuccessful) {
            if (hay != null) poner(hay.mas(suyas.quitadas(null)))
            _rechazadas.tryEmit(suyas.veces.mapTo(HashSet()) { it.id })
            _porDecir.trySend(suyas.entradas)
            return@withContext
        }
        val siguen = hay?.entradas.orEmpty().mapTo(HashSet()) { it.que() }
        val cuando = suyas.veces.associate { it.id to it.quitada }
        val ultimas = suyas.entradas.groupBy { it.que() }.filterKeys { it !in siguen }.values
            .map { veces -> Quitado(veces.first(), veces.maxOf { cuando[it.id] ?: Long.MAX_VALUE }) }
        runCatching { trasQuitar(ultimas) }
        Unit
    }

    private suspend fun delDisco(cuenta: String): HistorialGuardado? = _guardado.value?.takeIf { it.cuenta == cuenta }
        ?: withContext(Dispatchers.IO) { HistorialGuardado.leer(fichero) }?.takeIf { it.cuenta == cuenta }

    /** Lo que queda por quitar en [cuenta]; lo de otra no se le quita a esta. */
    private suspend fun porQuitar(cuenta: String): HistorialGuardado? =
        withContext(Dispatchers.IO) { if (ficheroPorQuitar.exists()) HistorialGuardado.leer(ficheroPorQuitar) else null }
            ?.takeIf { it.cuenta == cuenta && it.veces.isNotEmpty() }

    private suspend fun apuntar(lista: HistorialGuardado?) = withContext(Dispatchers.IO) {
        if (lista == null) HistorialGuardado.borrar(ficheroPorQuitar) else HistorialGuardado.escribir(ficheroPorQuitar, lista)
    }

    /** Al desvincular Trakt se borra lo guardado, como en Android. No vuelve. */
    suspend fun vigilarCuenta() = vinculada.filterNot { it }.collect {
        turno.withLock {
            // Si entretanto se ha vinculado otra, lo que haya ya es suyo.
            if (cuentaAhora() != null) return@withLock
            _guardado.value = null
            withContext(Dispatchers.IO) { HistorialGuardado.borrar(fichero) }
            apuntar(null)
        }
    }

    /** El episodio con la numeración que usa la tele; null si es la misma o no se sabe. */
    suspend fun enLaTele(entrada: EntradaHistorial): EpisodioVisto? = runCatching { numeracion(entrada) }.getOrNull()

    private suspend fun poner(nuevo: HistorialGuardado) {
        _guardado.value = nuevo
        withContext(Dispatchers.IO) { HistorialGuardado.escribir(fichero, nuevo) }
    }

    private suspend fun pedir(desde: String?): List<TraktHistoryItemDto> = buildList {
        var n = 1
        do {
            val respuesta = pagina(n, desde) ?: throw FalloHistorial(sinRed = !hayRed())
            if (!respuesta.isSuccessful) throw FalloHistorial(sinRed = false, respuesta.code())
            addAll(respuesta.body().orEmpty())
            val paginas = respuesta.headers()["X-Pagination-Page-Count"]?.toIntOrNull() ?: 1
            n++
        } while (n <= paginas)
    }

    companion object {
        /** Lo que se vio sin conexión, o en otro aparato, llega con su fecha de entonces. */
        private val MARGEN = TimeUnit.DAYS.toMillis(14)
        /** Con estos Trakt no dice que no, solo que ahora no: sesión por renovar, espera agotada, cuenta al tope, ocupado y demasiadas peticiones. */
        private val AHORA_NO = setOf(401, 408, 420, 423, 429)

        /** Lo que se espera antes de cada intento de mandar lo quitado, en milisegundos. */
        private val ESPERAS = listOf(0L, 30_000L, 120_000L, 600_000L)
        private val UN_DIA = TimeUnit.DAYS.toMillis(1)

        /** Qué se vio, sin contar cuándo: el título y, en una serie, su episodio. */
        private fun EntradaHistorial.que() = titulo.clave to episodio?.let { it.temporada to it.numero }

        /** Los ids con los que la tele puede tenerlo visto: el de la ficha y los que usan los carteles. */
        internal fun ids(e: EntradaHistorial): Set<String> =
            e.titulo.ids.let { i -> setOfNotNull(i.imdb, i.tmdb?.let { "tmdb:$it" }, i.trakt?.let { "trakt:$it" }) }

        /** Si una falla, las demás se olvidan igual. Lo que se ha vuelto a ver después de quitarlo se queda. */
        internal suspend fun olvidar(ultimas: List<Quitado>, progreso: WatchProgressRepository, numerar: suspend (EntradaHistorial) -> EpisodioVisto?) =
            ultimas.forEach { q -> runCatching { olvidar(q, progreso, numerar) } }

        private suspend fun olvidar(q: Quitado, progreso: WatchProgressRepository, numerar: suspend (EntradaHistorial) -> EpisodioVisto?) {
            val e = q.entrada
            val ids = ids(e)
            val episodio = e.episodio?.let { runCatching { numerar(e) }.getOrNull() ?: it }
            if (ids.any { progreso.vistoDespuesDe(it, episodio?.temporada, episodio?.numero, q.cuando) }) return
            if (episodio == null) progreso.applyOptimisticWatchedMovie(ids, add = false)
            ids.forEach { progreso.olvidarVisto(it, episodio?.temporada, episodio?.numero) }
        }

        private suspend fun numerar(e: EntradaHistorial, episodios: TraktEpisodeMappingService): EpisodioVisto? {
            val episodio = e.episodio ?: return null
            val id = e.titulo.ids.imdb ?: e.titulo.ids.tmdb?.let { "tmdb:$it" } ?: return null
            val suyo = episodios.resolveAddonEpisodeMapping(id, "series", episodio.temporada, episodio.numero, episodio.nombre) ?: return null
            return EpisodioVisto(suyo.season, suyo.episode, suyo.title?.takeIf { it.isNotBlank() } ?: episodio.nombre)
        }
    }
}
