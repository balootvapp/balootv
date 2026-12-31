package com.nuvio.tv.balootv.medida

import android.os.Process
import android.os.SystemClock
import android.util.Log

/**
 * Solo para medir (rama experimental de rendimiento): cuánto tarda la primera fila de carteles del Inicio en tener
 * pintados todos los carteles que se ven al arrancar. Una vez por proceso deja en el registro
 * `BalooTV/Medida: carteles-fila1 ms=<desde que arrancó el proceso>` (lo lee `scripts/balootv/arranque_carga.py`).
 *
 * El Inicio dice qué carteles esperar ([esperar]) y cada cartel avisa al pintarse ([pintado]). Tras la primera
 * medida queda apagado y [pintado] no hace nada más que leer un booleano.
 */
object MedidaCarteles {
    @Volatile private var hecho = false
    private val pendientes = HashSet<String>()
    private var esperando = false

    /** [visibles]: los que caben enteros en una fila al arrancar. */
    fun esperar(claves: List<String>, visibles: Int) {
        if (hecho || claves.isEmpty()) return
        synchronized(this) {
            if (esperando || hecho) return
            esperando = true
            pendientes += claves.take(visibles)
        }
    }

    fun pintado(clave: String) {
        if (hecho) return
        synchronized(this) {
            if (!esperando || !pendientes.remove(clave) || pendientes.isNotEmpty()) return
            hecho = true
        }
        val ms = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()
        Log.i("BalooTV/Medida", "carteles-fila1 ms=$ms")
    }
}
