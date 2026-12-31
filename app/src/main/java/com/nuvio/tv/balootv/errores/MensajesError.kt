package com.nuvio.tv.balootv.errores

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import com.nuvio.tv.balootv.cuenta.BloqueoServicio
import com.nuvio.tv.balootv.textos.Frases

/** Qué ha pasado y qué hacer, en dos frases cortas: lo que se enseña cuando algo falla. */
data class MensajeError(val titulo: String, val texto: String)

/**
 * Los errores de BalooTV, siempre con una salida. Se eligen con lo que se sabe en ese
 * momento: si hay red y qué fuentes han contestado. Las pantallas no inventan sus propios textos.
 */
object MensajesError {

    val SIN_RED: MensajeError get() = MensajeError(Frases.errores.sinRedTitulo, Frases.errores.sinRedTexto)

    /** AllDebrid ha bloqueado la clave hasta que el usuario lo autorice desde su correo (`BloqueoServicio`). */
    val BLOQUEO: MensajeError get() = MensajeError(BloqueoServicio.TITULO, BloqueoServicio.AVISO)

    /**
     * Lista de fuentes sin ninguna línea que enseñar. `conError` y `total` cuentan las fuentes que han terminado;
     * [bloqueo]: alguna ha dicho que AllDebrid bloqueó la clave, que es lo que hay que arreglar antes que nada;
     * [reciente]: `Peticion.estrenoReciente`; [rodadaEnEspanol]: su idioma original es el español.
     */
    fun sinFuentes(
        hayRed: Boolean, conError: Int, total: Int, bloqueo: Boolean = false, reciente: Boolean = false, rodadaEnEspanol: Boolean = false,
    ): MensajeError = when {
        !hayRed -> SIN_RED
        bloqueo -> BLOQUEO
        total > 0 && conError >= total -> MensajeError(Frases.errores.fuentesNoRespondenTitulo, Frases.errores.fuentesNoRespondenTexto)
        rodadaEnEspanol -> MensajeError(Frases.contenido.sinEnlacesTituloRodadaEnEspanol, Frases.contenido.sinEnlacesTextoRodadaEnEspanol(reciente))
        else -> MensajeError(Frases.contenido.sinEnlacesTitulo, Frases.contenido.sinEnlacesTexto(reciente))
    }

    /** Nota bajo la lista cuando algunas fuentes no han contestado: puede que falten opciones. */
    fun fuentesCaidas(nombres: List<String>, bloqueo: Boolean = false): String? = when {
        bloqueo -> BloqueoServicio.AVISO
        else -> Frases.errores.fuentesSinResponder(nombres)
    }

    fun ficha(hayRed: Boolean): MensajeError =
        if (!hayRed) SIN_RED else MensajeError(Frases.errores.fichaTitulo, Frases.errores.fichaTexto)

    fun inicio(hayRed: Boolean): MensajeError =
        if (!hayRed) SIN_RED else MensajeError(Frases.errores.catalogoTitulo, Frases.errores.catalogoTexto)
}

/** Cuándo hay que avisar de que hay conexión: al conectarse, y al comprobarse que por ella se llega a internet. */
internal class LlegadaDeRed(private val avisar: () -> Unit) {
    private var comprobada = false

    fun conectada() {
        comprobada = false
        avisar()
    }

    /** Android lo llama también por cambios que no importan, como la fuerza de la señal. */
    fun cambia(comprobada: Boolean) {
        if (comprobada && !this.comprobada) avisar()
        this.comprobada = comprobada
    }
}

/** ¿Tiene la tele una red con internet ahora mismo? */
object Red {
    fun hayConexion(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * Avisa cada vez que la tele tiene conexión: al volver y, si ya la hay, al empezar a mirar. Y otra vez cuando Android comprueba que
     * por ella se llega a internet, que suele ser unos segundos después.
     */
    fun alHaber(context: Context): Flow<Unit> = callbackFlow {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return@callbackFlow awaitClose()
        val aviso = object : ConnectivityManager.NetworkCallback() {
            private val llegada = LlegadaDeRed { trySend(Unit) }
            override fun onAvailable(network: Network) = llegada.conectada()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                llegada.cambia(comprobada = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
        }
        cm.registerDefaultNetworkCallback(aviso)
        awaitClose { cm.unregisterNetworkCallback(aviso) }
    }
}
