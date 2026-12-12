package com.nuvio.tv.core.tracking

import com.nuvio.tv.data.local.WatchProgressSource
import com.nuvio.tv.domain.model.LibrarySourceMode

val WatchProgressSource.providerId: TrackingProviderId?
    get() = when (this) {
        WatchProgressSource.TRAKT -> TrackingProviderId.TRAKT
        WatchProgressSource.NUVIO_SYNC -> null
    }

val LibrarySourceMode.providerId: TrackingProviderId?
    get() = when (this) {
        LibrarySourceMode.LOCAL -> null
        LibrarySourceMode.TRAKT -> TrackingProviderId.TRAKT
        LibrarySourceMode.SIMKL -> TrackingProviderId.SIMKL
    }

/** El modo de biblioteca de cada servicio (BalooTV, 022). */
fun TrackingProviderId.librarySourceMode(): LibrarySourceMode = when (this) {
    TrackingProviderId.TRAKT -> LibrarySourceMode.TRAKT
    TrackingProviderId.SIMKL -> LibrarySourceMode.SIMKL
}

fun effectiveWatchProgressSource(
    requestedSource: WatchProgressSource,
    isProviderAuthenticated: (TrackingProviderId) -> Boolean
): WatchProgressSource {
    val providerId = requestedSource.providerId ?: return WatchProgressSource.NUVIO_SYNC
    return requestedSource.takeIf { isProviderAuthenticated(providerId) } ?: WatchProgressSource.NUVIO_SYNC
}

/**
 * BalooTV: un modo de servicio quiere decir «el servicio vinculado». Se usa uno a la vez, y lo guardado es casi
 * siempre el de fábrica (Trakt), así que si el pedido no está vinculado y otro sí, manda el otro. LOCAL sigue local.
 */
fun effectiveLibrarySourceMode(
    requestedSource: LibrarySourceMode,
    isProviderAuthenticated: (TrackingProviderId) -> Boolean
): LibrarySourceMode {
    val providerId = requestedSource.providerId ?: return LibrarySourceMode.LOCAL
    if (isProviderAuthenticated(providerId)) return requestedSource
    return TrackingProviderId.entries.firstOrNull(isProviderAuthenticated)?.librarySourceMode()
        ?: LibrarySourceMode.LOCAL
}

data class TrackingSourceSelection(
    val watchProgressSource: WatchProgressSource,
    val librarySourceMode: LibrarySourceMode
)

fun effectiveTrackingSourceSelection(
    requested: TrackingSourceSelection,
    connectedProviderIds: Set<TrackingProviderId>
): TrackingSourceSelection {
    return TrackingSourceSelection(
        watchProgressSource = effectiveWatchProgressSource(requested.watchProgressSource) {
            it in connectedProviderIds
        },
        librarySourceMode = effectiveLibrarySourceMode(requested.librarySourceMode) {
            it in connectedProviderIds
        }
    )
}

fun availableWatchProgressSources(
    connectedProviderIds: Set<TrackingProviderId>
): List<WatchProgressSource> = buildList {
    add(WatchProgressSource.NUVIO_SYNC)
    if (TrackingProviderId.TRAKT in connectedProviderIds) add(WatchProgressSource.TRAKT)
}

fun availableLibrarySourceModes(
    connectedProviderIds: Set<TrackingProviderId>
): List<LibrarySourceMode> = buildList {
    add(LibrarySourceMode.LOCAL)
    if (TrackingProviderId.TRAKT in connectedProviderIds) add(LibrarySourceMode.TRAKT)
    if (TrackingProviderId.SIMKL in connectedProviderIds) add(LibrarySourceMode.SIMKL)
}
