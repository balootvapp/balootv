package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.textos.FrasesPaginasMovil

open class FrasesPaginasMovilIngles : FrasesPaginasMovil() {
    override val codigoIdioma: String get() = "en"
    override val enviar: String get() = "Send to BalooTV"

    // Añadir fuentes.
    override val fuentesTitulo: String get() = "Add sources"
    override val fuentesCabecera: String get() = "Add sources to BalooTV"
    override fun fuentesTexto(guia: String): String =
        "$guia One per line. Where your service key goes, type <code>{torbox}</code> and BalooTV " +
            "fills in the key for the service you use. If you set up the source on its website with your service, paste the address you get. No need to connect the service."
    override val subtitulosTitulo: String get() = "Add subtitle sources"
    override val subtitulosCabecera: String get() = "Add subtitle sources to BalooTV"
    override fun subtitulosTexto(guia: String): String =
        "$guia One per line. Each source gives you its address on its website. If it asks for a key, " +
            "enter it there first."
    override val pegaUnaDireccion: String get() = "Paste at least one address."

    // Las claves.
    override fun claveTitulo(servicio: String): String = "Your $servicio key"

    override fun nombreClave(servicio: Servicio): String = when (servicio) {
        Servicio.PREMIUMIZE -> "the “API Key”"
        Servicio.ALLDEBRID -> "an “API key”"
        else -> "the private “API token”"
    }

    override fun claveTexto(donde: String, nombreClave: String, servicio: String): String =
        "Go to <a href=\"https://$donde\" rel=\"noreferrer\">$donde</a>, sign in to your " +
            "account, copy the key ($nombreClave), and paste it " +
            "here. BalooTV checks it with $servicio and saves it only on the device where BalooTV is installed."
    override val mdblistTitulo: String get() = "Your MDBList key"
    override val mdblistTexto: String
        get() = "Create a free account at <a href=\"https://mdblist.com\" rel=\"noreferrer\">mdblist.com</a>, go to " +
            "Preferences › API, copy the key, and paste it here. BalooTV checks it and saves it only on the device where BalooTV is installed."

    // Qué ha pasado con las fuentes enviadas.
    override val noHaRespondido: String get() = "BalooTV didn’t respond"
    override val vuelveAEscanear: String get() = "Scan the QR code again."
    override val ningunaAnadida: String get() = "No sources added"
    override val fuenteAnadida: String get() = "Source added"
    override fun fuentesAnadidas(cuantas: Int): String = "$cuantas sources added"
    override val paraAnadirMas: String get() = "To add more, scan the QR code again."

    // Lo que no se puede atender.
    override val soloEnTuRed: String get() = "Only on your network"
    override val mismaRed: String get() = "This page only works on the same network as BalooTV."
    override val solicitudNoValida: String get() = "Invalid request"
    override val codigoCaducado: String get() = "Code expired"
    override val escaneaElQueAparece: String get() = "Scan the QR code BalooTV is showing now."
    override val usaElFormulario: String get() = "Use the form on the page."

    // Qué ha pasado con la clave enviada.
    override val cuentaVinculada: String get() = "Account connected"
    override fun cuentaVinculadaTexto(servicio: String, aviso: String?): String =
        "BalooTV now uses your $servicio account. " + (if (aviso != null) "$aviso " else "") + "You can close this page."
    override val noSeHaGuardado: String get() = "Not saved"
    override val escaneaElNuevo: String get() = "Scan the new code on the screen to try again."
    override val eligeDeNuevo: String get() = "To try again, choose the service in BalooTV again."
    override val claveGuardada: String get() = "Key saved"
    override val claveGuardadaTexto: String get() = "BalooTV posters can now show more ratings. You can close this page."
    override fun motivoYCodigoNuevo(motivo: String): String = "$motivo Scan the new code on the screen to try again."
}
