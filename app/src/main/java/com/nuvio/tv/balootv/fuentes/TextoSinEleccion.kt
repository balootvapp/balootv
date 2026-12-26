package com.nuvio.tv.balootv.fuentes

/**
 * Por qué BalooTV no ha empezado solo, para la cabecera de "Cambiar enlace" (nunca una lista sin
 * explicación). Sin castellano en absoluto se usa el aviso de `TextoSinCastellano`.
 */
object TextoSinEleccion {

    fun de(motivo: Motivo?): String? = when (motivo) {
        // Sin castellano seguro (regla común, sección 4): el panel lo dice arriba y enseña lo demás por si se quiere probar.
        Motivo.SOLO_DUDOSO ->
            "Ningún enlace confirma el castellano. Los de «En duda» pueden estar en castellano, en latino o solo subtitulados."
        Motivo.SIN_CASTELLANO -> "Puedes elegir un enlace en versión original."
        Motivo.SOLO_LATINO -> "Solo hay doblaje latino, que no se muestra. Puedes elegir un enlace en versión original."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay castellano a 1080p, pero ningún servicio lo tiene listo. " +
                "Los enlaces de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay castellano sin confirmar y por debajo de 1080p, que no se muestra."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay castellano, pero el nombre de estos enlaces no confirma que sean este título. " +
                "Comprueba el título y el año antes de elegir uno."
        Motivo.AUN_EN_CINES ->
            "Esta película solo está en cines. " +
                "Estos enlaces pueden ser de otra película o una grabación."
        null -> null
    }

    /** El aviso de arriba del panel cuando no hay ningún castellano seguro (regla común, sección 4). */
    const val NO_ENCONTRADO = "No se ha encontrado en castellano"

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha cuando no hay fuente que arranque sola. */
    fun corto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Aún en cines"
        Motivo.SOLO_LATINO -> "Solo en latino"
        Motivo.SIN_CASTELLANO -> "Sin castellano por ahora"
        Motivo.SIN_CALIDAD -> "Castellano solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Castellano aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en castellano"
        Motivo.SOLO_SIN_CONFIRMAR -> "Enlaces sin confirmar"
    }

    /**
     * Sin castellano y sin nada que enseñar en la lista: el aviso «Aún no hay versión en castellano». Si hay algo en
     * duda o en versión original, sale el panel con su aviso arriba.
     */
    fun sinCastellano(motivo: Motivo?, hayLista: Boolean = false): Boolean =
        !hayLista && (motivo == Motivo.SIN_CASTELLANO || motivo == Motivo.SOLO_LATINO)
}
