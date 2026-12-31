package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.ui.screens.player.TrackInfo

/**
 * La pista con la que empieza un anime (regla común, sección 3). Con «Audio del anime» en Japonés no cambia nada:
 * el reproductor ya prefiere el japonés. En doblado suena la del idioma que se busca si el vídeo la trae; si no, la
 * japonesa con subtítulos, como siempre. En versión original suena siempre la japonesa y el ajuste no cuenta.
 */
object PistaAnime {

    private val COMENTARIO = Regex("""comment|comentar|audio ?descri|descriptive""", RegexOption.IGNORE_CASE)

    /**
     * El `index` de la pista que tiene que sonar, o null si vale la que suena ([elegida]). Solo cuenta una pista marcada
     * como español (`es`, `spa`, `es-ES`…) y que sea del doblaje que se busca: una japonesa sin idioma de una publicación
     * «Japonés y castellano» no debe pasar por castellana, y la del otro español nunca se pone en lugar de la japonesa.
     */
    fun inicial(
        pistas: List<TrackInfo>,
        ajuste: AudioDelAnime,
        textoFuente: String?,
        elegida: Int,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Int? {
        val sinJapones = pistas.none { t -> IdiomaPista.grupo(t.language).let { it == null || it == "ja" } }
        fun puesto(t: TrackInfo) = if (IdiomaPista.grupo(t.language) != "es" || COMENTARIO.containsMatchIn(t.name)) 0 else
            contenido.reglas.puestoDoblajeAnime(t.language, t.name, textoFuente, pedido = ajuste == AudioDelAnime.CASTELLANO, sinJapones = sinJapones)
        val (pista, puesto) = pistas.map { it to puesto(it) }.maxByOrNull { it.second } ?: return null
        return pista.index.takeIf { puesto > 0 && it != elegida }
    }
}
