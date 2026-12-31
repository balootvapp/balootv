package com.nuvio.tv.data.local

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.enClave
import com.nuvio.tv.balootv.reproductor.RetrasoPuesto
import com.nuvio.tv.balootv.reproductor.RetrasosDeVideo
import com.nuvio.tv.core.profile.ProfileManager
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TrackPreferenceDataStore @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val profileManager: ProfileManager
) {
    companion object {
        private const val FEATURE = "track_preference"
        private const val SUB_TYPE = "sub_type"
        private const val SUB_LANG = "sub_lang"
        private const val SUB_NAME = "sub_name"
        private const val SUB_TRACK_ID = "sub_track_id"
        private const val SUB_IS_FORCED = "sub_is_forced"
        private const val SUB_ADDON_ID = "sub_addon_id"
        private const val SUB_ADDON_URL = "sub_addon_url"
        private const val SUB_ADDON_NAME = "sub_addon_name"
        private const val AUDIO_LANG = "audio_lang"
        private const val AUDIO_NAME = "audio_name"
        private const val AUDIO_TRACK_ID = "audio_track_id"
        // Keyed per-videoId (not per-contentId) so that a delay calibrated for
        // one episode is not blindly reapplied to the next episode where it is
        // almost certainly wrong.
        private const val SUB_DELAY_MS = "sub_delay_ms"
        // BalooTV: los puestos a mano, cada uno con sus subtitulos (RetrasosDeVideo). El de arriba, sin ellos, solo se lee.
        private const val RETRASOS = "retrasos_sub"
        private const val PLAYBACK_SPEED = "playback_speed"
    }

    private fun store() = factory.get(profileManager.activeProfileId.value, FEATURE)

    /** BalooTV: las pistas recordadas son de cada idioma del contenido. El retraso y la velocidad valen para todos. */
    private fun key(field: String, contentId: String, contenido: IdiomaContenido) =
        stringPreferencesKey("$field|$contentId${contenido.enClave}")

    private fun intKey(field: String, id: String) =
        intPreferencesKey("$field|$id")

    private fun floatKey(field: String, id: String) =
        floatPreferencesKey("$field|$id")

    suspend fun save(
        contentId: String,
        pref: PersistedTrackPreference,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ) {
        store().edit { prefs ->
            fun set(field: String, value: String?) {
                val k = key(field, contentId, contenido)
                if (value != null) prefs[k] = value else prefs.remove(k)
            }
            set(SUB_TYPE, pref.subtitleType)
            set(SUB_LANG, pref.subtitleLanguage)
            set(SUB_NAME, pref.subtitleName)
            set(SUB_TRACK_ID, pref.subtitleTrackId)
            set(SUB_IS_FORCED, pref.subtitleIsForced?.toString())
            set(SUB_ADDON_ID, pref.addonSubtitleId)
            set(SUB_ADDON_URL, pref.addonSubtitleUrl)
            set(SUB_ADDON_NAME, pref.addonSubtitleAddonName)
            set(AUDIO_LANG, pref.audioLanguage)
            set(AUDIO_NAME, pref.audioName)
            set(AUDIO_TRACK_ID, pref.audioTrackId)
        }
    }

    suspend fun load(
        contentId: String,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): PersistedTrackPreference? {
        val prefs = store().data.first()
        val subType = prefs[key(SUB_TYPE, contentId, contenido)]
        val audioLang = prefs[key(AUDIO_LANG, contentId, contenido)]
        val audioName = prefs[key(AUDIO_NAME, contentId, contenido)]
        val audioTrackId = prefs[key(AUDIO_TRACK_ID, contentId, contenido)]
        if (
            subType == null &&
            audioLang == null &&
            audioName == null &&
            audioTrackId == null
        ) return null
        return PersistedTrackPreference(
            subtitleType = subType,
            subtitleLanguage = prefs[key(SUB_LANG, contentId, contenido)],
            subtitleName = prefs[key(SUB_NAME, contentId, contenido)],
            subtitleTrackId = prefs[key(SUB_TRACK_ID, contentId, contenido)],
            subtitleIsForced = prefs[key(SUB_IS_FORCED, contentId, contenido)]?.toBooleanStrictOrNull(),
            addonSubtitleId = prefs[key(SUB_ADDON_ID, contentId, contenido)],
            addonSubtitleUrl = prefs[key(SUB_ADDON_URL, contentId, contenido)],
            addonSubtitleAddonName = prefs[key(SUB_ADDON_NAME, contentId, contenido)],
            audioLanguage = audioLang,
            audioName = audioName,
            audioTrackId = audioTrackId
        )
    }

    /**
     * Subtitle delay is persisted separately from audio/subtitle track selection
     * because it has different locality: tracks sensibly apply to every episode
     * of a series (same preferred language), but a delay calibrated against one
     * release/encode rarely transfers to the next episode. Keying by videoId
     * scopes the delay to exactly the video it was synced against. See #1063.
     */
    suspend fun guardarRetrasos(videoId: String, puestos: List<RetrasoPuesto>) {
        store().edit { prefs ->
            val k = stringPreferencesKey("$RETRASOS|$videoId")
            if (puestos.isEmpty()) prefs.remove(k) else prefs[k] = RetrasosDeVideo.aTexto(puestos)
            prefs.remove(intKey(SUB_DELAY_MS, videoId))
        }
    }

    suspend fun retrasos(videoId: String): List<RetrasoPuesto> {
        val prefs = store().data.first()
        val antiguo = prefs[intKey(SUB_DELAY_MS, videoId)]?.takeIf { it != 0 }?.let { RetrasoPuesto(it) }
        return listOfNotNull(antiguo) + RetrasosDeVideo.deTexto(prefs[stringPreferencesKey("$RETRASOS|$videoId")])
    }

    suspend fun loadPlaybackSpeed(contentId: String): Float? {
        return store().data.first()[floatKey(PLAYBACK_SPEED, contentId)]
    }
}

data class PersistedTrackPreference(
    val subtitleType: String?,
    val subtitleLanguage: String?,
    val subtitleName: String?,
    val subtitleTrackId: String?,
    val subtitleIsForced: Boolean? = null,
    val addonSubtitleId: String?,
    val addonSubtitleUrl: String?,
    val addonSubtitleAddonName: String?,
    val audioLanguage: String?,
    val audioName: String?,
    val audioTrackId: String?
)

internal fun PersistedTrackPreference.toTrackPreference(): com.nuvio.tv.ui.screens.player.PlayerRuntimeController.TrackPreference? {
    val audio = if (audioLanguage != null || audioName != null || audioTrackId != null) {
        com.nuvio.tv.ui.screens.player.PlayerRuntimeController.RememberedTrackSelection(
            language = audioLanguage,
            name = audioName,
            trackId = audioTrackId
        )
    } else null

    val subtitle = when (subtitleType) {
        "INTERNAL" -> com.nuvio.tv.ui.screens.player.PlayerRuntimeController.RememberedSubtitleSelection.Internal(
            track = com.nuvio.tv.ui.screens.player.PlayerRuntimeController.RememberedTrackSelection(
                language = subtitleLanguage,
                name = subtitleName,
                trackId = subtitleTrackId,
                isForcedHint = subtitleIsForced
            )
        )
        "ADDON" -> com.nuvio.tv.ui.screens.player.PlayerRuntimeController.RememberedSubtitleSelection.Addon(
            id = addonSubtitleId ?: "",
            url = addonSubtitleUrl ?: "",
            language = subtitleLanguage ?: "",
            addonName = addonSubtitleAddonName ?: ""
        )
        "DISABLED" -> com.nuvio.tv.ui.screens.player.PlayerRuntimeController.RememberedSubtitleSelection.Disabled
        else -> null
    }

    if (audio == null && subtitle == null) return null
    return com.nuvio.tv.ui.screens.player.PlayerRuntimeController.TrackPreference(
        audio = audio,
        subtitle = subtitle
    )
}
