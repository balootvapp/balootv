package com.nuvio.tv.balootv.reproductor

/** Una fila del panel para un subtítulo de fuera: qué es ([texto]) y, en una palabra, de dónde sale ([origen]). */
data class FilaSubtitulo(val externo: Externo, val texto: String, val origen: String)

data class Filas(val descargados: List<FilaSubtitulo>, val apartados: List<FilaSubtitulo>)

/**
 * Las filas de los subtítulos de fuera en el panel «Audio y subtítulos»: hasta [MAX_DESCARGADOS] en castellano,
 * en el orden de la regla, para poder probar otro sin salir del vídeo; y al final, apartada, la primera traducción
 * automática, por si no hay otra cosa. Lo latino no sale.
 *
 * El origen va en la misma fila, apagado: [VIDEO] para las pistas del fichero y [DESCARGADO] para lo de fuera, que en
 * la tele puede venir de cualquier addon de subtítulos instalado (no hay un único servicio que nombrar).
 */
object FilasSubtitulos {

    const val VIDEO = "Vídeo"
    const val DESCARGADO = "Descargado"
    const val CASTELLANO = "Castellano"
    const val AUTOMATICA = "Traducción automática"
    const val MAX_DESCARGADOS = 3

    fun de(opciones: OpcionesSubtitulos): Filas {
        val validos = opciones.externos.filter { it.elegible }.take(MAX_DESCARGADOS)
        val descargados = validos.mapIndexed { i, e -> FilaSubtitulo(e, if (i == 0) CASTELLANO else "$CASTELLANO ${i + 1}", DESCARGADO) }
        val apartados = listOfNotNull(
            opciones.externos.firstOrNull { it.clase == ClaseExterno.AUTOMATICA }?.let { FilaSubtitulo(it, AUTOMATICA, DESCARGADO) },
        )
        return Filas(descargados, apartados)
    }
}
