package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AudioCastellano
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.ui.screens.player.TrackInfo

/**
 * La pista con la que empieza un anime (regla común, sección 3). Con «Audio del anime» en Japonés no cambia nada:
 * el reproductor ya prefiere el japonés. En Castellano suena la castellana si el vídeo la trae; si no, la japonesa con
 * subtítulos, como siempre.
 */
object PistaAnime {

    private val COMENTARIO = Regex("""comment|comentar|audio ?descri|descriptive""", RegexOption.IGNORE_CASE)
    private val LATINO = Regex("""\b(lat|latin|latino|latam|latinoam[eé]rica)\b|🇲🇽""", RegexOption.IGNORE_CASE)
    private val DE_ESPANA = Regex("""castellano|espa[nñ]a|spain|european|\(es\)""", RegexOption.IGNORE_CASE)

    /**
     * El `index` de la pista que tiene que sonar, o null si vale la que suena ([elegida]). Solo cuenta una pista marcada
     * como español (`es`, `spa`, `es-ES`…) que sea castellano: una japonesa sin idioma de una publicación «Japonés y
     * castellano» no debe pasar por castellana, y una latina (`es-419`, «Latino») nunca se pone sola.
     */
    fun inicial(pistas: List<TrackInfo>, ajuste: AudioDelAnime, textoFuente: String?, elegida: Int): Int? {
        if (ajuste != AudioDelAnime.CASTELLANO) return null
        // Si la publicación dice latino, una pista `spa` sin más puede ser la latina: solo vale la que se diga de España.
        val fuenteLatina = textoFuente != null && LATINO.containsMatchIn(textoFuente)
        val castellana = pistas.firstOrNull { t ->
            IdiomaPista.grupo(t.language) == "es" && !COMENTARIO.containsMatchIn(t.name) &&
                AudioCastellano.esCastellano(t.language, t.name, textoFuente) &&
                (!fuenteLatina || t.language?.lowercase() == "es-es" || DE_ESPANA.containsMatchIn(t.name))
        } ?: return null
        return castellana.index.takeIf { it != elegida }
    }
}
