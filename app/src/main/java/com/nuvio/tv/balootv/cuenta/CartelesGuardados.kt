package com.nuvio.tv.balootv.cuenta

import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.domain.model.ContentType
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mi lista sin cuenta guardaba el cartel que traía la ficha, que era el del addon (en inglés). Desde la 1.1.4 la
 * ficha guarda el de TMDB en castellano; esto cambia los que ya estaban guardados, una vez por título.
 */
@Singleton
class CartelesGuardados @Inject constructor(
    private val guardado: LibraryPreferences,
    private val tmdbService: TmdbService,
    private val tmdbMetadataService: TmdbMetadataService,
    private val tmdbSettingsDataStore: TmdbSettingsDataStore,
) {
    private val probados = mutableSetOf<String>()

    suspend fun ponerEnCastellano() {
        val pendientes = guardado.getAllItems().filter { noEsDeTmdb(it.poster) && probados.add("${it.type}:${it.id}") }
        if (pendientes.isEmpty()) return
        val idioma = tmdbSettingsDataStore.settings.first().language
        // Se guardan todos de una vez: cada escritura hace que Mi lista y el Inicio se recalculen.
        val nuevos = pendientes.mapNotNull { item ->
            runCatching {
                val tmdbId = tmdbService.ensureTmdbId(item.id, item.type) ?: return@runCatching null
                val cartel = tmdbMetadataService.fetchEnrichment(tmdbId, ContentType.fromString(item.type), idioma)?.poster ?: return@runCatching null
                (item.id to item.type.lowercase()) to cartel
            }.getOrNull()
        }.toMap()
        if (nuevos.isNotEmpty()) guardado.updatePosters(nuevos)
    }

    companion object {
        /** Un cartel que no viene de TMDB es el del addon: sale en el idioma original. Sin cartel no hay nada que cambiar. */
        fun noEsDeTmdb(cartel: String?): Boolean = !cartel.isNullOrBlank() && "image.tmdb.org" !in cartel
    }
}
