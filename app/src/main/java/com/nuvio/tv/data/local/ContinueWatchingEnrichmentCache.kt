package com.nuvio.tv.data.local

import android.content.Context
import android.util.Log
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.core.profile.ProfileManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

data class CachedNextUpItem(
    val contentId: String,
    val contentType: String,
    val name: String,
    val poster: String?,
    val backdrop: String?,
    val logo: String?,
    val videoId: String,
    val season: Int,
    val episode: Int,
    val episodeTitle: String?,
    val episodeDescription: String? = null,
    val thumbnail: String?,
    val released: String? = null,
    val hasAired: Boolean = true,
    val airDateLabel: String? = null,
    val lastWatched: Long,
    val imdbRating: Float? = null,
    val genres: List<String> = emptyList(),
    val releaseInfo: String? = null,
    val sortTimestamp: Long,
    val releaseTimestamp: Long? = null,
    val isReleaseAlert: Boolean = false,
    val isNewSeasonRelease: Boolean = false,
    val seedSeason: Int? = null,
    val seedEpisode: Int? = null,
    val contentLanguage: String? = null
)

data class CachedInProgressItem(
    val contentId: String,
    val contentType: String,
    val name: String,
    val poster: String?,
    val backdrop: String?,
    val logo: String?,
    val videoId: String,
    val season: Int?,
    val episode: Int?,
    val episodeTitle: String?,
    val position: Long,
    val duration: Long,
    val lastWatched: Long,
    val progressPercent: Float?,
    val episodeThumbnail: String? = null,
    val episodeDescription: String? = null,
    val episodeImdbRating: Float? = null,
    val genres: List<String> = emptyList(),
    val releaseInfo: String? = null,
    val contentLanguage: String? = null
)

/**
 * BalooTV: lo guardado de «Seguir viendo» lleva nombres, carteles y sinopsis, así que va en un fichero por idioma del contenido
 * ([RegionContenido.fichero]; los del castellano son los de siempre). Quien guarda pasa el idioma con el que cargó.
 */
@Singleton
class ContinueWatchingEnrichmentCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileManager: ProfileManager
) {
    companion object {
        private const val TAG = "CwEnrichCache"
        private const val THROTTLE_MS = 1_000L

        private val OTRAS_REGIONES = RegionContenido.TODAS - RegionContenido.CASTELLANO
    }

    private val gson = Gson()
    private val mutex = Mutex()
    /** Cuándo se escribió un fichero y qué llevaba, para no repetir lo mismo. */
    private class LastWrite(val atMs: Long, val hash: Int)
    private val lastWrites = java.util.concurrent.ConcurrentHashMap<String, LastWrite>()

    /** Incremented when cache is cleared; observers can collect to trigger refresh. */
    private val _cacheCleared = kotlinx.coroutines.flow.MutableStateFlow(0)
    val cacheCleared: kotlinx.coroutines.flow.StateFlow<Int> = _cacheCleared

    // --- Next Up snapshot cache ---

    private fun file(kind: String, region: RegionContenido): File {
        val profileId = profileManager.activeProfileId.value
        val dir = File(context.filesDir, "cw_enrichment")
        dir.mkdirs()
        return File(dir, region.fichero("${kind}_${profileId}.json"))
    }

    private fun nextUpFile(region: RegionContenido): File = file("nextup", region)

    suspend fun getNextUpSnapshot(region: RegionContenido): List<CachedNextUpItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val file = nextUpFile(region)
                if (!file.exists()) return@withContext emptyList()
                gson.fromJson(file.readText(), object : TypeToken<List<CachedNextUpItem>>() {}.type)
                    ?: emptyList()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read next-up cache: ${e.message}")
                emptyList()
            }
        }
    }

    /**
     * @param force bypass throttle and content-change check (use at end of pipeline or for clears)
     */
    suspend fun saveNextUpSnapshot(items: List<CachedNextUpItem>, region: RegionContenido, force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && skipWrite(nextUpFile(region), items.hashCode())) return@withContext
        mutex.withLock {
            try {
                val file = nextUpFile(region)
                atomicWrite(file, gson.toJson(items))
                lastWrites[file.name] = LastWrite(System.currentTimeMillis(), items.hashCode())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to write next-up cache: ${e.message}")
            }
        }
    }

    // --- In-progress snapshot cache ---

    private fun inProgressFile(region: RegionContenido): File = file("inprogress", region)

    private fun skipWrite(file: File, contentHash: Int): Boolean {
        val last = lastWrites[file.name] ?: return false
        return contentHash == last.hash || System.currentTimeMillis() - last.atMs < THROTTLE_MS
    }

    suspend fun getInProgressSnapshot(region: RegionContenido): List<CachedInProgressItem> = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                val file = inProgressFile(region)
                if (!file.exists()) return@withContext emptyList()
                gson.fromJson(file.readText(), object : TypeToken<List<CachedInProgressItem>>() {}.type)
                    ?: emptyList()
            } catch (e: Exception) {
                Log.w(TAG, "Failed to read in-progress cache: ${e.message}")
                emptyList()
            }
        }
    }

    /**
     * @param force bypass throttle and content-change check (use at end of pipeline or for clears)
     */
    suspend fun saveInProgressSnapshot(items: List<CachedInProgressItem>, region: RegionContenido, force: Boolean = false) = withContext(Dispatchers.IO) {
        if (!force && skipWrite(inProgressFile(region), items.hashCode())) return@withContext
        mutex.withLock {
            try {
                val file = inProgressFile(region)
                atomicWrite(file, gson.toJson(items))
                lastWrites[file.name] = LastWrite(System.currentTimeMillis(), items.hashCode())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to write in-progress cache: ${e.message}")
            }
        }
    }

    /**
     * BalooTV: deja sin nada lo guardado del perfil activo en todos los idiomas del contenido, porque lo que había era de otra
     * cuenta. No avisa por [cacheCleared]: quien lo llama ya recarga.
     */
    suspend fun vaciarTodos() = withContext(Dispatchers.IO) {
        saveNextUpSnapshot(emptyList(), RegionContenido.CASTELLANO, force = true)
        saveInProgressSnapshot(emptyList(), RegionContenido.CASTELLANO, force = true)
        mutex.withLock { OTRAS_REGIONES.forEach(::borrar) }
    }

    /** Con [mutex]. */
    private fun borrar(region: RegionContenido) {
        for (file in listOf(nextUpFile(region), inProgressFile(region))) {
            file.delete()
            lastWrites.remove(file.name)
        }
    }

    /**
     * Deletes all CW enrichment cache files for the active profile.
     */
    suspend fun clearAll() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                borrar(RegionContenido.CASTELLANO)
                OTRAS_REGIONES.forEach(::borrar)
                Log.d(TAG, "Cleared CW enrichment cache for profile ${profileManager.activeProfileId.value}")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear CW enrichment cache: ${e.message}")
            }
        }
        _cacheCleared.value++
    }

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content)
        if (!tmp.renameTo(target)) {
            // renameTo can fail on some filesystems; fall back to copy+delete
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }
    }

}
