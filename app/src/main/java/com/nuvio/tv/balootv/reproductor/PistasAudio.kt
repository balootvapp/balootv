package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AudioCastellano
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.util.Locale

/**
 * Qué pistas de audio enseña el panel «Audio y subtítulos»: todo el castellano y la versión original
 * (en anime, el japonés). Nada de catalán, gallego, euskera, latino ni otros doblajes, salvo que sean la original.
 * Solo decide lo que se ve: la elección automática y las preferencias siguen con la lista entera.
 */
object PistasAudio {

    private val COMENTARIO = Regex(
        """comment|comentar|audio ?descri|audiodescri|descriptive|visually impaired|\bdescripci""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [idiomaOriginal]: el de la ficha (ISO 639-1, o lo que traiga TMDB), nulo si aún no se sabe. [textoFuente]: nombre
     * de la fuente o del fichero, que decide las pistas sin idioma. [elegida]: `index` de la que suena.
     * Conserva el orden y los `index` del fichero.
     */
    fun visibles(
        pistas: List<TrackInfo>,
        idiomaOriginal: String?,
        anime: Boolean,
        textoFuente: String?,
        elegida: Int,
    ): List<TrackInfo> {
        if (pistas.size <= 1) return pistas
        val original = if (anime) "ja" else IdiomaPista.grupo(idiomaOriginal)
        val grupos = pistas.map { IdiomaPista.grupo(it.language) }
        // Con otro idioma declarado no es castellano aunque el nombre lo diga (catalán, gallego y euskera llamados
        // «European Spanish»): manda el código, como en la etiqueta del panel.
        val castellano = pistas.mapIndexed { i, t ->
            (grupos[i] == null || grupos[i] == "es") && AudioCastellano.esCastellano(t.language, t.name, textoFuente)
        }
        val enOriginal = pistas.indices.filter { !castellano[it] && original != null && grupos[it] == original }
        val hayCastellano = castellano.any { it }
        // Red de seguridad: sin castellano ni original reconocibles no hay nada que filtrar con criterio.
        if (!hayCastellano && enOriginal.isEmpty()) return pistas
        val originalSinComentarios = enOriginal.filterNot { COMENTARIO.containsMatchIn(pistas[it].name) }
            .ifEmpty { enOriginal }
            .toSet()
        return pistas.filterIndexed { i, pista ->
            castellano[i] || i in originalSinComentarios || grupos[i] == null || pista.index == elegida
        }
    }
}

/**
 * Idioma de una pista o de una ficha reducido a un grupo comparable: `eng`, `en-US` y `en` son `en`; `fre`/`fra` son
 * `fr`; `baq`/`eus` son `eu`; el chino (`zh`, `chi`, `zho`, `cmn`, `yue` y el `cn` de TMDB) es `zh`. Nulo si no dice
 * nada (`und`, vacío, `xx`…).
 */
object IdiomaPista {

    private val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx", "mis", "xx", "qaa", "none")

    /** ISO 639-2 bibliográficos y otros alias que `Locale` no traduce. */
    private val ALIAS = mapOf(
        "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl",
        "fre" to "fr", "geo" to "ka", "ger" to "de", "gre" to "el", "ice" to "is", "mac" to "mk", "mao" to "mi",
        "may" to "ms", "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy", "scc" to "sr",
        "scr" to "hr", "iw" to "he", "in" to "id", "ji" to "yi", "jw" to "jv", "mo" to "ro",
        // Chino: TMDB llama `cn` al cantonés y `zh` al mandarín; en una pista da igual, es el mismo grupo.
        "cn" to "zh", "zho" to "zh", "cmn" to "zh", "yue" to "zh", "zhs" to "zh", "zht" to "zh",
        "nb" to "no", "nn" to "no", "nob" to "no", "nno" to "no", "nor" to "no",
        "fil" to "tl", "tgl" to "tl",
    )

    /** ISO 639-2/T (tres letras) a 639-1, sacado de la tabla de Java. */
    private val TRES_LETRAS: Map<String, String> by lazy {
        Locale.getISOLanguages().mapNotNull { dos ->
            runCatching { Locale(dos).isO3Language }.getOrNull()?.takeIf { it.length == 3 }?.let { it to dos }
        }.toMap()
    }

    fun grupo(codigo: String?): String? {
        val c = codigo?.trim()?.lowercase()?.replace('_', '-')?.substringBefore('-').orEmpty()
        if (c in SIN_IDIOMA || !c.all { it in 'a'..'z' }) return null
        ALIAS[c]?.let { return it }
        val dos = when (c.length) {
            2 -> c
            3 -> TRES_LETRAS[c] ?: c
            else -> c
        }
        return ALIAS[dos] ?: dos
    }
}
