package com.nuvio.tv.data.repository

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.network.safeApiCall
import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.data.mapper.toDomain
import com.nuvio.tv.data.remote.api.AddonApi
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi

/** Para el registro y el nombre provisional de una fuente: solo el servidor, sin el camino (puede llevar la clave de TorBox). */
private fun sinClave(url: String): String = runCatching { java.net.URI(url).host }.getOrNull() ?: com.nuvio.tv.balootv.textos.Frases.fuentes.sinServidor

/**
 * Scoped @Singleton on the class, not only on the @Binds in RepositoryModule. The binding scopes
 * the AddonRepository *interface*; anything injecting AddonRepositoryImpl directly would otherwise
 * get its own instance, with its own manifest cache, refresh clock and stateIn collector.
 */
@Singleton
class AddonRepositoryImpl(
    private val api: AddonApi,
    private val preferences: AddonPreferences,
    private val context: Context,
    /**
     * The dispatcher backing syncScope, the manifest cache disk IO and installedAddonsFlow.
     * Injectable so tests can drive the flow and the background sweep on a test dispatcher
     * instead of racing real IO threads; production always gets Dispatchers.IO.
     */
    private val dispatcher: CoroutineDispatcher,
    /** Source of the refresh clock, injectable so the TTL policy can be tested without waiting. */
    private val clock: () -> Long
) : AddonRepository {

    @Inject
    constructor(
        api: AddonApi,
        preferences: AddonPreferences,
        @ApplicationContext context: Context
    ) : this(
        api = api,
        preferences = preferences,
        context = context,
        dispatcher = Dispatchers.IO,
        clock = System::currentTimeMillis
    )

    companion object {
        private const val TAG = "AddonRepository"
        private const val MANIFEST_CACHE_PREFS = "addon_manifest_cache"
        private const val MANIFEST_CACHE_KEY = "manifests_v2"
        private const val LEGACY_MANIFEST_CACHE_KEY = "manifests"
        private const val MANIFEST_SUFFIX = "/manifest.json"
        private const val MANIFEST_CACHE_TTL_MS = 6 * 60 * 60 * 1000L 
        /** Lo que espera el arranque a un manifiesto que no contesta antes de darlo por fallido. */
        internal const val ESPERA_MANIFIESTO_LENTO_MS = 3_000L
    }

    private val syncScope = CoroutineScope(SupervisorJob() + dispatcher)

    private fun canonicalizeUrl(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        // Separate path from query string so we can detect /manifest.json
        // even when the URL carries query parameters (e.g. configurable addons).
        val queryStart = trimmed.indexOf('?')
        val path = if (queryStart >= 0) trimmed.substring(0, queryStart) else trimmed
        val query = if (queryStart >= 0) trimmed.substring(queryStart) else ""
        val cleanPath = if (path.endsWith(MANIFEST_SUFFIX, ignoreCase = true)) {
            path.dropLast(MANIFEST_SUFFIX.length).trimEnd('/')
        } else {
            path.trimEnd('/')
        }
        return cleanPath + query
    }

    private fun normalizeUrl(url: String): String = canonicalizeUrl(url).lowercase()

    private val gson = Gson()
    // Antes de installedAddonsFlow: su recolector arranca en otro hilo nada más crearse y los usa.
    private val manifiestosEnCurso = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    /** Fuentes cuyo último intento de manifiesto ha fallado (dirección canónica). */
    private val fallidos = MutableStateFlow<Set<String>>(emptySet())
    private val manifestCache = mutableMapOf<String, Addon>()
    private val manifestCacheLock = Any()
    private val manifestCacheRevision = MutableStateFlow(0L)
    @Volatile
    private var lastManifestRefreshAttemptTime = 0L
    private var manifestRefreshJob: Job? = null
    private val manifestRefreshLock = Any()

    /** Se completa cuando la caché de manifiestos del disco ya está en memoria (haya ido bien o no). */
    private val cacheDeDisco = kotlinx.coroutines.CompletableDeferred<Unit>()

    init {
        syncScope.launch {
            try {
                loadManifestCacheFromDisk()
            } finally {
                cacheDeDisco.complete(Unit)
            }
        }
    }

    private fun isCacheStale(): Boolean =
        clock() - lastManifestRefreshAttemptTime > MANIFEST_CACHE_TTL_MS

    /**
     * Scheduling is serialised so that the staleness check, the timestamp and the job assignment
     * happen as one step. Without the lock two recomputations can each observe a stale clock and
     * an inactive job before either launched coroutine runs, and both sweep - the timestamp alone
     * cannot prevent that, because it is written on the dispatcher rather than at the call site.
     *
     * The attempt is recorded here rather than after the fetches complete, so the record does not
     * depend on the sweep finishing or on fetchAddon staying exception-free. The cost is that a
     * cancelled sweep still counts as an attempt; nothing cancels this job or syncScope today, so
     * that only arises at process death, where the field dies with the process anyway.
     *
     * The policy this encodes is a minimum interval between refresh *starts*, not a guarantee of
     * freshness for a period after one completes. A sweep that outlived the TTL would therefore be
     * eligible to run again as soon as it finished. Do not "fix" that by moving the assignment to
     * completion: on an all-failed sweep that reinstates the bug this exists to prevent.
     */
    private fun scheduleManifestRefresh(urls: List<String>) {
        if (urls.isEmpty()) {
            // Nothing to attempt, so nothing is recorded - otherwise enabling an addon straight
            // afterwards inherits a full TTL window it never had.
            Log.d(TAG, "Background manifest refresh skipped: no enabled addons")
            return
        }
        synchronized(manifestRefreshLock) {
            if (manifestRefreshJob?.isActive == true) return
            // Re-checked under the lock: the caller tested this before we got here.
            if (!isCacheStale()) return
            lastManifestRefreshAttemptTime = clock()
            manifestRefreshJob = syncScope.launch {
                val refreshed = urls.map { url ->
                    async {
                        fetchAddon(url)
                    }
                }.awaitAll()
                // isCacheStale() is re-evaluated every time installedAddonsFlow's combine emits -
                // on any addon add, remove, rename, enable or disable, and on any manifest cache
                // mutation - so leaving the clock unset after a failed sweep makes each of those
                // schedule another full fetch of every addon, indefinitely, while offline or
                // while an addon is down. Manifests that are missing entirely are recovered by
                // the cache-miss path above, which does not consult this clock, so waiting out
                // the TTL here only delays refreshing manifests that are already cached and
                // usable.
                if (refreshed.any { it is NetworkResult.Success }) {
                    Log.d(TAG, "Background manifest refresh completed")
                } else {
                    Log.w(TAG, "Background manifest refresh failed for all ${urls.size} addon(s)")
                }
            }
        }
    }

    private suspend fun loadManifestCacheFromDisk() = kotlinx.coroutines.withContext(dispatcher) {
        try {
            val prefs = context.getSharedPreferences(MANIFEST_CACHE_PREFS, Context.MODE_PRIVATE)
            if (prefs.contains(LEGACY_MANIFEST_CACHE_KEY)) {
                prefs.edit().remove(LEGACY_MANIFEST_CACHE_KEY).apply()
            }
            val json = prefs.getString(MANIFEST_CACHE_KEY, null) ?: return@withContext
            val type = object : TypeToken<Map<String, Addon>>() {}.type
            val cached: Map<String, Addon> = gson.fromJson(json, type) ?: return@withContext
            synchronized(manifestCacheLock) {
                manifestCache.putAll(cached)
            }
            bumpManifestCacheRevision()
            Log.d(TAG, "Loaded ${cached.size} cached manifests from disk")
        } catch (e: Exception) {
            Log.w(TAG, "Failed to load manifest cache from disk", e)
        }
    }

    private fun persistManifestCacheToDisk() {
        syncScope.launch {
            try {
                val snapshot = synchronized(manifestCacheLock) { manifestCache.toMap() }
                val prefs = context.getSharedPreferences(MANIFEST_CACHE_PREFS, Context.MODE_PRIVATE)
                prefs.edit().putString(MANIFEST_CACHE_KEY, gson.toJson(snapshot)).apply()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to persist manifest cache to disk", e)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private val installedAddonsFlow: kotlinx.coroutines.flow.StateFlow<List<Addon>> =
        combine(
            preferences.installedAddonUrls,
            preferences.userSetNames,
            preferences.addonEnabledStates,
            manifestCacheRevision,
            // BalooTV: el nombre provisional de una fuente sin dirección lo escribe la app.
            androidx.compose.runtime.snapshotFlow { com.nuvio.tv.balootv.textos.Frases.idioma }
        ) { urls, names, enabledStates, _, _ -> Triple(urls, names, enabledStates) }
        .flatMapLatest { (urls, userNames, enabledStates) ->
            flow {
                // Sin esto, si las preferencias llegan antes que la caché de disco, todas las fuentes
                // parecen nuevas y se piden todos los manifiestos en cada arranque en frío.
                cacheDeDisco.await()
                if (urls.isEmpty()) {
                    emit(emptyList())
                    return@flow
                }

                val enabledByUrl = enabledStates.mapKeys { (url, _) -> canonicalizeUrl(url) }
                val cached = urls.mapNotNull { url ->
                    val canonical = canonicalizeUrl(url)
                    val enabled = enabledByUrl[canonical] ?: true
                    getCachedManifest(canonical)
                        ?.copy(enabled = enabled)
                        ?: if (!enabled) placeholderAddon(canonical, userNames, enabled) else null
                }
                if (cached.isNotEmpty()) {
                    emit(applyDisplayNames(cached, userNames, enabledByUrl))
                }

                val hasCacheMiss = urls.any { url ->
                    val canonical = canonicalizeUrl(url)
                    (enabledByUrl[canonical] ?: true) && getCachedManifest(canonical) == null
                }
                if (hasCacheMiss) {
                    // BalooTV (idea de NuvioTV Lite 64b3d22a7): no se espera a la red. Lo que no tiene
                    // manifiesto en caché sale ya como marcador (sin recursos ni catálogos, así que no se
                    // le piden enlaces ni filas, y sigue a la vista en Ajustes para poder quitarlo) y su
                    // manifiesto se pide en segundo plano; al llegar, la caché cambia de revisión y la
                    // lista se vuelve a emitir. Una fuente caída ya no retiene a las demás hasta que
                    // salta el tiempo de conexión.
                    val fresh = urls.map { url ->
                        val canonical = canonicalizeUrl(url)
                        val enabled = enabledByUrl[canonical] ?: true
                        val enCache = getCachedManifest(canonical)
                        if (enCache == null && enabled) pedirManifiesto(url, canonical)
                        (enCache ?: placeholderAddon(canonical, userNames, enabled)).copy(enabled = enabled)
                    }

                    if (fresh != cached) {
                        emit(applyDisplayNames(fresh, userNames, enabledByUrl))
                    }
                } else if (isCacheStale() && urls.isNotEmpty()) {
                    scheduleManifestRefresh(
                        urls.filter { url -> enabledByUrl[canonicalizeUrl(url)] ?: true }
                    )
                }
            }.flowOn(dispatcher)
        }
        .stateIn(syncScope, SharingStarted.Eagerly, emptyList<Addon>())

    override fun getInstalledAddons(): Flow<List<Addon>> = installedAddonsFlow

    /**
     * Una sola petición por fuente a la vez: la lista se recalcula a menudo y una fuente caída tarda en
     * fallar. Cada recálculo vuelve a probar las que fallaron (así se recupera una fuente añadida sin red).
     */
    private fun pedirManifiesto(url: String, canonical: String) {
        if (!manifiestosEnCurso.add(canonical)) return
        syncScope.launch {
            // Una fuente que acepta la conexión y no contesta tarda lo que el cliente de red (30–60 s) en
            // fallar: pasados unos segundos ya cuenta como fallida para no retener el arranque. La petición
            // sigue y, si llega bien, deja de contar.
            val lenta = launch {
                delay(ESPERA_MANIFIESTO_LENTO_MS)
                fallidos.update { it + canonical }
            }
            try {
                val resultado = fetchAddon(url)
                lenta.cancelAndJoin()
                if (resultado is NetworkResult.Success) fallidos.update { it - canonical }
            } finally {
                lenta.cancel()
                manifiestosEnCurso.remove(canonical)
            }
        }
    }

    override val manifiestosFallidos: Flow<Set<String>> = fallidos

    override suspend fun fetchAddon(baseUrl: String): NetworkResult<Addon> {
        val cleanBaseUrl = canonicalizeUrl(baseUrl)
        val queryStart = cleanBaseUrl.indexOf('?')
        val basePath = if (queryStart >= 0) cleanBaseUrl.substring(0, queryStart).trimEnd('/') else cleanBaseUrl
        val baseQuery = if (queryStart >= 0) cleanBaseUrl.substring(queryStart) else ""
        val manifestUrl = "$basePath/manifest.json$baseQuery"

        return when (val result = safeApiCall(context) { api.getManifest(manifestUrl) }) {
            is NetworkResult.Success -> {
                val addon = result.data.toDomain(cleanBaseUrl)
                fallidos.update { it - cleanBaseUrl }
                if (putCachedManifestIfChanged(cleanBaseUrl, addon)) {
                    Log.d(TAG, "Updated addon manifest cache url=${sinClave(cleanBaseUrl)} version=${addon.version} configVersion=${addon.configVersion}")
                }
                NetworkResult.Success(addon)
            }
            is NetworkResult.Error -> {
                fallidos.update { it + cleanBaseUrl }
                Log.w(TAG, "Failed to fetch addon manifest for url=${sinClave(manifestUrl)} code=${result.code} message=${result.message}")
                result
            }
            NetworkResult.Loading -> NetworkResult.Loading
        }
    }

    override suspend fun addAddon(url: String) {
        val cleanUrl = canonicalizeUrl(url)
        preferences.addAddon(cleanUrl)
    }

    override suspend fun removeAddon(url: String) {
        val cleanUrl = canonicalizeUrl(url)
        if (!preferences.removeAddon(cleanUrl)) return
        if (removeCachedManifest(cleanUrl)) {
            persistManifestCacheToDisk()
            bumpManifestCacheRevision()
        }
    }

    override suspend fun setAddonOrder(urls: List<String>) {
        preferences.setAddonOrder(urls)
    }

    override suspend fun setAddonEnabled(url: String, enabled: Boolean) {
        val cleanUrl = canonicalizeUrl(url)
        if (!preferences.setAddonEnabled(cleanUrl, enabled)) return
        if (enabled && getCachedManifest(cleanUrl) == null) {
            fetchAddon(cleanUrl)
        }
    }

    private fun placeholderAddon(
        url: String,
        userSetNames: Map<String, String>,
        enabled: Boolean
    ): Addon {
        val canonical = canonicalizeUrl(url)
        val displayName = (userSetNames[canonical] ?: userSetNames[url])?.takeIf { it.isNotBlank() }
            // BalooTV: el nombre provisional es el servidor, nunca el último tramo del camino, que en
            // una fuente configurada lleva la clave del servicio y saldría en Ajustes.
            ?: sinClave(canonical)
        return Addon(
            id = canonical,
            name = displayName,
            displayName = displayName,
            version = "",
            description = null,
            logo = null,
            baseUrl = canonical,
            catalogs = emptyList(),
            types = emptyList(),
            rawTypes = emptyList(),
            resources = emptyList(),
            enabled = enabled
        )
    }

    private fun applyDisplayNames(
        addons: List<Addon>,
        userSetNames: Map<String, String>,
        enabledStates: Map<String, Boolean>
    ): List<Addon> {
        // BalooTV: de las fuentes solo se usan los enlaces (sin sus catálogos ni sus fichas).
        val withUserNames = addons.map(com.nuvio.tv.balootv.fuentes.SoloEnlaces::de).map { addon ->
            val canonical = canonicalizeUrl(addon.baseUrl)
            val userSetName = userSetNames[canonical] ?: userSetNames[addon.baseUrl]
            val enabled = enabledStates[canonical] ?: addon.enabled
            if (!userSetName.isNullOrBlank() && userSetName != addon.name) {
                addon.copy(displayName = userSetName, enabled = enabled)
            } else {
                addon.copy(enabled = enabled)
            }
        }

        val unrenamed = withUserNames.filter { it.displayName == it.name }
        val nameCounts = mutableMapOf<String, Int>()
        for (addon in unrenamed) {
            nameCounts[addon.name] = (nameCounts[addon.name] ?: 0) + 1
        }

        val nameCounters = mutableMapOf<String, Int>()
        return withUserNames.map { addon ->
            if (addon.displayName != addon.name) {
                addon
            } else if ((nameCounts[addon.name] ?: 0) <= 1) {
                addon
            } else {
                val occurrence = (nameCounters[addon.name] ?: 0) + 1
                nameCounters[addon.name] = occurrence
                if (occurrence == 1) {
                    addon
                } else {
                    addon.copy(displayName = "${addon.name} ($occurrence)")
                }
            }
        }
    }

    private fun getCachedManifest(url: String): Addon? =
        synchronized(manifestCacheLock) { manifestCache[url] }

    private fun putCachedManifestIfChanged(url: String, addon: Addon): Boolean {
        val changed = synchronized(manifestCacheLock) {
            val existing = manifestCache[url]
            if (existing == null || hasManifestChanged(existing, addon)) {
                manifestCache[url] = addon
                true
            } else {
                false
            }
        }
        if (changed) {
            persistManifestCacheToDisk()
            bumpManifestCacheRevision()
        }
        return changed
    }

    private fun removeCachedManifest(url: String): Boolean =
        synchronized(manifestCacheLock) {
            manifestCache.remove(url) != null
        }

    private fun bumpManifestCacheRevision() {
        // scheduleManifestRefresh fetches every addon in parallel and each success can call
        // this through putCachedManifestIfChanged, so a plain read-modify-write can lose an
        // increment and with it one re-emission of installedAddonsFlow.
        manifestCacheRevision.update { it + 1 }
    }

    private fun hasManifestChanged(existing: Addon, incoming: Addon): Boolean =
        existing.id != incoming.id ||
            existing.name != incoming.name ||
            existing.version != incoming.version ||
            existing.description != incoming.description ||
            existing.logo != incoming.logo ||
            existing.background != incoming.background ||
            existing.baseUrl != incoming.baseUrl ||
            existing.catalogs != incoming.catalogs ||
            existing.types != incoming.types ||
            existing.rawTypes != incoming.rawTypes ||
            existing.resources != incoming.resources ||
            existing.idPrefixes != incoming.idPrefixes ||
            existing.behaviorHints != incoming.behaviorHints ||
            existing.stremioAddonsConfig != incoming.stremioAddonsConfig ||
            existing.manifestLanguage != incoming.manifestLanguage ||
            existing.configVersion != incoming.configVersion
}
