package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.enClave
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the last-used binge group per content ID (series).
 * When a user watches an episode with a stream that has a bingeGroup,
 * we store it so that subsequent episode plays (from Continue Watching,
 * Details, or Next Episode) can automatically prefer the same source group.
 *
 * Stored locally only - not synced to remote.
 *
 * BalooTV: cada idioma del contenido tiene los suyos.
 */
@Singleton
class BingeGroupCacheDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        private const val FEATURE = "binge_group_cache"
    }

    private fun store(profileId: Int = profileManager.activeProfileId.value) =
        factory.get(profileId, FEATURE)

    private fun prefKey(contentId: String, contenido: IdiomaContenido) = stringPreferencesKey("bg_$contentId${contenido.enClave}")
    private fun filenamePrefKey(contentId: String, contenido: IdiomaContenido) = stringPreferencesKey("bg_fn_$contentId${contenido.enClave}")
    private fun infoHashPrefKey(contentId: String, contenido: IdiomaContenido) = stringPreferencesKey("bg_ih_$contentId${contenido.enClave}")

    suspend fun save(contentId: String, bingeGroup: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) {
        store().edit { prefs ->
            prefs[prefKey(contentId, contenido)] = bingeGroup
        }
    }

    suspend fun replace(
        contentId: String,
        bingeGroup: String?,
        filename: String? = null,
        infoHash: String? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ) {
        store().edit { prefs ->
            val value = bingeGroup?.takeIf { it.isNotBlank() }
            if (value == null) {
                prefs.remove(prefKey(contentId, contenido))
            } else {
                prefs[prefKey(contentId, contenido)] = value
            }
            val fn = filename?.takeIf { it.isNotBlank() }
            if (fn == null) {
                prefs.remove(filenamePrefKey(contentId, contenido))
            } else {
                prefs[filenamePrefKey(contentId, contenido)] = fn
            }
            val ih = infoHash?.takeIf { it.isNotBlank() }
            if (ih == null) {
                prefs.remove(infoHashPrefKey(contentId, contenido))
            } else {
                prefs[infoHashPrefKey(contentId, contenido)] = ih
            }
        }
    }

    suspend fun get(contentId: String, contenido: IdiomaContenido = PreferenciasAparato.contenido): String? {
        return store().data.first()[prefKey(contentId, contenido)]
    }

    suspend fun getFilename(contentId: String, contenido: IdiomaContenido = PreferenciasAparato.contenido): String? {
        return store().data.first()[filenamePrefKey(contentId, contenido)]
    }

    suspend fun getInfoHash(contentId: String, contenido: IdiomaContenido = PreferenciasAparato.contenido): String? {
        return store().data.first()[infoHashPrefKey(contentId, contenido)]
    }

    suspend fun remove(contentId: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) {
        store().edit { prefs ->
            prefs.remove(prefKey(contentId, contenido))
        }
    }
}
