package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.domain.model.Addon

/**
 * Por qué ninguna fuente admite un título (Reproducir de la ficha o de «Seguir viendo»). Lo normal en un estreno muy
 * reciente: aún no tiene ficha en IMDb, el título va con su número de TMDB y las fuentes solo buscan por IMDb.
 */
object TextoNoReproducible {

    const val SIN_IMDB = "Este título aún no tiene ficha en IMDb, necesaria para buscar enlaces. " +
        "Suele aparecer a los pocos días del estreno."
    const val NINGUNA = "Ninguna de tus fuentes admite este título."

    /** Al elegir en «Cambiar enlace» un enlace de torrent que nada puede servir (fuente sin la parte del servicio). */
    const val ENLACE_TORRENT = "La fuente de este enlace no está preparada para tu servicio (falta " +
        "{torbox}, {realdebrid}, {premiumize} o {alldebrid} en la dirección). Elige otro enlace o corrige la fuente en Ajustes."

    /** Mientras se prepara el enlace elegido en «Cambiar enlace» del reproductor. */
    const val PREPARANDO = "Preparando el enlace…"

    fun de(videoId: String, addons: List<Addon>): String {
        val conEnlaces = addons.any { it.enabled && it.resources.any { r -> r.name == "stream" } }
        return if (conEnlaces && !videoId.startsWith("tt")) SIN_IMDB else NINGUNA
    }
}
