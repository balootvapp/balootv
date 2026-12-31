package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.Formato
import com.nuvio.tv.balootv.fuentes.Idioma
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.util.Locale

/** "Castellano · DTS 5.1": cómo se nombra una pista de audio en el panel del reproductor. */
object EtiquetaPista {

    private val LATINO = Regex("latin|\\blat\\b|mexic|419", RegexOption.IGNORE_CASE)
    private val CANALES = Regex("""\b[1-7]\.[01]\b""")

    /**
     * [textoFuente]: nombre de la fuente o del fichero, que decide las pistas sin idioma ("und"). [idiomaFuente] y
     * [originalEnEspanol], como en [com.nuvio.tv.balootv.fuentes.ReglasContenido.esAudio]. [idiomaOriginal], como en
     * [PistasAudio.visibles]: solo cuenta en versión original.
     */
    fun audio(
        t: TrackInfo,
        textoFuente: String? = null,
        idiomaFuente: Idioma? = null,
        originalEnEspanol: Boolean = false,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaOriginal: String? = null,
    ): String {
        val idioma = idiomaAudio(t, textoFuente, idiomaFuente, originalEnEspanol, contenido, idiomaOriginal) ?: return t.name
        val nombre = t.name.lowercase()
        val formato = listOfNotNull(
            codec(t.codec) ?: codec(nombre),
            canales(t.channelCount) ?: CANALES.find(nombre)?.value?.let { if (it == "2.0") Frases.pistas.estereo else it },
        ).joinToString(" ")
        return if (formato.isEmpty()) idioma else "$idioma · $formato"
    }

    /**
     * Las etiquetas de [visibles] en el panel, sabiendo qué [todas] trae el vídeo ([PistasAudio.paraNombrar]). Donde el enlace manda
     * en pantalla, las que se leen igual llevan número («Español · AC-3 5.1», «Español 2 · AC-3 5.1»), también las que van con el nombre del
     * fichero («Surround 5.1», «Surround 5.1 · 2»): si no, no hay cómo distinguirlas.
     */
    fun delPanel(
        visibles: List<TrackInfo>,
        todas: List<TrackInfo>,
        textoFuente: String? = null,
        idiomaFuente: Idioma? = null,
        originalEnEspanol: Boolean = false,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaOriginal: String? = null,
    ): List<String> {
        val manda = contenido.reglas.elEnlaceMandaEnPantalla
        val unica = if (manda) PistasAudio.laDelEnlace(todas, contenido, idiomaOriginal) else null
        val veces = mutableMapOf<String, Int>()
        return visibles.map { t ->
            val delEnlace = if (!manda || t.index == unica) idiomaFuente else Idioma.DUDOSO
            val etiqueta = audio(t, textoFuente, delEnlace, originalEnEspanol, contenido, idiomaOriginal)
            val n = (veces[etiqueta] ?: 0) + 1
            veces[etiqueta] = n
            if (n == 1 || !manda) return@map etiqueta
            val idioma = idiomaAudio(t, textoFuente, delEnlace, originalEnEspanol, contenido, idiomaOriginal) ?: return@map Frases.pistas.nombreNumerado(etiqueta, n)
            Frases.pistas.numerado(idioma, n) + etiqueta.removePrefix(idioma)
        }
    }

    /** El idioma de la pista en una palabra («Castellano», «Inglés»…), o null si no se sabe. */
    fun idiomaAudio(
        t: TrackInfo,
        textoFuente: String? = null,
        idiomaFuente: Idioma? = null,
        originalEnEspanol: Boolean = false,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaOriginal: String? = null,
    ): String? {
        val reglas = contenido.reglas
        // En versión original suena cualquier idioma, y el aparato no sabe decir todos los códigos («zho»).
        val codigo = if (contenido == IdiomaContenido.VERSION_ORIGINAL) IdiomaPista.grupo(t.language) else t.language
        return reglas.nombrePista(t.language, t.name, textoFuente, idiomaFuente, originalEnEspanol)
            ?: idioma(codigo, t.name, espanol = contenido == IdiomaContenido.CASTELLANO)
            ?: reglas.nombreAudio.takeIf { reglas.esAudio(t.language, t.name, textoFuente, idiomaFuente, originalEnEspanol, idiomaOriginal) }
    }

    /**
     * La etiqueta de formato de la fuente ([formato], sacada del nombre del enlace) con el idioma de la pista que suena
     * ahora ([pista], una de [pistas]): al pasar a inglés en Audio, los controles dicen «Inglés» y no lo que prometía la fuente.
     * [idiomaFuente]: lo que se decidió del enlace. Si no se sabe si la que suena es la que prometía, no se dice que lo sea.
     */
    fun formatoConPista(
        formato: Formato?,
        pista: TrackInfo?,
        pistas: List<TrackInfo>,
        textoFuente: String?,
        idiomaFuente: Idioma? = null,
        originalEnEspanol: Boolean = false,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaOriginal: String? = null,
    ): Formato? {
        if (formato == null || pista == null) return formato
        val idioma = idiomaAudio(pista, textoFuente, PistasAudio.paraNombrar(pista, pistas, idiomaFuente, contenido, idiomaOriginal), originalEnEspanol, contenido, idiomaOriginal)
        return when {
            idioma != null -> formato.copy(nombre = Escrito.fijo(idioma))
            contenido.reglas.elEnlaceMandaEnPantalla && formato.idioma in prometidos(contenido) ->
                formato.copy(nombre = Escrito { Frases.pistas.idiomaPorConfirmar }, audio = null)
            else -> formato
        }
    }

    /** Cómo se llama el audio que promete un enlace bueno, si lo que suena no se sabe si lo es. */
    private fun prometidos(contenido: IdiomaContenido): List<String> =
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) listOf(Frases.pistas.versionOriginal) else listOf(Frases.pistas.latino, Frases.pistas.espanol)

    /** [espanol]: si aquí se le pone nombre al español; en los demás contenidos ya lo ha puesto su `nombrePista`. */
    private fun idioma(codigo: String?, nombre: String, espanol: Boolean): String? {
        val c = codigo?.trim()?.lowercase()?.takeIf { it.isNotEmpty() && it != "und" } ?: IdiomaPista.porNombre(nombre) ?: return null
        if (espanol && (c.startsWith("es") || c == "spa")) return if (LATINO.containsMatchIn(nombre) || c.length > 3 && c != "es-es") Frases.pistas.latino else Frases.pistas.castellano
        val nombreIdioma = Locale.forLanguageTag(c).getDisplayLanguage(Frases.formatos.local)
        if (nombreIdioma.isBlank() || nombreIdioma.equals(c, ignoreCase = true)) return null
        return nombreIdioma.replaceFirstChar { it.titlecase(Frases.formatos.local) }
    }

    private fun codec(mime: String?): String? {
        val m = mime?.lowercase() ?: return null
        return when {
            "eac3" in m || "e-ac-3" in m -> "E-AC-3"
            "ac3" in m || "ac-3" in m -> "AC-3"
            "true-hd" in m || "truehd" in m -> "TrueHD"
            "dts-hd" in m || "dts.hd" in m -> "DTS-HD"
            "dts" in m -> "DTS"
            "mp4a" in m || "aac" in m -> "AAC"
            "opus" in m -> "Opus"
            "flac" in m -> "FLAC"
            else -> null
        }
    }

    private fun canales(n: Int?): String? = when (n) {
        null, 0 -> null
        1 -> Frases.pistas.mono
        2 -> Frases.pistas.estereo
        6 -> "5.1"
        8 -> "7.1"
        else -> Frases.pistas.canales(n)
    }
}
