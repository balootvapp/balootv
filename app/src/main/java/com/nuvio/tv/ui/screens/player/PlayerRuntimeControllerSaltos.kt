package com.nuvio.tv.ui.screens.player

import androidx.media3.exoplayer.SeekParameters
import com.nuvio.tv.balootv.reproductor.ClienteIntroDb
import com.nuvio.tv.balootv.reproductor.ReglaAniSkip
import com.nuvio.tv.balootv.reproductor.Salto
import com.nuvio.tv.balootv.reproductor.Saltos
import com.nuvio.tv.balootv.reproductor.SaltosYFinal
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// BalooTV: los tramos de IntroDB del vídeo en curso. Se piden aparte y la reproducción nunca los espera; hasta
// que llegan (o si no llegan en 2,5 s) no hay botón y el final va por la duración.

/** Pide los tramos del vídeo en curso si aún no están pedidos. Al cambiar de episodio, los del anterior se olvidan. */
internal fun PlayerRuntimeController.buscarSaltos() {
    val tipo = contentType
    val pelicula = tipo.equals("movie", ignoreCase = true)
    val serie = tipo.equals("series", ignoreCase = true) || tipo.equals("anime", ignoreCase = true)
    val temporada = currentSeason
    val episodio = currentEpisode
    val ids = listOf(currentVideoId, contentId)
    val imdb = ClienteIntroDb.imdbDe(ids.filterNotNull())
    // En anime se pregunta antes a AniSkip. Si esAnime llega después de la primera llamada, la clave cambia. En
    // anime la clave lleva también el enlace: otra fuente del mismo episodio puede durar distinto, y AniSkip depende
    // de la duración.
    val anime = ReglaAniSkip.aplica(serie, esAnime, imdb, temporada, episodio)
    val enlace = if (anime) currentStreamUrl else ""
    val clave = if (pelicula || serie) "$tipo|$ids|$temporada|$episodio|$anime|$enlace" else null
    if (clave == saltosClave) return
    saltosJob?.cancel()
    saltos = Saltos.NINGUNO
    saltosClave = clave
    if (clave == null) return
    if (duracionSaltos.isCompleted) duracionSaltos = CompletableDeferred()
    val duracion = duracionSaltos
    saltosJob = scope.launch {
        val introDb = async { clienteIntroDb.saltos(ids, pelicula, temporada, episodio) }
        // Si AniSkip da algún tramo útil, solo AniSkip (no se mezcla con IntroDB); si no sabe, IntroDB como siempre.
        val deAniSkip = if (anime) saltosDeAniSkip(imdb!!, temporada!!, episodio!!) { duracion.await() } else null
        val encontrados = deAniSkip ?: introDb.await()
        if (deAniSkip != null) introDb.cancel()
        if (saltosClave == clave) saltos = encontrados
        // Ni AniSkip ni IntroDB: TheIntroDB, solo si declara la duración de este vídeo. En los demás casos no se le pide nada.
        if (anime && deAniSkip == null) {
            val otros = clienteTheIntroDb.siFaltan(encontrados, imdb!!, temporada!!, episodio!!, duracion.await())
            if (otros != null && saltosClave == clave) saltos = otros
        }
    }
}

/**
 * AniSkip para un episodio de anime: espera a la ficha de Cinemeta (la fecha de emisión y los episodios de la
 * temporada salen de ella) y a la duración real. Null si «AniSkip no sabe».
 */
private suspend fun PlayerRuntimeController.saltosDeAniSkip(
    imdb: String,
    temporada: Int,
    episodio: Int,
    duracion: suspend () -> Long,
): Saltos? {
    val videos = withTimeoutOrNull(ESPERA_FICHA_MS) {
        while (metaVideos.none { it.season == temporada && it.episode == episodio }) delay(300)
        metaVideos
    } ?: return null
    val released = videos.firstOrNull { it.season == temporada && it.episode == episodio }?.released
    val cuenta = videos.count { it.season == temporada }
    return clienteAniSkip.saltosAnime(imdb, temporada, episodio, released, cuenta, duracion)
}

/** Lo más que se espera a la ficha para preguntar a AniSkip (llega en menos de un segundo casi siempre). */
private const val ESPERA_FICHA_MS = 20_000L

/**
 * En cada vuelta del progreso: el botón de saltar que toca. Un tramo nuevo (o volver a él rebobinando) lo enseña
 * otra vez aunque se hubiera descartado.
 */
internal fun PlayerRuntimeController.actualizarSalto(posMs: Long, duracionMs: Long) {
    val d = maxOf(duracionMs, lastKnownDuration)
    // La duración para AniSkip, solo con el primer fotograma del vídeo nuevo a la vista: hasta entonces, al cambiar de
    // episodio o de fuente, el reproductor aún puede dar la del anterior.
    if (hasRenderedFirstFrame && d >= SaltosYFinal.DURACION_MINIMA_MS && !duracionSaltos.isCompleted) duracionSaltos.complete(d)
    val salto = SaltosYFinal.saltoEn(posMs, d, saltos)
    val actual = _uiState.value.saltoActivo
    if (salto == actual) return
    _uiState.update { it.copy(saltoActivo = salto, saltoDescartado = false) }
}

/** OK en el botón: al final del tramo (o al inicio de la escena poscréditos). */
internal fun PlayerRuntimeController.saltar() {
    val salto = _uiState.value.saltoActivo ?: return
    // Intro y resumen al fotograma clave siguiente (más rápido); a la escena, exacto para no perder su principio.
    val parametros = if (salto.tipo == Salto.Tipo.CREDITOS) SeekParameters.EXACT else SeekParameters.NEXT_SYNC
    saltarA(salto.hastaMs, parametros)
    updatePlaybackTimeline(currentPosition = salto.hastaMs)
    scheduleProgressSyncAfterSeek()
    _uiState.update { it.copy(saltoActivo = null, saltoDescartado = false) }
}
