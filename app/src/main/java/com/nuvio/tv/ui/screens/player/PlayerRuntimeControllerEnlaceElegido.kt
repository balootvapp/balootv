package com.nuvio.tv.ui.screens.player

import kotlinx.coroutines.launch

// BalooTV: el enlace que alguien elige en la lista se recuerda para ese episodio o película, y «Continuar» sigue con él. Antes solo se
// guardaba al elegirlo antes de empezar y nadie lo leía, así que lo que la app no elige sola volvía a preguntar cada vez.

/** Con la primera imagen, que es cuando se sabe que vale y de qué episodio es. */
internal fun PlayerRuntimeController.recordarSiEsElegido() {
    if (!enlaceElegidoAMano) return
    val clave = streamCacheKey ?: return
    val url = currentStreamUrl.takeIf { it.isNotBlank() } ?: return
    val nombre = _uiState.value.currentStreamName?.takeIf { it.isNotBlank() } ?: title
    // Se leen ya: el guardado va después y para entonces puede sonar otro.
    val cabeceras = currentHeaders
    val fichero = currentFilename
    val (huella, bytes) = currentVideoHash to currentVideoSize
    val grupo = currentStreamBingeGroup
    val contenido = contenidoDeLaSesion
    val origen = origenCopia
    val (infoHash, indice) = _uiState.value.run { currentStreamInfoHash to currentStreamFileIdx }
    recordandoElegido = scope.launch {
        streamLinkCacheDataStore.save(
            contentKey = clave, url = url, streamName = nombre, headers = cabeceras, filename = fichero, videoHash = huella, videoSize = bytes,
            infoHash = infoHash, fileIdx = indice, bingeGroup = grupo, contentLanguage = contentLanguage, year = year, contenido = contenido,
            origenCopia = origen,
        )
        streamLinkCacheDataStore.recordarElegido(clave, url, contenido)
    }
}

/** No vale (no da imagen, lleva a un vídeo de aviso o se ha apartado): que «Continuar» no vuelva a él. */
internal fun PlayerRuntimeController.olvidarElegido() {
    if (!enlaceElegidoAMano) return
    enlaceElegidoAMano = false
    val clave = streamCacheKey ?: return
    val contenido = contenidoDeLaSesion
    val recordando = recordandoElegido
    scope.launch {
        // Si aún se está guardando, después: si no, quedaría recordado.
        recordando?.join()
        streamLinkCacheDataStore.olvidarElegido(clave, contenido)
    }
}
