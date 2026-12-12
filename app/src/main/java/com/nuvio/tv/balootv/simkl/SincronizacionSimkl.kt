package com.nuvio.tv.balootv.simkl

import android.util.Log
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.data.local.WatchProgressPreferences
import com.nuvio.tv.data.local.WatchedItemsPreferences
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
)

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
}

/**
 * Trae a la tele lo que cambió en SIMKL (022, bloque 3), con el ciclo que piden los docs («Sync»): primero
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
) {
    @Inject constructor(cuenta: CuentaSimkl, almacen: AlmacenSincronizacionSimklPerfil, local: LocalSimklPerfil) :
        this({ cuenta.cliente }, { cuenta.vinculada.value }, almacen, local)

    private val turno = Mutex()

    /** La lista de pendientes de SIMKL del perfil, tal como quedó en la última sincronización. */
    val pendientes: Flow<List<PendienteSimkl>> get() = almacen.estado.map { it.pendientes }

    /** Lo que sale en Mi lista con SIMKL: los pendientes y las listas personales. */
    val biblioteca: Flow<EstadoSincronizacion> get() = almacen.estado

    suspend fun sincronizar(intent: TrackingRefreshIntent) {
        if (!vinculada()) return
        turno.withLock {
            val perfil = local.perfil()
            val antes = almacen.leer()
            val ahora = reloj()
            val espera = if (intent == TrackingRefreshIntent.AUTOMATIC) ESPERA_AUTOMATICA else ESPERA_PEDIDA
            if (ahora - antes.ultimaConsulta < espera) return
            var estado = antes.copy(ultimaConsulta = ahora)
            try {
                val actividades = ClienteSimkl.objeto(cliente().get("/sync/activities").cuerpo) ?: return
                val vieja = antes.instantanea?.let(ClienteSimkl::objeto)
                val cambios = CambiosSimkl.entre(vieja, actividades)
                if (!cambios.nada) {
                    if (cambios.puntos) estado = traerPuntos(perfil, estado)
                    if (cambios.vistos) estado = traerVistos(perfil, estado, vieja?.texto("all"))
                    for (tipo in cambios.pendientes) estado = traerPendientes(tipo, estado)
                    if (cambios.listas) estado = traerListas(estado)
                    // Solo con todo bien se guarda la instantánea: si algo falla, la próxima vez se repite.
                    estado = estado.copy(instantanea = actividades.toString())
                }
            } catch (e: ErrorSimkl.Cuota) {
                Log.i(TAG, "Sin sincronizar: cuota del día gastada")
            } finally {
                if (local.perfil() == perfil) almacen.guardar(estado)
            }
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
            if (quitar.isEmpty()) return
            val borrados = quitar.filter { p ->
                runCatching { cliente().delete("/sync/playback/${p.id}") }
                    .fold({ true }, { e -> (e as? ErrorSimkl.Http)?.codigo == 404 })
            }.toSet()
            almacen.guardar(estado.copy(puntos = estado.puntos - borrados))
        }
    }

    private suspend fun traerPuntos(perfil: Int, estado: EstadoSincronizacion): EstadoSincronizacion {
        val puntos = LecturaSimkl.puntos(cliente().get("/sync/playback").cuerpo)
        var ids = resolver(estado.idsSimkl, puntos.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl })
        val escribir = UnirPuntos.unir(local.progresos(perfil), puntos) { ids[it.ids.simkl] }
        if (local.perfil() == perfil) local.guardarProgresos(perfil, escribir)
        val guardados = puntos.mapNotNull { p ->
            val contentId = p.ids.contentId ?: ids[p.ids.simkl] ?: return@mapNotNull null
            val otros = (p.ids.candidatos + listOfNotNull(ids[p.ids.simkl])).distinct() - contentId
            PuntoGuardado(p.id, contentId, p.temporada.takeUnless { p.tipo.esPelicula }, p.episodio.takeUnless { p.tipo.esPelicula }, otros)
        }
        return estado.copy(puntos = guardados, idsSimkl = ids)
    }

    private suspend fun traerVistos(perfil: Int, estado: EstadoSincronizacion, desde: String?): EstadoSincronizacion {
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
        val vistos = cuerpos.flatMap(LecturaSimkl::vistos)
        val ids = resolver(estado.idsSimkl, vistos.filter { it.ids.contentId == null }.map { it.tipo to it.ids.simkl })
        val marcas = UnirPuntos.vistos(vistos) { ids[it.ids.simkl] }
        if (marcas.isNotEmpty() && local.perfil() == perfil) local.anadirVistos(perfil, marcas)
        return estado.copy(idsSimkl = ids)
    }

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
     * - quitar mira antes si sigue en pendientes (una petición) y, si allí tiene algo visto, lo pasa a «vista»
     *   (película) o «viendo» (serie) en vez de sacarlo de la biblioteca.
     */
    suspend fun apuntarPendiente(titulo: PendienteSimkl, apuntar: Boolean) {
        val mismo = { p: PendienteSimkl -> p.tipo.esPelicula == titulo.tipo.esPelicula && p.ids.candidatos.any(titulo.ids.candidatos::contains) }
        val cuerpo = MediosSimkl.pendiente(titulo, apuntar) ?: error("Sin ids para SIMKL")
        if (apuntar) {
            val consulta = MediosSimkl.consultaVisto(titulo) ?: error("Sin ids para SIMKL")
            if (LecturaSimkl.yaVisto(cliente().post("/sync/watched", consulta).cuerpo)) throw ErrorSimkl.YaVisto()
            cliente().post("/sync/add-to-list", cuerpo)
        } else {
            // Lo guardado en la tele puede ir atrasado (se vio después y SIMKL lo pasó a «viendo» o «visto»): se
            // pregunta antes, porque quitarlo borraría también lo visto. Si ya no está en pendientes, solo se quita aquí.
            val tipo = almacen.leer().pendientes.firstOrNull(mismo)?.tipo ?: titulo.tipo
            val alli = enPendientes(tipo, titulo.ids)
            when {
                alli == null -> Unit
                alli.visto -> cliente().post(
                    "/sync/add-to-list",
                    MediosSimkl.pendiente(titulo, apuntar = true, a = if (titulo.tipo.esPelicula) "completed" else "watching")!!,
                )
                else -> cliente().post("/sync/history/remove", cuerpo)
            }
        }
        turno.withLock {
            val e = almacen.leer()
            val sin = e.pendientes.filterNot(mismo)
            almacen.guardar(e.copy(pendientes = if (apuntar) sin + titulo.copy(anadido = reloj()) else sin))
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
}
