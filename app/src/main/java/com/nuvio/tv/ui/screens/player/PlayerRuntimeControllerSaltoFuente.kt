package com.nuvio.tv.ui.screens.player

import android.os.SystemClock
import com.nuvio.tv.balootv.fuentes.Candidato
import com.nuvio.tv.balootv.fuentes.LineasFuente
import com.nuvio.tv.balootv.fuentes.Puntuado
import com.nuvio.tv.balootv.fuentes.Veredicto
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.reproductor.SaltoFuente
import com.nuvio.tv.balootv.reproductor.SondeoEnlace
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.domain.model.AddonStreams
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// BalooTV (spec F4 §3): si la fuente falla al abrir o se corta al principio, se prueba sola la siguiente buena
// con un aviso discreto, sin volver a la lista.

private const val AVISO_MS = 5_000L
private const val BUSQUEDA_MS = 20_000L
/** Lo que un salto espera al sondeo del enlace que acaba de fallar, si aún no ha contestado. */
private const val ESPERA_SONDEO_MS = 1_500L
private const val TAG_SALTO = "BalooTV/Salto"

internal val PlayerRuntimeController.modoBalooTV: Boolean
    get() = streamAutoPlayModeSetting == StreamAutoPlayMode.BALOOTV

/** Al empezar a cargar una fuente: si a los 20 s no hay imagen, se salta. El reloj solo se reinicia con otra URL. */
internal fun PlayerRuntimeController.vigilarPrimeraImagen(url: String) {
    if (urlPrimeraImagen != url) {
        urlPrimeraImagen = url
        primeraImagenEnMs = 0L
        dvReintentadaPorHevc = null
        vigilanteAtascos.olvidar()
    }
    decodificadorVideo = null
    vigilanciaImagenJob?.cancel()
    vigilarArranque(url)
    sondearEnlace(url)
    // El modo se mira al cumplirse el plazo: al abrir el reproductor los ajustes pueden no haber llegado aún.
    vigilanciaImagenJob = scope.launch {
        delay(SaltoFuente.SIN_IMAGEN_MS)
        if (!modoBalooTV) return@launch
        android.util.Log.i(TAG_SALTO, "sin imagen a los ${SaltoFuente.SIN_IMAGEN_MS / 1000} s: primeraImagen=$hasRenderedFirstFrame pausa=$userPausedManually")
        if (hasRenderedFirstFrame || userPausedManually) return@launch
        // Un Dolby Vision 8 con datos cargados se prueba antes por HEVC con la misma fuente.
        if (reintentarDolbyVisionPorHevc(url, plazoAgotado = true, desdeArranque = false)) return@launch
        intentarSaltoDeFuente(mensajeError = null, fallo = SaltoFuente.fallo(null, hayRed()))
    }
}

/**
 * A la vez que el reproductor empieza a abrir el enlace, se le pide un byte ([SondeoEnlace]). Si está
 * muerto sin duda (no existe, no conecta en 2,5 s, 404/410), se salta ya a la siguiente fuente con los topes de siempre,
 * en vez de esperar a los reintentos del reproductor o a los 20 s sin imagen. Si no se sabe (lento, la cuenta, 5xx), se
 * sondea además la siguiente que se elegiría, para no saltar a otra muerta; si contesta, nada más: así no se llama de
 * más a los servicios. Una vez por enlace; nunca los enlaces locales.
 */
internal fun PlayerRuntimeController.sondearEnlace(url: String) {
    if (urlSondeada == url) return
    urlSondeada = url
    sondeoEnlaceJob?.cancel()
    veredictoSondeo?.cancel()
    veredictoSondeo = null
    if (com.nuvio.tv.balootv.medida.FuenteCaida.sinSondeo || PlayerMediaSourceFactory.isLoopbackUrl(url)) return
    val cabeceras = currentHeaders
    // Muchas fuentes no dan el tamaño como dato, solo escrito en la descripción del enlace.
    val anunciado = currentVideoSize ?: com.nuvio.tv.core.debrid.StreamTextSizeParser.sizeBytesFromText(currentStreamDescription)
    val pendiente = kotlinx.coroutines.CompletableDeferred<SondeoEnlace.Veredicto>()
    veredictoSondeo = pendiente
    sondeoEnlaceJob = scope.launch {
        val inicio = SystemClock.elapsedRealtime()
        val veredicto = withContext(Dispatchers.IO) { SondeoEnlace.sondear(url, cabeceras, anunciado) }
        android.util.Log.i(TAG_SALTO, "sondeo: $veredicto en ${SystemClock.elapsedRealtime() - inicio} ms")
        val red = hayInternetValidada()
        if (red) descartarSiNoSirve(url, veredicto)
        pendiente.complete(veredicto)
        val accion = SondeoEnlace.accion(
            veredicto,
            sigueSiendoElActual = currentStreamUrl == url && url !in fuentesFallidas,
            yaAtendido = saltoFuenteJob?.isActive == true || debridResolveJob?.isActive == true,
            primeraImagen = hasRenderedFirstFrame,
            modoBalooTV = modoBalooTV,
            hayRed = red,
        )
        when (accion) {
            // Eligiendo a mano no se salta, y el reproductor puede haberse rendido antes: el error se cambia por lo que pasa.
            SondeoEnlace.Accion.NADA -> if (veredicto == SondeoEnlace.Veredicto.NO_ES_VIDEO && red && currentStreamUrl == url) {
                mensajeSinVideo()?.let { sinVideo ->
                    _uiState.update { if (it.error == null) it else it.copy(error = sinVideo, showSwitchToMpvErrorAction = false) }
                }
            }
            SondeoEnlace.Accion.SALTAR -> {
                // Los reintentos del reproductor ya no sirven: el enlace no existe o no conecta.
                errorRetryJob?.cancel()
                val sinVideo = veredicto == SondeoEnlace.Veredicto.NO_ES_VIDEO
                val saltado = intentarSaltoDeFuente(
                    mensajeError = com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA,
                    motivo = if (sinVideo) Frases.reproductor.enlaceSinVideo else Frases.reproductor.enlaceNoResponde,
                )
                if (saltado || sinVideo) runCatching { _exoPlayer?.stop() }
                // Sin más saltos, el reproductor diría que la tele no puede abrirlo: lo que pasa es que no hay vídeo.
                if (!saltado && sinVideo) {
                    vigilanciaImagenJob?.cancel()
                    vigilanciaArranqueJob?.cancel()
                    cancelNextEpisodeAutoPlayOnFatalError()
                    _uiState.update {
                        it.copy(
                            error = mensajeSinVideo() ?: com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA,
                            avisoFuente = null,
                            showSwitchToMpvErrorAction = false,
                            showLoadingOverlay = false,
                            showPauseOverlay = false,
                            isBuffering = false,
                        )
                    }
                }
            }
            SondeoEnlace.Accion.SONDEAR_SIGUIENTE -> {
                val siguiente = buscarFuenteSiguiente(soloCache = true, ademas = setOf(url))?.candidato?.stream ?: return@launch
                val urlSiguiente = siguiente.url ?: return@launch
                if (PlayerMediaSourceFactory.isLoopbackUrl(urlSiguiente)) return@launch
                // Si mientras tanto ya hay imagen (o se cambió de enlace), no se llama a la siguiente para nada.
                if (currentStreamUrl != url || hasRenderedFirstFrame) return@launch
                val cabecerasSiguiente = siguiente.behaviorHints?.proxyHeaders?.request.orEmpty()
                val deLaSiguiente = withContext(Dispatchers.IO) {
                    SondeoEnlace.sondear(urlSiguiente, cabecerasSiguiente, com.nuvio.tv.core.debrid.StreamTextSizeParser.effectiveSizeBytes(siguiente))
                }
                android.util.Log.i(TAG_SALTO, "sondeo de la siguiente: $deLaSiguiente")
                if (hayInternetValidada()) descartarSiNoSirve(urlSiguiente, deLaSiguiente)
            }
        }
    }
}

private fun PlayerRuntimeController.descartarSiNoSirve(url: String, veredicto: SondeoEnlace.Veredicto) {
    if (veredicto != SondeoEnlace.Veredicto.MUERTO && veredicto != SondeoEnlace.Veredicto.NO_ES_VIDEO) return
    enlacesMuertos += url
    if (veredicto == SondeoEnlace.Veredicto.NO_ES_VIDEO) enlacesSinVideo += url
}

/** Lo que se dice al final si todo lo que ha fallado en esta tanda contestó con algo que no es el vídeo; si no, null. */
internal fun PlayerRuntimeController.mensajeSinVideo(): String? =
    com.nuvio.tv.balootv.errores.ErrorReproductor.ENLACES_SIN_VIDEO.takeIf {
        SaltoFuente.todosSinVideo(currentStreamUrl, fuentesFallidas, synchronized(enlacesSinVideo) { enlacesSinVideo.toSet() })
    }

/**
 * Dolby Vision 8 sin imagen con su decodificador (ver [com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen]): se
 * vuelve a abrir la misma fuente desde el mismo punto por HEVC, sin salto ni fallo apuntado. true si se reintenta o
 * se salta. Si ya se reintentó y por HEVC sigue sin imagen con datos cargados, se salta de fuente sin esperar al plazo
 * general; si no se puede saltar, o aún no hay datos, se olvida la prueba y sigue lo de siempre (false).
 */
internal fun PlayerRuntimeController.reintentarDolbyVisionPorHevc(url: String, plazoAgotado: Boolean, desdeArranque: Boolean): Boolean {
    if (currentStreamUrl != url) return false
    val memoria = com.nuvio.tv.balootv.reproductor.MemoriaDolbyVision.deLaApp(context)
    val clave = com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.clave(currentVideoTrackCodecs, currentVideoTrackWidth, currentVideoTrackHeight)
    val decodificador = decodificadorVideo
    val player = _exoPlayer
    val msConDatos = if (dvDatosDesdeMs == 0L) -1L else SystemClock.elapsedRealtime() - dvDatosDesdeMs
    val yaReintentada = dvReintentadaPorHevc == url
    val veredicto = com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.evaluar(
        clave = clave,
        decodificadorDv = decodificador != null && esDecodificadorDolbyVision(decodificador),
        yaReintentada = yaReintentada,
        primeraImagen = hasRenderedFirstFrame,
        hayError = _uiState.value.error != null || player?.playerError != null,
        msConDatos = msConDatos,
        plazoAgotado = plazoAgotado,
    )
    // Por HEVC tampoco: se salta ya, una sola vez (la prueba se olvida al saltar). Si no se puede saltar, sigue lo de siempre.
    if (veredicto == com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.Veredicto.SALTAR && memoria.enPrueba != null) {
        android.util.Log.i(
            TAG_DOLBY_VISION,
            "por HEVC tampoco hay imagen (${memoria.enPrueba}, ${msConDatos / 1000} s con datos cargados): no se recuerda y se salta ya"
        )
        memoria.descartar()
        return intentarSaltoDeFuente(mensajeError = null, fallo = SaltoFuente.fallo(null, hayRed()))
    }
    if (veredicto != com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.Veredicto.REINTENTAR_HEVC) {
        if (plazoAgotado && yaReintentada && !hasRenderedFirstFrame && memoria.enPrueba != null) {
            android.util.Log.i(TAG_DOLBY_VISION, "por HEVC tampoco hay imagen (${memoria.enPrueba}): no se recuerda y sigue el salto de siempre")
            memoria.descartar()
        }
        return false
    }
    val posicion = player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    android.util.Log.i(
        TAG_DOLBY_VISION,
        "sin imagen con el decodificador de Dolby Vision $decodificador ($clave, ${msConDatos.coerceAtLeast(0L) / 1000} s con datos " +
            "cargados): se reintenta la misma fuente por HEVC desde ${posicion / 1000} s, sin saltar de fuente"
    )
    dvReintentadaPorHevc = url
    memoria.probar(clave!!)
    // El vigilante que no llama se para; el que llama termina solo. Al volver a abrir se ponen los dos en marcha.
    if (desdeArranque) vigilanciaImagenJob?.cancel() else vigilanciaArranqueJob?.cancel()
    scheduleDeferredPlayerReinitialize(fromPositionMs = posicion)
    return true
}

/**
 * Una fuente con vídeo cargado que no arranca y no da error se trata como una fuente que falla: se apunta en el
 * registro de fallos y se salta a la siguiente con los topes de siempre; si no se puede saltar, se dice que falla
 * para elegir otra, en vez de quedarse en «Iniciando transmisión…». Reloj real, no animaciones.
 */
internal fun PlayerRuntimeController.vigilarArranque(url: String) {
    vigilanciaArranqueJob?.cancel()
    dvDatosDesdeMs = 0L
    vigilanciaArranqueJob = scope.launch {
        val inicio = SystemClock.elapsedRealtime()
        while (true) {
            delay(com.nuvio.tv.balootv.reproductor.ArranqueAtascado.SONDEO_MS)
            if (currentStreamUrl != url) return@launch
            val transcurrido = SystemClock.elapsedRealtime() - inicio
            // Sin ExoPlayer (el otro motor, o reconstruyéndose) no hay nada que medir.
            val player = _exoPlayer
            if (player == null) {
                if (transcurrido >= com.nuvio.tv.balootv.reproductor.ArranqueAtascado.TOPE_MS) return@launch
                continue
            }
            val posicion = player.currentPosition.coerceAtLeast(0L)
            val cargado = (player.bufferedPosition - posicion).coerceAtLeast(0L)
            val pistas = player.currentTracks
            // Con las pistas ya leídas y ninguna de vídeo, no hay imagen que esperar.
            val sinVideo = !pistas.isEmpty && !pistas.containsType(androidx.media3.common.C.TRACK_TYPE_VIDEO)
            if (dvDatosDesdeMs == 0L && cargado >= com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.CARGADO_MIN_MS) {
                dvDatosDesdeMs = SystemClock.elapsedRealtime()
            }
            if (!sinVideo && reintentarDolbyVisionPorHevc(url, plazoAgotado = false, desdeArranque = true)) return@launch
            val veredicto = com.nuvio.tv.balootv.reproductor.ArranqueAtascado.evaluar(
                transcurridoMs = transcurrido,
                primeraImagen = hasRenderedFirstFrame || sinVideo,
                cargadoMs = cargado,
                hayError = _uiState.value.error != null || player.playerError != null,
            )
            when (veredicto) {
                com.nuvio.tv.balootv.reproductor.ArranqueAtascado.Veredicto.ESPERAR -> continue
                com.nuvio.tv.balootv.reproductor.ArranqueAtascado.Veredicto.DEJAR -> return@launch
                com.nuvio.tv.balootv.reproductor.ArranqueAtascado.Veredicto.ATASCADO -> {
                    atenderArranqueAtascado(transcurrido, cargado, posicion)
                    return@launch
                }
            }
        }
    }
}

private fun PlayerRuntimeController.atenderArranqueAtascado(transcurridoMs: Long, cargadoMs: Long, posicionMs: Long) {
    if (reintentarDolbyVisionPorHevc(currentStreamUrl, plazoAgotado = true, desdeArranque = true)) return
    val nombre = _uiState.value.currentStreamName ?: streamName ?: currentFilename ?: "?"
    val detalle = "no arranca a los ${transcurridoMs / 1000} s con ${cargadoMs / 1000} s cargados " +
        "(posición ${posicionMs / 1000} s, imagen=$hasRenderedFirstFrame, vídeo=${currentVideoTrackCodecs ?: "?"} " +
        "${currentVideoTrackWidth}x$currentVideoTrackHeight) · $nombre"
    android.util.Log.w(TAG_SALTO, "ARRANQUE_ATASCADO: $detalle")
    com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ARRANQUE", detalle)
    val saltado = intentarSaltoDeFuente(
        mensajeError = com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA,
        motivo = Frases.reproductor.enlaceNoArranca,
    )
    if (!saltado) decirQueLaFuenteFalla()
}

/**
 * La imagen sigue parada en el mismo sitio después de recrear el reproductor: se pasa al siguiente enlace, que sigue donde iba este. Si no
 * se puede, se dice que falla. No se prueba a quitar el sonido, porque la película se quedaría muda sin saber si la culpa es suya.
 */
internal fun PlayerRuntimeController.atenderAtascoSinRemedio(posicionMs: Long, cargadoMs: Long) {
    val nombre = _uiState.value.currentStreamName ?: streamName ?: currentFilename ?: "?"
    val detalle = "sigue quieta en ${posicionMs / 1000} s con ${cargadoMs / 1000} s cargados tras recrear el reproductor · $nombre"
    android.util.Log.w(TAG_SALTO, "ATASCO: $detalle")
    com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ATASCO", detalle)
    // Puede pasar a mitad de la película: cuenta como recién empezada, y el tope de saltos sigue valiendo.
    primeraImagenEnMs = 0L
    if (intentarSaltoDeFuente(mensajeError = com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA)) {
        runCatching { _exoPlayer?.stop() }
    } else {
        decirQueLaFuenteFalla()
    }
}

/** No hay más saltos: se para y se dice, para que se elija otra. */
private fun PlayerRuntimeController.decirQueLaFuenteFalla() {
    vigilanciaImagenJob?.cancel()
    runCatching { _exoPlayer?.stop() }
    cancelNextEpisodeAutoPlayOnFatalError()
    _uiState.update {
        it.copy(
            error = com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA,
            avisoFuente = null,
            showSwitchToMpvErrorAction = false,
            showLoadingOverlay = false,
            showPauseOverlay = false,
            isBuffering = false,
        )
    }
}

internal fun PlayerRuntimeController.anotarPrimeraImagen() {
    vigilanciaImagenJob?.cancel()
    // El reintento por HEVC de un Dolby Vision que no daba imagen ha funcionado: se recuerda para ir directo la próxima vez.
    val memoria = com.nuvio.tv.balootv.reproductor.MemoriaDolbyVision.deLaApp(context)
    val enPrueba = memoria.enPrueba
    val porHevc = decodificadorVideo?.let { !esDecodificadorDolbyVision(it) } == true
    if (enPrueba != null && dvReintentadaPorHevc == currentStreamUrl && porHevc) {
        val nueva = memoria.confirmar(enPrueba)
        android.util.Log.i(TAG_DOLBY_VISION, "por HEVC sí hay imagen (${decodificadorVideo}): ${if (nueva) "se recuerda" else "ya se recordaba"} $enPrueba para ir directo por HEVC")
    }
    if (primeraImagenEnMs == 0L) primeraImagenEnMs = SystemClock.elapsedRealtime()
    // La fuente ya da imagen: termina la tanda de pruebas y el minuto vuelve a contar desde el próximo salto.
    primerSaltoEnMs = 0L
    anotarQueSuena()
}

/** El servicio no tiene preparado el enlace puesto: su fila de «Cambiar enlace» lo dice, y no que se está reproduciendo. */
private fun PlayerRuntimeController.anotarSinPreparar() {
    enlacesSinPreparar = enlacesSinPreparar + currentStreamUrl
    _uiState.update { it.copy(lineasFuente = it.lineasFuente?.let { l -> LineasFuente.sinPreparar(l, enlacesSinPreparar) }) }
}

/** El enlace puesto ya da imagen: si constaba como no preparado, deja de decirlo. */
internal fun PlayerRuntimeController.anotarQueSuena() {
    val url = currentStreamUrl
    if (url !in enlacesSinPreparar) return
    enlacesSinPreparar = enlacesSinPreparar - url
    _uiState.update { it.copy(lineasFuente = it.lineasFuente?.let { l -> LineasFuente.yaSuena(l, url) }) }
}

/** Al cambiar de episodio las fuentes fallidas y los saltos vuelven a cero. */
internal fun PlayerRuntimeController.reiniciarSaltosDeFuente() {
    fuentesFallidas.clear()
    saltosFuente = 0
    primerSaltoEnMs = 0L
    serviciosCaidos.clear()
    urlFalloCuenta = null
    huboEnlacePreparando = false
    enlacesMuertos.clear()
    enlacesSinVideo.clear()
    urlSondeada = null
}

/** Qué ha fallado en [error] del reproductor: la cuenta del servicio (401, 403…), la red o la fuente. */
internal fun PlayerRuntimeController.falloDe(error: Throwable?): SaltoFuente.Fallo {
    var c: Throwable? = error
    var codigo: Int? = null
    while (c != null && codigo == null) {
        codigo = (c as? androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException)?.responseCode
        c = c.cause
    }
    return SaltoFuente.fallo(codigo, hayRed())
}

internal fun PlayerRuntimeController.hayRed(): Boolean = runCatching {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
    val red = cm?.activeNetwork?.let(cm::getNetworkCapabilities)
    red?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}.getOrDefault(true)

/** Para el sondeo: un wifi conectado a un router sin salida no cuenta como red (un DNS que falla ahí no es un enlace muerto). */
internal fun PlayerRuntimeController.hayInternetValidada(): Boolean = runCatching {
    val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
    val red = cm?.activeNetwork?.let(cm::getNetworkCapabilities)
    red?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
}.getOrDefault(true)

/**
 * Sin internet no hay nada que reintentar ni otro motor que probar: se dice al momento, con el aviso de la app, en vez
 * de esperar ~30 s a que el reproductor se rinda y enseñe la excepción (visto con «Continuar»).
 * true si no hay red y ya se ha dicho; los enlaces locales (`127.0.0.1`) no necesitan red.
 */
internal fun PlayerRuntimeController.avisarSiNoHayRed(url: String = currentStreamUrl): Boolean {
    if (PlayerMediaSourceFactory.isLoopbackUrl(url) || hayRed()) return false
    android.util.Log.i(TAG_SALTO, "sin red: se avisa sin esperar al reproductor")
    vigilanciaImagenJob?.cancel()
    errorRetryJob?.cancel()
    runCatching { _exoPlayer?.stop() }
    cancelNextEpisodeAutoPlayOnFatalError()
    _uiState.update {
        it.copy(
            error = com.nuvio.tv.balootv.errores.MensajesError.SIN_RED.texto,
            avisoFuente = null,
            showSwitchToMpvErrorAction = false,
            showLoadingOverlay = false,
            showPauseOverlay = false,
            isBuffering = false,
            playbackEnded = false,
            postPlayMode = null,
        )
    }
    return true
}

/**
 * true si se encarga BalooTV (busca o prueba otra fuente); false para seguir con el error de siempre.
 * Sin otra fuente buena, muestra [mensajeError] como el reproductor de siempre. [fallo] dice si fue la cuenta
 * (se salta el servicio entero) o la red (no se salta).
 */
internal fun PlayerRuntimeController.intentarSaltoDeFuente(
    mensajeError: String?,
    motivo: String = Frases.reproductor.enlaceNoFunciona,
    fallo: SaltoFuente.Fallo = SaltoFuente.Fallo.FUENTE,
): Boolean {
    if (saltoFuenteJob?.isActive == true) return true
    if (!hasRenderedFirstFrame && fallo == SaltoFuente.Fallo.FUENTE) olvidarElegido()
    val ahora = SystemClock.elapsedRealtime()
    val enSesion = if (primeraImagenEnMs == 0L) 0L else ahora - primeraImagenEnMs
    val probando = if (primerSaltoEnMs == 0L) 0L else ahora - primerSaltoEnMs
    if (!SaltoFuente.debeSaltar(enSesion, saltosFuente, modoBalooTV, probando, fallo)) {
        android.util.Log.i(TAG_SALTO, "no se salta: enSesion=${enSesion}ms saltos=$saltosFuente probando=${probando}ms fallo=$fallo modoBalooTV=$modoBalooTV")
        return false
    }
    if (primerSaltoEnMs == 0L) primerSaltoEnMs = ahora
    saltosFuente++
    fuentesFallidas += currentStreamUrl
    if (fallo == SaltoFuente.Fallo.CUENTA) urlFalloCuenta = currentStreamUrl
    vigilanciaImagenJob?.cancel()
    // El reproductor puede rendirse con un fichero de unos KB antes de que el sondeo diga que no es el vídeo.
    val sondeo = veredictoSondeo?.takeIf { urlSondeada == currentStreamUrl }
    saltoFuenteJob = scope.launch {
        if (sondeo?.isActive == true && !hasRenderedFirstFrame) withTimeoutOrNull(ESPERA_SONDEO_MS) { sondeo.join() }
        val siguiente = buscarFuenteSiguiente()
        val stream = siguiente?.candidato?.stream
        android.util.Log.i(TAG_SALTO, "salto ${saltosFuente}: ${if (stream == null) "sin otra fuente" else LineasFuente.de(siguiente, contenido = contenidoDeLaSesion).principal}")
        if (siguiente == null || stream == null) {
            _uiState.update {
                it.copy(
                    error = when {
                        com.nuvio.tv.balootv.errores.ErrorReproductor.esBloqueo(mensajeError) -> mensajeError
                        huboEnlacePreparando -> com.nuvio.tv.balootv.cuenta.BloqueoServicio.PREPARANDO
                        else -> mensajeSinVideo() ?: mensajeError ?: com.nuvio.tv.balootv.errores.ErrorReproductor.sinOtraFuente(originalEnEspanol)
                    },
                    avisoFuente = null,
                    showLoadingOverlay = false,
                    showPauseOverlay = false
                )
            }
            return@launch
        }
        val aviso = Frases.reproductor.probandoElSiguiente(motivo, LineasFuente.de(siguiente, contenido = contenidoDeLaSesion).principal)
        _uiState.update { it.copy(error = null) }
        // El aviso se quita aparte: si el salto siguiera «activo» mientras se ve, el fallo del enlace nuevo (un vídeo
        // de aviso llega en un segundo) se daba por atendido y la tele se quedaba en «Iniciando transmisión».
        avisarUnRato(aviso)
        switchToSourceStream(stream)
    }
    return true
}

/**
 * El enlace ha llevado a un vídeo de aviso de la fuente en vez de a la película: se salta ese enlace, como uno roto.
 * AllDebrid bloquea fuente por fuente, así que los enlaces de otra fuente ya autorizada siguen valiendo. Si no queda
 * nada, con el bloqueo se dice qué hacer.
 */
internal fun PlayerRuntimeController.atenderVideoDeAviso(aviso: com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso) {
    android.util.Log.i(TAG_SALTO, "vídeo de aviso de la fuente: $aviso")
    _exoPlayer?.stop()
    olvidarElegido()
    if (aviso == com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.PREPARANDO) {
        huboEnlacePreparando = true
        anotarSinPreparar()
    }
    val mensaje = when (aviso) {
        com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.BLOQUEO -> com.nuvio.tv.balootv.cuenta.BloqueoServicio.AVISO
        com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.PREPARANDO -> com.nuvio.tv.balootv.cuenta.BloqueoServicio.PREPARANDO
        // Si antes uno «aún no estaba listo», reintentar es lo que sirve: se dice eso y no «elige otra».
        com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.FALLO ->
            if (huboEnlacePreparando) com.nuvio.tv.balootv.cuenta.BloqueoServicio.PREPARANDO
            else com.nuvio.tv.balootv.errores.ErrorReproductor.FUENTE_FALLA
    }
    val saltado = intentarSaltoDeFuente(
        mensajeError = mensaje,
        motivo = when (aviso) {
            com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.BLOQUEO -> Frases.reproductor.allDebridPideAutorizacion
            com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.PREPARANDO -> Frases.reproductor.enlaceNoListo
            com.nuvio.tv.balootv.cuenta.BloqueoServicio.Aviso.FALLO -> Frases.reproductor.enlaceNoFunciona
        },
        fallo = SaltoFuente.Fallo.FUENTE,
    )
    if (!saltado) {
        vigilanciaImagenJob?.cancel()
        _uiState.update {
            it.copy(
                error = mensaje,
                avisoFuente = null,
                showLoadingOverlay = false,
                showPauseOverlay = false,
            )
        }
    }
}

/**
 * La siguiente fuente buena, sin las que han fallado ni las que el sondeo dio por muertas. [soloCache]: sin buscar de
 * nuevo ni apuntar nada (para sondearla antes de hacer falta); [ademas], URLs que tampoco valen (la que suena).
 */
private suspend fun PlayerRuntimeController.buscarFuenteSiguiente(
    soloCache: Boolean = false,
    ademas: Set<String> = emptySet(),
): Puntuado? {
    val request = currentSourceStreamsRequestForBalooTV() ?: return null
    val enCache = streamRepository.getCachedStreamsFromAllAddons(
        request.type, request.videoId, request.season, request.episode
    )
    if (soloCache && enCache == null) return null
    val grupos: List<AddonStreams> = enCache ?: withTimeoutOrNull(BUSQUEDA_MS) {
        streamRepository.getStreamsFromAllAddons(request.type, request.videoId, request.season, request.episode)
            .filterIsInstance<NetworkResult.Success<List<AddonStreams>>>()
            .toList()
            .lastOrNull()
            ?.data
    } ?: return null
    val peticion = proveedorTitulosTmdb.repositorio.peticion(
        imdbId = com.nuvio.tv.balootv.fuentes.TitulosTmdbRepositorio.idDe(contentId ?: request.videoId),
        esSerie = request.season != null,
        anio = year?.take(4)?.toIntOrNull(),
        temporada = request.season,
        episodio = request.episode
    )
    // Los conjuntos se copian aquí, en el hilo que los escribe; el cálculo va aparte.
    val fallidas = fuentesFallidas.toSet() + synchronized(enlacesMuertos) { enlacesMuertos.toSet() } + ademas
    val caidos = serviciosCaidos.toSet()
    val urlCuenta = if (soloCache) null else urlFalloCuenta.also { urlFalloCuenta = null }
    val (siguiente, servicioCaido) = withContext(Dispatchers.Default) {
        val candidatos = grupos.flatMap { it.streams }.map(Candidato::desde)
        val nuevo = urlCuenta?.let { SaltoFuente.servicioDe(candidatos, it) }
        SaltoFuente.siguiente(candidatos, peticion, fallidas, caidos + listOfNotNull(nuevo), pref = com.nuvio.tv.balootv.fuentes.PreferenciasAparato.con(contenidoDeLaSesion)) to nuevo
    }
    servicioCaido?.let { serviciosCaidos += it }
    return siguiente
}

/** Líneas del motor para el panel "Cambiar enlace" del reproductor (en cualquier modo de elegir fuente). */
internal suspend fun PlayerRuntimeController.actualizarLineasFuente(enlaces: List<com.nuvio.tv.domain.model.Stream>) {
    val request = currentSourceStreamsRequestForBalooTV() ?: return
    val lineas = lineasDe(enlaces, request.videoId, request.season, request.episode)
    _uiState.update { it.copy(lineasFuente = LineasFuente.sinPreparar(lineas, enlacesSinPreparar)) }
}

/** Las del episodio al que se pasa, para elegir su enlace en el mismo panel. Si entretanto se ha pedido otro, no se ponen. */
internal suspend fun PlayerRuntimeController.actualizarLineasEpisodio(enlaces: List<com.nuvio.tv.domain.model.Stream>, videoId: String, temporada: Int?, episodio: Int?) {
    val lineas = lineasDe(enlaces, videoId, temporada, episodio)
    _uiState.update { if (it.episodeStreamsForVideoId == videoId) it.copy(lineasEpisodio = LineasFuente.sinPreparar(lineas, enlacesSinPreparar)) else it }
}

private suspend fun PlayerRuntimeController.lineasDe(
    enlaces: List<com.nuvio.tv.domain.model.Stream>, videoId: String, temporada: Int?, episodio: Int?,
): List<com.nuvio.tv.balootv.fuentes.LineaFuente> {
    val peticion = proveedorTitulosTmdb.repositorio.peticion(
        imdbId = com.nuvio.tv.balootv.fuentes.TitulosTmdbRepositorio.idDe(contentId ?: videoId),
        esSerie = temporada != null,
        anio = year?.take(4)?.toIntOrNull(),
        temporada = temporada,
        episodio = episodio
    )
    return withContext(Dispatchers.Default) {
        val eleccion = com.nuvio.tv.balootv.fuentes.SelectorBalooTV.elegir(
            enlaces.map(Candidato::desde), peticion, com.nuvio.tv.balootv.fuentes.PreferenciasAparato.con(contenidoDeLaSesion),
        )
        LineasFuente.de(eleccion, urlActual = currentStreamUrl, contenido = contenidoDeLaSesion)
    }
}

/**
 * Lo comprobado se recuerda (regla común, sección 4): con las pistas de audio reales de lo que suena, se apunta por
 * su huella si trae castellano de España (cuenta como seguro) o no (no se vuelve a ofrecer, como con «Esta no está en
 * castellano»). Una vez por enlace y solo con los que eligió el motor ([idiomaPrometido]): en castellano y en latino, el anime
 * tiene su propia regla y no se mira. Si no lo trae y era castellano seguro o probable, lo que
 * la app elige sola, se salta a la siguiente segura como cuando un enlace falla. En latino solo se aparta lo que prometía
 * latino: el castellano o lo dudoso puesto a mano sigue sonando. En versión original, lo mismo con el idioma en que se rodó.
 */
internal fun PlayerRuntimeController.comprobarAudioCastellano(pistas: List<TrackInfo>) {
    if (pistas.isEmpty() || audioComprobadoDe == currentStreamUrl) return
    val idioma = idiomaPrometido() ?: return
    // Lo que se elige solo y lo que está en duda; lo descartado, no.
    val reglas = contenidoDeLaSesion.reglas
    val porNombre = reglas.veredicto(idioma)
    if (porNombre == null || porNombre == Veredicto.FUERA) return
    val huella = huellaFuente ?: return
    audioComprobadoDe = currentStreamUrl
    val veredicto = reglas.veredictoPistas(
        pistas.map { it.language to it.name },
        originalEnEspanol,
        sinDeclarar = com.nuvio.tv.balootv.reproductor.PistasAudio.sinDeclarar(pistas, esMkv()),
        idiomaOriginal = idiomaRodado(),
        comentarios = pistas.indices.filter { pistas[it].esComentario }.toSet(),
    )
    android.util.Log.i(TAG_SALTO, "pistas de audio: ${pistas.map { "${it.language}/${it.name}" }} idioma=$idioma veredicto=$veredicto")
    when (veredicto) {
        true -> almacenListaNegra.confirmar(huella, contenidoDeLaSesion)
        false -> if (reglas.seAparta(porNombre)) {
            almacenListaNegra.marcar(huella, contenidoDeLaSesion)
            // Si se eligió a mano, «Continuar» tampoco vuelve a él, y la ficha no puede decir que sí.
            olvidarElegido()
            // Lo que la app puede elegir sola (seguro o probable, regla común, sección 4 bis) salta a la siguiente.
            if (porNombre == Veredicto.BUENO && modoBalooTV) {
                // Los topes de saltos siguen valiendo (si las huellas no casaran, no se repite el mismo enlace sin fin);
                // solo se cuenta como recién empezada, que la pista se lee cuando ya hay imagen.
                primeraImagenEnMs = 0L
                olvidarSubtitulosAnime()
                val motivo = Frases.contenido(contenidoDeLaSesion).run { if (originalEnEspanol) enlaceEnOtroIdiomaRodadaEnEspanol else enlaceEnOtroIdioma }
                if (!intentarSaltoDeFuente(mensajeError = null, motivo = motivo)) {
                    _uiState.update {
                        it.copy(error = com.nuvio.tv.balootv.errores.ErrorReproductor.sinOtraFuente(originalEnEspanol), showLoadingOverlay = false)
                    }
                }
            }
        }
        null -> Unit
    }
}

/** «No está en castellano»: se aparta y se salta a la siguiente buena. */
internal fun PlayerRuntimeController.marcarNoCastellano() = apartarEnlace(
    Frases.contenido(contenidoDeLaSesion).run { if (originalEnEspanol) descartadoPorElIdiomaRodadaEnEspanol else descartadoPorElIdioma },
) { huella ->
    almacenListaNegra.apartar(huella, currentSeason, currentEpisode, contenidoDeLaSesion)
}

/** «No es este título» (otra película, otro capítulo, una muestra): lo mismo, sin decir nada del idioma. */
internal fun PlayerRuntimeController.marcarNoEs() = apartarEnlace(Frases.reproductor.enlaceDescartado) { huella ->
    almacenListaNegra.apartarNoEs(huella, currentSeason, currentEpisode)
}

private fun PlayerRuntimeController.apartarEnlace(motivo: String, apartar: (String) -> Unit) {
    val actual = _uiState.value.lineasFuente?.firstOrNull { it.stream?.url == currentStreamUrl }?.stream
    // Por la huella de lo que suena, aunque el panel aún no tenga las líneas; si no hay huella, por el enlace.
    (huellaFuente ?: actual?.let { com.nuvio.tv.balootv.fuentes.Huella.de(Candidato.desde(it)) })
        ?.let(apartar)
    olvidarElegido()
    _uiState.update {
        it.copy(
            showSourcesPanel = false,
            lineasFuente = null,
            lineasEpisodio = emptyList(),
            // La lista del panel de episodios se guarda de una vez a otra.
            episodeAllStreams = sinApartados(it.episodeAllStreams, it.episodeStreamsSeason, it.episodeStreamsEpisode),
            episodeFilteredStreams = sinApartados(it.episodeFilteredStreams, it.episodeStreamsSeason, it.episodeStreamsEpisode),
        )
    }
    saltosFuente = 0
    primerSaltoEnMs = 0L
    primeraImagenEnMs = 0L
    if (!intentarSaltoDeFuente(mensajeError = null, motivo = motivo)) {
        // Eligiendo a mano (o sin más saltos): el panel, ya sin el apartado.
        showSourcesPanel()
        avisarUnRato(Frases.reproductor.eligeOtro(motivo))
    }
}

/** Los [enlaces] de un episodio (o de una película) sin los que no se vuelven a enseñar. */
internal fun PlayerRuntimeController.sinApartados(enlaces: List<com.nuvio.tv.domain.model.Stream>, temporada: Int?, episodio: Int?) =
    enlaces.filterNot { com.nuvio.tv.balootv.fuentes.ListaNegraFuentes.contiene(Candidato.desde(it), temporada, episodio, contenidoDeLaSesion) }

/** Un aviso de una línea que se quita solo. */
internal fun PlayerRuntimeController.avisarUnRato(aviso: String) {
    _uiState.update { it.copy(avisoFuente = aviso) }
    scope.launch {
        delay(AVISO_MS)
        _uiState.update { if (it.avisoFuente == aviso) it.copy(avisoFuente = null) else it }
    }
}

/**
 * ¿Es anime lo que se va a reproducir? ¿Se rodó en español? Lo dice la ficha de TMDB (ya en caché casi siempre), en una sola
 * consulta. Si no contesta, lo segundo puede saberse por el enlace, que se eligió con esa misma ficha.
 */
internal suspend fun PlayerRuntimeController.averiguarFicha() {
    val imdbId = (contentId ?: currentVideoId)?.let(com.nuvio.tv.balootv.fuentes.TitulosTmdbRepositorio::idDe)
        ?.takeIf { it.startsWith("tt") || it.startsWith("tmdb:") }
    val ficha = imdbId?.let {
        runCatching {
            proveedorTitulosTmdb.repositorio.peticion(it, esSerie = currentSeason != null, anio = null, temporada = null, episodio = null)
        }.getOrNull()
    }
    originalEnEspanol = ficha?.titulos?.idiomaOriginal == "es" ||
        com.nuvio.tv.balootv.fuentes.RegistroIdioma.originalEnEspanol(currentStreamUrl, currentFilename, contenido = contenidoDeLaSesion)
    esAnime = ficha?.anime ?: false
    idiomaDeLaObra = ficha?.titulos?.rodada
    idiomaDeRodaje = idiomaDeLaObra.takeIf { contenidoDeLaSesion == com.nuvio.tv.balootv.idioma.IdiomaContenido.VERSION_ORIGINAL }
}

/** El idioma original de lo que suena, o varios separados por comas, para las reglas de la versión original: en anime, siempre el japonés. */
internal fun PlayerRuntimeController.idiomaRodado(): String? = if (esAnime) "ja" else idiomaDeRodaje

/** El que se pide primero al reproductor viendo en versión original; null en castellano y en latino, que lo piden como siempre. */
internal fun PlayerRuntimeController.audioRodado(): String? =
    idiomaRodado().takeIf { enVersionOriginal() }

/** Lo que el motor decidió del enlace que suena, si cuenta para lo que se ve en pantalla. */
internal fun PlayerRuntimeController.idiomaDelEnlace(): com.nuvio.tv.balootv.fuentes.Idioma? =
    if (esAnime) idiomaDelAnime() else com.nuvio.tv.balootv.fuentes.RegistroIdioma.idioma(currentStreamUrl, currentFilename, contenido = contenidoDeLaSesion)
        .takeIf { contenidoDeLaSesion.reglas.elEnlaceMandaEnPantalla }

/** Un MKV no siempre dice el idioma de sus pistas, y el que falta se lee como inglés. */
private fun PlayerRuntimeController.esMkv(): Boolean =
    currentStreamMimeType == androidx.media3.common.MimeTypes.VIDEO_MATROSKA || currentFilename?.endsWith(".mkv", ignoreCase = true) == true
