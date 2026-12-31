package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.reproductor.EleccionSubtitulos
import com.nuvio.tv.balootv.reproductor.SubtitulosAlRetroceder
import com.nuvio.tv.balootv.reproductor.SubtitulosCastellano
import com.nuvio.tv.balootv.reproductor.opcionesDeSubtitulos
import kotlinx.coroutines.flow.update

// BalooTV: al retroceder para repetir una frase, subtítulos completos en castellano hasta volver al punto de partida,
// como en tvOS. El cambio de pista va en el mismo paso que el salto, que ya recarga: no añade espera.

/** Se llama justo antes de buscar hacia atrás de [desdeMs] a [aMs]. */
internal fun PlayerRuntimeController.subtitulosAlRetroceder(desdeMs: Long, aMs: Long) {
    // Con mpv la posición tarda en llegar tras el salto y el tramo se cerraba nada más abrirse.
    if (isUsingMpvEngine()) return
    val state = _uiState.value
    val opciones = opcionesDeSubtitulos(state.subtitleTracks, state.addonSubtitles, fichero = currentFilename, contenido = contenidoDeLaSesion)
    val actual = SubtitulosCastellano.eleccion(
        opciones, state.subtitleTracks, state.selectedSubtitleTrackIndex, conAddon = state.selectedAddonSubtitle != null,
    )
    val anterior = tramoSubtitulos
    val completos = opciones.completoInterno
    val nuevo = SubtitulosAlRetroceder.alRetroceder(desdeMs, aMs, actual, hayCompletos = completos != null, tramo = anterior)
    tramoSubtitulos = nuevo
    when {
        anterior == null && nuevo != null && completos != null -> ponerPistaSubtitulos(completos.index)
        anterior != null && nuevo == null -> dejarSubtitulosComoAntes(anterior)
    }
}

/** En cada lectura de la posición: al llegar al punto de partida, se deja lo que había. */
internal fun PlayerRuntimeController.vigilarTramoSubtitulos(posicionMs: Long) {
    val tramo = tramoSubtitulos ?: return
    if (!SubtitulosAlRetroceder.terminado(posicionMs, tramo)) return
    tramoSubtitulos = null
    dejarSubtitulosComoAntes(tramo)
}

private fun PlayerRuntimeController.dejarSubtitulosComoAntes(tramo: SubtitulosAlRetroceder.Tramo) {
    val state = _uiState.value
    val forzados = opcionesDeSubtitulos(state.subtitleTracks, state.addonSubtitles, fichero = currentFilename, contenido = contenidoDeLaSesion).forzados
    if (tramo.antes == EleccionSubtitulos.FORZADOS && forzados != null) {
        ponerPistaSubtitulos(forzados.index)
    } else {
        disableSubtitles()
        _uiState.update { it.copy(selectedSubtitleTrackIndex = -1, selectedAddonSubtitle = null) }
    }
}

/**
 * Tras elegir otro audio en el panel ([indiceAudio]): con audio que no es castellano, los completos en castellano; al
 * volver al castellano, los forzados (`SubtitulosCastellano.alCambiarAudio`). No se guarda como preferencia.
 */
internal fun PlayerRuntimeController.subtitulosAlCambiarAudio(indiceAudio: Int, indiceAntes: Int) {
    val state = _uiState.value
    val pista = state.audioTracks.firstOrNull { it.index == indiceAudio } ?: return
    val textoFuente = listOfNotNull(state.currentStreamName, state.currentStreamUrl).joinToString(" / ")
    val castellano = contenidoDeLaSesion.reglas.bastanForzados(pista.language, pista.name, textoFuente, idiomaDelEnlace(), originalEnEspanol, idiomaRodado())
    // De castellano a castellano (5.1 a estéreo), o entre dos que no lo son, los subtítulos que hubiera siguen igual.
    val antes = state.audioTracks.firstOrNull { it.index == indiceAntes }
    if (antes != null && contenidoDeLaSesion.reglas.bastanForzados(antes.language, antes.name, textoFuente, idiomaDelEnlace(), originalEnEspanol, idiomaRodado()) == castellano) return
    val opciones = opcionesSubtitulos(state)
    val actual = SubtitulosCastellano.eleccion(
        opciones, state.subtitleTracks, state.selectedSubtitleTrackIndex, conAddon = state.selectedAddonSubtitle != null,
    )
    // BalooTV: sin audio castellano y aún leyendo los de fuera, los completos pueden estar por saberse.
    completosAlLeer = !castellano && leyendoSubtitulos(state)
    val nueva = SubtitulosCastellano.alCambiarAudio(castellano, actual, opciones, aMano = subtitulosAMano) ?: return
    android.util.Log.i("BalooTV/Subtitulos", "audio ${pista.language} castellano=$castellano: $actual → $nueva")
    tramoSubtitulos = null
    when (nueva) {
        EleccionSubtitulos.FORZADOS -> opciones.forzados?.let { ponerPistaSubtitulos(it.index) }
        EleccionSubtitulos.CASTELLANO -> opciones.internoParaPoner?.let { ponerPistaSubtitulos(it.index) }
            ?: opciones.completoExterno?.let { selectAddonSubtitle(it) }
        EleccionSubtitulos.DESACTIVADOS -> {
            disableSubtitles()
            _uiState.update { it.copy(selectedSubtitleTrackIndex = -1, selectedAddonSubtitle = null) }
        }
    }
}

/**
 * BalooTV: al acabar de leer los de fuera tras cambiar a un audio que no es castellano, los completos que no se
 * sabían al cambiar (con «Solo forzados» o nada puesto, y sin tocar lo elegido a mano).
 */
internal fun PlayerRuntimeController.subtitulosTrasLeerConAudio() {
    val state = _uiState.value
    val pista = state.audioTracks.firstOrNull { it.index == state.selectedAudioTrackIndex } ?: return
    val textoFuente = listOfNotNull(state.currentStreamName, state.currentStreamUrl).joinToString(" / ")
    if (contenidoDeLaSesion.reglas.bastanForzados(pista.language, pista.name, textoFuente, idiomaDelEnlace(), originalEnEspanol, idiomaRodado())) return
    val opciones = opcionesSubtitulos(state)
    val actual = SubtitulosCastellano.eleccion(
        opciones, state.subtitleTracks, state.selectedSubtitleTrackIndex, conAddon = state.selectedAddonSubtitle != null,
    )
    if (SubtitulosCastellano.alCambiarAudio(false, actual, opciones, aMano = subtitulosAMano) != EleccionSubtitulos.CASTELLANO) return
    android.util.Log.i("BalooTV/Subtitulos", "tras leer, audio ${pista.language}: $actual → CASTELLANO")
    tramoSubtitulos = null
    opciones.internoParaPoner?.let { ponerPistaSubtitulos(it.index) } ?: opciones.completoExterno?.let { selectAddonSubtitle(it) }
}

private fun PlayerRuntimeController.ponerPistaSubtitulos(indice: Int) {
    selectSubtitleTrack(indice)
    _uiState.update { it.copy(selectedSubtitleTrackIndex = indice, selectedAddonSubtitle = null) }
}
