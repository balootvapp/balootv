package com.nuvio.tv.ui.screens.detail

import com.nuvio.tv.balootv.inicio.PausaSuperada
import com.nuvio.tv.domain.model.WatchProgress

/** BalooTV: un especial ya visto no dice por dónde va la serie. Uno a medias sí se queda, para seguirlo. */
internal fun sinEspecialesVistos(progreso: Map<Pair<Int, Int>, WatchProgress>): Map<Pair<Int, Int>, WatchProgress> =
    if (progreso.none { (episodio, p) -> episodio.first <= 0 && p.isCompleted() }) progreso
    else progreso.filterNot { (episodio, p) -> episodio.first <= 0 && p.isCompleted() }

/**
 * BalooTV: sin los que se quedaron a medias antes de ver otros posteriores, como en «Seguir viendo» ([PausaSuperada]). [marcados]: cuándo se
 * vieron, también el mismo que está a medias (acabado en otro aparato); de los que no se sabe, no cuentan.
 */
internal fun sinPausasSuperadas(
    progreso: Map<Pair<Int, Int>, WatchProgress>,
    marcados: Map<Pair<Int, Int>, Long>,
    porElMasAvanzado: Boolean,
): Map<Pair<Int, Int>, WatchProgress> {
    val vistos = marcados + progreso.filterValues { it.isCompleted() }.mapValues { it.value.lastWatched }
    val decide = PausaSuperada.elQueDecide(vistos, porElMasAvanzado) ?: return progreso
    return progreso.filterNot { (episodio, p) -> !p.isCompleted() && PausaSuperada.es(episodio, p.lastWatched, decide) }
}

/** BalooTV: con otro episodio a medias, los abiertos un momento (por debajo del 2 %) no mandan, como en «Seguir viendo» (`porDondeVa`). */
internal fun sinApenasEmpezados(progreso: Map<Pair<Int, Int>, WatchProgress>): Map<Pair<Int, Int>, WatchProgress> =
    if (progreso.values.none { it.isInProgress() }) progreso
    else progreso.filterValues { it.isCompleted() || it.isInProgress() }

/** El último de los [marcados], si se vio después que todo lo que hay en [progreso]; si no, null. Los especiales no cuentan. */
internal fun ultimoMarcado(progreso: Map<Pair<Int, Int>, WatchProgress>, marcados: Map<Pair<Int, Int>, Long>): Pair<Pair<Int, Int>, Long>? =
    PausaSuperada.elQueDecide(marcados, porElMasAvanzado = false)
        ?.takeIf { m -> progreso.values.none { it.lastWatched >= m.cuando } }?.let { it.episodio to it.cuando }

/**
 * BalooTV: de lo [marcados], lo último que se vio. Con [sinEspeciales] no vale uno: lo que se vio en otro aparato con SIMKL llega solo como
 * marcas, y si lo último era un especial la ficha volvía al primer episodio.
 */
internal fun ultimoVisto(marcados: Map<Pair<Int, Int>, Long>, sinEspeciales: Boolean): Pair<Pair<Int, Int>, Long>? =
    marcados.entries.filter { !sinEspeciales || it.key.first > 0 }
        .maxWithOrNull(compareBy({ it.value }, { it.key.first }, { it.key.second }))?.toPair()

internal fun resolveNextToWatchLatestProgress(
    latestProgress: WatchProgress?,
    progressEntries: Collection<WatchProgress>,
    isResumable: (WatchProgress) -> Boolean
): WatchProgress? {
    val resumeOverride = progressEntries
        .filter(isResumable)
        .maxWithOrNull(
            // BalooTV: el último que se dejó a medias, como en «Seguir viendo». Se cogía el más antiguo.
            compareBy<WatchProgress> { it.lastWatched }
                .thenBy { it.season ?: 0 }
                .thenBy { it.episode ?: 0 }
        )
    return when {
        resumeOverride != null && (
            latestProgress == null ||
                !isResumable(latestProgress) ||
                resumeOverride.lastWatched >= latestProgress.lastWatched
            ) -> resumeOverride
        else -> latestProgress
    }
}
