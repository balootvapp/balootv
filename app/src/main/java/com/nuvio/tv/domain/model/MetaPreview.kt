package com.nuvio.tv.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class MetaPreview(
    val id: String,
    val type: ContentType,
    val rawType: String = type.toApiString(),
    val name: String,
    val poster: String?,
    val posterShape: PosterShape,
    val background: String?,
    val logo: String?,
    val description: String?,
    val releaseInfo: String?,
    val imdbRating: Float?,
    val genres: List<String>,
    val runtime: String? = null,
    val status: String? = null,
    val ageRating: String? = null,
    val language: String? = null,
    val released: String? = null,
    val country: String? = null,
    val imdbId: String? = null,
    val slug: String? = null,
    val landscapePoster: String? = null,
    val rawPosterUrl: String? = null,
    val director: List<String> = emptyList(),
    val writer: List<String> = emptyList(),
    val links: List<MetaLink> = emptyList(),
    val behaviorHints: MetaBehaviorHints? = null,
    val trailers: List<MetaTrailer> = emptyList(),
    val trailerYtIds: List<String> = emptyList(),
    val seasonCount: Int? = null,
    val voteCount: Int? = null,
    val sourceAddonBaseUrl: String? = null,
    /** BalooTV: plataforma de España donde está el título, para el logo de la carátula. */
    val plataforma: InsigniaPlataforma? = null,
    /** BalooTV: lo que la lista ya sabe para los carteles con estilo (género, año, logotipo…); lo demás se pide aparte. */
    val ficha: com.nuvio.tv.balootv.carteles.FichaCartel? = null,
    /** BalooTV: lo que dice la etiqueta de arriba de su cartel en vez de la suya, en cualquier estilo: el día, en «Episodios de esta semana». */
    val rotulo: String? = null,
) {
    val apiType: String
        get() = type.toApiString(rawType)

    val backdropUrl: String?
        get() = background ?: landscapePoster ?: poster
}

/** Nombre y logo (URL completa) de una plataforma de streaming. */
@Immutable
data class InsigniaPlataforma(val nombre: String, val logo: String)
