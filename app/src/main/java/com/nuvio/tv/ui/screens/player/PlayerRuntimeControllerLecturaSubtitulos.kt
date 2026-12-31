package com.nuvio.tv.ui.screens.player

import android.util.Log
import com.nuvio.tv.balootv.reproductor.LecturaTexto
import com.nuvio.tv.balootv.reproductor.OpcionesSubtitulos
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.reproductor.OrdenSubtitulos
import com.nuvio.tv.balootv.reproductor.SubtitulosCastellano
import com.nuvio.tv.balootv.reproductor.TextoSubtitulo
import com.nuvio.tv.domain.model.Subtitle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

// BalooTV: los subtítulos de fuera en español se bajan y se leen aparte, después de que el vídeo arranque, para
// saber si son castellano, latino o traducción automática antes de ponerlos (regla común de
// subtítulos).

private const val TAG_TEXTO = "BalooTV/SubsTexto"

/** Espera máxima a que el vídeo arranque antes de bajar nada: si tarda más, se lee igual. */
private const val ESPERA_ARRANQUE_MS = 20_000L

/** Pausa entre dos descargas: pocas peticiones y separadas. */
private const val PAUSA_ENTRE_DESCARGAS_MS = 250L

/** Fallos al bajar tras los que se deja de pedir. */
private const val FALLOS_MAXIMOS = 2

/** Lo leído, mientras la app sigue abierta: volver al mismo episodio no vuelve a bajar nada. */
internal object LecturasGuardadas {
    private const val MAX = 300
    private val mapa = object : LinkedHashMap<String, LecturaTexto>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, LecturaTexto>?) = size > MAX
    }

    @Synchronized fun de(subs: List<Subtitle>): Map<String, LecturaTexto> =
        subs.mapNotNull { s -> mapa[OrdenSubtitulos.clave(s)]?.let { OrdenSubtitulos.clave(s) to it } }.toMap()

    @Synchronized fun poner(clave: String, lectura: LecturaTexto) { mapa[clave] = lectura }
}

/** Las opciones del panel con lo leído hasta ahora. */
internal fun PlayerRuntimeController.opcionesSubtitulos(state: PlayerUiState = _uiState.value): OpcionesSubtitulos =
    com.nuvio.tv.balootv.reproductor.opcionesDeSubtitulos(
        state.subtitleTracks, state.addonSubtitles, state.lecturasSubtitulos, currentFilename, state.lecturasInternas,
        state.installedSubtitleAddonOrder, contenidoDeLaSesion,
    )

/** Si aún se están leyendo subtítulos de fuera que podrían cambiar cuál es el mejor. */
internal fun PlayerRuntimeController.leyendoSubtitulos(state: PlayerUiState = _uiState.value): Boolean =
    lecturaSubtitulosJob?.isActive == true &&
        OrdenSubtitulos.porLeer(state.addonSubtitles, state.lecturasSubtitulos, currentFilename, state.installedSubtitleAddonOrder, contenidoDeLaSesion).isNotEmpty()

/** Cada vez que termina de llegar la lista de fuera, se leen los que falten. */
internal fun PlayerRuntimeController.vigilarLecturaSubtitulos() {
    scope.launch {
        _uiState.map { it.addonSubtitles to it.isLoadingAddonSubtitles }
            .distinctUntilChanged()
            .collect { (subs, cargando) -> if (!cargando && subs.isNotEmpty()) leerSubtitulosDeFuera(subs) }
    }
}

/** Lo que tiene que durar sin subtítulos para decirlo: los del vídeo y los de fuera se saben poco después de la primera imagen. */
private const val ESPERA_SIN_SUBTITULOS_MS = 4_000L

/**
 * El vídeo empieza aunque no haya subtítulos en el idioma que se busca, y se dice una vez por título o episodio.
 * Un anime lo pregunta antes de empezar. Viendo en castellano o en latino, solo si lo que suena dice que está en otro idioma.
 */
internal fun PlayerRuntimeController.vigilarSinSubtitulos() {
    var avisadoPara: String? = null
    scope.launch {
        _uiState.map { s -> (currentVideoId ?: contentId).takeIf { faltanSubtitulos(s) } }
            .distinctUntilChanged()
            .collectLatest { titulo ->
                if (titulo == null || titulo == avisadoPara) return@collectLatest
                delay(ESPERA_SIN_SUBTITULOS_MS)
                avisadoPara = titulo
                avisarUnRato(com.nuvio.tv.balootv.textos.Frases.contenido(contenidoDeLaSesion).noHaySubtitulos)
            }
    }
}

internal fun PlayerRuntimeController.faltanSubtitulos(state: PlayerUiState): Boolean {
    if (!state.isPlaying || !hasScannedTextTracksOnce || state.isLoadingAddonSubtitles || state.leyendoSubtitulos || esAnime) return false
    val audio = selectedAudioTrackForSubtitleMatching(state) ?: return false
    if (!enVersionOriginal() && com.nuvio.tv.balootv.reproductor.IdiomaPista.grupo(audio.language).let { it == null || it == "es" }) return false
    if (subtitulosAMano || state.selectedAddonSubtitle != null || state.selectedSubtitleTrackIndex >= 0) return false
    val textoFuente = listOfNotNull(state.currentStreamName, state.currentStreamUrl).joinToString(" / ")
    val sobran = contenidoDeLaSesion.reglas.bastanForzados(audio.language, audio.name, textoFuente, idiomaDelEnlace(), originalEnEspanol, idiomaRodado())
    return !sobran && opcionesSubtitulos(state).run { completoInterno == null && completoExterno == null }
}

/**
 * Lo que sale en pantalla de una pista castellana del vídeo (con ExoPlayer; mpv no da las líneas) se apunta en
 * [LecturaEnVivo]. Si resulta latina o automática deja de contar como castellana y, si la había puesto la app sola, se
 * cambia por lo que diga la regla ahora; elegida a mano, una automática solo cambia su fila en el panel y una latina
 * se cambia también, porque lo latino no se ofrece (regla común). En versión original vale cualquier español, así que la
 * elegida a mano otro día ([PlayerRuntimeController.pistaElegidaOtroDia]) no se cambia por ser del otro.
 */
internal fun PlayerRuntimeController.leerPistaEnVivo(cues: List<androidx.media3.common.text.Cue>) {
    val state = _uiState.value
    if (state.selectedAddonSubtitle != null) return
    val pista = state.subtitleTracks.firstOrNull { it.index == state.selectedSubtitleTrackIndex } ?: return
    val reglas = contenidoDeLaSesion.reglas
    if (!reglas.esSubtitulo(pista.language, pista.name)) return
    val lineas = cues.mapNotNull { it.text?.toString() }.flatMap { it.lines() }
    val clave = SubtitulosCastellano.claveInterna(pista)
    if (clave in state.lecturasInternas) return
    val apartada = lecturaEnVivo.apuntar(clave, lineas, contenidoDeLaSesion)
    val lectura = lecturaEnVivo.lecturas[clave] ?: return
    Log.i(
        TAG_TEXTO,
        "pista del vídeo ${pista.index} ${lectura.variante} auto=${lectura.automatica} lineas=${lectura.lineas} " +
            "c=${lectura.puntosCastellano} l=${lectura.puntosLatino} cortes=${"%.3f".format(lectura.cortesRaros)} " +
            "may=${"%.3f".format(lectura.seguidasEnMayuscula)} ordenes=${"%.1f".format(lectura.ordenesEnInfinitivo)}",
    )
    _uiState.update { it.copy(lecturasInternas = lecturaEnVivo.lecturas) }
    val elegida = subtitulosAMano || clave == pistaElegidaOtroDia && !lectura.automatica
    if (!apartada || elegida && !reglas.textoApartado(lectura.variante)) return
    val opciones = opcionesSubtitulos()
    val eraForzada = pista.isForced || pista.name.contains("forz", ignoreCase = true) || pista.name.contains("forced", ignoreCase = true)
    // En versión original, una del otro español sigue valiendo si no hay otra mejor.
    if (pista == opciones.forzados || pista == opciones.internoParaPoner) return
    val interno = opciones.internoParaPoner.takeUnless { eraForzada }
    val externo = opciones.completoExterno.takeUnless { eraForzada }
    when {
        interno != null -> {
            selectSubtitleTrack(interno.index)
            _uiState.update { it.copy(selectedSubtitleTrackIndex = interno.index, selectedAddonSubtitle = null) }
        }
        externo != null -> selectAddonSubtitle(externo)
        else -> {
            disableSubtitles()
            _uiState.update { it.copy(selectedSubtitleTrackIndex = -1, selectedAddonSubtitle = null) }
        }
    }
}

/** Otro vídeo (episodio o fuente): la lectura en curso y lo que esperaba a ella eran del anterior. */
internal fun PlayerRuntimeController.olvidarLecturaSubtitulos() {
    lecturaSubtitulosJob?.cancel()
    lecturaSubtitulosJob = null
    lecturaEnVivo.olvidar()
    acompasados = null
    recolocarRetraso()
    _uiState.update { it.copy(leyendoSubtitulos = false, lecturasInternas = emptyMap()) }
    ponerMejorExternoAlLeer = false
    completosAlLeer = false
}

private fun PlayerRuntimeController.leerSubtitulosDeFuera(subs: List<Subtitle>) {
    lecturaSubtitulosJob?.cancel()
    _uiState.update { it.copy(leyendoSubtitulos = false) }
    val guardadas = LecturasGuardadas.de(subs)
    if (guardadas.isNotEmpty()) {
        _uiState.update { it.copy(lecturasSubtitulos = it.lecturasSubtitulos + guardadas) }
    }
    val pendientes = OrdenSubtitulos.porLeer(subs, _uiState.value.lecturasSubtitulos, currentFilename, _uiState.value.installedSubtitleAddonOrder, contenidoDeLaSesion)
    if (pendientes.isEmpty()) {
        alAcabarDeLeer()
        return
    }
    _uiState.update { it.copy(leyendoSubtitulos = true) }
    lecturaSubtitulosJob = scope.launch {
        // Nada de descargas mientras arranca el vídeo: compiten con él por la red y la memoria. Un anime espera en pausa
        // a saber si hay castellano, así que entonces se lee ya.
        if (!comprobandoSubsAnime) {
            withTimeoutOrNull(ESPERA_ARRANQUE_MS) { _uiState.first { it.isPlaying && !it.isBuffering } }
        }
        var fallos = 0
        for ((i, s) in pendientes.withIndex()) {
            // Tras dos fallos se deja de pedir: un 429 no se arregla insistiendo (como el móvil).
            if (fallos >= FALLOS_MAXIMOS) break
            // Viendo en latino, con uno latino ya no hace falta bajar más.
            if (OrdenSubtitulos.bastaLoLeido(subs, _uiState.value.lecturasSubtitulos, currentFilename, contenidoDeLaSesion)) break
            if (i > 0) delay(PAUSA_ENTRE_DESCARGAS_MS)
            val clave = OrdenSubtitulos.clave(s)
            val lectura = try {
                val cuerpo = downloadSubtitleBody(s.url, s.lang, s.headers)
                withContext(Dispatchers.Default) { TextoSubtitulo.clasificar(cuerpo, contenidoDeLaSesion.reglas.textoEnEspanol) }
                    .also { LecturasGuardadas.poner(clave, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No se pudo bajar: se queda sin leer, así que no se enseña ni se pone solo (regla común).
                Log.w(TAG_TEXTO, "no se pudo leer id=${s.id}: ${e.javaClass.simpleName}")
                fallos++
                null
            } ?: continue
            Log.i(
                TAG_TEXTO,
                "id=${s.id} ${lectura.variante} auto=${lectura.automatica} lineas=${lectura.lineas} " +
                    "c=${lectura.puntosCastellano} l=${lectura.puntosLatino} cortes=${"%.3f".format(lectura.cortesRaros)} " +
                    "may=${"%.3f".format(lectura.seguidasEnMayuscula)} ordenes=${"%.1f".format(lectura.ordenesEnInfinitivo)}",
            )
            _uiState.update { it.copy(lecturasSubtitulos = it.lecturasSubtitulos + (clave to lectura)) }
        }
        if (lecturaSubtitulosJob === coroutineContext[kotlinx.coroutines.Job]) {
            lecturaSubtitulosJob = null
            _uiState.update { it.copy(leyendoSubtitulos = false) }
        }
        alAcabarDeLeer()
    }
}

/**
 * Con todo leído: si venía del episodio anterior una elección de fuera, se pone el mejor; si hay puesto uno latino o
 * automático sin haberlo elegido en el panel (una preferencia recordada, el cambio de motor…), se cambia por el mejor
 * o se quitan. Después, lo que quedó a la espera de la lectura (cambio de audio, anime) y la elección automática.
 * Nada de esto toca lo elegido a mano en el panel.
 */
internal fun PlayerRuntimeController.alAcabarDeLeer() {
    val state = _uiState.value
    val opciones = opcionesSubtitulos(state)
    val puesto = state.selectedAddonSubtitle
    val apartadoPuesto = puesto != null && opciones.externos.any { it.subtitulo.url == puesto.url && it.apartado }
    val restaurar = ponerMejorExternoAlLeer && !subtitulosAMano
    ponerMejorExternoAlLeer = false
    when {
        restaurar -> {
            val interno = opciones.internoParaPoner
            when {
                interno != null -> {
                    selectSubtitleTrack(interno.index)
                    _uiState.update { it.copy(selectedSubtitleTrackIndex = interno.index, selectedAddonSubtitle = null) }
                }
                opciones.completoExterno != null -> selectAddonSubtitle(opciones.completoExterno)
            }
            Log.i(TAG_TEXTO, "restaurado el castellano completo: interno=${interno?.index} externo=${opciones.completoExterno?.id}")
        }
        apartadoPuesto && !subtitulosAMano -> {
            // Unos forzados de fuera que resultan latinos se quitan sin más: con audio castellano no tocan completos.
            val forzados = puesto != null && SubtitulosCastellano.esForzadoDeFuera(puesto)
            val interno = opciones.internoParaPoner.takeUnless { forzados }
            val mejor = opciones.completoExterno.takeUnless { forzados }
            Log.i(TAG_TEXTO, "quitado id=${puesto?.id}: latino o automático; interno=${interno?.index} externo=${mejor?.id}")
            when {
                interno != null -> {
                    selectSubtitleTrack(interno.index)
                    _uiState.update { it.copy(selectedSubtitleTrackIndex = interno.index, selectedAddonSubtitle = null) }
                }
                mejor != null -> selectAddonSubtitle(mejor)
                else -> {
                    disableSubtitles()
                    _uiState.update { it.copy(selectedAddonSubtitle = null, selectedSubtitleTrackIndex = -1) }
                }
            }
        }
        // En versión original, los del vídeo eran del otro español y se pusieron mientras se leían los de fuera.
        opciones.externoPrimero && !subtitulosAMano && !isUserExplicitSubtitleSelection && puesto == null &&
            state.selectedSubtitleTrackIndex == opciones.completoInterno?.index -> opciones.completoExterno?.let {
            Log.i(TAG_TEXTO, "cambiada la pista ${state.selectedSubtitleTrackIndex} (${opciones.varianteInterna}) por id=${it.id}")
            selectAddonSubtitle(it)
        }
    }
    if (completosAlLeer) {
        completosAlLeer = false
        subtitulosTrasLeerConAudio()
    }
    tryAutoSelectPreferredSubtitleFromAvailableTracks()
    // Un anime en pausa: leído todo lo que se podía (aunque alguno no se bajara), se decide ya si las pistas del vídeo
    // también se han visto.
    decidirSubtitulosAnime(forzar = hasScannedTextTracksOnce)
}
