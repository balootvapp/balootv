package com.nuvio.tv.data.remote.dto

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class SubtitleResponseDto(
    @Json(name = "subtitles") val subtitles: List<SubtitleItemDto>? = null
)

@JsonClass(generateAdapter = true)
data class SubtitleItemDto(
    @Json(name = "id") val id: String? = null,
    @Json(name = "url") val url: String? = null,
    @Json(name = "lang") val lang: String? = null,
    @Json(name = "language") val language: String? = null,
    @Json(name = "headers") val headers: Map<String, String>? = null,
    // BalooTV: lo que algunos addons dicen además del idioma. Sin tipo fijo (`Any?`): si un addon manda un
    // número donde otro manda texto, no se pierde la lista entera.
    @Json(name = "m") val casoPor: Any? = null,
    @Json(name = "movieReleaseName") val movieReleaseName: Any? = null,
    @Json(name = "releaseGroup") val releaseGroup: Any? = null,
    @Json(name = "subtitleFileName") val subtitleFileName: Any? = null,
    @Json(name = "ai_translated") val aiTranslated: Any? = null,
    @Json(name = "machine_translated") val machineTranslated: Any? = null,
    @Json(name = "aiTranslated") val aiTranslatedCamel: Any? = null,
    @Json(name = "machineTranslated") val machineTranslatedCamel: Any? = null,
)

