package com.nuvio.tv.balootv.simkl

import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.reproductor.ReproduccionEnCurso
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.remote.api.TmdbApi
import java.io.IOException
import com.nuvio.tv.core.tracking.TrackingMediaReference
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.WatchProgressPreferences
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que la tele recuerda de SIMKL entre una vez y otra, por perfil. */
data class EstadoSincronizacion(
    /** La última respuesta entera de `/sync/activities` que se procesó bien. */
    val instantanea: String? = null,
    /** Cuándo se preguntó por última vez (para no preguntar más de lo necesario). */
    val ultimaConsulta: Long = 0L,
    /** Los puntos que hay en SIMKL, para poder borrarlos al quitar algo de «Seguir viendo». */
    val puntos: List<PuntoGuardado> = emptyList(),
    /** Id de SIMKL → id del catálogo de BalooTV, para los títulos que SIMKL da sin tmdb ni imdb. */
    val idsSimkl: Map<Long, String> = emptyMap(),
    /** La lista de pendientes de SIMKL («Mi lista» con SIMKL). */
    val pendientes: List<PendienteSimkl> = emptyList(),
    /** Las listas personales (solo PRO y VIP); vacío con una cuenta gratis. */
    val listas: List<ListaSimkl> = emptyList(),
    /** El id y el tipo de cuenta (`free`, `pro`, `vip`), de `/users/settings`; se piden una vez. */
    val cuentaId: Long? = null,
    val cuentaTipo: String? = null,
    /**
     * Con qué regla de ids se trajo lo visto. Por debajo de [SincronizacionSimkl.VERSION_VISTOS] se vuelve a traer
     * entero una vez (031: antes los episodios entraban con el id de TMDB y «Seguir viendo» no los encontraba).
     */
    val versionVistos: Int = 0,
    /** La subida única de lo que la tele ya tenía está hecha: no se vuelve a hacer con esta cuenta. */
    val subidaHecha: Boolean = false,
    /** Lo ya subido (claves de [ReglaSubida]), para seguir sin repetir si la subida se cortó. Se vacía al acabar. */
    val subidos: List<String> = emptyList(),
    /** Las pausas que subió la tele: cuando vuelven de SIMKL sin cambios, manda la de la tele (su posición y su fecha). */
    val pausasSubidas: List<PausaSubida> = emptyList(),
    /** Vueltas de la subida que SIMKL rechazó (no por límite ni red); a las [SincronizacionSimkl.MAXIMO_INTENTOS] se deja. */
    val intentosSubida: Int = 0,
    /**
     * Cuándo empezó la subida (0: aún no). Una pausa de la tele más vieja que algo visto después de esta hora ya no se
     * sube: SIMKL la fecharía al recibirla y saldría en el móvil por encima de lo que se vio después.
     */
    val inicioSubida: Long = 0L,
    /**
     * Las series que en SIMKL están en pausa, abandonadas o solo pendientes, por cada id con que la tele puede
     * tenerlas (`tt…`, `tmdb:…`), con el momento en que se supo. No salen en «Seguir viendo» salvo que en la tele se
     * vea algo suyo después de ese momento ([SeriesAparcadas]).
     */
    val aparcadas: Map<String, Long> = emptyMap(),
    /**
     * Las series que en SIMKL se están viendo o están terminadas, por cada id con que la tele puede tenerlas; null si aún no se han
     * traído. Son las que se siguen ([SeguidasSimkl]).
     */
    val seguidas: Set<String>? = null,
    /** Hasta cuándo se sabe lo que dice SIMKL: la última consulta que salió entera. */
    val seguidasEn: Long = 0L,
    /** Lo visto en la tele que SIMKL no sabe: se sigue igual, hasta que él la tenga. */
    val sinContar: List<SerieSinContar> = emptyList(),
    /** Lo quitado de «Seguir viendo» cuyo punto aún puede seguir en SIMKL: se reintenta en cada sincronización y no vuelve a entrar. */
    val quitados: List<QuitadoSimkl> = emptyList(),
)

/**
 * Algo quitado de «Seguir viendo» en [cuando]; sin [temporada] ni [episodio], el título entero. [puntos]: los de SIMKL que no se han podido
 * borrar. Vacío, aún no se sabe si tiene alguno (se acaba de pausar aquí): se mira la próxima vez que se traigan.
 */
data class QuitadoSimkl(val ids: List<String>, val temporada: Int?, val episodio: Int?, val cuando: Long, val puntos: List<Long> = emptyList()) {
    /** Si [p] es de lo que se quitó. Uno pausado después es que se ha vuelto a ver, aquí o en otro aparato, y ese se queda. */
    fun tapa(p: PuntoSimkl, idSimkl: String?): Boolean =
        p.pausadoEn <= cuando + MARGEN_RELOJ && (p.ids.candidatos + listOfNotNull(idSimkl)).any(ids::contains) &&
            (temporada == null || p.temporada == temporada) && (episodio == null || p.episodio == episodio)

    fun seHaVuelto(progresos: Collection<WatchProgress>): Boolean = progresos.any { p ->
        p.lastWatched > cuando && p.contentId in ids && (temporada == null || p.season == temporada) && (episodio == null || p.episode == episodio)
    }

    private companion object {
        /** El reloj de SIMKL y el de la tele no van clavados, y el «paró» puede llegar un poco después de quitarlo. */
        const val MARGEN_RELOJ = 60_000L
    }
}

/**
 * Un punto de SIMKL recordado para poder borrarlo. [otros]: los demás ids con los que la tele puede tenerlo en
 * «Seguir viendo» (el de IMDb si entró nuevo, el `tmdb:` si venía del catálogo). Puede faltar en lo guardado antes.
 */
data class PuntoGuardado(val id: Long, val contentId: String, val temporada: Int?, val episodio: Int?, val otros: List<String>? = null) {
    fun es(id: String): Boolean = contentId == id || otros?.contains(id) == true
}

interface AlmacenSincronizacionSimkl {
    val estado: Flow<EstadoSincronizacion>
    suspend fun leer(): EstadoSincronizacion
    suspend fun guardar(estado: EstadoSincronizacion)
}

/** Lo de la tele que toca la sincronización: «Seguir viendo» y lo visto del perfil. */
interface LocalSimkl {
    fun perfil(): Int
    suspend fun progresos(perfil: Int): Collection<WatchProgress>
    suspend fun guardarProgresos(perfil: Int, lista: List<WatchProgress>)
    suspend fun anadirVistos(perfil: Int, lista: List<WatchedItem>)
    suspend fun vistos(perfil: Int): Collection<WatchedItem>
    /** Quita de la tele estas marcas (contentId, temporada, episodio); solo aquí, no se manda a ningún servicio. */
    suspend fun quitarVistos(perfil: Int, claves: List<Triple<String, Int?, Int?>>)
}

/**
 * Trae a la tele lo que cambió en SIMKL, con el ciclo que piden los docs («Sync»): primero
 * `/sync/activities` (barata), y solo si algo se movió, lo que haga falta:
 * - `playback` → `/sync/playback`, que se une con «Seguir viendo» ([UnirPuntos]);
 * - lo visto → `/sync/all-items?date_from=…` con los episodios, que se añade a las marcas de la tele (se añade,
 *   nunca se quita: desmarcar en otro aparato no se copia aquí);
 * - la lista de pendientes → `/sync/all-items/{tipo}/plantowatch`, entera, por tipo.
 *
 * Al volver a la app se pregunta como mucho cada [ESPERA_AUTOMATICA]; al pedirlo la app, cada [ESPERA_PEDIDA]. Así un
 * día normal se queda en unas decenas de peticiones (la cuota es de 500).
 */
@Singleton
class SincronizacionSimkl(
    private val cliente: () -> ClienteSimkl,
    private val vinculada: () -> Boolean,
    private val almacen: AlmacenSincronizacionSimkl,
    private val local: LocalSimkl,
    private val reloj: () -> Long = System::currentTimeMillis,
    /** La espera entre pausa y pausa de la subida; en las pruebas, un reloj de mentira. */
    private val esperar: suspend (Long) -> Unit = { delay(it) },
    /**
     * Hay un vídeo abierto en el reproductor (o se acaba de cerrar). La subida no escribe mientras tanto: SIMKL deja una
     * escritura de scrobble por usuario a la vez y la que choca puede perder el «paró» de lo que se está viendo.
     */
    private val reproduciendo: () -> Boolean = { false },
    /**
     * El id de IMDb de una serie por su id de TMDB (TMDB, sin gastar cuota de SIMKL), para las que SIMKL da sin él.
     * null si TMDB no lo tiene; lanza si no se pudo preguntar.
     */
    private val imdbDeSerie: suspend (Long) -> String? = { null },
) {
    @Inject constructor(cuenta: CuentaSimkl, almacen: AlmacenSincronizacionSimklPerfil, local: LocalSimklPerfil, tmdb: TmdbService, api: TmdbApi) :
        this({ cuenta.cliente }, { cuenta.vinculada.value }, almacen, local, reproduciendo = { ReproduccionEnCurso.app.ocupada() }, imdbDeSerie = { id ->
            val r = api.getTvExternalIds(id.toInt(), tmdb.apiKey())
            when {
                r.isSuccessful -> r.body()?.imdbId
                r.code() == 404 -> null
                else -> throw IOException("TMDB ${r.code()}")
            }
        })

    private val turno = Mutex()

    /** Alguna pregunta a TMDB falló en esta sincronización: lo visto se vuelve a traer entero la próxima vez. */
    private var faltoImdb = false

    /** La lista de pendientes de SIMKL del perfil, tal como quedó en la última sincronización. */
    val pendientes: Flow<List<PendienteSimkl>> get() = almacen.estado.map { it.pendientes }

    /** Lo que sale en Mi lista con SIMKL: los pendientes y las listas personales. */
    val biblioteca: Flow<EstadoSincronizacion> get() = almacen.estado

    suspend fun sincronizar(intent: TrackingRefreshIntent) {
        if (!vinculada()) return
        turno.withLock {
            faltoImdb = false
            val perfil = local.perfil()
            val antes = almacen.leer()
            val ahora = reloj()
            val espera = if (intent == TrackingRefreshIntent.AUTOMATIC) ESPERA_AUTOMATICA else ESPERA_PEDIDA
            if (ahora - antes.ultimaConsulta < espera) return
            var estado = antes.copy(ultimaConsulta = ahora)
            try {
                estado = reintentarQuitados(estado)
                val actividades = ClienteSimkl.objeto(cliente().get("/sync/activities").cuerpo) ?: return
                val vieja = antes.instantanea?.let(ClienteSimkl::objeto)
                val cambios = CambiosSimkl.entre(vieja, actividades)
                // Lo visto traído con la regla de ids vieja se vuelve a traer entero una vez, aunque nada haya cambiado.
                val rehacer = antes.versionVistos < VERSION_VISTOS
                Log.i(TAG, "Sincronizar ($intent): ${if (cambios.nada) "sin cambios" else "puntos=${cambios.puntos} vistos=${cambios.vistos} pendientes=${cambios.pendientes.size}"}${if (rehacer) ", lo visto entero otra vez" else ""}")
                if (!cambios.nada || rehacer) {
                    if (cambios.puntos || rehacer) estado = traerPuntos(perfil, estado)
                    // Lo que se saca de la biblioteca no viene en lo cambiado desde una fecha: solo se nota trayéndolo entero.
                    val entero = rehacer || cambios.seriesQuitadas
                    if (cambios.vistos || entero) estado = traerVistos(perfil, estado, vieja?.texto("all")?.takeUnless { entero }, ahora)
                    for (tipo in cambios.pendientes) estado = traerPendientes(tipo, estado)
                    if (cambios.listas) estado = traerListas(estado)
                    // Solo con todo bien se guarda la instantánea: si algo falla, la próxima vez se repite.
                    // Si TMDB no contestó, algún episodio entró con el id de TMDB: la próxima vez, lo visto entero otra vez.
                    estado = estado.copy(instantanea = actividades.toString(), versionVistos = if (faltoImdb) 0 else VERSION_VISTOS)
                }
                estado = estado.copy(seguidasEn = ahora, sinContar = SerieSinContar.pendientes(estado.sinContar, estado.seguidas.orEmpty(), estado.aparcadas))
            } catch (e: ErrorSimkl.Cuota) {
                Log.i(TAG, "Sin sincronizar: cuota del día gastada")
            } finally {
                if (local.perfil() == perfil) almacen.guardar(estado)
            }
        }
    }

    /** SIMKL no se ha enterado de que se han visto [medios], o no los conoce: sus series se siguen igual ([SeguidasSimkl]). */
    suspend fun faltaContar(medios: Collection<TrackingMediaReference>) {
        if (!vinculada()) return
        val perfil = local.perfil()
        turno.withLock {
            if (local.perfil() != perfil) return
            val e = almacen.leer()
            val nuevas = SerieSinContar.anadir(e.sinContar, medios, reloj())
            if (nuevas != e.sinContar) almacen.guardar(e.copy(sinContar = nuevas))
        }
    }

    /** Olvida lo recordado de la cuenta anterior (al vincular una). Lo guardado en la tele no se toca. */
    suspend fun olvidar() = turno.withLock { almacen.guardar(EstadoSincronizacion()) }

    /** Borra en SIMKL el punto guardado de [contentId] (sin temporada ni episodio: todos los suyos). */
    suspend fun quitarPunto(contentId: String, season: Int?, episode: Int?) {
        if (!vinculada()) return
        turno.withLock {
            val estado = almacen.leer()
            val quitar = estado.puntos.filter { p ->
                p.es(contentId) && (season == null || p.temporada == season) && (episode == null || p.episodio == episode)
            }
            // Apuntado antes de pedirlo: si la app se cierra a mitad, se borra la próxima vez.
            val ids = (listOf(contentId) + quitar.flatMap { listOf(it.contentId) + it.otros.orEmpty() }).distinct()
            val quitado = QuitadoSimkl(ids, season, episode, reloj(), quitar.map { it.id })
            val otros = estado.quitados.filterNot { it.ids.any(ids::contains) && it.temporada == season && it.episodio == episode }
            val apuntado = estado.copy(quitados = (otros + quitado).takeLast(MAXIMO_QUITADOS))
            almacen.guardar(apuntado)
            if (quitar.isEmpty()) return
            val borrados = borrarPuntos(quitado.puntos)
            almacen.guardar(
                apuntado.copy(
                    puntos = estado.puntos.filterNot { it.id in borrados },
                    quitados = apuntado.quitados.map { if (it == quitado) it.copy(puntos = it.puntos - borrados) else it },
                )
            )
        }
    }

    /** Borra estos puntos en SIMKL; devuelve los que ya no están allí. Con un error o un límite, los demás se dejan para otra vez. */
    private suspend fun borrarPuntos(ids: Collection<Long>): Set<Long> = buildSet {
        for (id in ids) {
            try {
                cliente().delete("/sync/playback/$id")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if ((e as? ErrorSimkl.Http)?.codigo != 404) {
                    Log.i(TAG, "Punto sin borrar (${e.message}); se reintenta en la próxima sincronización")
                    return@buildSet
                }
            }
            add(id)
        }
    }

    /** Lo quitado que SIMKL no dejó borrar. Si se ha vuelto a ver aquí, ya no está quitado. */
    private suspend fun reintentarQuitados(estado: EstadoSincronizacion): EstadoSincronizacion {
        if (estado.quitados.isEmpty()) return estado
        val progresos = local.progresos(local.perfil())
        val siguen = estado.quitados.filterNot { it.seHaVuelto(progresos) }
        val borrados = borrarPuntos(siguen.flatMap { it.puntos }.distinct())
        return estado.copy(
            puntos = estado.puntos.filterNot { it.id in borrados },
            quitados = siguen.map { it.copy(puntos = it.puntos - borrados) },
        )
    }

    /**
     * La subida única a SIMKL de lo que la tele ya tenía guardado: lo que está a medias, como pausas, y lo visto,
     * al historial con su fecha. Se hace una vez por cuenta y perfil (al vincular, o en el primer arranque tras
     * actualizar si ya estaba vinculada), después de que el Inicio esté pintado (lo lanza la aplicación).
     *
     * - Primero se lee lo que SIMKL ya tiene (`/sync/playback` y la biblioteca por tipo, [bibliotecaParaSubir]) y solo se
     *   sube lo que falta ([ReglaSubida]): gana SIMKL y nada se borra, ni allí ni aquí.
     * - Lo visto va en lotes de [LOTE_VISTOS] a `/sync/history` («Every write endpoint accepts arrays. Send 50 items in
     *   one call rather than 50 calls», api.simkl.org/guides/sync), como mucho [MAXIMO_LOTES] por arranque.
     * - Cada pausa es un `POST /scrobble/pause` con su porcentaje: SIMKL no tiene otra forma de escribir un punto, y
     *   «pause is forgiving — the server treats it as a fresh session» y lo guarda como punto (api.simkl.org/guides/scrobble).
     *   Van de una en una, de la más antigua a la más reciente y con [ENTRE_PAUSAS] entre ellas, todas en la misma
     *   pasada mientras a la cuota del día le queden más de [RESERVA_CUOTA] peticiones (lo demás, para el reproductor).
     * - Mientras haya un vídeo abierto ([reproduciendo]) no se escribe nada: se para y el resumen lo dice
     *   ([ResumenSubida.porReproduccion]) para que quien llama espere a que acabe y vuelva a empezar.
     * - Lo hecho se apunta en el estado a cada paso: si se corta (sin red, límite de ritmo, cuota, la app se cierra), el
     *   arranque siguiente vuelve a leer SIMKL y sigue sin repetir. Un límite de ritmo (429 o `400 rate_limit`) no es
     *   un rechazo.
     *
     * [pareja]: el otro id (IMDb ⇄ TMDB) que la tele ya sabe de un título. Devuelve null si no toca.
     */
    suspend fun subirLoDeLaTele(pareja: (pelicula: Boolean, id: String) -> String? = { _, _ -> null }): ResumenSubida? {
        if (!vinculada()) return null
        val perfil = local.perfil()
        val inicio = almacen.leer()
        if (inicio.subidaHecha) return null
        if (reproduciendo()) return ResumenSubida(0, 0, 0, 0, 0, terminada = false, porReproduccion = true)
        val empezada = inicio.inicioSubida.takeIf { it > 0L } ?: reloj().also { ahora ->
            turno.withLock { if (local.perfil() == perfil) almacen.guardar(almacen.leer().copy(inicioSubida = ahora)) }
        }
        var vistos = 0
        var pausas = 0
        var noEncontrados = 0
        var plan: PlanSubida? = null
        var terminada = false
        var rechazada = false
        var porReproduccion = false
        fun sigue(): Boolean {
            if (reproduciendo()) porReproduccion = true
            return !porReproduccion && vinculada() && local.perfil() == perfil
        }
        try {
            val puntos = LecturaSimkl.puntos(cliente().get("/sync/playback").cuerpo)
            val titulos = bibliotecaParaSubir()
            plan = ReglaSubida.plan(local.progresos(perfil), local.vistos(perfil), titulos, puntos, inicio.subidos.toSet(), reloj(), pareja, empezada)
            Log.i(TAG, "Subida: ${plan.vistos.size} vistos y ${plan.pausas.size} pausas por subir; ${plan.yaEnSimkl} ya en SIMKL, ${plan.sinId} sin id, ${plan.sinEquivalente} anime sin equivalente seguro, ${plan.atrasadas} pausas atrasadas")
            val lotes = plan.vistos.chunked(LOTE_VISTOS)
            var lotesHechos = 0
            for (lote in lotes.take(MAXIMO_LOTES)) {
                if (!sigue()) break
                MediosSimkl.historial(lote.map { it.medio to it.cuando }, conFecha = true)?.let { cuerpo ->
                    val sinEncontrar = MediosSimkl.noEncontrados(cliente().post("/sync/history", cuerpo).cuerpo)
                    noEncontrados += sinEncontrar
                    // No se sabe cuáles; las que sí ha guardado se quitan en la siguiente sincronización.
                    if (sinEncontrar > 0) faltaContar(lote.map { it.medio })
                    vistos += lote.size
                }
                apuntar(perfil, lote.map { it.clave }, emptyList())
                lotesHechos++
            }
            var pausasHechas = 0
            for ((i, p) in plan.pausas.withIndex()) {
                if (i > 0) esperar(ENTRE_PAUSAS)
                if (!sigue()) break
                if ((cliente().restantes ?: Int.MAX_VALUE) <= RESERVA_CUOTA) {
                    Log.i(TAG, "Subida parada: queda poca cuota hoy; sigue en otro arranque")
                    break
                }
                val cuerpo = MediosSimkl.scrobble(p.medio, p.porcentaje)
                if (cuerpo == null) {
                    apuntar(perfil, listOf(p.clave), emptyList())
                    pausasHechas++
                    continue
                }
                try {
                    cliente().post("/scrobble/pause", cuerpo)
                    pausas++
                    apuntar(perfil, listOf(p.clave), listOf(PausaSubida(p.ids, p.temporada, p.episodio, p.porcentaje.toFloat())))
                } catch (e: ErrorSimkl.Http) {
                    // 404: SIMKL no conoce el título. Se cuenta y no se vuelve a intentar.
                    if (e.codigo != 404) throw e
                    noEncontrados++
                    apuntar(perfil, listOf(p.clave), emptyList())
                }
                pausasHechas++
            }
            terminada = lotesHechos == lotes.size && pausasHechas == plan.pausas.size
        } catch (e: CancellationException) {
            throw e
        } catch (e: ErrorSimkl.Cuota) {
            Log.i(TAG, "Subida parada: cuota del día gastada; sigue en otro arranque")
        } catch (e: ErrorSimkl.Http) {
            // Un límite de ritmo (429, o el 400 `rate_limit` que SIMKL da mientras otra escritura de scrobble sigue en
            // curso) no es un fallo: se reintenta otro día. Otro 4xx: SIMKL rechaza algo; tras unas vueltas se deja.
            rechazada = e.codigo in 400..499 && !ClienteSimkl.esLimiteDeRitmo(e)
            Log.i(TAG, "Subida parada: ${e.message}; sigue en otro arranque")
        } catch (e: Exception) {
            Log.i(TAG, "Subida parada (${e.javaClass.simpleName}); sigue en otro arranque")
        }
        // Se deja sin acabar: lo que quedaba no se le va a decir.
        if (rechazada && !terminada && inicio.intentosSubida + 1 >= MAXIMO_INTENTOS && local.perfil() == perfil) {
            faltaContar(plan?.vistos.orEmpty().map { it.medio })
        }
        turno.withLock {
            if (local.perfil() == perfil) {
                val e = almacen.leer()
                val intentos = if (rechazada) e.intentosSubida + 1 else e.intentosSubida
                val hecha = terminada || intentos >= MAXIMO_INTENTOS
                val conIntentos = e.copy(intentosSubida = intentos)
                almacen.guardar(if (hecha) conIntentos.copy(subidaHecha = true, subidos = emptyList()) else conIntentos)
            }
        }
        val resumen = ResumenSubida(
            vistos, pausas, plan?.yaEnSimkl ?: 0, plan?.sinId ?: 0, noEncontrados, terminada, plan?.sinEquivalente ?: 0,
            atrasadas = plan?.atrasadas ?: 0, porReproduccion = porReproduccion && !terminada,
        )
        Log.i(TAG, "Subida: $resumen")
        return resumen
    }

    /** Lo hecho en la subida, en el estado del perfil, en cuanto se hace. */
    private suspend fun apuntar(perfil: Int, claves: List<String>, pausas: List<PausaSubida>) = turno.withLock {
        if (local.perfil() != perfil) return@withLock
        val e = almacen.leer()
        almacen.guardar(e.copy(subidos = e.subidos + claves, pausasSubidas = e.pausasSubidas + pausas))
    }

    /**
     * Lo que la subida necesita de la biblioteca de SIMKL, pidiendo solo eso y leyendo cada respuesta antes de pedir la
     * siguiente (la tele va justa de memoria): de películas y anime, sus ids y su lista, sin episodios (el anime no se
     * sube por episodios, ver [ReglaSubida.plan]); de las series, además los episodios vistos, sin fechas. Si las series no
     * caben en una respuesta (`400 max_items`), por lista.
     */
    private suspend fun bibliotecaParaSubir(): List<TituloSimkl> = buildList {
        for (tipo in TipoSimkl.entries) {
            val parametros = if (tipo == TipoSimkl.SERIE) mapOf("extended" to "full", "include_all_episodes" to "original") else emptyMap()
            val ruta = "/sync/all-items/${tipo.rutaLista}"
            try {
                addAll(LecturaSimkl.titulos(cliente().get(ruta, parametros).cuerpo))
            } catch (e: ErrorSimkl.Http) {
                if (tipo != TipoSimkl.SERIE || e.codigo != 400 || e.error != "max_items") throw e
                for (lista in LISTAS_SIMKL) addAll(LecturaSimkl.titulos(cliente().get("$ruta/$lista", parametros).cuerpo))
            }
        }
    }

    private suspend fun traerPuntos(perfil: Int, estado: EstadoSincronizacion): EstadoSincronizacion {
        val leidos = LecturaSimkl.puntos(cliente().get("/sync/playback").cuerpo)
        val imdb = imdbDeSeries(leidos.filterNot { it.tipo.esPelicula }.map { it.ids })
        val todos = leidos.map { p -> if (p.tipo.esPelicula) p else p.copy(ids = p.ids.conImdb(imdb)) }
        val ids = resolver(estado.idsSimkl, todos.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl })
        // Lo que se quitó de «Seguir viendo» no vuelve a entrar aunque siga en SIMKL: se borra ahora o, si no deja (o
        // no ha dejado hace un momento, en [reintentarQuitados]), la próxima vez.
        val deQuitado = todos.mapNotNull { p -> estado.quitados.firstOrNull { it.tapa(p, ids[p.ids.simkl]) }?.let { p to it } }
        val borrados = borrarPuntos(deQuitado.filterNot { (p, q) -> p.id in q.puntos }.map { it.first.id })
        val puntos = todos - deQuitado.map { it.first }.toSet()
        val quitados = deQuitado.filterNot { it.first.id in borrados }.groupBy({ it.second }, { it.first.id }).map { (q, suyos) -> q.copy(puntos = suyos) }
        // Las pausas que subió la propia tele vuelven con la fecha de la subida: sin esto, pisarían la de la tele
        // (su posición exacta y su fecha) y todo «Seguir viendo» saltaría arriba de golpe.
        val propias = puntos.filter { p -> estado.pausasSubidas.any { it.es(p) } }
        val escribir = UnirPuntos.unir(local.progresos(perfil), puntos - propias.toSet()) { ids[it.ids.simkl] }
        if (local.perfil() == perfil) local.guardarProgresos(perfil, escribir)
        Log.i(TAG, "Puntos: ${puntos.size} en SIMKL, ${escribir.size} a este dispositivo, ${puntos.count { it.ids.candidatos.isEmpty() && ids[it.ids.simkl] == null }} sin id")
        val guardados = puntos.mapNotNull { p ->
            val contentId = p.ids.contentId ?: ids[p.ids.simkl] ?: return@mapNotNull null
            val otros = (p.ids.candidatos + listOfNotNull(ids[p.ids.simkl])).distinct() - contentId
            PuntoGuardado(p.id, contentId, p.temporada.takeUnless { p.tipo.esPelicula }, p.episodio.takeUnless { p.tipo.esPelicula }, otros)
        }
        return estado.copy(puntos = guardados, idsSimkl = ids, quitados = quitados)
    }

    private suspend fun traerVistos(perfil: Int, estado: EstadoSincronizacion, desde: String?, ahora: Long): EstadoSincronizacion {
        val parametros = buildMap {
            put("extended", "full_anime_seasons")
            put("episode_watched_at", "yes")
            put("include_all_episodes", "original")
            desde?.let { put("date_from", it) }
        }
        val cuerpos = try {
            listOf(cliente().get("/sync/all-items", parametros).cuerpo)
        } catch (e: ErrorSimkl.Http) {
            // Una biblioteca muy grande no cabe en una respuesta (`400 max_items`): se pide por tipo.
            if (e.codigo != 400 || e.error != "max_items") throw e
            TipoSimkl.entries.map { cliente().get("/sync/all-items/${it.rutaLista}", parametros).cuerpo }
        }
        val leidos = cuerpos.flatMap(LecturaSimkl::vistos)
        val enLista = cuerpos.flatMap(LecturaSimkl::seriesEnLista)
        val imdb = imdbDeSeries(leidos.filterNot { it.tipo.esPelicula }.map { it.ids } + enLista.map { it.ids })
        val vistos = leidos.map { v -> if (v.tipo.esPelicula) v else v.copy(ids = v.ids.conImdb(imdb)) }
        val ids = resolver(estado.idsSimkl, vistos.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl })
        val marcas = UnirPuntos.vistos(vistos) { ids[it.ids.simkl] }
        // Traído entero: las marcas de episodios que entraron antes con el id de TMDB se cambian por las nuevas.
        val viejas = if (desde == null) UnirPuntos.marcasViejas(local.vistos(perfil), vistos) else emptyList()
        if (local.perfil() == perfil) {
            if (viejas.isNotEmpty()) local.quitarVistos(perfil, viejas)
            if (marcas.isNotEmpty()) local.anadirVistos(perfil, marcas)
        }
        // Traído entero, las que ya no vienen se olvidan; a trozos, solo cambian las series que vienen.
        val series = enLista.map { s -> (s.ids.conImdb(imdb).candidatos + listOfNotNull(ids[s.ids.simkl])).distinct() to s.estado }
        val vienen = series.flatMapTo(HashSet()) { it.first }
        val aparcadas = SeriesAparcadas.actualizar(
            antes = if (desde == null) estado.aparcadas.filterKeys(vienen::contains) else estado.aparcadas, series = series, ahora = ahora,
        )
        val seguidas = SeguidasSimkl.actualizar(antes = if (desde == null) emptySet() else estado.seguidas.orEmpty(), series = series)
        Log.i(TAG, "Vistos: ${vistos.size} en SIMKL, ${marcas.size} a este dispositivo, ${viejas.size} con el id viejo cambiadas, ${enLista.count { it.estado in SeriesAparcadas.ESTADOS }} series aparcadas")
        return estado.copy(idsSimkl = ids, aparcadas = aparcadas, seguidas = seguidas)
    }

    /** Las series que SIMKL da con el id de TMDB y sin el de IMDb, con el de IMDb que da TMDB. */
    private suspend fun imdbDeSeries(lista: List<IdsSimkl>): Map<Long, String> = buildMap {
        for (tmdb in lista.filter { it.imdb == null }.mapNotNull { it.tmdb }.distinct()) {
            val imdb = try {
                imdbDeSerie(tmdb)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                faltoImdb = true
                null
            }
            imdb?.takeIf { it.startsWith("tt") }?.let { put(tmdb, it) }
        }
    }

    private fun IdsSimkl.conImdb(imdbDe: Map<Long, String>): IdsSimkl =
        if (imdb != null || tmdb == null) this else imdbDe[tmdb]?.let { copy(imdb = it) } ?: this

    private suspend fun traerPendientes(tipo: TipoSimkl, estado: EstadoSincronizacion): EstadoSincronizacion {
        val nuevos = LecturaSimkl.pendientes(cliente().get("/sync/all-items/${tipo.rutaLista}/plantowatch").cuerpo)
        val ids = resolver(estado.idsSimkl, nuevos.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl })
        val conId = nuevos.map { p -> if (p.ids.contentId != null) p else p.copy(ids = conCatalogo(p.ids, ids[p.ids.simkl])) }
        return estado.copy(pendientes = estado.pendientes.filterNot { it.tipo == tipo } + conId, idsSimkl = ids)
    }

    /**
     * Las listas personales. Son de pago: con una cuenta gratis no se piden (y si SIMKL contesta `premium_only`, como
     * si no hubiera). Con muchas, solo las [MAXIMO_LISTAS] primeras.
     */
    private suspend fun traerListas(estado: EstadoSincronizacion): EstadoSincronizacion {
        var e = estado
        if (e.cuentaId == null || e.cuentaTipo == null) {
            val cuenta = ClienteSimkl.objeto(cliente().get("/users/settings").cuerpo)?.get("account")
                ?.takeIf { it.isJsonObject }?.asJsonObject
            e = e.copy(cuentaId = cuenta?.get("id")?.takeIf { it.isJsonPrimitive }?.asLong, cuentaTipo = cuenta?.texto("type") ?: "free")
        }
        val id = e.cuentaId
        if (id == null || e.cuentaTipo == "free") return e.copy(listas = emptyList())
        val listas = LecturaSimkl.listas(cliente().get("/lists/user/$id").cuerpo).take(MAXIMO_LISTAS).map { (lista, nombre) ->
            val titulos = LecturaSimkl.elementosLista(cliente().get("/lists/$lista", mapOf("limit" to "100")).cuerpo)
            ListaSimkl(lista, nombre, titulos)
        }
        val faltan = listas.flatMap { it.titulos }.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl }
        val ids = resolver(e.idsSimkl, faltan)
        return e.copy(
            listas = listas.map { l -> l.copy(titulos = l.titulos.map { p -> if (p.ids.contentId != null) p else p.copy(ids = conCatalogo(p.ids, ids[p.ids.simkl])) }) },
            idsSimkl = ids,
        )
    }

    /**
     * Apunta o quita [titulo] de los pendientes de SIMKL y lo refleja ya en la tele (sin esperar a la próxima
     * sincronización). Quitar usa `/sync/history/remove`, que con una película o una serie sin episodios la saca de
     * todas las listas de SIMKL (docs «Remove from History»): solo se hace con lo que está en pendientes.
     *
     * SIMKL guarda un solo estado por título (como en el móvil):
     * - apuntar pregunta antes (`/sync/watched`, una petición) y, si ya está visto, a medias o en pausa, o tiene fecha
     *   de visto, no lo mueve ni lo apunta en la tele: lanza [ErrorSimkl.YaVisto], que es el aviso;
     * - quitar mira antes si sigue en pendientes (una petición; dos si una serie no está en su lista y se busca en la
     *   del anime, o al revés) y, si allí tiene algo visto, lo pasa a «vista» (película) o «viendo» (serie) en vez de
     *   sacarlo de la biblioteca. Solo se saca entero lo que SIMKL tiene en pendientes sin nada visto.
     *
     * Una serie apuntada desde la tele se guarda aquí como anime si SIMKL contesta que la guardó como anime: así sale
     * ya en el filtro Anime de Mi lista, sin esperar a la siguiente sincronización.
     */
    suspend fun apuntarPendiente(titulo: PendienteSimkl, apuntar: Boolean) {
        val mismo = { p: PendienteSimkl -> p.esPelicula == titulo.esPelicula && p.ids.candidatos.any(titulo.ids.candidatos::contains) }
        MediosSimkl.pendiente(titulo, apuntar) ?: error(Frases.cuentas.simklSinIds)
        val guardado = almacen.leer().pendientes.firstOrNull(mismo)
        var queda = titulo
        if (apuntar) {
            val consulta = MediosSimkl.consultaVisto(titulo) ?: error(Frases.cuentas.simklSinIds)
            if (LecturaSimkl.yaVisto(cliente().post("/sync/watched", consulta).cuerpo)) throw ErrorSimkl.YaVisto()
            val cuerpo = MediosSimkl.pendiente(titulo, apuntar = true) ?: error(Frases.cuentas.simklSinIds)
            val respuesta = cliente().post("/sync/add-to-list", cuerpo).cuerpo
            if (titulo.tipo == TipoSimkl.SERIE && LecturaSimkl.anadidoComoAnime(respuesta)) {
                Log.i(TAG, "Apuntado en pendientes como anime: ${titulo.titulo}")
                queda = titulo.copy(tipo = TipoSimkl.ANIME)
            }
        } else {
            // Lo guardado en la tele puede ir atrasado (se vio después y SIMKL lo pasó a «viendo» o «visto»): se
            // pregunta antes, porque quitarlo borraría también lo visto. Si ya no está en pendientes, solo se quita aquí.
            val tipo = guardado?.tipo ?: titulo.tipo
            val alli = enPendientes(tipo, titulo.ids)
                // Una película apuntada desde la tele puede estar allí en la lista de anime.
                ?: if (titulo.esPelicula) enPendientes(TipoSimkl.ANIME, titulo.ids)?.takeIf { it.esPelicula }
                else enPendientes(if (tipo == TipoSimkl.ANIME) TipoSimkl.SERIE else TipoSimkl.ANIME, titulo.ids)
            // Con el tipo y el id de SIMKL de lo encontrado, para tocar justo ese título.
            val objetivo = alli?.let { titulo.copy(tipo = it.tipo, ids = titulo.ids.copy(simkl = it.ids.simkl ?: titulo.ids.simkl)) }
            when {
                alli == null || objetivo == null -> Log.i(TAG, "Quitar: no está en pendientes de SIMKL, solo se quita de este dispositivo")
                alli.visto -> {
                    Log.i(TAG, "Quitar: tiene algo visto en SIMKL, se mueve en vez de borrarlo")
                    cliente().post(
                        "/sync/add-to-list",
                        MediosSimkl.pendiente(objetivo, apuntar = true, a = if (alli.esPelicula) "completed" else "watching")!!,
                    )
                }
                else -> {
                    Log.i(TAG, "Quitar: en pendientes de SIMKL sin nada visto, se saca de su biblioteca")
                    cliente().post("/sync/history/remove", MediosSimkl.pendiente(objetivo, apuntar = false)!!)
                }
            }
        }
        turno.withLock {
            val e = almacen.leer()
            val sin = e.pendientes.filterNot(mismo)
            almacen.guardar(e.copy(pendientes = if (apuntar) sin + queda.copy(anadido = reloj()) else sin))
        }
    }

    /** [ids] tal como está ahora mismo en los pendientes de SIMKL de [tipo], o null si no está (una petición). */
    suspend fun enPendientes(tipo: TipoSimkl, ids: IdsSimkl): PendienteSimkl? =
        LecturaSimkl.pendientes(cliente().get("/sync/all-items/${tipo.rutaLista}/plantowatch").cuerpo).firstOrNull { p ->
            p.ids.candidatos.any(ids.candidatos::contains) || (ids.simkl != null && p.ids.simkl == ids.simkl)
        }

    /**
     * Busca el id del catálogo (tmdb o imdb) de los títulos que SIMKL da solo con el suyo, en su ficha pública: no
     * lleva cuenta ni gasta cuota (docs «Rate limits»). Lo encontrado se recuerda; como mucho [MAXIMO_FICHAS] cada vez.
     */
    private suspend fun resolver(conocidos: Map<Long, String>, faltan: List<Pair<TipoSimkl, Long?>>): Map<Long, String> {
        val ids = conocidos.toMutableMap()
        faltan.mapNotNull { (tipo, simkl) -> simkl?.takeIf { it !in ids }?.let { tipo to it } }
            .distinctBy { it.second }
            .take(MAXIMO_FICHAS)
            .forEach { (tipo, simkl) ->
                runCatching { cliente().publico("/${tipo.rutaFicha}/$simkl", mapOf("extended" to "full")) }.getOrNull()?.let { r ->
                    LecturaSimkl.ids(ClienteSimkl.objeto(r.cuerpo)).contentId?.let { ids[simkl] = it }
                }
            }
        return ids
    }

    private fun conCatalogo(ids: IdsSimkl, contentId: String?): IdsSimkl = when {
        contentId == null -> ids
        contentId.startsWith("tmdb:") -> ids.copy(tmdb = contentId.removePrefix("tmdb:").toLongOrNull())
        else -> ids.copy(imdb = contentId)
    }

    companion object {
        private const val TAG = "SIMKL"
        const val ESPERA_AUTOMATICA = 5 * 60_000L
        const val ESPERA_PEDIDA = 30_000L
        const val MAXIMO_FICHAS = 20
        const val MAXIMO_LISTAS = 10
        /** Lo quitado de «Seguir viendo» que se recuerda como mucho hasta confirmarlo con SIMKL. */
        const val MAXIMO_QUITADOS = 50
        /**
         * 1: los episodios vistos entran con el id de IMDb, el de la ficha y «Seguir viendo».
         * 2: se guarda además en qué lista de SIMKL está cada serie, para no sacar las aparcadas.
         * 3: y cuáles se siguen, para «Temporada nueva disponible» y «Episodios de esta semana».
         */
        const val VERSION_VISTOS = 3
        /** Subida: episodios y películas por `POST /sync/history`, y cuántos lotes por arranque. */
        const val LOTE_VISTOS = 100
        const val MAXIMO_LOTES = 5
        /** Subida: espera entre pausa y pausa (SIMKL deja una escritura de scrobble por usuario a la vez). */
        const val ENTRE_PAUSAS = 3_000L
        /** Peticiones de la cuota del día que la subida deja siempre para el reproductor y la sincronización. */
        const val RESERVA_CUOTA = 100
        /** Las listas de SIMKL, para pedir la biblioteca por partes cuando no cabe entera. */
        val LISTAS_SIMKL = listOf("watching", "plantowatch", "hold", "completed", "dropped")
        /** Vueltas rechazadas por SIMKL (un 4xx que no es límite) tras las que la subida se deja. */
        const val MAXIMO_INTENTOS = 3
    }
}

@Singleton
class AlmacenSincronizacionSimklPerfil @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val perfiles: ProfileManager,
) : AlmacenSincronizacionSimkl {
    private val gson = Gson()
    private val clave = stringPreferencesKey("estado")

    private fun store() = factory.get(perfiles.activeProfileId.value, "balootv_simkl_sincronizacion")

    @OptIn(ExperimentalCoroutinesApi::class)
    override val estado: Flow<EstadoSincronizacion> = perfiles.activeProfileId.flatMapLatest { p ->
        factory.get(p, "balootv_simkl_sincronizacion").data.map { decodificar(it[clave]) }
    }

    override suspend fun leer(): EstadoSincronizacion = decodificar(store().data.first()[clave])

    override suspend fun guardar(estado: EstadoSincronizacion) {
        store().edit { it[clave] = gson.toJson(estado) }
    }

    private fun decodificar(json: String?): EstadoSincronizacion =
        json?.let { runCatching { gson.fromJson(it, EstadoSincronizacion::class.java) }.getOrNull() }?.sano() ?: EstadoSincronizacion()

    /** Gson deja a null las listas que faltan en un JSON viejo; aquí vuelven a estar vacías. */
    @Suppress("SENSELESS_COMPARISON")
    private fun EstadoSincronizacion.sano() = copy(
        puntos = if (puntos == null) emptyList() else puntos,
        idsSimkl = if (idsSimkl == null) emptyMap() else idsSimkl,
        pendientes = if (pendientes == null) emptyList() else pendientes,
        listas = if (listas == null) emptyList() else listas,
        subidos = if (subidos == null) emptyList() else subidos,
        pausasSubidas = if (pausasSubidas == null) emptyList() else pausasSubidas,
        aparcadas = if (aparcadas == null) emptyMap() else aparcadas,
        sinContar = if (sinContar == null) emptyList() else sinContar,
        quitados = if (quitados == null) emptyList() else quitados,
    )
}

@Singleton
class LocalSimklPerfil @Inject constructor(
    private val perfiles: ProfileManager,
    private val progreso: WatchProgressPreferences,
    private val vistos: WatchedItemsPreferences,
) : LocalSimkl {
    override fun perfil(): Int = perfiles.activeProfileId.value
    override suspend fun progresos(perfil: Int): Collection<WatchProgress> = progreso.getAllRawEntries(perfil).values
    override suspend fun guardarProgresos(perfil: Int, lista: List<WatchProgress>) = progreso.saveProgressBatch(lista, profileId = perfil)
    override suspend fun anadirVistos(perfil: Int, lista: List<WatchedItem>) = vistos.mergeRemoteItems(lista, profileId = perfil)
    override suspend fun vistos(perfil: Int): Collection<WatchedItem> = vistos.getAllItems(perfil)
    override suspend fun quitarVistos(perfil: Int, claves: List<Triple<String, Int?, Int?>>) =
        vistos.applyRemoteChanges(upserts = emptyList(), deletes = claves, profileId = perfil)
}
