package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesFuentes

open class FrasesFuentesIngles : FrasesFuentes() {
    // Las cabeceras y los avisos de la lista de enlaces.
    override val recomendado: String get() = "Recommended"
    override val menosDe1080: String get() = "Below 1080p"
    override val sinPreparar: String get() = "Not ready yet"
    override val enDuda: String get() = "Unconfirmed"
    override val grupoVersionOriginal: String get() = "Original version"
    override val ocultarEnDuda: String get() = "Hide unconfirmed"
    override fun verEnDuda(n: Int): String = "Show $n unconfirmed"
    override val enReproduccion: String get() = "Now playing"

    // Por qué la recomendada no es la primera de la lista.
    override val noReproduce4k: String get() = "This device can’t play 4K"
    override val noReproduceEsaResolucion: String get() = "This device can’t play that resolution"
    override val noReproduceDolbyVision: String get() = "This device can’t play Dolby Vision"
    override val masLigero: String get() = "Smaller file"
    override val tituloConfirmado: String get() = "Confirmed title"
    override val igualQueElAnterior: String get() = "Same as the previous episode"
    override val dePrimerServicio: String get() = "From your first service"
    override val masFiable: String get() = "More reliable"
    override val mejorSonido: String get() = "Better sound"
    override val menosComprimido: String get() = "Less compressed"

    override val descansando: String get() = "paused after a 429"
    override val sinServidor: String get() = "(address)"

    // El panel.
    override val cambiarEnlace: String get() = "Change link"
    override val otrasOpciones: String get() = "Other options · 1080p or higher"
    override val noEsEsteTitulo: String get() = "Wrong title"
    override val buscandoEnlaces: String get() = "Finding links…"
    override val ahoraNo: String get() = "Not now"

    // Al añadir una fuente.
    override fun anadida(nombre: String): String = "Added: $nombre"
    override fun anadidaDeSubtitulos(nombre: String): String = "Added as a subtitle source: $nombre"
    override fun unicaDeSubtitulos(nombre: String): String = "$nombre is your only subtitle source. Add another before removing it"
    override val noEsDireccion: String get() = "The address isn’t valid. It has to start with https://"
    override val repetida: String get() = "Already added"
    override val necesitaServicio: String get() = "It needs a service. Connect your account first in Settings › Services"
    override fun guardada(servicio: String): String = "Saved. It will be used once you connect $servicio in Settings › Services"
    override val noResponde: String get() = "It isn’t responding. Check the address or try later"
    override val noEsFuente: String get() = "The address isn’t from a valid source"
    override fun sinConfigurar(nombre: String): String = "$nombre isn’t set up. Set it up on its website and paste the address you get"
    override fun sinEnlacesNiSubtitulos(nombre: String): String = "$nombre doesn’t offer links or subtitles"
    override fun sinSubtitulos(nombre: String): String = "$nombre doesn’t offer subtitles"
    override fun esDeEnlaces(nombre: String): String = "$nombre is a link source. Add it in Settings › Sources"
    override fun noPreparadaPara(nombre: String, servicio: String, marcador: String): String =
        "$nombre isn’t set up for $servicio. The address is missing $marcador"
    override fun soloTorrents(nombre: String): String =
        "$nombre only offers torrents. The address is missing your service ({torbox}, {realdebrid}, {premiumize}, or {alldebrid})"

    // La guía.
    override val sinContenido: String get() = "BalooTV doesn’t include movies or TV shows. You add the sources."
    override val pegaTusFuentes: String get() = "Paste your source addresses here."
    override val pegaFuenteDeSubtitulos: String get() = "Paste the address of a subtitle source here."

    override val guia: String
        get() = sinContenido + " Scan the code with your phone and add one or more addresses, one per line (they end in manifest.json). " +
            "Where your service key goes, type {torbox} and BalooTV fills in the key for the service you use. " +
            "If you set up the source on its website with your service, paste the address you get. No need to connect the service."

    // Cuando un título no se puede reproducir.
    override val sinImdb: String
        get() = "This title isn’t on IMDb yet, and that’s needed to find links. " +
            "It usually appears a few days after release."
    override val ningunaFuenteLoAdmite: String get() = "None of your sources support this title."
    override val faltanFuentes: String get() = "No sources yet"
    override val enlaceTorrent: String
        get() = "The source of this link isn’t set up for your service (the address is missing " +
            "{torbox}, {realdebrid}, {premiumize}, or {alldebrid}). Choose another link or fix the source in Settings."
    override val preparandoEnlace: String get() = "Preparing the link…"

    // La pantalla de fuentes.
    override val tituloEnlaces: String get() = "Sources"
    override val tituloSubtitulos: String get() = "Subtitle sources"

    override fun instaladasDeEnlaces(n: Int): String =
        when (n) { 0 -> "No link sources"; 1 -> "1 link source"; else -> "$n link sources" }

    override fun instaladasDeSubtitulos(n: Int): String =
        when (n) { 0 -> "No subtitle sources"; 1 -> "1 subtitle source"; else -> "$n subtitle sources" }

    override val codigoQr: String get() = "QR code to add sources from your phone"
    override val escaneaOEntra: String get() = "With your phone on the same network as this device, scan the code or go to:"
    override val unSoloEnvio: String get() = "Each code works only once."
    override val sinRedLocal: String get() = "This device isn’t on a local network. Type the address with the remote."
    override val preparandoCodigo: String get() = "Preparing the code for your phone…"
    override val escribirConElMando: String get() = "Type with the remote"
    override val comprobarYAnadir: String get() = "Check and add"
    override val comprobando: String get() = "Checking…"
    override fun pulsaOtraVezParaQuitar(nombre: String): String = "Press again to remove $nombre"
    override val cambiarNombre: String get() = "Rename"
    override fun cambiarNombreDe(nombre: String): String = "$cambiarNombre $nombre"
    override fun volverA(nombre: String): String = "Back to “$nombre”"
    override val guardar: String get() = "Save"
    override val subir: String get() = "Up"
    override val bajar: String get() = "Down"

    // Lo que dice de sí cada fuente en su fila.
    override val sinRespuesta: String get() = "No response"
    override val desactivado: String get() = "off"
    override val papelFuente: String get() = "Source"
    override val papelFichas: String get() = "Details and catalog"
    override val papelSubtitulos: String get() = "Subtitles"
    override val papelOtros: String get() = "Other"
    override val noHaRespondido: String
        get() = "It didn’t respond when the app opened and won’t be used until it does. If this continues, remove it and add it again."
    override val soloDaFichas: String get() = "Title details that TMDB doesn’t have."

    /** «TorBox», «TorBox and AllDebrid», «TorBox, Premiumize, and AllDebrid». */
    override fun enLlano(nombres: List<String>): String = when (nombres.size) {
        0 -> ""
        1 -> nombres[0]
        2 -> "${nombres[0]} and ${nombres[1]}"
        else -> nombres.dropLast(1).joinToString(", ") + ", and " + nombres.last()
    }

    // «Cómo mostrar los enlaces».
    override val comoMostrar: String get() = "How links are shown"
    override val siempreSeMuestran: String
        get() = "Quality, type, size, language, and whether it’s ready are always shown."
    override val fuente: String get() = "Source"
    override val quienOfrece: String get() = "Who offers the link"
    override val servicio: String get() = "Service"
    override val nombreDelArchivo: String get() = "File name"
    override val enUnaLinea: String get() = "On one line"
    override val seVe: String get() = "Shown"
    override val soloConVarios: String get() = "Only with several"
    override val siempre: String get() = "Always"
    override val nunca: String get() = "Never"
    override val ejemploFuente: String get() = "My source"
    override val ejemploOtraFuente: String get() = "Another source"

    // «Calidad automática».
    override val calidadEquilibrada: String get() = "Balanced"
    override val ayudaEquilibrada: String get() = "Good quality without very large files"
    override val calidadMaxima: String get() = "Maximum"
    override val ayudaMaxima: String get() = "The best quality this device supports. Needs a good connection"
}
