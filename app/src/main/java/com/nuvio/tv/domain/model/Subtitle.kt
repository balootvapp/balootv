package com.nuvio.tv.domain.model

import androidx.compose.runtime.Immutable
import com.nuvio.tv.ui.util.languageCodeToName

@Immutable
data class Subtitle(
    val id: String,
    val url: String,
    val lang: String,
    val addonName: String,
    val addonLogo: String?,
    val isStreamProvided: Boolean = false,
    val headers: Map<String, String>? = null,
    /** BalooTV: cómo casó el addon el subtítulo con el vídeo («h», por la huella), si lo dice. */
    val casoPor: String? = null,
    /** BalooTV: nombre de la publicación o del fichero del subtítulo, si el addon lo da. */
    val nombrePublicacion: String? = null,
    /** BalooTV: grupo de la publicación, si el addon lo da. */
    val grupoPublicacion: String? = null,
    /** BalooTV: el addon lo marca como traducción automática o por inteligencia artificial. */
    val automaticaSegunAddon: Boolean = false,
) {
    fun getDisplayLanguage(): String = languageCodeToName(lang)

    companion object {
        fun languageCodeToName(code: String): String = com.nuvio.tv.ui.util.languageCodeToName(code)
    }
}
