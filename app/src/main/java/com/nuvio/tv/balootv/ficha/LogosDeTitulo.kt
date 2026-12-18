package com.nuvio.tv.balootv.ficha

import com.nuvio.tv.core.tmdb.TmdbMetadataService
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.domain.model.ContentType
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException

/**
 * El logotipo del título enfocado en la cabecera de Películas, Series y Anime: el mismo que la ficha (TMDB, en
 * castellano si lo hay, si no en inglés o sin texto). Lo pide la portada cuando el foco se queda quieto, no al pasar
 * de largo; aquí se recuerda en memoria lo sabido, también «no tiene», para no volver a pedirlo. Un fallo de red no se
 * recuerda: la próxima vez se vuelve a probar. Mientras no llega, la cabecera enseña el nombre en texto.
 */
@Singleton
class LogosDeTitulo(
    private val idTmdb: suspend (id: String, tipo: String) -> String?,
    private val logo: suspend (idTmdb: String, esSerie: Boolean) -> String?,
) {
    @Inject constructor(tmdb: TmdbService, metadatos: TmdbMetadataService) : this(
        idTmdb = { id, tipo -> tmdb.ensureTmdbId(id, tipo) },
        logo = { id, serie -> metadatos.fetchLogo(id, if (serie) ContentType.SERIES else ContentType.MOVIE) },
    )

    private val sabidos = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > MAXIMO
    }

    /** Lo ya sabido, al momento: el logotipo, [SIN_LOGO] si no tiene, o null si aún no se ha preguntado. */
    fun sabido(id: String, tipo: String): String? = synchronized(sabidos) { sabidos[clave(id, tipo)] }

    /** El logotipo de [id], o null si no tiene o no se ha podido saber. */
    suspend fun de(id: String, tipo: String): String? {
        sabido(id, tipo)?.let { return it.takeIf { l -> l != SIN_LOGO } }
        val encontrado = try {
            val tmdb = idTmdb(id, tipo) ?: return null
            logo(tmdb, esSerie(tipo))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return null
        }
        synchronized(sabidos) { sabidos[clave(id, tipo)] = encontrado ?: SIN_LOGO }
        return encontrado
    }

    private fun clave(id: String, tipo: String) = "${if (esSerie(tipo)) "tv" else "movie"}|$id"
    private fun esSerie(tipo: String) = tipo.equals("series", true) || tipo.equals("tv", true) || tipo.equals("anime", true)

    companion object {
        const val SIN_LOGO = ""
        /** Lo que se recuerda como mucho (unas filas enteras recorridas); lo más viejo se olvida. */
        const val MAXIMO = 300
    }
}

