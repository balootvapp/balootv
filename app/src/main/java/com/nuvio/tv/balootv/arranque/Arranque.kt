package com.nuvio.tv.balootv.arranque

import com.nuvio.tv.domain.model.Addon

/** A dónde va la app al arrancar: nunca cuenta, perfiles ni "elige tu experiencia". */
enum class DestinoArranque { CARGA, INICIO }

object Arranque {

    /** Tiempo máximo en la pantalla de carga esperando a las fuentes (sin red, se entra igual). */
    const val ESPERA_MAXIMA_MS = 8_000L

    /**
     * Las fuentes del usuario están listas cuando cada una ya tiene su manifiesto con recursos o ya ha fallado
     * al pedirlo ([fallidas]): una fuente caída no retiene la pantalla de carga hasta el tiempo máximo. Mientras
     * el manifiesto se descarga, el addon es un marcador sin recursos y las pantallas no lo ven como fuente.
     */
    fun fuentesListas(instalados: List<Addon>, urls: List<String>, fallidas: Set<String> = emptySet()): Boolean {
        val conRecursos = instalados.filter { it.resources.isNotEmpty() }.map { base(it.baseUrl) }.toSet()
        val caidas = fallidas.map(::base).toSet()
        return urls.all { base(it) in conRecursos || base(it) in caidas }
    }

    fun destino(fuentesListas: Boolean, tiempoAgotado: Boolean): DestinoArranque =
        if (fuentesListas || tiempoAgotado) DestinoArranque.INICIO else DestinoArranque.CARGA

    private fun base(url: String): String =
        url.trim().trimEnd('/').removeSuffix("/manifest.json").trimEnd('/').lowercase()
}
