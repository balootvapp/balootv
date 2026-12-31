package com.nuvio.tv.balootv.fuentes

import android.util.Log

/**
 * Deja en el registro (etiqueta `BalooTV/Tiempos`) cuánto tarda cada fuente y cuándo se elige, para medir con las
 * fuentes reales de la tele («Cómo se pregunta a las fuentes»). Solo nombres de fuente y tiempos: nada
 * de direcciones.
 */
object TiemposFuentes {
    private const val TAG = "BalooTV/Tiempos"

    fun inicio(id: String, fuentes: Int) {
        Log.i(TAG, "inicio id=$id fuentes=$fuentes")
    }

    fun fuente(id: String, nombre: String, ms: Long, estado: String) {
        Log.i(TAG, "fuente id=$id ms=$ms estado=$estado nombre=$nombre")
    }

    fun elegido(respondidas: Int, todas: Boolean, motivo: String, e: Eleccion?) {
        Log.i(TAG, "elegido respondidas=$respondidas todas=$todas motivo=$motivo linea=${(e as? Eleccion.Elegido)?.mejor?.let(::resumen)}")
    }

    private fun resumen(x: Puntuado) = "${x.puntos} ${SelectorBalooTV.principal(x.idioma, x.calidad)} ${x.calidad.bytes?.let(SelectorBalooTV::tamano)}"
}
