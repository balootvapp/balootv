package com.nuvio.tv.ui.screens.home

import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.domain.model.WatchProgress
import kotlinx.coroutines.flow.update

/*
 * BalooTV: «Seguir viendo» por idioma del contenido. Los nombres con los que nace la fila vienen del progreso guardado, que los
 * tiene en el idioma en el que se vio cada cosa ([WatchProgress.contenido]). En castellano todo sigue como siempre, salvo lo que se
 * vio en otro idioma. En los demás solo se guarda y se da por hecho lo que TMDB ya ha nombrado en ese idioma ([nombreEn]). Lo que
 * falte se vuelve a pedir.
 */

/** Con el que se carga ahora. Es el de los ajustes de TMDB, así que lo que se pide y donde se guarda no pueden ser de dos. */
internal val HomeViewModel.regionSeguir: RegionContenido get() = RegionContenido.deIdiomaTmdb(currentTmdbSettings.language)

/** Lo que lleva un título ya nombrado en esta región. Null en castellano, que no lleva marca. */
internal val RegionContenido.marcaSeguir: String?
    get() = idiomaTmdb.takeIf { this !== RegionContenido.CASTELLANO }

private val ContinueWatchingItem.nombreEn: String?
    get() = when (this) {
        is ContinueWatchingItem.InProgress -> nombreEn
        is ContinueWatchingItem.NextUp -> info.nombreEn
    }

/** El idioma de lo que ya está en esta región, como lo escribe [WatchProgress.contenido]. */
internal val RegionContenido.enGuardado: String? get() = enClave.ifEmpty { null }

private val ContinueWatchingItem.contenido: String?
    get() = when (this) {
        is ContinueWatchingItem.InProgress -> progress.contenido
        is ContinueWatchingItem.NextUp -> info.contenido
    }

/** Si [item] ya está en el idioma de esta región: se puede guardar y no hay que volver a pedirlo. */
internal fun RegionContenido.yaNombrado(item: ContinueWatchingItem): Boolean =
    if (marcaSeguir == null) item.contenido == null else item.nombreEn == marcaSeguir

/** El idioma de una tarjeta a la que se le pone lo guardado en el disco: si falta el [cartel], el que se queda es el de antes. */
internal fun RegionContenido.contenidoConLoGuardado(cartel: String?, deAntes: String?): String? = if (cartel != null) enGuardado else deAntes

/** El idioma de una tarjeta tras preguntar a TMDB: el de esta región si le ha puesto [nombre]; si no, el que tuviera. */
internal fun RegionContenido.contenidoTrasTmdb(nombre: String?, deAntes: String?): String? = if (nombre != null) enGuardado else deAntes

/** Cambia lo que se ve, salvo que entretanto haya otro idioma del contenido: lo de [region] ya no vale. */
internal inline fun HomeViewModel.pintarSeguir(region: RegionContenido, cambio: (HomeUiState) -> HomeUiState) =
    _uiState.update { if (regionSeguir === region) cambio(it) else it }

/**
 * Lo que se ve ahora y se puede guardar como de [region]; null si ya se ve otro idioma. El idioma se mira después de leer lo que se
 * ve, porque al cambiar se pone antes que la fila nueva.
 */
internal fun HomeViewModel.seguirParaGuardar(region: RegionContenido): List<ContinueWatchingItem>? {
    val vistos = _uiState.value.run { continueWatchingItems + upcomingItems }
    return if (regionSeguir === region) vistos.filter(region::yaNombrado) else null
}

/**
 * El cartel de una tarjeta: en castellano manda el que hubiera, como siempre, si no es de otro idioma ([contenido]); en los demás, el
 * de su idioma.
 */
internal fun RegionContenido.cartelSeguir(deAntes: String?, contenido: String?, deTmdb: String?, otro: () -> String?): String? =
    if (marcaSeguir == null && contenido == null) deAntes ?: otro() else deTmdb ?: deAntes ?: otro()

/** Lo de [progreso] que hay que devolver al progreso guardado: solo en castellano, que por dónde se iba no cambia de idioma. */
internal fun RegionContenido.paraElProgreso(progreso: List<WatchProgress>): List<WatchProgress> = if (marcaSeguir == null) progreso else emptyList()
