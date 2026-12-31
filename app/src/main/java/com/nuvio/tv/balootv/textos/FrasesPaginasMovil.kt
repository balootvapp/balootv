package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.cuenta.Servicio

/**
 * Las páginas que sirve la app para el móvil (fuentes y claves). Se piden desde el hilo del servidor. El HTML que las
 * envuelve está en `ServidorFuentes.kt`; aquí solo quedan las etiquetas que van dentro de una frase. Los párrafos se
 * insertan tal cual, sin escapar.
 */
open class FrasesPaginasMovil {
    /** El `lang` de la página. */
    open val codigoIdioma: String get() = "es"
    open val enviar: String get() = "Enviar a BalooTV"

    // Añadir fuentes.
    open val fuentesTitulo: String get() = "Añadir fuentes"
    open val fuentesCabecera: String get() = "Añadir fuentes a BalooTV"
    open fun fuentesTexto(guia: String): String =
        "$guia Una por línea. Donde va la clave de tu servicio, escribe <code>{torbox}</code> y BalooTV " +
            "pone la del servicio que uses. Si la configuras en su web con tu servicio, pega la dirección que te dé, sin vincularlo."
    open val subtitulosTitulo: String get() = "Añadir fuentes de subtítulos"
    open val subtitulosCabecera: String get() = "Añadir fuentes de subtítulos a BalooTV"
    open fun subtitulosTexto(guia: String): String =
        "$guia Una por línea. Cada fuente da la dirección en su web; si te pide una clave, " +
            "introdúcela allí antes."
    open val pegaUnaDireccion: String get() = "Pega al menos una dirección."

    // Las claves.
    open fun claveTitulo(servicio: String): String = "Tu clave de $servicio"

    /** Cómo llama cada servicio a esa clave en su web. */
    open fun nombreClave(servicio: Servicio): String = when (servicio) {
        Servicio.PREMIUMIZE -> "la «API Key»"
        Servicio.ALLDEBRID -> "una «API key»"
        else -> "el «API token» privado"
    }

    open fun claveTexto(donde: String, nombreClave: String, servicio: String): String =
        "Entra en <a href=\"https://$donde\" rel=\"noreferrer\">$donde</a> con tu " +
            "cuenta, copia la clave ($nombreClave) y pégala " +
            "aquí. BalooTV la comprueba con $servicio y la guarda solo en el dispositivo donde está instalada."
    open val mdblistTitulo: String get() = "Tu clave de MDBList"
    open val mdblistTexto: String
        get() = "Crea una cuenta gratuita en <a href=\"https://mdblist.com\" rel=\"noreferrer\">mdblist.com</a>, entra en " +
            "Preferences › API, copia la clave y pégala aquí. BalooTV la comprueba y la guarda solo en el dispositivo donde está instalada."

    // Qué ha pasado con las fuentes enviadas.
    open val noHaRespondido: String get() = "BalooTV no ha respondido"
    open val vuelveAEscanear: String get() = "Vuelve a escanear el código QR."
    open val ningunaAnadida: String get() = "No se ha añadido ninguna"
    open val fuenteAnadida: String get() = "Fuente añadida"
    open fun fuentesAnadidas(cuantas: Int): String = "$cuantas fuentes añadidas"
    open val paraAnadirMas: String get() = "Para añadir más, vuelve a escanear el código QR."

    // Lo que no se puede atender.
    open val soloEnTuRed: String get() = "Acceso solo en tu red"
    open val mismaRed: String get() = "Esta página solo funciona en la misma red que BalooTV."
    open val solicitudNoValida: String get() = "Solicitud no válida"
    open val codigoCaducado: String get() = "Código caducado"
    open val escaneaElQueAparece: String get() = "Escanea el código QR que aparece ahora en BalooTV."
    open val usaElFormulario: String get() = "Usa el formulario de la página."

    // Qué ha pasado con la clave enviada. Los motivos van en [FrasesCuentas].
    open val cuentaVinculada: String get() = "Cuenta vinculada"

    /** [aviso]: lo que además haya que saber de ese servicio. */
    open fun cuentaVinculadaTexto(servicio: String, aviso: String?): String =
        "BalooTV usa ahora tu cuenta de $servicio. " + (if (aviso != null) "$aviso " else "") + "Puedes cerrar esta página."

    open val noSeHaGuardado: String get() = "No se ha guardado"
    open val escaneaElNuevo: String get() = "Escanea el código nuevo de la pantalla para volver a intentarlo."
    open val eligeDeNuevo: String get() = "Para volver a intentarlo, elige de nuevo el servicio en BalooTV."
    open val claveGuardada: String get() = "Clave guardada"
    open val claveGuardadaTexto: String get() = "Los carteles de BalooTV ya pueden mostrar más notas. Puedes cerrar esta página."
    open fun motivoYCodigoNuevo(motivo: String): String = "$motivo Escanea el código nuevo de la pantalla para volver a intentarlo."
}
