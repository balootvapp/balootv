package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesPaginasMovil

open class FrasesPaginasMovilLatino : FrasesPaginasMovil() {
    /** El español de Latinoamérica, sin decir país. */
    override val codigoIdioma: String get() = "es-419"

    // Agregar fuentes.
    override val fuentesTitulo: String get() = "Agregar fuentes"
    override val fuentesCabecera: String get() = "Agregar fuentes a BalooTV"
    override fun fuentesTexto(guia: String): String =
        "$guia Una por línea. Donde va la clave de tu servicio, escribe <code>{torbox}</code> y BalooTV " +
            "pone la del servicio que uses. Si la configuras en su sitio web con tu servicio, pega la dirección que te dé, sin vincularlo."
    override val subtitulosTitulo: String get() = "Agregar fuentes de subtítulos"
    override val subtitulosCabecera: String get() = "Agregar fuentes de subtítulos a BalooTV"
    override fun subtitulosTexto(guia: String): String =
        "$guia Una por línea. Cada fuente da la dirección en su sitio web; si te pide una clave, " +
            "escríbela allí antes."

    // La clave de un servicio y la de MDBList.
    override fun claveTexto(donde: String, nombreClave: String, servicio: String): String =
        "Entra en <a href=\"https://$donde\" rel=\"noreferrer\">$donde</a> con tu " +
            "cuenta, copia la clave ($nombreClave) y pégala " +
            "aquí. BalooTV la verifica con $servicio y la guarda solo en el dispositivo donde está instalada."
    override val mdblistTexto: String
        get() = "Crea una cuenta gratuita en <a href=\"https://mdblist.com\" rel=\"noreferrer\">mdblist.com</a>, entra en " +
            "Preferences › API, copia la clave y pégala aquí. BalooTV la verifica y la guarda solo en el dispositivo donde está instalada."

    // Qué ha pasado con lo enviado.
    override val noHaRespondido: String get() = "BalooTV no respondió"
    override val ningunaAnadida: String get() = "No se agregó ninguna"
    override val fuenteAnadida: String get() = "Fuente agregada"
    override fun fuentesAnadidas(cuantas: Int): String = "$cuantas fuentes agregadas"
    override val paraAnadirMas: String get() = "Para agregar más, vuelve a escanear el código QR."
    override val noSeHaGuardado: String get() = "No se guardó"
    override val claveGuardadaTexto: String get() = "Los pósteres de BalooTV ya pueden mostrar más calificaciones. Puedes cerrar esta página."
}
