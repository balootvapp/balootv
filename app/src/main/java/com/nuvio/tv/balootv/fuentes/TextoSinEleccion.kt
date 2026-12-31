package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.textos.Frases

/**
 * Por qué BalooTV no ha empezado solo, para la cabecera de "Cambiar enlace" (nunca una lista sin
 * explicación). Lo cuenta con las frases del idioma que se busca. Sin castellano en absoluto se usa el aviso de `TextoSinCastellano`.
 */
object TextoSinEleccion {

    // Sin castellano seguro (regla común, sección 4): el panel lo dice arriba y enseña lo demás por si se quiere probar.
    /** [rodadaEnEspanol]: su idioma original es el español, y buscando latino vale cualquiera. */
    fun de(motivo: Motivo?, rodadaEnEspanol: Boolean = false): String? =
        motivo?.let { Frases.contenido.run { if (rodadaEnEspanol) porQueNoEmpiezaRodadaEnEspanol(it) else porQueNoEmpieza(it) } }

    /** El aviso de arriba del panel cuando no hay ningún castellano seguro (regla común, sección 4). */
    val NO_ENCONTRADO: String get() = Frases.contenido.noEncontrado

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha cuando no hay fuente que arranque sola. */
    fun corto(motivo: Motivo, rodadaEnEspanol: Boolean = false): String =
        Frases.contenido.run { if (rodadaEnEspanol) porQueNoEmpiezaCortoRodadaEnEspanol(motivo) else porQueNoEmpiezaCorto(motivo) }

    /**
     * Sin castellano y sin nada que enseñar en la lista: el aviso «No se ha encontrado en castellano». Si hay algo en
     * duda o en versión original, sale el panel con su aviso arriba.
     */
    fun sinCastellano(motivo: Motivo?, hayLista: Boolean = false): Boolean =
        !hayLista && (motivo == Motivo.SIN_CASTELLANO || motivo == Motivo.SOLO_LATINO)
}
