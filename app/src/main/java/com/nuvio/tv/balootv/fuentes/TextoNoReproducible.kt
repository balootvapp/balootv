package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.Addon

/**
 * Por qué ninguna fuente admite un título (Reproducir de la ficha o de «Seguir viendo»). Lo normal en un estreno muy
 * reciente: aún no tiene ficha en IMDb, el título va con su número de TMDB y las fuentes solo buscan por IMDb.
 */
object TextoNoReproducible {

    val SIN_IMDB: String get() = Frases.fuentes.sinImdb
    val NINGUNA: String get() = Frases.fuentes.ningunaFuenteLoAdmite

    /** Al pulsar en «Seguir viendo» sin ninguna fuente, camino de la pantalla de fuentes. El mismo título que en Android y Windows. */
    val SIN_FUENTES: String get() = Frases.fuentes.faltanFuentes

    /** Al elegir en «Cambiar enlace» un enlace de torrent que nada puede servir (fuente sin la parte del servicio). */
    val ENLACE_TORRENT: String get() = Frases.fuentes.enlaceTorrent

    /** Mientras se prepara el enlace elegido en «Cambiar enlace» del reproductor. */
    val PREPARANDO: String get() = Frases.fuentes.preparandoEnlace

    fun de(videoId: String, addons: List<Addon>): String {
        val conEnlaces = addons.any { it.enabled && it.resources.any { r -> r.name == "stream" } }
        return if (conEnlaces && !videoId.startsWith("tt")) SIN_IMDB else NINGUNA
    }
}
