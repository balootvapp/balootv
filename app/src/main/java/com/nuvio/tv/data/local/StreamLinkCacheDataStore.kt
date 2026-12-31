package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.enClave
import com.nuvio.tv.balootv.reproductor.OrigenDeVideo
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class CachedStreamLink(
    val url: String,
    val streamName: String,
    val headers: Map<String, String>,
    val cachedAtMs: Long,
    val filename: String? = null,
    val videoHash: String? = null,
    val videoSize: Long? = null,
    val infoHash: String? = null,
    val fileIdx: Int? = null,
    val sources: List<String>? = null,
    val bingeGroup: String? = null,
    val contentLanguage: String? = null,
    val year: String? = null,
    /** BalooTV: de dónde sale la copia según la lista, que al seguir con el enlace guardado ya no está. */
    val origenCopia: OrigenDeVideo? = null
)

@Singleton
class StreamLinkCacheDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        private const val FEATURE = "stream_link_cache"

        /** Una semana: lo que se deja a medias un fin de semana se sigue al siguiente con el mismo enlace. */
        const val VIDA_ELEGIDO_MS = 7 * 24 * 60 * 60 * 1000L
    }

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    suspend fun save(
        contentKey: String,
        url: String,
        streamName: String,
        headers: Map<String, String>?,
        filename: String? = null,
        videoHash: String? = null,
        videoSize: Long? = null,
        infoHash: String? = null,
        fileIdx: Int? = null,
        sources: List<String>? = null,
        bingeGroup: String? = null,
        contentLanguage: String? = null,
        year: String? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        origenCopia: OrigenDeVideo? = null,
    ) {
        val payload = JSONObject().apply {
            put("url", url)
            put("streamName", streamName)
            put("cachedAtMs", System.currentTimeMillis())
            put("headers", JSONObject(headers ?: emptyMap<String, String>()))
            put("filename", filename)
            put("videoHash", videoHash)
            videoSize?.let { put("videoSize", it) }
            infoHash?.let { put("infoHash", it) }
            fileIdx?.let { put("fileIdx", it) }
            sources?.let { put("sources", JSONArray(it)) }
            bingeGroup?.let { put("bingeGroup", it) }
            contentLanguage?.let { put("contentLanguage", it) }
            year?.let { put("year", it) }
            origenCopia?.let { put("origenCopia", it.name) }
        }.toString()

        guardar(contentKey, url, contenido, payload)
    }

    /** BalooTV: con otro enlace guardado para lo mismo, el que se eligió a mano deja de ser con el que se sigue. */
    internal suspend fun guardar(contentKey: String, url: String, contenido: IdiomaContenido, payload: String) {
        store().edit { prefs ->
            prefs[cachePrefKey(contentKey, contenido)] = payload
            val elegido = claveElegido(contentKey, contenido)
            if (prefs[elegido]?.substringAfter('|') != url) prefs.remove(elegido)
        }
    }

    /**
     * BalooTV: el enlace de [contentKey] lo eligió alguien en la lista y ha sonado: «Continuar» sigue con él en vez de volver a elegir. Va aparte
     * de lo demás, con su dirección: si luego se guarda otro enlace para lo mismo, deja de valer.
     */
    suspend fun recordarElegido(contentKey: String, url: String, contenido: IdiomaContenido, ahora: Long = System.currentTimeMillis()) {
        store().edit { it[claveElegido(contentKey, contenido)] = "$ahora|$url" }
    }

    /** No ha dado imagen, o se ha apartado: la próxima vez se elige otra vez. */
    suspend fun olvidarElegido(contentKey: String, contenido: IdiomaContenido) {
        store().edit { it.remove(claveElegido(contentKey, contenido)) }
    }

    /** La dirección del que se eligió a mano para [contentKey], o null si no hay o tiene más de [VIDA_ELEGIDO_MS]. */
    fun elegido(contentKey: String, contenido: IdiomaContenido): Flow<String?> = store().data.map { prefs ->
        val (cuando, url) = prefs[claveElegido(contentKey, contenido)]?.split('|', limit = 2)?.takeIf { it.size == 2 } ?: return@map null
        url.takeIf { it.isNotBlank() && System.currentTimeMillis() - (cuando.toLongOrNull() ?: 0L) in 0..VIDA_ELEGIDO_MS }
    }.distinctUntilChanged()

    private fun claveElegido(contentKey: String, contenido: IdiomaContenido) =
        stringPreferencesKey(cachePrefKey(contentKey, contenido).name.replaceFirst("stream_link_", "elegido_a_mano_"))

    suspend fun getValid(
        contentKey: String,
        maxAgeMs: Long,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): CachedStreamLink? {
        if (maxAgeMs <= 0L) return null

        val key = cachePrefKey(contentKey, contenido)
        val raw = store().data.first()[key] ?: return null

        val parsed = runCatching {
            val json = JSONObject(raw)
            val cachedAtMs = json.optLong("cachedAtMs", 0L)
            val age = System.currentTimeMillis() - cachedAtMs
            if (cachedAtMs <= 0L || age > maxAgeMs) return@runCatching null

            val headersJson = json.optJSONObject("headers")
            val headers = buildMap {
                headersJson?.keys()?.forEach { headerKey ->
                    put(headerKey, headersJson.optString(headerKey, ""))
                }
            }.filterValues { it.isNotEmpty() }

            val url = json.optString("url", "")
            val streamName = json.optString("streamName", "")
            val infoHash = json.optString("infoHash", "").ifBlank { null }
            // Accept entry if it has either a real URL (HTTP stream) or an
            // infoHash (torrent stream — URL is re-resolved on each playback).
            if (streamName.isBlank() || (url.isBlank() && infoHash == null)) return@runCatching null

            val sourcesJson = json.optJSONArray("sources")
            val sources = sourcesJson?.let { arr ->
                (0 until arr.length()).mapNotNull { i ->
                    arr.optString(i).takeIf { it.isNotEmpty() }
                }
            }?.takeIf { it.isNotEmpty() }

            CachedStreamLink(
                url = url,
                streamName = streamName,
                headers = headers,
                cachedAtMs = cachedAtMs,
                filename = json.optString("filename", "").ifBlank { null },
                videoHash = json.optString("videoHash", "").ifBlank { null },
                videoSize = json.optLong("videoSize", -1L).takeIf { it >= 0L },
                infoHash = infoHash,
                fileIdx = if (json.has("fileIdx")) json.optInt("fileIdx", -1).takeIf { it >= 0 } else null,
                sources = sources,
                bingeGroup = json.optString("bingeGroup", "").ifBlank { null },
                contentLanguage = json.optString("contentLanguage", "").ifBlank { null },
                year = json.optString("year", "").ifBlank { null },
                origenCopia = OrigenDeVideo.de(json.optString("origenCopia", ""))
            )
        }.getOrNull()

        if (parsed == null) {
            store().edit { mutablePrefs ->
                mutablePrefs.remove(key)
            }
        }

        return parsed
    }

    /** BalooTV: el último enlace es de un idioma del contenido; el elegido para uno no vale para otro. */
    internal fun cachePrefKey(contentKey: String, contenido: IdiomaContenido): Preferences.Key<String> {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(contentKey.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return stringPreferencesKey("stream_link_$digest${contenido.enClave}")
    }
}
