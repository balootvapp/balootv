package com.nuvio.tv.balootv.ui

import androidx.compose.runtime.Immutable
import com.nuvio.tv.balootv.ficha.TerminaALas
import com.nuvio.tv.balootv.ficha.TextosFicha
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.iconos.conSeparadores
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.ui.screens.home.ContinueWatchingItem
import com.nuvio.tv.ui.screens.home.NextUpInfo
import java.time.LocalDate

/**
 * Lo que enseña una tarjeta de "Seguir viendo". `progreso` va de 0 a 1. `imagenes` son las
 * candidatas por orden de preferencia, sin vacías ni repetidas: si una no carga se pasa a la siguiente (la
 * miniatura de episodio de DAN DA DAN llegaba vacía y dejaba la tarjeta en negro). `fondo` es el del Inicio con la
 * tarjeta enfocada: la imagen apaisada de la serie o la película, nunca la del episodio ni el cartel.
 * El detalle sigue el contrato C7 con el móvil (casos en compartido/seguir.json); en pantalla va [corto], como en el
 * móvil: sin «Quedan», que ya lo dice la barra, y el siguiente episodio con su icono y sin barra vacía ([siguiente]).
 */
@Immutable
data class TarjetaSeguir(
    val titulo: String,
    val detalle: String,
    val imagenes: List<String>,
    val progreso: Float,
    val fondo: String? = null,
    val corto: List<Pieza> = emptyList(),
    val siguiente: Boolean = false,
) {
    val imagen: String? get() = imagenes.firstOrNull()

    companion object {
        /** C7: a medias es del 2 al 90 %, venga de donde venga el progreso. Lo usa la fila de HomeViewModel. */
        fun aMedias(p: WatchProgress): Boolean = p.isInProgress()

        /**
         * Las parejas de ids (IMDb ⇄ TMDB) que la tele ya sabe, de lo visto y de lo que está a medias, en el formato de
         * [ReglaVisto]. Las pone la aplicación al arrancar y cada vez que cambian.
         */
        @Volatile var pares: Map<String, String> = emptyMap()

        internal fun parejaSabida(pelicula: Boolean, id: String): String? = ReglaVisto.pareja(pares[ReglaVisto.clave(pelicula, id)])

        /**
         * Un mismo título no sale dos veces: la tele guarda lo suyo con el id de IMDb y lo que llega de SIMKL puede traer el
         * de TMDB (y el nombre en inglés). Son el mismo si tienen el mismo id o si uno es la pareja sabida del otro
         * ([pareja]); de una serie se queda el episodio más reciente. Si se sabe la pareja de alguno y no casa, son
         * distintos (un remake con el mismo nombre). Solo cuando no se sabe ninguna y los ids son de familias distintas
         * (uno `tmdb:`, otro no) se mira el nombre y el tipo, como último recurso.
         */
        fun sinRepetidos(
            items: List<WatchProgress>,
            pareja: (pelicula: Boolean, id: String) -> String? = ::parejaSabida,
        ): List<WatchProgress> {
            fun pelicula(p: WatchProgress) = p.contentType.equals("movie", ignoreCase = true)
            fun tmdb(p: WatchProgress) = p.contentId.startsWith("tmdb:")
            fun nombre(p: WatchProgress) = p.name.trim().lowercase()
            fun mismo(e: WatchProgress, p: WatchProgress): Boolean {
                if (pelicula(e) != pelicula(p)) return false
                if (e.contentId == p.contentId) return true
                val deE = pareja(pelicula(e), e.contentId)
                val deP = pareja(pelicula(p), p.contentId)
                if (deE != null || deP != null) return deE == p.contentId || deP == e.contentId
                return tmdb(e) != tmdb(p) && nombre(p).isNotEmpty() && nombre(e) == nombre(p)
            }
            val elegidos = ArrayList<WatchProgress>(items.size)
            for (p in items.sortedByDescending { it.lastWatched }) {
                if (elegidos.none { mismo(it, p) }) elegidos += p
            }
            return items.filter { it in elegidos }
        }

        /** Cuándo sale un episodio que aún no se ha emitido: «Se estrena el» y el día, o que no se sabe. Null si ya se puede ver. */
        private fun estreno(info: NextUpInfo, hoy: LocalDate): List<Pieza>? =
            if (info.hasAired) null else TextosFicha.fechaEpisodio(info.released, hoy) ?: listOf(Pieza.Texto(Frases.ficha.sinEmitir))

        fun de(item: ContinueWatchingItem, hoy: LocalDate = LocalDate.now()): TarjetaSeguir = when (item) {
            is ContinueWatchingItem.InProgress -> {
                val p = item.progress
                val fraccion = if (p.duration > 0) p.position.toFloat() / p.duration else (p.progressPercent ?: 0f) / 100f
                val minutos = if (p.duration > 0) TerminaALas.minutosQueda(p.position, p.duration) else null
                val queda = minutos?.let(TerminaALas::queda)
                val episodio = if (p.season != null && p.episode != null) Frases.formatos.codigoEpisodio(p.season, p.episode) else null
                val corto = listOfNotNull(episodio, minutos?.let(TerminaALas::corto)).joinToString(" · ")
                TarjetaSeguir(
                    titulo = p.name,
                    detalle = listOfNotNull(episodio, queda).joinToString(" · "),
                    corto = listOfNotNull(corto.ifEmpty { null }?.let(Pieza::Texto)),
                    imagenes = candidatas(item.episodeThumbnail, p.backdrop, item.customLandscapePoster, p.poster, item.originalPoster),
                    progreso = fraccion.coerceIn(0f, 1f),
                    fondo = candidatas(p.backdrop, item.customLandscapePoster).firstOrNull(),
                )
            }
            // La imagen del episodio que aún no se ha visto puede destripar algo: la de la serie.
            is ContinueWatchingItem.NextUp -> TarjetaSeguir(
                titulo = item.info.name,
                detalle = Frases.inicio.detalleSiguiente(item.info.season, item.info.episode),
                corto = conSeparadores(
                    listOf(Pieza.Icono(Simbolo.SIGUIENTE, Frases.inicio.siguienteEpisodio), Pieza.Texto(Frases.formatos.codigoEpisodio(item.info.season, item.info.episode))),
                    estreno(item.info, hoy).orEmpty(),
                ),
                siguiente = true,
                imagenes = candidatas(item.info.backdrop, item.customLandscapePoster, item.info.poster, item.originalPoster),
                progreso = 0f,
                fondo = candidatas(item.info.backdrop, item.customLandscapePoster).firstOrNull(),
            )
        }

        private fun candidatas(vararg urls: String?): List<String> = urls.mapNotNull { it?.trim()?.ifEmpty { null } }.distinct()
    }
}
