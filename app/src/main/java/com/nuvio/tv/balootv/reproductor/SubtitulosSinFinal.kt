package com.nuvio.tv.balootv.reproductor

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Consumer
import androidx.media3.extractor.text.CuesWithTiming
import androidx.media3.extractor.text.SubtitleParser

/**
 * Los subtítulos de un MP4 (tx3g) no dicen cuánto duran: se quitan cuando llega una muestra vacía. Hay copias que no llevan ninguna,
 * y cada línea se quedaba en pantalla hasta la siguiente (en «Duna: Parte dos», más de un minuto y medio). Mientras una pista no
 * haya traído ninguna vacía, a cada línea se le pone lo que se tarda en leerla ([duracionUs]). La siguiente la sigue quitando antes.
 */
class SubtitulosSinFinal(private val base: SubtitleParser.Factory) : SubtitleParser.Factory by base {

    override fun create(format: Format): SubtitleParser {
        val lector = base.create(format)
        return if (format.sampleMimeType == MimeTypes.APPLICATION_TX3G) ConFinal(lector) else lector
    }

    private class ConFinal(private val base: SubtitleParser) : SubtitleParser by base {
        /** Esta pista sí dice cuándo se quita cada línea. No se olvida al saltar en el vídeo. */
        private var traeVacias = false

        override fun parse(data: ByteArray, offset: Int, length: Int, outputOptions: SubtitleParser.OutputOptions, output: Consumer<CuesWithTiming>) =
            base.parse(data, offset, length, outputOptions) { c ->
                if (c.cues.isEmpty()) traeVacias = true
                output.accept(
                    if (traeVacias || c.durationUs != C.TIME_UNSET) c
                    else CuesWithTiming(c.cues, c.startTimeUs, duracionUs(c.cues.sumOf { it.text?.length ?: 0 })),
                )
            }
    }

    companion object {
        private const val MINIMO_US = 3_000_000L
        private const val MAXIMO_US = 7_000_000L

        /** Un segundo y 70 ms por letra, entre 3 y 7 segundos, que es lo más que suele durar una línea. */
        fun duracionUs(letras: Int): Long = (1_000_000L + letras * 70_000L).coerceIn(MINIMO_US, MAXIMO_US)
    }
}
