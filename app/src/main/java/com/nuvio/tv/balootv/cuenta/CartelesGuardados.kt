package com.nuvio.tv.balootv.cuenta

import android.content.Context
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.ClienteTmdbInicio
import com.nuvio.tv.balootv.inicio.FichaTmdb
import com.nuvio.tv.balootv.inicio.Tipo
import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.LibraryPreferences
import com.nuvio.tv.data.local.TmdbSettingsDataStore
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.SavedLibraryItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mi lista sin cuenta guarda en la tele el nombre y las imágenes de cada título, y aquí se ponen al día: lo que se guardó con otro
 * idioma del contenido pasa al de ahora. Además, hasta la 1.1.4 el cartel era el del addon (en inglés); los que quedan se cambian
 * por el de TMDB, una vez por título.
 */
@Singleton
class CartelesGuardados @Inject constructor(
    private val guardado: LibraryPreferences,
    private val tmdbService: TmdbService,
    private val tmdbMetadataService: TmdbMetadataService,
    private val tmdbSettingsDataStore: TmdbSettingsDataStore,
    @ApplicationContext private val contexto: Context,
) {
    private val probados = mutableSetOf<String>()

    /** Lo guardado, en [contenido]. Si se cancela a mitad, no se cambia nada. */
    suspend fun ponerAlDia(contenido: RegionContenido) {
        pasarA(contenido)
        quitarLosDeAddon(contenido)
    }

    private suspend fun pasarA(contenido: RegionContenido) {
        val marca = marca(contenido)
        val deOtro = guardado.getAllItems().filter { it.contenido != marca }
        if (deOtro.isEmpty()) return
        // Es la misma ficha que pide Mi lista para los nombres: suele estar ya en el disco.
        val fichas = ClienteTmdbInicio.deLaApp(contexto).en(contenido)
        val cambios = coroutineScope {
            deOtro.map { item ->
                async {
                    runCatching {
                        val tmdbId = tmdbService.ensureTmdbId(item.id, item.type)?.toIntOrNull() ?: return@runCatching null
                        val ficha = fichas.ficha(if (item.type.equals("movie", ignoreCase = true)) Tipo.PELICULA else Tipo.SERIE, tmdbId)
                        ficha?.takeIf { it.entera }?.let { f -> clave(item) to { i: SavedLibraryItem -> i.con(f, marca) } }
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull().toMap()
        }
        currentCoroutineContext().ensureActive()
        if (cambios.isNotEmpty()) guardado.updateItems(cambios)
    }

    private suspend fun quitarLosDeAddon(contenido: RegionContenido) {
        val marca = marca(contenido)
        val pendientes = guardado.getAllItems().filter { it.contenido == marca && noEsDeTmdb(it.poster) && probados.add("${it.type}:${it.id}${marca.orEmpty()}") }
        if (pendientes.isEmpty()) return
        val idioma = tmdbSettingsDataStore.settings.first().language
        // Se guardan todos de una vez: cada escritura hace que Mi lista y el Inicio se recalculen.
        val nuevos = pendientes.mapNotNull { item ->
            runCatching {
                val tmdbId = tmdbService.ensureTmdbId(item.id, item.type) ?: return@runCatching null
                val cartel = tmdbMetadataService.fetchEnrichment(tmdbId, ContentType.fromString(item.type), idioma)?.poster ?: return@runCatching null
                clave(item) to cartel
            }.getOrNull()
        }.toMap()
        currentCoroutineContext().ensureActive()
        if (nuevos.isNotEmpty()) guardado.updatePosters(nuevos)
    }

    private fun clave(item: SavedLibraryItem) = item.id to item.type.lowercase()

    companion object {
        /** Un cartel que no viene de TMDB es el del addon: sale en el idioma original. Sin cartel no hay nada que cambiar. */
        fun noEsDeTmdb(cartel: String?): Boolean = !cartel.isNullOrBlank() && "image.tmdb.org" !in cartel

        /** Lo que se apunta en cada título guardado con [contenido]. */
        fun marca(contenido: RegionContenido): String? = contenido.enClave.ifEmpty { null }

        /** La de lo que se guarda ahora. */
        fun marcaDeAhora(): String? = marca(PreferenciasAparato.region)

        /** Este título con el nombre y las imágenes de [ficha]; lo que ella no trae se queda. */
        private fun SavedLibraryItem.con(ficha: FichaTmdb, marca: String?): SavedLibraryItem = copy(
            name = ficha.titulo.titulo.ifBlank { name },
            // Al tamaño que guarda la ficha: el cartel más grande lo necesita.
            poster = ficha.titulo.cartel?.replace("/w342/", "/w500/") ?: poster,
            logo = ficha.titulo.logo ?: logo,
            description = ficha.titulo.sinopsis ?: description,
            contenido = marca,
        )
    }
}
