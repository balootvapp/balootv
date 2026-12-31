@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.nuvio.tv.ui.screens.player

import android.util.Log
import androidx.media3.extractor.text.CuesWithTiming
import com.nuvio.tv.balootv.reproductor.AlcanceSubtitulos
import com.nuvio.tv.balootv.reproductor.AlineacionSubtitulos
import com.nuvio.tv.balootv.reproductor.CorreccionSubtitulos
import com.nuvio.tv.balootv.reproductor.OrdenSubtitulos
import com.nuvio.tv.balootv.reproductor.RelojSubtitulos
import com.nuvio.tv.balootv.reproductor.RelojesDelVideo
import com.nuvio.tv.balootv.reproductor.RelojesSubtitulos
import com.nuvio.tv.balootv.reproductor.RetrasoPuesto
import com.nuvio.tv.balootv.reproductor.RetrasoSubtitulos
import com.nuvio.tv.balootv.reproductor.RetrasosDeVideo
import com.nuvio.tv.balootv.reproductor.SubtitulosAcompasados
import com.nuvio.tv.balootv.reproductor.SubtitulosCastellano
import com.nuvio.tv.balootv.reproductor.SubtitulosDelMkv
import com.nuvio.tv.balootv.reproductor.TextoSubtitulo
import com.nuvio.tv.balootv.reproductor.VeredictoAlineacion
import com.nuvio.tv.domain.model.Subtitle
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

// BalooTV: los subtítulos de fuera que no están hechos para la copia que suena se miden contra las pistas de subtítulos
// del propio vídeo o, si no trae, contra uno o dos de fuera en inglés. Si van adelantados o atrasados, se corrigen; si no cuadran y los puso la app, se pasa a otros que sí. Como en Samsung y LG (`acompasar.ts` de `balootv-web`).
// Con ExoPlayer los pinta la app encima del vídeo, también los que llevan estilos (ASS), y la corrección se aplica al buscar la línea que toca. Con mpv
// los pinta él, y se le dice cuánto moverlos y a qué ritmo ([ponerRetrasoEnMpv]).

private const val TAG_COMPAS = "BalooTV/SubsCompas"
private const val PAUSA_ENTRE_DESCARGAS_MS = 250L

/** Lo que se espera a que los subtítulos puestos estén bajados y leídos. */
private const val ESPERA_LINEAS_MS = 30_000L
private const val MIRAR_CADA_MS = 250L

/** Lo que se espera como mucho a leer del fichero del vídeo cuándo habla cada una de sus pistas. */
private const val ESPERA_INDICE_MS = 15_000L

/** Otros que se prueban como mucho si los puestos no valen. */
private const val OTROS_MAXIMOS = 3

private data class PorMedir(val copia: String, val subtitulo: Subtitle)

/** Cada vez que quedan puestos unos de fuera, con la lista ya recibida y leída y el vídeo en marcha, se miran. */
internal fun PlayerRuntimeController.vigilarCompasSubtitulos() {
    scope.launch {
        _uiState.map { s ->
            s.selectedAddonSubtitle?.takeIf { !s.isLoadingAddonSubtitles && !s.leyendoSubtitulos }?.let { PorMedir(currentStreamUrl, it) }
        }
            .distinctUntilChanged()
            .collectLatest { por ->
                if (por == null) return@collectLatest
                try {
                    _uiState.first { it.isPlaying && !it.isBuffering }
                    acompasarSubtitulos(por.subtitulo)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // Sin poder medir se quedan como vienen.
                    Log.w(TAG_COMPAS, "no se pudo medir id=${por.subtitulo.id}: ${e.javaClass.simpleName}")
                }
            }
    }
    scope.launch {
        _uiState.map { RetrasosDeVideo.clave(it.selectedAddonSubtitle) }.distinctUntilChanged().collect { recolocarRetraso() }
    }
}

/** El retraso que toca a [s] (null, los de dentro del vídeo): el que se les dejó a mano, contando con la corrección que lleven ahora. */
internal fun PlayerRuntimeController.retrasoDe(s: Subtitle?): Int =
    RetrasoSubtitulos.trasCorregir(retrasos?.de(RetrasosDeVideo.clave(s), currentFilename), correccionDe(s)) { currentPlaybackPositionMs() ?: 0L }

/** mpv pinta él los subtítulos: el retraso y la corrección de [de] van en lo que los mueve y en el ritmo al que los lleva. */
internal fun PlayerRuntimeController.ponerRetrasoEnMpv(
    view: NuvioMpvSurfaceView? = mpvView,
    de: Subtitle? = _uiState.value.selectedAddonSubtitle,
    ms: Int = _uiState.value.subtitleDelayMs,
) {
    val c = correccionDe(de)
    view?.setSubtitleDelayMs(ms + (c?.desplazamientoMs ?: 0L).toInt(), c?.ritmo ?: 1.0)
}

/** Pone a los subtítulos que se ven su retraso y su corrección. */
internal fun PlayerRuntimeController.recolocarRetraso() {
    val ms = retrasoDe(_uiState.value.selectedAddonSubtitle)
    if (isUsingMpvEngine()) ponerRetrasoEnMpv(ms = ms)
    if (ms == _uiState.value.subtitleDelayMs) return
    subtitleDelayUs.set(ms * 1000L)
    lastSidecarCueSignature = null
    _uiState.update { it.copy(subtitleDelayMs = ms) }
}

/** La persona acaba de mover los que hay puestos: se guarda para ellos, con la corrección que ya llevaban. */
internal fun PlayerRuntimeController.recordarRetraso(ms: Int) {
    val video = currentVideoId?.takeIf { it.isNotBlank() }
    val clave = RetrasosDeVideo.clave(_uiState.value.selectedAddonSubtitle)
    guardarRetrasos((retrasos?.takeIf { it.video == video } ?: RetrasosDeVideo(video)).con(RetrasoPuesto(ms, clave, currentFilename, correccionDe(_uiState.value.selectedAddonSubtitle))))
}

private fun PlayerRuntimeController.guardarRetrasos(nuevos: RetrasosDeVideo) {
    retrasos = nuevos
    val video = nuevos.video ?: return
    scope.launch { trackPreferenceDataStore.guardarRetrasos(video, nuevos.puestos) }
}

private fun PlayerRuntimeController.correccionDe(s: Subtitle?): CorreccionSubtitulos? = s?.let { acompasados?.correccion(OrdenSubtitulos.clave(it)) }

internal suspend fun PlayerRuntimeController.acompasarSubtitulos(puesto: Subtitle) {
    // Los de esta misma copia y los que trae el propio enlace ya van bien; unos forzados tienen pocas líneas para medir.
    if (puesto.isStreamProvided || OrdenSubtitulos.casaConCopia(puesto, currentFilename) || SubtitulosCastellano.esForzadoDeFuera(puesto)) return
    val clave = OrdenSubtitulos.clave(puesto)
    // Los que ya están medidos no se vuelven a leer.
    val horas = if (acompasados?.medida(clave) != null) DoubleArray(0) else horasDelPuesto(puesto, clave) ?: return
    val duracion = currentPlaybackDurationMs().takeIf { it > 0 } ?: return
    val mirados = acompasados ?: SubtitulosAcompasados(duracion).also { acompasados = it }

    val medida = mirados.medida(clave) ?: medirCon(mirados, clave, horas)
    val correccion = mirados.corregir(clave)
    Log.i(
        TAG_COMPAS,
        "id=${puesto.id} relojes=${mirados.relojes?.size} ${medida.alineacion?.veredicto} ${medida.alcance} " +
            "ritmo=${correccion?.ritmo} despl=${correccion?.desplazamientoMs}",
    )
    if (correccion != null) {
        lastSidecarCueSignature = null
        recolocarRetraso()
        return
    }
    if (!medida.noValen || elegidosPorLaPersona()) return
    val otros = opcionesSubtitulos().externos.filter { it.elegible }
    // Solo se cambian unos completos del idioma que se busca por otros iguales.
    if (otros.none { OrdenSubtitulos.clave(it.subtitulo) == clave }) return
    val mejor = otros.asSequence().filter { OrdenSubtitulos.clave(it.subtitulo) != clave && canAttachAddonSubtitleViaSidecar(it.subtitulo) }
        .take(OTROS_MAXIMOS).toList()
        .firstOrNull { it.casaConCopia || valeEste(it.subtitulo, mirados) }?.subtitulo ?: return
    if (acompasados !== mirados || elegidosPorLaPersona() || _uiState.value.selectedAddonSubtitle?.url != puesto.url) return
    // Ya se han medido para escogerlos: salen corregidos desde la primera línea.
    val suya = mirados.corregir(OrdenSubtitulos.clave(mejor))
    Log.i(TAG_COMPAS, "cambiado id=${puesto.id} por id=${mejor.id} ritmo=${suya?.ritmo} despl=${suya?.desplazamientoMs}")
    // El retraso de los que se quitan no es de los nuevos, tampoco el guardado antes de apuntar de cuáles era.
    retrasos?.let { r -> r.conElAntiguoDe(clave, currentFilename).takeIf { it != r }?.let(::guardarRetrasos) }
    autoSubtitleSelected = true
    selectAddonSubtitle(mejor)
}

/** Las horas de los que se ven: las de lo que ya ha leído la app para pintarlos o, con mpv, las del texto que se le dio. */
private suspend fun PlayerRuntimeController.horasDelPuesto(puesto: Subtitle, clave: String): DoubleArray? {
    if (isUsingMpvEngine()) {
        val texto = textoDadoAMpv?.takeIf { it.first == clave }?.second
        textoDadoAMpv = null
        return if (texto == null) bajarHoras(puesto) else withContext(Dispatchers.Default) { horasDe(texto, puesto.url) }
    }
    val lineas = withTimeoutOrNull(ESPERA_LINEAS_MS) {
        while (activeSidecarSubtitleKey != clave || sidecarTimedCues.isEmpty()) delay(MIRAR_CADA_MS)
        sidecarTimedCues
    } ?: return null
    return withContext(Dispatchers.Default) { horasDe(lineas) }
}

private fun horasDe(lineas: List<CuesWithTiming>): DoubleArray =
    AlineacionSubtitulos.horas(lineas.map { l -> l.startTimeUs / 1_000L to l.cues.joinToString("\n") { it.text ?: "" } })

private fun horasDe(texto: String, url: String): DoubleArray = AlineacionSubtitulos.horas(
    TextoSubtitulo.lineasConEstilos(texto) ?: PlayerSubtitleCueParser.parseFromText(texto, url).map { it.startTimeMs to it.text },
)

/** Los puso la persona, ahora o en otra ocasión: se corrigen, pero no se cambian por otros. */
private fun PlayerRuntimeController.elegidosPorLaPersona(): Boolean =
    subtitulosAMano || isUserExplicitSubtitleSelection || subtitleAddonRestoredByPersistedPreference

private suspend fun PlayerRuntimeController.valeEste(s: Subtitle, mirados: SubtitulosAcompasados): Boolean {
    val clave = OrdenSubtitulos.clave(s)
    val medida = mirados.medida(clave) ?: run {
        delay(PAUSA_ENTRE_DESCARGAS_MS)
        val horas = bajarHoras(s) ?: return false
        medirCon(mirados, clave, horas)
    }
    return medida.valen(hayRelojes = !mirados.relojes.isNullOrEmpty())
}

/** Mide [horas]. Primero, con lo que diga el propio vídeo; los de fuera se bajan si no trae nada o si, siendo de imagen, no lo deja claro. */
private suspend fun PlayerRuntimeController.medirCon(mirados: SubtitulosAcompasados, clave: String, horas: DoubleArray): SubtitulosAcompasados.Medida {
    if (mirados.relojes == null) {
        val delVideo = relojesDelVideo(mirados.duracionMs)
        mirados.sinPedirMas = delVideo.any { !it.deImagen }
        mirados.relojes = delVideo.withIndex().associate { (i, r) -> "video$i" to r.reloj }
    }
    if (!mirados.relojes.isNullOrEmpty()) {
        val medida = withContext(Dispatchers.Default) { mirados.probar(clave, horas) }
        if (mirados.sinPedirMas || medida.alineacion.let { it != null && it.veredicto != VeredictoAlineacion.SIN_DATOS }) return mirados.apuntar(clave, medida)
    }
    if (!mirados.sinPedirMas) {
        // Se apunta al acabar: si a mitad se eligen otros, esto se corta y los siguientes tienen que poder pedirlos.
        val deFuera = bajarRelojes(mirados.duracionMs)
        mirados.relojes = mirados.relojes.orEmpty() + deFuera
        mirados.sinPedirMas = true
    }
    return withContext(Dispatchers.Default) { mirados.medir(clave, horas) }
}

/** Las pistas de subtítulos del fichero que suena, con las horas que apunta su índice. Solo de un MKV y si su servidor da trozos. */
internal suspend fun PlayerRuntimeController.relojesDelVideo(duracionMs: Long): List<RelojesDelVideo.Reloj> {
    val url = currentStreamUrl.takeIf { it.startsWith("http", ignoreCase = true) } ?: return emptyList()
    val cabeceras = currentHeaders
    val pistas = withTimeoutOrNull(ESPERA_INDICE_MS) {
        withContext(Dispatchers.IO) {
            val cliente = PlayerPlaybackNetworking.createHttpClient(cabeceras)
            SubtitulosDelMkv.leer { desde, cuantos -> runInterruptible { trozoDelVideo(cliente, url, cabeceras, desde, cuantos) } }
        }
    }
    val relojes = withContext(Dispatchers.Default) { RelojesDelVideo.de(pistas.orEmpty(), duracionMs) }
    Log.i(TAG_COMPAS, "del vídeo: ${pistas?.size ?: "sin leer"} pistas, relojes=${relojes.map { "${it.idioma}${if (it.deImagen) "/imagen" else ""}:${it.reloj.horas.size}" }}")
    return relojes
}

private fun trozoDelVideo(cliente: OkHttpClient, url: String, cabeceras: Map<String, String>, desde: Long, cuantos: Int): ByteArray? = try {
    val peticion = Request.Builder().url(url)
    cabeceras.forEach { (k, v) -> if (!k.equals("Range", ignoreCase = true)) peticion.header(k, v) }
    if (cabeceras.keys.none { it.equals("User-Agent", ignoreCase = true) }) peticion.header("User-Agent", PlayerMediaSourceFactory.DEFAULT_USER_AGENT)
    peticion.header("Range", "bytes=$desde-${desde + cuantos - 1}")
    cliente.newCall(peticion.build()).execute().use { r ->
        // Un 200 es el vídeo entero desde el principio: no da trozos.
        if (r.code != 206) null else r.body?.source()?.let { s ->
            s.request(cuantos.toLong())
            s.readByteArray(minOf(cuantos.toLong(), s.buffer.size))
        }
    }
} catch (e: IOException) {
    null
}

/** Uno o dos en inglés de la copia que suena o de otras de su mismo origen. Los que no son de ella, de publicaciones distintas. */
private suspend fun PlayerRuntimeController.bajarRelojes(duracionMs: Long): Map<String, RelojSubtitulos> {
    val salida = LinkedHashMap<String, RelojSubtitulos>()
    val yaEstan = mutableSetOf<String>()
    var pedidos = 0
    for (s in RelojesSubtitulos.escoger(_uiState.value.addonSubtitles, currentFilename, origenCopia ?: RelojesSubtitulos.origen(_uiState.value.currentStreamName))) {
        if (pedidos >= RelojesSubtitulos.MAXIMO * 2 || salida.size >= RelojesSubtitulos.MAXIMO) break
        val casa = OrdenSubtitulos.casaConCopia(s, currentFilename)
        val suya = RelojesSubtitulos.publicacion(s)
        if (!casa && suya in yaEstan) continue
        if (pedidos++ > 0) delay(PAUSA_ENTRE_DESCARGAS_MS)
        val horas = bajarHoras(s) ?: continue
        val alcance = AlineacionSubtitulos.alcance(horas, duracionMs)
        if (horas.size < RelojesSubtitulos.LINEAS || alcance == AlcanceSubtitulos.CORTO || alcance == AlcanceSubtitulos.IMPOSIBLE) continue
        yaEstan += suya
        salida[OrdenSubtitulos.clave(s)] = RelojSubtitulos(casa, horas)
    }
    return salida
}

/** Las horas a las que habla cada línea de [s], o null si no se pudo bajar. */
private suspend fun PlayerRuntimeController.bajarHoras(s: Subtitle): DoubleArray? = try {
    val cuerpo = downloadSubtitleBody(s.url, s.lang, s.headers)
    withContext(Dispatchers.Default) { horasDe(cuerpo, s.url) }
} catch (e: CancellationException) {
    throw e
} catch (e: Exception) {
    Log.w(TAG_COMPAS, "no se pudo bajar id=${s.id}: ${e.javaClass.simpleName}")
    null
}
