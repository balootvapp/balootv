package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesCuentas

/** Una cuenta se conecta («connect»): «link» es siempre un enlace. */
open class FrasesCuentasIngles : FrasesCuentas() {
    // Trakt y SIMKL.
    override val reintentar: String get() = "Try again"
    override fun vincular(servicio: String): String = "Connect $servicio"
    override val pedirOtroCodigo: String get() = "Get a new code"
    override fun sustituye(actual: String, nueva: String): String =
        "You’re using $actual, and only one account can be used at a time. Connecting $nueva disconnects $actual from this device. Your saved data is kept."

    override fun cuentaDeVinculada(servicio: String): String = "$servicio account connected"
    override fun cuentaVinculadaDe(usuario: String): String = "Account connected · $usuario"
    override fun obteniendoCodigo(servicio: String): String = "Getting the $servicio code…"
    override fun qrParaVincular(servicio: String): String = "QR code to connect $servicio"
    override fun entraCon(direccion: String, servicio: String): String = "On your phone, go to $direccion with your $servicio account and enter:"
    override val oEscanea: String get() = "Or scan the QR code. The account connects once you approve it."
    override fun vinculado(servicio: String, usuario: String?): String = "$servicio connected${usuario?.let { " as $it" }.orEmpty()}."

    // Los servicios y las claves.
    override val obteniendoCodigoTorbox: String get() = "Getting the TorBox code…"
    override val preparandoPagina: String get() = "Preparing the page for your key…"
    override val qrParaClaveMdblist: String get() = "QR code to paste your MDBList key"
    override fun qrParaClave(servicio: String): String = "QR code to paste your $servicio key"
    override val vuelveAEscanear: String get() = "Scan the code again or go to:"
    override val escaneaOEntra: String get() = "With your phone on the same network as this device, scan the code or go to:"
    override fun dondeEstaTuClave(donde: String): String = "Your key is at $donde."
    override val qrParaVincularTorbox: String get() = "QR code to connect TorBox"
    override fun entraConTorbox(direccion: String): String = "On your phone, go to $direccion with your TorBox account and enter:"
    override fun servicioVinculado(servicio: String, aviso: String?): String =
        "$servicio account connected." + (if (aviso != null) " $aviso" else "")

    override val sinServicio: String get() = "No service"
    override fun variosServicios(nombres: List<String>): String = nombres.joinToString(", then ")

    // Cómo ha ido la vinculación de Trakt.
    override val traktNoAbierto: String get() = "You can connect it later in Settings."
    override val traktPista: String get() = "Try again or continue without Trakt. $traktNoAbierto"
    override val traktDenegado: String get() = "Trakt rejected the connection. $traktPista"
    override val traktCaducado: String get() = "The code expired. Get a new one or continue without Trakt. $traktNoAbierto"
    override val traktSinCodigo: String get() = "Couldn’t get the Trakt code. Try again."

    // Cómo ha ido la de SIMKL.
    override val simklNoAbierto: String get() = "You can connect it later in Settings."
    override val simklPista: String get() = "Try again or continue without SIMKL. $simklNoAbierto"
    override val simklCaducado: String get() = "The code expired. Get a new one or continue without SIMKL. $simklNoAbierto"
    override val simklSinCodigo: String get() = "Couldn’t get the SIMKL code. Try again."
    override val simklSinRed: String get() = "SIMKL isn’t responding. Check your internet connection and try again."
    override val simklSoloLectura: String
        get() = "SIMKL only gave permission to read, and BalooTV also needs to save what you watch. Get a new code."
    override val simklNoDisponible: String get() = "SIMKL isn’t available in this version of BalooTV."
    override val simklSesionCaducada: String
        get() = "Your SIMKL session expired. Connect the account again. The data on this device is kept."

    // Lo que puede salir en un aviso al usar la cuenta de SIMKL.
    override val simklSinVincular: String get() = "SIMKL isn’t connected"
    override val simklHaCaducado: String get() = "Your SIMKL session expired"
    override fun simklCuotaGastada(hasta: Long): String = "SIMKL limit reached until $hasta"
    override fun simklRespondio(codigo: Int, error: String?): String = "SIMKL responded $codigo${error?.let { " ($it)" }.orEmpty()}"
    override val simklRespuestaSinToken: String get() = "response without a token"
    override val simklSinIds: String get() = "No IDs for SIMKL"
    override val simklYaVisto: String get() = "It’s watched or in progress on SIMKL and can’t be added to My list"
    override val simklPendientes: String get() = "Plan to watch"

    // Por qué no vale una cuenta o una clave, o no se ha podido guardar.
    override val sinSuscripcion: String get() = "This account doesn’t have an active subscription."
    override val claveNoValida: String get() = "The key isn’t valid. Copy all of it."
    override val sinComprobarCuenta: String get() = "Couldn’t check the account. Try again."
    override val sinComprobarClave: String get() = "Couldn’t check the key. Try again."
    override val vinculacionCancelada: String get() = "The connection was canceled before the key was saved."
    override val sinVincular: String get() = "Couldn’t connect. Try again."
    override val sinRedLocal: String get() = "This device isn’t on a local network."
    override val sinPagina: String get() = "Couldn’t open the page for your phone."
    override val sinPaginaReintentar: String get() = "Couldn’t open the page for your phone. Try again."
    override val pegaTuClave: String get() = "Paste your key."
    override val cuentaYaVinculada: String get() = "The account was already connected."
    override val claveYaGuardada: String get() = "The key was already saved."
    override val sinGuardarClave: String get() = "Couldn’t save the key. Try again."
    override val cerradaSinGuardar: String get() = "The key wasn’t saved because the screen was closed."
}
