package com.nuvio.tv.balootv.fuentes

/**
 * Por qué BalooTV no ha empezado solo, para la cabecera de "Cambiar fuente" (nunca una lista sin
 * explicación). Sin castellano en absoluto se usa el aviso de `TextoSinCastellano`.
 */
object TextoSinEleccion {

    fun de(motivo: Motivo?): String? = when (motivo) {
        // Sin castellano seguro (regla común, sección 4): el panel lo dice arriba y enseña lo demás por si se quiere probar.
        Motivo.SOLO_DUDOSO ->
            "No he empezado solo. Lo de «En duda» puede estar en castellano, o ser latino o subtítulos."
        Motivo.SIN_CASTELLANO -> "No he empezado solo. Debajo, la versión original por si quieres probarla."
        Motivo.SOLO_LATINO -> "Solo hay doblaje latino, que no se enseña. Debajo, la versión original por si quieres probarla."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay castellano a 1080p, pero ningún servicio lo tiene listo aún, así que no he empezado solo. " +
                "Las de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay castellano por debajo de 1080p y sin confirmar, que no se enseña. No he empezado solo."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay castellano, pero el nombre de estos enlaces no deja claro que sean lo que has pedido, así que no he " +
                "empezado solo. Mira el título y el año antes de elegir uno."
        Motivo.AUN_EN_CINES ->
            "Esta película aún no ha salido en casa, solo en cines: estos enlaces pueden ser de otra película o una " +
                "grabación, así que no he empezado solo."
        null -> null
    }

    /** El aviso de arriba del panel cuando no hay ningún castellano seguro (regla común, sección 4). */
    const val NO_ENCONTRADO = "No se ha encontrado en castellano"

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha cuando no hay fuente que arranque sola. */
    fun corto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Aún en cines"
        Motivo.SOLO_LATINO -> "Solo en latino"
        Motivo.SIN_CASTELLANO -> "Sin castellano todavía"
        Motivo.SIN_CALIDAD -> "Castellano solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Castellano aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en castellano"
        Motivo.SOLO_SIN_CONFIRMAR -> "Enlaces sin confirmar: elige a mano"
    }

    /**
     * Sin castellano y sin nada que enseñar en la lista: el aviso «Aún no hay versión en castellano». Si hay algo en
     * duda o en versión original, sale el panel con su aviso arriba.
     */
    fun sinCastellano(motivo: Motivo?, hayLista: Boolean = false): Boolean =
        !hayLista && (motivo == Motivo.SIN_CASTELLANO || motivo == Motivo.SOLO_LATINO)
}
