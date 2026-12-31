package com.nuvio.tv.balootv.simkl

import androidx.compose.runtime.snapshotFlow
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.tracking.TrackingLibraryProvider
import com.nuvio.tv.core.tracking.TrackingProviderId
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.domain.model.LibraryEntry
import com.nuvio.tv.domain.model.LibraryEntryInput
import com.nuvio.tv.domain.model.LibraryListTab
import com.nuvio.tv.domain.model.ListMembershipChanges
import com.nuvio.tv.domain.model.ListMembershipSnapshot
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Mi lista con SIMKL: la lista de pendientes («Plan to watch»), donde se apunta y se quita con «+»,
 * y debajo las listas personales de SIMKL (solo PRO y VIP), que solo se leen. Sale de lo que trajo la última
 * sincronización, así que abrir Mi lista no gasta peticiones.
 */
@Singleton
class BibliotecaSimkl @Inject constructor(
    cuenta: CuentaSimkl,
    private val sincronizacion: SincronizacionSimkl,
) : TrackingLibraryProvider {
    override val providerId = TrackingProviderId.SIMKL
    override val isAuthenticated: Flow<Boolean> = cuenta.vinculada
    override val isRefreshing: Flow<Boolean> = flowOf(false)

    override val items: Flow<List<LibraryEntry>> = sincronizacion.biblioteca.map(::entradas).distinctUntilChanged()

    override val tabs: Flow<List<LibraryListTab>> = 
        combine(sincronizacion.biblioteca, snapshotFlow { Frases.idioma }) { e, _ -> pestanas(e) }.distinctUntilChanged()

    override fun recognizesListKey(key: String): Boolean = key.startsWith(PREFIJO)

    override fun observeMembership(itemId: String, itemType: String): Flow<Set<String>> =
        items.map { lista -> lista.filter { esElMismo(it, itemId, itemType) }.flatMapTo(linkedSetOf()) { it.listKeys } }
            .distinctUntilChanged()

    override fun toggledDefaultMembership(currentMembership: Map<String, Boolean>): Map<String, Boolean> =
        currentMembership + (PENDIENTES to (currentMembership[PENDIENTES] != true))

    /** Solo la lista de pendientes: las personales no se pueden tocar desde la tele. */
    override suspend fun getMembershipSnapshot(item: LibraryEntryInput): ListMembershipSnapshot {
        val esta = items.first().any { esElMismo(it, item.itemId, item.itemType) && PENDIENTES in it.listKeys }
        return ListMembershipSnapshot(mapOf(PENDIENTES to esta))
    }

    override suspend fun applyMembershipChanges(
        item: LibraryEntryInput,
        changes: ListMembershipChanges,
        destructiveRemovalConfirmed: Boolean,
    ) {
        val quiero = changes.desiredMembership[PENDIENTES] ?: return
        if (getMembershipSnapshot(item).listMembership[PENDIENTES] == quiero) return
        sincronizacion.apuntarPendiente(pendienteDe(item), quiero)
    }

    override suspend fun refresh(intent: TrackingRefreshIntent) = sincronizacion.sincronizar(intent)

    companion object {
        const val PREFIJO = "simkl:"
        const val PENDIENTES = "simkl:pendientes"
        fun claveLista(id: Long) = "${PREFIJO}lista:$id"

        fun pestanas(e: EstadoSincronizacion): List<LibraryListTab> =
            listOf(LibraryListTab(PENDIENTES, Frases.cuentas.simklPendientes, LibraryListTab.Type.WATCHLIST, trackingProviderId = "simkl")) +
                e.listas.map { l ->
                    LibraryListTab(claveLista(l.id), l.nombre.takeUnless { it == LecturaSimkl.SIN_NOMBRE } ?: Frases.miLista.listaSinNombre, LibraryListTab.Type.PERSONAL, trackingProviderId = "simkl", isMembershipDestination = false)
                }

        /**
         * Una entrada por título (puede estar en pendientes y en varias listas a la vez). En las listas personales la
         * «fecha» es su puesto al revés, para que Mi lista (que ordena por fecha, lo último primero) respete el orden de
         * SIMKL.
         */
        fun entradas(e: EstadoSincronizacion): List<LibraryEntry> {
            val porTitulo = LinkedHashMap<Pair<Boolean, String>, LibraryEntry>()
            fun anadir(p: PendienteSimkl, clave: String, fecha: Long) {
                val id = p.ids.contentId ?: return
                val k = p.esPelicula to id
                val previa = porTitulo[k] ?: LibraryEntry(
                    id = id,
                    type = if (p.esPelicula) "movie" else p.tipo.contentType,
                    name = p.titulo,
                    poster = p.urlPoster,
                    background = null,
                    logo = null,
                    description = null,
                    releaseInfo = p.anio?.toString(),
                    imdbRating = null,
                    // Mi lista reconoce el anime por el género.
                    genres = if (p.tipo == TipoSimkl.ANIME) listOf("anime") else emptyList(),
                    addonBaseUrl = null,
                    listedAt = fecha,
                    imdbId = p.ids.imdb,
                    tmdbId = p.ids.tmdb?.toInt(),
                    mediaCategory = if (p.tipo == TipoSimkl.ANIME) "anime" else null,
                    rawPosterUrl = p.urlPoster,
                    trackingProviderId = "simkl",
                    trackingProviderItemId = p.ids.simkl?.toString(),
                )
                porTitulo[k] = previa.copy(
                    listKeys = previa.listKeys + clave,
                    fechaEnLista = previa.fechaEnLista + (clave to fecha),
                    listedAt = minOf(previa.listedAt, fecha),
                )
            }
            e.pendientes.forEach { anadir(it, PENDIENTES, it.anadido) }
            e.listas.forEach { l -> l.titulos.forEachIndexed { i, p -> anadir(p, claveLista(l.id), (l.titulos.size - i).toLong()) } }
            return porTitulo.values.toList()
        }

        fun esElMismo(e: LibraryEntry, itemId: String, itemType: String): Boolean {
            val pelicula = itemType.equals("movie", ignoreCase = true)
            if ((e.type == "movie") != pelicula) return false
            return itemId == e.id || itemId == e.imdbId || (e.tmdbId != null && itemId == "tmdb:${e.tmdbId}")
        }

        fun pendienteDe(item: LibraryEntryInput): PendienteSimkl {
            val tmdb = item.tmdbId?.toLong() ?: item.itemId.takeIf { it.startsWith("tmdb:") }?.removePrefix("tmdb:")?.substringBefore(':')?.toLongOrNull()
            val imdb = item.imdbId ?: item.itemId.takeIf { it.startsWith("tt") }?.substringBefore(':')
            val tipo = if (item.itemType.equals("movie", ignoreCase = true)) TipoSimkl.PELICULA else TipoSimkl.SERIE
            return PendienteSimkl(tipo, item.title, item.year, IdsSimkl(tmdb = tmdb, imdb = imdb), item.poster, 0L)
        }
    }
}
