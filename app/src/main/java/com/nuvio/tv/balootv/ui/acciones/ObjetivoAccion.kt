package com.nuvio.tv.balootv.ui.acciones

import com.nuvio.tv.balootv.cuenta.CartelesGuardados
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem

/** Un episodio concreto, el de una tarjeta de Seguir viendo o el que toca marcar en una carátula de serie. */
data class EpisodioObjetivo(val temporada: Int, val episodio: Int, val videoId: String, val titulo: String?)

/** El título sobre el que se ha dejado pulsado, venga de una carátula o de una tarjeta de Seguir viendo. */
data class ObjetivoAccion(
    val id: String,
    val esSerie: Boolean,
    val nombre: String,
    val poster: String?,
    val fondo: String?,
    val logo: String?,
    val releaseInfo: String?,
    /** El episodio de la tarjeta; en una carátula de serie, `null` hasta saber cuál toca. */
    val episodio: EpisodioObjetivo? = null,
    val enSeguirViendo: Boolean = false,
    /** El idioma del contenido en que están el nombre y las imágenes; null en castellano. */
    val contenido: String? = CartelesGuardados.marcaDeAhora(),
    /** Está en «Temporada nueva disponible» o en «Episodios de esta semana»: se puede dejar de seguir. */
    val enEstrenos: Boolean = false,
    /** Su id de IMDb, si se sabe. */
    val imdb: String? = null,
) {
    val tipo: String get() = if (esSerie) "series" else "movie"

    companion object {
        /** Un año suelto o un intervalo («2019-2023»); el «E1155» de un episodio no lo es. */
        private val CON_ANO = Regex("\\b(?:19|20)\\d{2}\\b")

        fun de(item: MetaPreview) = ObjetivoAccion(
            id = item.id, esSerie = item.apiType == "series" || item.apiType == "tv", nombre = item.name,
            poster = item.poster, fondo = item.backdropUrl, logo = item.logo,
            // En el Inicio puede ser «Jueves · T2 E5» o «Temporada 2», que no es para guardarlo en Mi lista: entonces, el año.
            releaseInfo = item.releaseInfo?.takeIf { CON_ANO.containsMatchIn(it) } ?: item.ficha?.ano,
            imdb = item.imdbId,
        )

        fun de(item: ContinueWatchingItem): ObjetivoAccion = when (item) {
            is ContinueWatchingItem.InProgress -> {
                val p = item.progress
                val episodio = if (p.season != null && p.episode != null) EpisodioObjetivo(p.season, p.episode, p.videoId, p.episodeTitle) else null
                ObjetivoAccion(
                    id = p.contentId, esSerie = episodio != null || p.contentType != "movie", nombre = p.name,
                    poster = p.poster, fondo = p.backdrop, logo = p.logo, releaseInfo = null,
                    episodio = episodio, enSeguirViendo = true, contenido = p.contenido,
                )
            }
            is ContinueWatchingItem.NextUp -> {
                val i = item.info
                ObjetivoAccion(
                    id = i.contentId, esSerie = true, nombre = i.name, poster = i.poster, fondo = i.backdrop, logo = i.logo,
                    releaseInfo = i.releaseInfo, episodio = EpisodioObjetivo(i.season, i.episode, i.videoId, i.episodeTitle),
                    enSeguirViendo = true, contenido = i.contenido,
                )
            }
        }
    }
}
