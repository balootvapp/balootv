package com.nuvio.tv.balootv.historial

import com.nuvio.tv.balootv.inicio.Ids
import com.nuvio.tv.balootv.inicio.Tipo
import com.nuvio.tv.balootv.inicio.Titulo
import com.nuvio.tv.data.remote.dto.trakt.TraktHistoryItemDto
import java.io.File
import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Una vez, como se guarda. [titulo]: la clave del suyo en [HistorialGuardado.titulos], que en una serie larga es el mismo cientos de veces.
 * [quitada]: cuándo se quitó aquí, solo en lo que Trakt aún no sabe.
 */
@Serializable
data class VezVista(
    val id: Long, val titulo: String, val vistoEn: Long, val temporada: Int? = null, val numero: Int? = null, val nombre: String? = null,
    val quitada: Long? = null,
)

/** El historial de [cuenta] que hay en la tele. [entero]: cuándo se bajó entero por última vez. */
@Serializable
data class HistorialGuardado(
    val cuenta: String, val entero: Long, val titulos: Map<String, Titulo>, val veces: List<VezVista>, val version: Int = VERSION,
) {
    val entradas: List<EntradaHistorial> by lazy {
        veces.mapNotNull { v ->
            val titulo = titulos[v.titulo] ?: return@mapNotNull null
            val episodio = if (v.temporada != null && v.numero != null) EpisodioVisto(v.temporada, v.numero, v.nombre) else null
            EntradaHistorial(v.id, titulo, episodio, Instant.ofEpochMilli(v.vistoEn))
        }
    }

    fun sin(ids: Set<Long>): HistorialGuardado = copy(veces = veces.filterNot { it.id in ids })

    /** Solo esas veces, con sus títulos. */
    fun solo(ids: Set<Long>): HistorialGuardado = copy(veces = veces.filter { it.id in ids }).limpio()

    /** Las mismas, quitadas en [momento]; null, en su sitio otra vez. */
    fun quitadas(momento: Long?): HistorialGuardado = copy(veces = veces.map { it.copy(quitada = momento) })

    /** Con las de [otro] que no estén ya. */
    fun mas(otro: HistorialGuardado): HistorialGuardado {
        val hay = veces.mapTo(HashSet()) { it.id }
        return copy(titulos = otro.titulos + titulos, veces = veces + otro.veces.filterNot { it.id in hay })
    }

    /** Con lo que ha dado Trakt [desde] ese momento, que manda: lo que ya no venga se ha quitado en otro aparato. */
    fun con(items: List<TraktHistoryItemDto>, desde: Long): HistorialGuardado {
        val nuevas = de(cuenta, entero, items)
        val ids = nuevas.veces.mapTo(HashSet()) { it.id }
        val juntas = nuevas.veces + veces.filter { it.vistoEn < desde && it.id !in ids }
        return copy(titulos = titulos + nuevas.titulos, veces = juntas).limpio()
    }

    private fun limpio(): HistorialGuardado {
        val usados = veces.mapTo(HashSet()) { it.titulo }
        return copy(titulos = titulos.filterKeys(usados::contains))
    }

    companion object {
        const val VERSION = 1
        const val FICHERO = "historial_trakt.json"
        private val json = Json { ignoreUnknownKeys = true }

        fun de(cuenta: String, entero: Long, items: List<TraktHistoryItemDto>): HistorialGuardado {
            val titulos = HashMap<String, Titulo>()
            val veces = items.mapNotNull { item ->
                val id = item.id ?: return@mapNotNull null
                val visto = instante(item.watchedAt) ?: return@mapNotNull null
                val titulo = tituloDe(item) ?: return@mapNotNull null
                val episodio = item.episode
                if (titulo.tipo == Tipo.SERIE && (episodio?.season == null || episodio.number == null)) return@mapNotNull null
                titulos[titulo.clave] = titulo
                VezVista(id, titulo.clave, visto.toEpochMilli(), episodio?.season, episodio?.number, episodio?.title)
            }.distinctBy { it.id }
            return HistorialGuardado(cuenta, entero, titulos, veces)
        }

        private fun tituloDe(item: TraktHistoryItemDto): Titulo? {
            val serie = item.show
            val pelicula = item.movie
            val (tipo, ids, nombre) = when {
                serie != null -> Triple(Tipo.SERIE, serie.ids, serie.title)
                pelicula != null -> Triple(Tipo.PELICULA, pelicula.ids, pelicula.title)
                else -> return null
            }
            if (ids?.tmdb == null && ids?.trakt == null) return null
            return Titulo.minimo(tipo, Ids(ids.tmdb, ids.imdb, ids.trakt), nombre.orEmpty(), serie?.year ?: pelicula?.year)
        }

        private fun instante(texto: String?): Instant? = try {
            texto?.let(Instant::parse)
        } catch (_: DateTimeParseException) {
            null
        }

        fun leer(fichero: File): HistorialGuardado? =
            runCatching { json.decodeFromString(serializer(), fichero.readText()) }.getOrNull()?.takeIf { it.version == VERSION }

        private fun parteDe(fichero: File) = File(fichero.path + ".parte")

        fun borrar(fichero: File) {
            runCatching { fichero.delete(); parteDe(fichero).delete() }
        }

        fun escribir(fichero: File, guardado: HistorialGuardado) {
            runCatching {
                val parte = parteDe(fichero)
                parte.writeText(json.encodeToString(serializer(), guardado))
                if (!parte.renameTo(fichero)) { fichero.delete(); parte.renameTo(fichero) }
            }
        }
    }
}
