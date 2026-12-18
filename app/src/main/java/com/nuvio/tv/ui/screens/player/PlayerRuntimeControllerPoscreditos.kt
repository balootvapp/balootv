package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.reproductor.Poscreditos
import kotlinx.coroutines.flow.update

// BalooTV (C6): la escena poscréditos de una película. Qué se enseña lo decide balootv/reproductor/Poscreditos;
// aquí solo se lleva al estado.

/**
 * Atrás para salir de una película que según TMDB tiene escena: la primera vez, en el último 10 %, avisa en vez de
 * salir. Devuelve si ha avisado.
 */
internal fun PlayerRuntimeController.avisarPoscreditosAlSalir(): Boolean {
    val escena = _uiState.value.escenaCreditosTmdb ?: return false
    if (poscreditosAvisadoAlSalir) return false
    val posicion = currentPlaybackPositionMs() ?: return false
    if (!Poscreditos.avisarAlSalir(posicion, currentPlaybackDurationMs(), escena)) return false
    poscreditosAvisadoAlSalir = true
    _uiState.update { it.copy(avisoPoscreditosAlSalir = Poscreditos.textoAlSalir(escena)) }
    return true
}
