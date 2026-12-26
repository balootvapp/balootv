package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio

/**
 * Las dos filas de ejemplo de la vista previa de «Cómo mostrar los enlaces»: datos inventados (ni títulos ni fuentes
 * reales), redactados con la misma regla que la lista de verdad ([FilasFuente.fila]). [varios]: si hay más de un
 * servicio activo, para «Solo con varios».
 */
object EjemploEnlaces {

    const val FUENTE_1 = "Mi fuente"
    const val FUENTE_2 = "Otra fuente"

    fun filas(vista: VistaEnlaces, varios: Boolean): List<FilaFuente> = listOf(
        LineaFuente(
            stream = null, principal = "", detalle = "", etiqueta = EtiquetaFuente.LISTA,
            formato = Formato("4K", Hdr.DV, "Castellano", "DTS"),
            servicio = Servicio.TORBOX.takeIf { varios },
            calidad = Calidad(2160, Hdr.DV, null, Audio.DTS, Tipo.REMUX, 58_400_000_000, false),
            idioma = Idioma.CASTELLANO_SEGURO,
            fuente = FUENTE_1, servicioDe = Servicio.TORBOX,
            fichero = "Pelicula.De.Ejemplo.2026.2160p.UHD.Remux.DV.Castellano.DTS-HD.Ingles.Atmos.mkv",
        ),
        LineaFuente(
            stream = null, principal = "", detalle = "", etiqueta = EtiquetaFuente.LISTA,
            formato = Formato("1080p", Hdr.SDR, "Castellano", "AC-3"),
            servicio = Servicio.ALLDEBRID.takeIf { varios },
            calidad = Calidad(1080, Hdr.SDR, null, Audio.AC3, Tipo.WEBDL, 6_200_000_000, false),
            idioma = Idioma.CASTELLANO_SEGURO,
            fuente = FUENTE_2, servicioDe = Servicio.ALLDEBRID,
            fichero = "Pelicula de ejemplo (2026) 1080p WEB-DL Castellano AC3 5.1.mkv",
        ),
    ).map { FilasFuente.fila(it, conResolucion = true, vista = vista) }
}
