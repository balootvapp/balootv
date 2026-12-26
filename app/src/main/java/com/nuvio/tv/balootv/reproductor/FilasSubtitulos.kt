package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.NombreFuente

/** Una fila del panel para un subtítulo de fuera: qué es ([texto]) y de dónde sale ([origen], el nombre de su fuente). */
data class FilaSubtitulo(val externo: Externo, val texto: String, val origen: String)

/**
 * Las filas de los subtítulos de fuera en el panel «Audio y subtítulos»: hasta [MAX_DESCARGADOS] en castellano, en el
 * orden de la regla (que ya reparte los huecos entre fuentes, `OrdenSubtitulos.intercalar`), para poder probar otro sin
 * salir del vídeo. La traducción automática no se ofrece, ni apartada, y lo latino no sale.
 *
 * El origen va en la misma fila, apagado: [VIDEO] para las pistas del fichero y, para lo de fuera, el nombre de
 * la fuente que lo trajo ([NombreFuente.visible]), como sale en Ajustes. Hay fuentes más fiables y
 * menos fiables: así cada uno va sabiendo cuál es cuál.
 */
object FilasSubtitulos {

    const val VIDEO = "Vídeo"
    const val CASTELLANO = "Castellano"
    const val MAX_DESCARGADOS = 3

    fun de(opciones: OpcionesSubtitulos): List<FilaSubtitulo> =
        opciones.externos.filter { it.elegible }.take(MAX_DESCARGADOS).mapIndexed { i, e ->
            FilaSubtitulo(e, if (i == 0) CASTELLANO else "$CASTELLANO ${i + 1}", origen(e))
        }

    /** El nombre de la fuente; sin nombre (no debería pasar), «Descargado». */
    fun origen(e: Externo): String = NombreFuente.visible(e.subtitulo.addonName).ifBlank { "Descargado" }
}
