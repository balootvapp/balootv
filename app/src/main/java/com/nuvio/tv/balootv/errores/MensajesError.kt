package com.nuvio.tv.balootv.errores

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.nuvio.tv.balootv.cuenta.BloqueoServicio

/** Qué ha pasado y qué hacer, en dos frases cortas: lo que se enseña cuando algo falla. */
data class MensajeError(val titulo: String, val texto: String)

/**
 * Textos de error de BalooTV en castellano y siempre con una salida. Se eligen con lo que se sabe en ese
 * momento: si hay red y qué fuentes han contestado. Las pantallas no inventan sus propios textos.
 */
object MensajesError {

    val SIN_RED = MensajeError(
        "Sin conexión a internet",
        "Este dispositivo no tiene conexión. Comprueba la red y vuelve a intentarlo.",
    )

    /** AllDebrid ha bloqueado la clave hasta que el usuario lo autorice desde su correo (`BloqueoServicio`). */
    val BLOQUEO = MensajeError(BloqueoServicio.TITULO, BloqueoServicio.AVISO)

    /**
     * Lista de fuentes sin ninguna línea que enseñar. `conError` y `total` cuentan las fuentes que han terminado;
     * [bloqueo]: alguna ha dicho que AllDebrid bloqueó la clave, que es lo que hay que arreglar antes que nada.
     */
    fun sinFuentes(hayRed: Boolean, conError: Int, total: Int, bloqueo: Boolean = false): MensajeError = when {
        !hayRed -> SIN_RED
        bloqueo -> BLOQUEO
        total > 0 && conError >= total -> MensajeError(
            "Las fuentes no responden",
            "Ninguna fuente ha respondido. Vuelve atrás y pulsa Reproducir en unos minutos.",
        )
        else -> MensajeError(
            "No hay enlaces en castellano",
            "No hay castellano a 1080p o más para este título. Suele estar disponible unas semanas después del estreno.",
        )
    }

    /** Nota bajo la lista cuando algunas fuentes no han contestado: puede que falten opciones. */
    fun fuentesCaidas(nombres: List<String>, bloqueo: Boolean = false): String? = when {
        bloqueo -> BloqueoServicio.AVISO
        else -> caidas(nombres)
    }

    private fun caidas(nombres: List<String>): String? = when (nombres.size) {
        0 -> null
        1 -> "${nombres[0]} no ha respondido. Puede que falten enlaces."
        else -> "${nombres.dropLast(1).joinToString(", ")} y ${nombres.last()} no han respondido. Puede que falten enlaces."
    }

    fun ficha(hayRed: Boolean): MensajeError =
        if (!hayRed) SIN_RED else MensajeError("No se ha podido cargar la ficha", "Pulsa Atrás y vuelve a abrirla en unos minutos.")

    fun inicio(hayRed: Boolean): MensajeError =
        if (!hayRed) SIN_RED else MensajeError("No se ha podido cargar el catálogo", "Pulsa OK para volver a intentarlo.")
}

/** ¿Tiene la tele una red con internet ahora mismo? */
object Red {
    fun hayConexion(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
