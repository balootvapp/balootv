package com.nuvio.tv.balootv.inicio

import android.content.Context
import android.util.Log
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.remote.api.TraktApi
import com.nuvio.tv.data.remote.dto.trakt.TraktHiddenItemDto
import com.nuvio.tv.data.remote.dto.trakt.TraktHiddenMutationRequestDto
import com.nuvio.tv.data.remote.dto.trakt.TraktHiddenShowDto
import com.nuvio.tv.data.remote.dto.trakt.TraktIdsDto
import com.nuvio.tv.data.repository.TraktAuthService
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Una serie como la da la cuenta: puede no traer su número de TMDB. */
data class SerieDeCuenta(val tmdb: Int?, val imdb: String?, val nombre: String)

/** Qué ha contestado la cuenta al decirle que se deja o se vuelve a seguir una serie. */
enum class RespuestaApartar { HECHO, NO_LA_CONOCE, RECHAZO, SIN_RESPUESTA }

/** Una cuenta que sabe apartar series. */
interface CuentaQueAparta {
    /** De quién es (`trakt:usuario`); null sin sesión. */
    suspend fun clave(): String?
    suspend fun seguir(tmdb: Int, seguir: Boolean): RespuestaApartar
    /** Las que tiene apartadas; null si no contesta, que no es lo mismo que ninguna. */
    suspend fun apartadas(): List<SerieDeCuenta>?
}

/** De un título, su número de TMDB y su nombre en el idioma del contenido. Null si no se saben. */
interface SeriesDeTmdb {
    suspend fun numero(imdb: String): Int?
    suspend fun nombre(tmdb: Int): String?
}

/**
 * Las series que se han dejado de seguir. Se guardan primero en el aparato (en los ficheros de la app, no en la caché) y
 * después se le dice a la cuenta: que no conteste no cambia lo elegido, y se le vuelve a decir más tarde. Con SIMKL, que no
 * tiene nada igual, o sin cuenta, se quedan solo aquí. Las reglas, en [ReglasSinSeguir].
 */
@Singleton
class SeriesSinSeguir internal constructor(
    private val fichero: File,
    private val cuenta: CuentaQueAparta,
    private val tmdb: SeriesDeTmdb,
    private val ambito: CoroutineScope,
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    @Inject constructor(
        @ApplicationContext context: Context, trakt: TraktApi, auth: TraktAuthService, servicio: TmdbService, cambio: CambioDeContenido,
    ) : this(
        File(context.filesDir, "balootv_sin_seguir.json"),
        ApartadasEnTrakt(trakt, auth),
        object : SeriesDeTmdb {
            override suspend fun numero(imdb: String) = servicio.ensureTmdbId(imdb, "tv")?.toIntOrNull()
            override suspend fun nombre(tmdb: Int) =
                ClienteTmdbInicio.deLaApp(context).en(cambio.region.first()).ficha(Tipo.SERIE, tmdb)?.titulo?.titulo?.ifBlank { null }
        },
        CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val serie = ListSerializer(SerieApartada.serializer())

    /** Null hasta que se lee del disco. */
    private val lista = MutableStateFlow<List<SerieApartada>?>(null)
    private val deUnoEnUno = Mutex()
    /** A la cuenta se le habla de una en una, para que lo último elegido sea lo último que oye. */
    private val conLaRed = Mutex()
    /** Hasta cuándo no se le pregunta otra vez, y a cuál se le preguntó. */
    @Volatile private var siguiente = 0L
    @Volatile private var preguntada: String? = null

    /** La última elegida primero. */
    val series: Flow<List<SerieSinSeguir>> = lista.onStart { cargar() }.filterNotNull()
        .map { l -> l.filterNot { it.sigue }.map { SerieSinSeguir(it.tmdb, it.nombre) } }.distinctUntilChanged()

    val numeros: Flow<Set<Int>> = series.map { l -> l.mapTo(HashSet()) { it.tmdb } }

    private suspend fun cargar() = deUnoEnUno.withLock { leidas() }

    /** Con [deUnoEnUno] tomado. Un fichero roto es que no hay ninguna. */
    private suspend fun leidas(): List<SerieApartada> = lista.value ?: withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(serie, fichero.readText()).filter { it.tmdb > 0 } }.getOrDefault(emptyList())
    }.also { lista.value = it }

    /** Guarda y después lo da por hecho. Lanza si no se ha podido guardar. */
    private suspend fun cambiar(hacer: (List<SerieApartada>) -> List<SerieApartada>) = deUnoEnUno.withLock {
        val antes = leidas()
        val nueva = hacer(antes)
        if (nueva === antes) return@withLock
        val guardar = nueva.take(ReglasSinSeguir.MAXIMO)
        withContext(Dispatchers.IO) {
            val temporal = File(fichero.parentFile, "${fichero.name}.tmp")
            temporal.writeText(json.encodeToString(serie, guardar))
            if (!temporal.renameTo(fichero)) {
                // En Windows, donde se prueba, no se pisa lo que ya hay.
                fichero.delete()
                if (!temporal.renameTo(fichero)) throw IOException(fichero.name)
            }
        }
        lista.value = guardar
    }

    /** El número de TMDB de una serie de la app (`tmdb:N`, `tt…`); null si no se sabe. */
    suspend fun numeroDe(id: String, imdb: String? = null): Int? = SinCuenta.tmdbDe(id)
        ?: (SinCuenta.imdbDe(id) ?: imdb)?.let { i -> withTimeoutOrNull(ESPERA_NUMERO_MS) { deTmdb { numero(i) } } }

    /** Si es una serie que se ha dejado de seguir. Sin ninguna en la lista no se pregunta nada. */
    suspend fun noSigue(id: String, imdb: String? = null): Boolean {
        val suyas = numeros.first()
        return suyas.isNotEmpty() && numeroDe(id, imdb) in suyas
    }

    /** Deja de seguirla o vuelve a seguirla. Vuelve con lo elegido ya guardado, sin esperar a la cuenta; false si no se ha podido guardar. */
    suspend fun poner(serie: SerieSinSeguir, seguir: Boolean): Boolean {
        val clave = claveDeLaCuenta()
        try {
            cambiar { if (seguir) ReglasSinSeguir.volverASeguir(it, serie.tmdb, clave) else ReglasSinSeguir.apartar(it, serie, clave, ahora()) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "No se ha podido guardar si se sigue la serie", e)
            return false
        }
        if (clave != null) ambito.launch {
            val hecho = conLaRed.withLock { intentar { subir(clave) } }
            if (!hecho) siguiente = minOf(siguiente, ahora() + TRAS_FALLO_MS)
        }
        return true
    }

    /**
     * Cuenta lo que falte y lee lo que diga la cuenta, si ya toca: como mucho cada 10 minutos, o al minuto si ha fallado, y al
     * momento si la cuenta es otra. Sin cuenta, suelta lo que solo venía de la que había. [ya]: sin mirar cuándo fue la última.
     */
    suspend fun repasar(ya: Boolean = false) {
        val clave = claveDeLaCuenta()
        if (clave == null) {
            preguntada = null
            intentar { cambiar { ReglasSinSeguir.soltarCuentas(it, null) }; true }
            return
        }
        if (!ya && clave == preguntada && ahora() < siguiente) return
        preguntada = clave
        siguiente = ahora() + CADA_MS
        if (!conLaRed.withLock { intentar { sincronizar(clave) } }) siguiente = ahora() + TRAS_FALLO_MS
    }

    /** Lo mismo, sin que nadie espere y aunque se cierre la pantalla que lo pide. */
    fun repasarAparte(): Job = ambito.launch { repasar() }

    private suspend fun claveDeLaCuenta(): String? = try {
        cuenta.clave()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private suspend fun intentar(hacer: suspend () -> Boolean): Boolean = try {
        hacer()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "No se ha podido hablar con la cuenta de las series que no se siguen", e)
        false
    }

    private suspend fun <T> deTmdb(pedir: suspend SeriesDeTmdb.() -> T?): T? = try {
        tmdb.pedir()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** Le cuenta a la cuenta lo que no sabe. False si no contesta: lo que queda, otra vez será. */
    private suspend fun subir(clave: String): Boolean {
        val intentadas = ArrayList<SerieApartada>()
        while (true) {
            val x = lista.value.orEmpty().firstOrNull { y -> y.porContar == clave && intentadas.none { it === y } } ?: return true
            intentadas += x
            val r = cuenta.seguir(x.tmdb, x.sigue)
            // Si mientras tanto se ha cambiado de cuenta, esto era de la otra.
            if (cuenta.clave() != clave) return false
            when {
                r == RespuestaApartar.HECHO || r == RespuestaApartar.NO_LA_CONOCE || (r == RespuestaApartar.RECHAZO && !x.sigue) -> cambiar { l ->
                    if (x.sigue) l.filter { it !== x }
                    else l.map { if (it === x) x.copy(porContar = null, cuenta = clave.takeIf { r == RespuestaApartar.HECHO }) else it }
                }
                r == RespuestaApartar.SIN_RESPUESTA -> return false
            }
        }
    }

    private suspend fun sincronizar(clave: String): Boolean {
        cambiar { ReglasSinSeguir.soltarCuentas(it, clave) }
        if (!subir(clave)) return false
        val suyas = cuenta.apartadas() ?: return false
        var completa = true
        var buscados = 0
        val conocidas = lista.value.orEmpty().mapTo(HashSet()) { it.tmdb }
        val series = suyas.mapNotNull { s ->
            val n = s.tmdb ?: s.imdb?.let { i -> deTmdb { numero(i) } }
            if (n == null) {
                completa = false
                return@mapNotNull null
            }
            val nombre = if (n !in conocidas && buscados++ < CON_NOMBRE) deTmdb { nombre(n) } else null
            SerieSinSeguir(n, nombre ?: s.nombre)
        }
        if (cuenta.clave() != clave) return false
        cambiar { ReglasSinSeguir.conLaCuenta(it, series, clave, completa, ahora()) }
        return true
    }

    companion object {
        private const val TAG = "BalooSinSeguir"
        /** Cada cuánto se le pregunta a la cuenta como mucho, y tras un fallo. */
        internal const val CADA_MS = 10 * 60_000L
        internal const val TRAS_FALLO_MS = 60_000L
        /** De cuántas de las que trae la cuenta se busca el nombre en tu idioma; las demás salen con el suyo. */
        private const val CON_NOMBRE = 40
        private const val ESPERA_NUMERO_MS = 3_000L
    }
}

/**
 * En Trakt, `users/hidden/calendar`: solo la quita del calendario de Trakt. No se usan `progress_watched` ni `dropped`, que
 * cambian «Seguir viendo».
 */
internal class ApartadasEnTrakt(private val trakt: TraktApi, private val auth: TraktAuthService) : CuentaQueAparta {

    override suspend fun clave(): String? =
        auth.getCurrentAuthState().takeIf { it.isAuthenticated }?.let { "trakt:" + (it.userSlug ?: it.username).orEmpty() }

    override suspend fun seguir(tmdb: Int, seguir: Boolean): RespuestaApartar {
        val cuerpo = TraktHiddenMutationRequestDto(listOf(TraktHiddenShowDto(TraktIdsDto(tmdb = tmdb))))
        val r = try {
            auth.executeAuthorizedWriteRequest { if (seguir) trakt.devolverAlCalendario(it, cuerpo) else trakt.quitarDelCalendario(it, cuerpo) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return RespuestaApartar.SIN_RESPUESTA
        return when {
            r.isSuccessful -> if (r.body()?.notFound?.shows.isNullOrEmpty()) RespuestaApartar.HECHO else RespuestaApartar.NO_LA_CONOCE
            r.code() == 404 -> RespuestaApartar.NO_LA_CONOCE
            r.code() in 400..499 && r.code() !in SIN_CONTESTAR -> RespuestaApartar.RECHAZO
            else -> RespuestaApartar.SIN_RESPUESTA
        }
    }

    override suspend fun apartadas(): List<SerieDeCuenta>? {
        val todas = ArrayList<TraktHiddenItemDto>()
        for (pagina in 1..PAGINAS) {
            // Una respuesta buena que no es una lista (la página de entrada de un wifi, un cuerpo cortado) lanza al leerse: no contesta.
            val r = try {
                auth.executeAuthorizedRequest { trakt.getHiddenItems(it, "calendar", type = "show", page = pagina, limit = POR_PAGINA) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }?.takeIf { it.isSuccessful }
            val suyas = r?.body() ?: return null
            todas += suyas
            // Trakt puede dar menos por página de las pedidas: manda el total que dice él.
            val total = r.headers()["X-Pagination-Page-Count"]?.toIntOrNull()
            if (suyas.isEmpty() || (if (total != null) pagina >= total else suyas.size < POR_PAGINA)) break
        }
        return todas.mapNotNull { it.show }.map { SerieDeCuenta(it.ids?.tmdb, it.ids?.imdb, it.title.orEmpty()) }
    }

    private companion object {
        const val POR_PAGINA = 250
        const val PAGINAS = 20
        /** La sesión, el límite de peticiones y el tiempo: se vuelve a intentar. */
        val SIN_CONTESTAR = setOf(401, 403, 408, 420, 429)
    }
}
