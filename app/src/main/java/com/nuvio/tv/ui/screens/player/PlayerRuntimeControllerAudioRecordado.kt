package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.fuentes.AudioLatino
import com.nuvio.tv.balootv.fuentes.QueEspanol
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.reproductor.IdiomaPista
import com.nuvio.tv.balootv.textos.Frases

/**
 * BalooTV: qué pista de este episodio es la que se eligió a mano en otro ([r]), o -1 si no está y deciden las reglas de siempre. El castellano
 * elegido no se cambia nunca por el latino, ni al revés: con uno solo de los dos en el fichero, la coincidencia por idioma ponía el contrario. La
 * misma regla que en Android y Windows (`PistasRecordadas.audioRecordado` de `balootv-movil`, con sus mismos casos).
 */
internal fun PlayerRuntimeController.pistaDelAudioRecordado(pistas: List<TrackInfo>, r: PlayerRuntimeController.RememberedTrackSelection): Int {
    val cual = AudioLatino.que(r.language, r.name)
    val elContrario = when (cual) {
        QueEspanol.CASTELLANO -> QueEspanol.LATINO
        QueEspanol.LATINO -> QueEspanol.CASTELLANO
        // Si la elegida no decía cuál era, se tiene por la del idioma en que se ve.
        else -> if (seVeEnLatino()) QueEspanol.CASTELLANO else QueEspanol.LATINO
    }
    fun que(i: Int) = AudioLatino.que(pistas[i].language, pistas[i].name)
    val valen = pistas.indices.filter { que(it) != elContrario }
    findStrictMatchingTrackIndex(valen.map(pistas::get), r).takeIf { it >= 0 }?.let { return valen[it] }
    val suyo = IdiomaPista.grupo(r.language) ?: return -1
    val delIdioma = valen.filter { IdiomaPista.grupo(pistas[it].language) == suyo }
    return delIdioma.firstOrNull { que(it) == cual && !pistas[it].esComentario }
        ?: delIdioma.firstOrNull { !pistas[it].esComentario }
        ?: delIdioma.firstOrNull() ?: -1
}

private fun PlayerRuntimeController.seVeEnLatino(): Boolean = when (contenidoDeLaSesion) {
    IdiomaContenido.LATINO -> true
    IdiomaContenido.VERSION_ORIGINAL -> Frases.idioma == IdiomaAplicacion.LATINO
    IdiomaContenido.CASTELLANO -> false
}

/** Si va a sonar la elegida a mano otro día o la de antes de cambiar de motor. Con una recordada que este fichero no trae, no. */
internal fun PlayerRuntimeController.sueneLaRecordada(pistas: List<TrackInfo>): Boolean {
    if (pendingEngineSwitchTrackPreference?.takeIf { it.streamUrl == currentStreamUrl }?.preference?.audio != null) return true
    return persistedTrackPreference?.audio?.let { pistaDelAudioRecordado(pistas, it) >= 0 } == true
}
