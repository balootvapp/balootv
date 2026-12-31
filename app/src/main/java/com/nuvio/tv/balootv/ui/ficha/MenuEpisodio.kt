package com.nuvio.tv.balootv.ui.ficha

import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.Video
import com.nuvio.tv.domain.model.WatchProgress

/**
 * El menú de mantener OK sobre un episodio. [visto] es como estaba al abrirlo: se marca lo que decía la opción aunque el servicio
 * cambie el estado con el menú abierto.
 */
data class MenuEpisodio(val video: Video, val visto: Boolean) {
    val titulo: String get() = Frases.reproductor.episodio(video.season ?: 0, video.episode ?: 0, video.title.takeIf { it.isNotBlank() })
    val opcion: String get() = if (visto) Frases.acciones.marcarComoNoVisto else Frases.acciones.marcarComoVisto

    companion object {
        /** Null si no se sabe qué episodio es: no hay nada que marcar. */
        fun de(video: Video, vistos: Set<Pair<Int, Int>>, progreso: Map<Pair<Int, Int>, WatchProgress>): MenuEpisodio? {
            val clave = (video.season ?: return null) to (video.episode ?: return null)
            return MenuEpisodio(video, estaVisto(clave, vistos, progreso))
        }

        /** Visto según el historial, o terminado según lo reproducido. */
        fun estaVisto(clave: Pair<Int, Int>, vistos: Set<Pair<Int, Int>>, progreso: Map<Pair<Int, Int>, WatchProgress>): Boolean =
            clave in vistos || progreso[clave]?.isCompleted() == true
    }
}
