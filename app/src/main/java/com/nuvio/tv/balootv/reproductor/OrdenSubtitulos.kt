package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.domain.model.Subtitle
import java.text.Normalizer

/** Qué es un subtítulo de fuera «en español», por su etiqueta, lo que dice el addon y su texto. */
enum class ClaseExterno {
    /** Leído, completo, y su texto es castellano. */
    CASTELLANO,
    /** Leído y completo, pero sus palabras no deciden. Vale como «Castellano», detrás de los que sí. */
    NO_SE_SABE,
    /** Aún no se ha leído (o no se pudo bajar). No se enseña ni se pone solo. */
    SIN_LEER,
    /** Leído, pero con muy pocas líneas: forzados o un trozo. No vale como «Castellano». */
    TROZO,
    /** Latino por la etiqueta, el nombre o el texto (aunque además sea automático). No sale en el panel ni se pone solo. */
    LATINO,
    /** Traducción automática según el addon, el nombre o el texto, y no latina. Va apartada; nunca se pone sola. */
    AUTOMATICA,
}

data class Externo(val subtitulo: Subtitle, val clase: ClaseExterno, val casaConCopia: Boolean) {
    /** Vale como «Castellano» (en el panel y para ponerse solo): leído, completo, ni latino ni automático. */
    val elegible: Boolean get() = clase == ClaseExterno.CASTELLANO || clase == ClaseExterno.NO_SE_SABE

    /** Latino o automático: no vale, va detrás en el orden y nunca se elige solo (en el panel solo sale lo automático). */
    val apartado: Boolean get() = clase == ClaseExterno.LATINO || clase == ClaseExterno.AUTOMATICA
}

/**
 * Ordena los subtítulos de fuera en español según la regla común de subtítulos, igual
 * que el móvil (`balootv-movil`, `Pistas.kt` y `SubtitulosDeFuera.kt`): primero los que valen (el que casa
 * con la copia, luego castellano por el texto, luego los que no se sabe), en el orden del addon dentro de cada grupo;
 * después lo demás, con los latinos y los automáticos apartados al final.
 *
 * El addon de la tele no da valoración ni descargas (visto en sus respuestas): dentro de cada grupo manda su orden.
 */
object OrdenSubtitulos {

    /** Cuántos de fuera se bajan y se leen como mucho por vídeo, como en el móvil. */
    const val MAX_LEER = 5

    // «ea» y «spl» son los códigos de algunos addons para el español de América: cuentan como español, y como latino.
    private val ESPANOL = setOf("es", "spa", "spn", "esp", "castellano", "spanish", "espanol", "español", "ea", "spl")
    private val AUTOMATICA_EN_NOMBRE = Regex(
        """machine[ ._-]?translat|auto[ ._-]?translat|ai[ ._-]translat|\bdeepl\b|google[ ._-]?translat|traduccion[ ._-]automatica""",
    )

    /** Si la etiqueta dice español, de donde sea (es, spa, es-419, es-MX…). */
    fun esEspanol(lang: String?): Boolean {
        val c = lang?.trim()?.lowercase()?.replace('_', '-') ?: return false
        return c in ESPANOL || c.substringBefore('-') in setOf("es", "spa")
    }

    /** Lo que se mira para decidir por el nombre: addon, id y nombre de la publicación. */
    fun nombre(s: Subtitle): String = listOfNotNull(s.addonName, s.id, s.nombrePublicacion, s.grupoPublicacion).joinToString(" ")

    /** Marcado como automático sin leerlo: por el addon o por el nombre. */
    private fun automaticaSinLeer(s: Subtitle): Boolean =
        s.automaticaSegunAddon || AUTOMATICA_EN_NOMBRE.containsMatchIn(normalizar(nombre(s)))

    // Lo latino, antes que lo automático: lo latino no se ofrece y lo automático sale apartado.
    fun clase(s: Subtitle, lectura: LecturaTexto?): ClaseExterno = when {
        !SubtitulosCastellano.esCastellano(s.lang, nombre(s)) -> ClaseExterno.LATINO
        automaticaSinLeer(s) -> ClaseExterno.AUTOMATICA
        lectura == null -> ClaseExterno.SIN_LEER
        lectura.variante == VarianteTexto.LATINO -> ClaseExterno.LATINO
        lectura.automatica -> ClaseExterno.AUTOMATICA
        !lectura.completa -> ClaseExterno.TROZO
        lectura.variante == VarianteTexto.CASTELLANO -> ClaseExterno.CASTELLANO
        else -> ClaseExterno.NO_SE_SABE
    }

    /** Si es de la copia que suena: el addon dice que casó por la huella, o es de la misma publicación. */
    fun casaConCopia(s: Subtitle, fichero: String?): Boolean =
        s.casoPor?.trim()?.lowercase() in setOf("h", "hash") || mismaPublicacion(s.nombrePublicacion, fichero)

    /** Los de fuera en español, ordenados: los que valen delante, los apartados al final. */
    fun ordenar(externos: List<Subtitle>, lecturas: Map<String, LecturaTexto>, fichero: String?): List<Externo> =
        externos.asSequence()
            .filter { esEspanol(it.lang) }
            .distinctBy { clave(it) }
            .mapIndexed { i, s -> i to Externo(s, clase(s, lecturas[clave(s)]), casaConCopia(s, fichero)) }
            .sortedWith(
                compareBy<Pair<Int, Externo>>(
                    { !it.second.elegible },
                    { it.second.apartado },
                    { !it.second.casaConCopia },
                    { if (it.second.clase == ClaseExterno.CASTELLANO) 0 else 1 },
                    { it.first },
                ),
            )
            .map { it.second }
            .toList()

    /** El mejor de fuera para «Castellano», o null si ninguno vale. */
    fun mejor(ordenados: List<Externo>): Externo? = ordenados.firstOrNull { it.elegible }

    /**
     * Los que hay que bajar y leer: los [MAX_LEER] primeros que podrían ser castellano (en español y sin apartar ya por
     * la etiqueta, el nombre o el addon), los que casan con la copia delante y luego en el orden del addon, menos los
     * ya leídos.
     */
    fun porLeer(externos: List<Subtitle>, lecturas: Map<String, LecturaTexto>, fichero: String?): List<Subtitle> =
        externos.asSequence()
            .filter { esEspanol(it.lang) && clase(it, null) == ClaseExterno.SIN_LEER }
            .distinctBy { clave(it) }
            .sortedBy { !casaConCopia(it, fichero) }
            .take(MAX_LEER)
            .filter { lecturas[clave(it)] == null }
            .toList()

    /** La clave de una lectura: la dirección del subtítulo (el id no es único entre addons). */
    fun clave(s: Subtitle): String = s.url

    private val PISTA = Regex("""_track\d+_\[\w+]$""")
    private val EXTENSION = Regex("""\.(mkv|mp4|avi|m4v|webm|ts|srt)$""")
    private val RESOLUCION = Regex("""\b(2160p|1080p|720p|480p|4k)\b""")
    private val ORIGEN = Regex("""\b(web-?dl|webrip|bluray|blu-ray|bdrip|brrip|remux|hdtv|dvdrip)\b""")
    private val GRUPO = Regex("""-([a-z0-9]+)$""")

    /**
     * El subtítulo se hizo para esta publicación: el mismo nombre, o el mismo grupo con la misma resolución y origen.
     * Sin nombre de un lado, no se sabe (false). Igual que `SubtitulosDeFuera.mismaPublicacion` del móvil.
     */
    fun mismaPublicacion(publicacion: String?, fichero: String?): Boolean {
        val a = limpiar(publicacion ?: return false)
        val b = limpiar(fichero ?: return false)
        if (a.isEmpty() || b.isEmpty()) return false
        if (plano(a) == plano(b)) return true
        val grupoA = grupo(a) ?: return false
        if (grupoA != grupo(b)) return false
        val resA = RESOLUCION.find(a)?.value
        val resB = RESOLUCION.find(b)?.value
        val origenA = ORIGEN.find(a)?.value?.replace("-", "")
        val origenB = ORIGEN.find(b)?.value?.replace("-", "")
        return resA == resB && origenA == origenB && resA != null
    }

    private fun limpiar(t: String): String = normalizar(t.trim()).replace(EXTENSION, "").replace(PISTA, "")

    private fun plano(t: String) = t.replace(Regex("[^a-z0-9]+"), " ").trim()

    // «…H.264-GRUPO» → «grupo»; sin guion al final, no hay grupo.
    private fun grupo(t: String): String? = GRUPO.find(t.replace(Regex("""\s+"""), "."))?.groupValues?.get(1)

    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
