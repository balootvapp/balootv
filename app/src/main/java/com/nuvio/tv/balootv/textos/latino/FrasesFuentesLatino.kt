package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesFuentes

open class FrasesFuentesLatino : FrasesFuentes() {
    // Al agregar una fuente.
    override fun anadida(nombre: String): String = "Agregada: $nombre"
    override fun anadidaDeSubtitulos(nombre: String): String = "Agregada como fuente de subtítulos: $nombre"
    override fun unicaDeSubtitulos(nombre: String): String = "$nombre es tu única fuente de subtítulos. Agrega otra antes de quitarla"
    override val noEsDireccion: String get() = "La dirección no es válida. Tiene que empezar con https://"
    override val noResponde: String get() = "No responde. Revisa la dirección o prueba más tarde"
    override val repetida: String get() = "Ya estaba agregada"
    override fun sinConfigurar(nombre: String): String = "$nombre está sin configurar. Configúrala en su sitio web y pega la dirección que te dé"
    override fun esDeEnlaces(nombre: String): String = "$nombre es una fuente de enlaces. Agrégala en Ajustes › Fuentes"

    // La guía.
    override val sinContenido: String get() = "BalooTV no incluye películas ni series. Las fuentes las agregas tú."
    override val guia: String
        get() = sinContenido + " Escanea el código con el celular y agrega una o varias direcciones, una por línea (terminan en manifest.json). " +
            "Donde va la clave de tu servicio, escribe {torbox} y BalooTV pone la del servicio que uses. " +
            "Si la configuras en su sitio web con tu servicio, pega la dirección que te dé, sin vincularlo."

    // La pantalla de fuentes.
    override val codigoQr: String get() = "Código QR para agregar fuentes desde el celular"
    override val escaneaOEntra: String get() = "Con el celular en la misma red que este dispositivo, escanea el código o entra en:"
    override val sinRedLocal: String get() = "Este dispositivo no tiene red local. Escribe la dirección con el control remoto."
    override val preparandoCodigo: String get() = "Preparando el código para el celular…"
    override val escribirConElMando: String get() = "Escribir con el control remoto"
    override val comprobarYAnadir: String get() = "Verificar y agregar"
    override val comprobando: String get() = "Verificando…"
    override fun pulsaOtraVezParaQuitar(nombre: String): String = "Presiona otra vez para quitar $nombre"
    override val noHaRespondido: String
        get() = "No respondió al abrir la app y no se usará hasta que responda. Si continúa así, quítala y vuelve a agregarla."
}
