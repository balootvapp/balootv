package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.StreamDebridCacheState
import java.text.Normalizer

/**
 * Lo que el motor sabe de un enlace: su texto visible unido, de dónde viene, si está en la caché del servicio y de
 * qué servicio (null: de una fuente que no pide ninguno). El mismo torrent en dos servicios son dos candidatos.
 */
data class Candidato(
    val texto: String,
    val addon: String,
    val enCache: Boolean,
    val bytes: Long?,
    val infoHash: String?,
    val bingeGroup: String?,
    val stream: Stream?,
    val servicio: Servicio? = null,
) {
    /** Texto en minúsculas y sin acentos, para buscar marcas. */
    val normalizado: String by lazy { normalizar(texto) }

    /** Qué fichero es, venga de la fuente que venga: su torrent y su puesto en él. Null si la fuente no dice el torrent. */
    val publicacion: String? get() = infoHash?.lowercase()?.let { "$it#${stream?.fileIdx}" }

    companion object {
        // [TB+], [RD+], [PM+], [AD+] y el rayo, según el addon. Con Real-Debrid es una estimación del addon:
        // si falla al reproducir, el automático salta al siguiente.
        private val MARCA_CACHE = Regex("""\[(TB|RD|PM|AD)\+]|⚡""")

        // Una fuente pegada ya configurada con varios servicios a la vez dice el de cada enlace al principio del nombre:
        // «AD ⚡ 4K», «TB ⚡ 1080p», «[RD+] Fuente», «[TB⚡] Fuente».
        private val MARCA_SERVICIO = Regex("""^\s*\[?(TB|RD|PM|AD)(?=[+⚡\]\s])""")

        /** El servicio que dice el nombre del enlace, o null si no dice ninguno. */
        fun servicioDeMarca(nombre: String?): Servicio? =
            nombre?.let { MARCA_SERVICIO.find(it) }?.groupValues?.get(1)?.let { c -> Servicio.entries.firstOrNull { it.corto == c } }

        fun desde(stream: Stream): Candidato = desde(stream, ServiciosDeEnlaces.actual)

        fun desde(stream: Stream, mapa: MapaServicios): Candidato {
            val texto = listOfNotNull(stream.name, stream.title, stream.description, stream.behaviorHints?.filename)
                .joinToString("\n")
            return Candidato(
                texto = texto,
                addon = stream.addonName,
                enCache = stream.debridCacheStatus?.state == StreamDebridCacheState.CACHED || MARCA_CACHE.containsMatchIn(texto),
                bytes = stream.behaviorHints?.videoSize ?: stream.debridCacheStatus?.cachedSize,
                infoHash = stream.infoHash,
                bingeGroup = stream.behaviorHints?.bingeGroup,
                stream = stream,
                // La variante instalada sabe su servicio; si no (fuente pegada tal cual), lo dice el enlace.
                servicio = mapa.de(stream.addonName) ?: servicioDeMarca(stream.name),
            )
        }
    }
}

/** Títulos de TMDB para el clasificador y el validador: España, México, original y el de TMDB en inglés. */
data class TitulosTmdb(
    val es: String? = null,
    val mx: String? = null,
    val original: String? = null,
    val en: String? = null,
    /** El idioma en que se rodó, como lo da TMDB («en», «es», «ja»). Null si no se sabe. */
    val idiomaOriginal: String? = null,
    /**
     * Los idiomas en que se rodó, separados por comas y el principal delante («ca,es»), si no basta con [idiomaOriginal]
     * ([Rodaje]). Solo lo mira la versión original.
     */
    val rodaje: String? = null,
) {
    /** En qué se rodó, para la versión original: uno o varios idiomas separados por comas. Null si no se sabe. */
    val rodada: String? get() = rodaje ?: idiomaOriginal
}

private val MARCAS_DIACRITICAS = Regex("\\p{M}+")
private val NO_ALFANUMERICO = Regex("[^a-z0-9]+")

internal fun normalizar(texto: String): String =
    Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(MARCAS_DIACRITICAS, "")

/** Texto normalizado con separadores (., _, -, :, paréntesis…) convertidos en espacios simples, para comparar títulos. */
internal fun comoPalabras(texto: String): String =
    normalizar(texto).replace(NO_ALFANUMERICO, " ").trim()
