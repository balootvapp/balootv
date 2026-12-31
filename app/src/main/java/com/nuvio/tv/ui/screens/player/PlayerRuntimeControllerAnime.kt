package com.nuvio.tv.ui.screens.player

import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.reproductor.AvisoAnime
import com.nuvio.tv.balootv.textos.Frases
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// BalooTV (spec F4 §5): el anime se ve en japonés con subtítulos en castellano (en español, buscando latino). Si no los hay, se avisa antes de
// reproducir (tablero 23): el anime arranca en pausa hasta saber qué subtítulos hay, como mucho 10 s.

private const val ESPERA_SUBTITULOS_MS = 10_000L
private const val ESPERA_LECTURA_MS = 10_000L

/** Al crear el reproductor de un anime: en pausa hasta comprobar los subtítulos (una vez por episodio). */
internal fun PlayerRuntimeController.retenerAnimeSiHaceFalta() {
    val clave = currentVideoId ?: contentId
    if (!esAnime || animeComprobadoPara == clave) return
    animeComprobadoPara = clave
    comprobandoSubsAnime = true
    userPausedManually = true
    shouldEnforceAutoplayOnFirstReady = false
    comprobacionAnimeJob?.cancel()
    comprobacionAnimeJob = scope.launch {
        delay(ESPERA_SUBTITULOS_MS)
        // Los de fuera solo cuentan como castellano leídos; si aún se leen, se espera un poco más a que acaben.
        withTimeoutOrNull(ESPERA_LECTURA_MS) { _uiState.first { !it.isLoadingAddonSubtitles && !it.leyendoSubtitulos } }
        decidirSubtitulosAnime(forzar = true)
    }
}

/** El enlace se cambia por otro sin haber visto nada: con el siguiente se vuelve a preguntar por los subtítulos. */
internal fun PlayerRuntimeController.olvidarSubtitulosAnime() {
    if (!esAnime) return
    animeComprobadoPara = null
    comprobandoSubsAnime = false
    comprobacionAnimeJob?.cancel()
    _uiState.update { it.copy(avisoAnimeSinSubs = null) }
}

/** Se llama cada vez que cambian las pistas o llegan los subtítulos externos. */
internal fun PlayerRuntimeController.decidirSubtitulosAnime(forzar: Boolean) {
    if (!comprobandoSubsAnime) return
    val state = _uiState.value
    // Con de fuera aún por leer, solo se decide si ya hay castellano (si no, al acabar de leer o por tiempo).
    // Uno que no se pudo bajar sigue «por leer»: al acabar la lectura se decide igual (ver `alAcabarDeLeer`).
    val porLeer = com.nuvio.tv.balootv.reproductor.OrdenSubtitulos
        .porLeer(state.addonSubtitles, state.lecturasSubtitulos, currentFilename, state.installedSubtitleAddonOrder, contenidoDeLaSesion).isNotEmpty()
    val listo = hasScannedTextTracksOnce && !state.isLoadingAddonSubtitles &&
        (!porLeer || opcionesSubtitulos(state).hayCastellano)
    if (!listo && !forzar) return
    comprobandoSubsAnime = false
    comprobacionAnimeJob?.cancel()
    // Con «Audio del anime» en doblado, al empezar suena el doblaje que se busca si el vídeo lo trae.
    val pistaDoblada = com.nuvio.tv.balootv.reproductor.PistaAnime.inicial(
        state.audioTracks, com.nuvio.tv.balootv.fuentes.PreferenciasAparato.actual.audioAnime,
        // La descripción lleva las banderas del audio: sin ella no se ve un latino marcado solo con 🇲🇽.
        textoDelEnlace(), state.selectedAudioTrackIndex, contenidoDeLaSesion,
    )
    if (pistaDoblada != null) {
        selectAudioTrack(pistaDoblada)
        _uiState.update { it.copy(selectedAudioTrackIndex = pistaDoblada) }
    }
    // Un doblaje elegido en «Cambiar enlace» no necesita subtítulos: nada de aviso. Tampoco el de reserva.
    val audio = selectedAudioTrackForSubtitleMatching(_uiState.value)
    val reglas = contenidoDeLaSesion.reglas
    val audioEnEspanol = audio != null && com.nuvio.tv.balootv.reproductor.IdiomaPista.grupo(audio.language) == "es" &&
        (reglas.esAudio(audio.language, audio.name, currentFilename) || reglas.seOfreceSiNoHay(audio.language, audio.name))
    // En versión original, el del idioma de los subtítulos.
    val sobran = audio != null && !reglas.soloPistasEnEspanol && reglas.bastanForzados(audio.language, audio.name, null, idiomaOriginal = idiomaRodado())
    if (audioEnEspanol || sobran || opcionesSubtitulos(state).hayCastellano) {
        reanudarAnime()
        return
    }
    val temporada = state.currentSeason
    val episodio = state.currentEpisode
    val esEpisodio = temporada != null && episodio != null
    val cabecera = if (temporada != null && episodio != null) {
        "${state.contentName ?: state.title} · ${Frases.formatos.codigoEpisodio(temporada, episodio)}"
    } else {
        state.title
    }
    _uiState.update { it.copy(avisoAnimeSinSubs = AvisoAnime.de(cabecera, esEpisodio), showControls = false) }
}

/** Todo lo que se sabe del enlace que suena, con las banderas de su descripción. */
internal fun PlayerRuntimeController.textoDelEnlace(): String =
    listOfNotNull(currentFilename, streamName, currentStreamDescription).joinToString(" / ")

/** El último enlace leído: la pantalla lo pregunta cada vez que pinta el panel de audio. */
private var ultimoLeido: Triple<com.nuvio.tv.balootv.fuentes.ReglasContenido, String, com.nuvio.tv.balootv.fuentes.Idioma?>? = null

/**
 * [idiomaDelEnlace] en anime, que el motor no apunta: por su nombre, si estas reglas lo cuentan. Con una pista sin idioma no
 * se da por hecho nada, porque suele ser la japonesa.
 */
internal fun PlayerRuntimeController.idiomaDelAnime(): com.nuvio.tv.balootv.fuentes.Idioma? {
    val reglas = contenidoDeLaSesion.reglas
    val texto = textoDelEnlace()
    val leido = ultimoLeido?.takeIf { it.first === reglas && it.second == texto }
        ?: Triple(reglas, texto, reglas.idiomaEnlaceAnime(texto)).also { ultimoLeido = it }
    val sinIdioma = _uiState.value.audioTracks.any { com.nuvio.tv.balootv.reproductor.IdiomaPista.grupo(it.language) == null }
    return if (leido.third != null && sinIdioma) com.nuvio.tv.balootv.fuentes.Idioma.DUDOSO else leido.third
}

internal fun PlayerRuntimeController.animeSinSubtitulos() {
    disableSubtitles()
    autoSubtitleSelected = true
    _uiState.update { it.copy(avisoAnimeSinSubs = null, selectedSubtitleTrackIndex = -1, selectedAddonSubtitle = null) }
    reanudarAnime()
}

private fun PlayerRuntimeController.reanudarAnime() {
    // Con un error en pantalla no hay nada que reanudar; «Reintentar» lo pone en marcha.
    if (_uiState.value.error != null) return
    userPausedManually = false
    if (isUsingMpvEngine()) setPlaybackPaused(false) else _exoPlayer?.play()
}
