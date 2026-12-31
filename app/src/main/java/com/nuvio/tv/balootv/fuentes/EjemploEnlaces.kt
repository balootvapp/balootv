package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases

/**
 * Las dos filas de ejemplo de la vista previa de «Cómo mostrar los enlaces»: datos inventados (ni títulos ni fuentes
 * reales), redactados con la misma regla que la lista de verdad ([FilasFuente.fila]). [varios]: si hay más de un
 * servicio activo, para «Solo con varios». El audio es el que se busca.
 */
object EjemploEnlaces {

    val FUENTE_1: String get() = Frases.fuentes.ejemploFuente
    val FUENTE_2: String get() = Frases.fuentes.ejemploOtraFuente

    /** El audio en el nombre de un fichero. El original no se dice, y en su sitio va el [codec]. */
    private fun dicho(codec: String): String =
        if (PreferenciasAparato.contenido == IdiomaContenido.VERSION_ORIGINAL) codec else Frases.contenido.nombreAudio

    fun filas(vista: VistaEnlaces, varios: Boolean): List<FilaFuente> = listOf(
        LineaFuente(
            stream = null, principal = "", detalle = "", etiqueta = EtiquetaFuente.LISTA,
            formato = Formato("4K", Hdr.DV, Frases.contenido.nombreAudio, "DTS"),
            servicio = Servicio.TORBOX.takeIf { varios },
            calidad = Calidad(2160, Hdr.DV, null, Audio.DTS, Tipo.REMUX, 58_400_000_000, false),
            idioma = PreferenciasAparato.contenido.reglas.confirmado,
            fuente = FUENTE_1, servicioDe = Servicio.TORBOX,
            fichero = "Pelicula.De.Ejemplo.2026.2160p.UHD.Remux.DV.${dicho("HEVC")}.DTS-HD.Ingles.Atmos.mkv",
        ),
        LineaFuente(
            stream = null, principal = "", detalle = "", etiqueta = EtiquetaFuente.LISTA,
            formato = Formato("1080p", Hdr.SDR, Frases.contenido.nombreAudio, "AC-3"),
            servicio = Servicio.ALLDEBRID.takeIf { varios },
            calidad = Calidad(1080, Hdr.SDR, null, Audio.AC3, Tipo.WEBDL, 6_200_000_000, false),
            idioma = PreferenciasAparato.contenido.reglas.confirmado,
            fuente = FUENTE_2, servicioDe = Servicio.ALLDEBRID,
            fichero = "Pelicula de ejemplo (2026) 1080p WEB-DL ${dicho("H264")} AC3 5.1.mkv",
        ),
    ).map { FilasFuente.fila(it, conResolucion = true, vista = vista) }
}
