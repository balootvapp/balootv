package com.nuvio.tv.balootv.textos

/** La vinculación de cuentas, servicios y claves: el código, su QR, la página del móvil y cómo ha ido. */
open class FrasesCuentas {
    // Trakt y SIMKL.
    open val reintentar: String get() = "Reintentar"
    open fun vincular(servicio: String): String = "Vincular $servicio"
    open val pedirOtroCodigo: String get() = "Pedir otro código"

    /** Cuando ya hay una cuenta, [actual], y se va a vincular [nueva]. */
    open fun sustituye(actual: String, nueva: String): String =
        "Ahora usas $actual y solo se puede usar una cuenta a la vez. Al vincular $nueva, $actual se desvincula de este dispositivo y los datos guardados se conservan."

    open fun cuentaDeVinculada(servicio: String): String = "Cuenta de $servicio vinculada"
    open fun cuentaVinculadaDe(usuario: String): String = "Cuenta vinculada · $usuario"
    open fun obteniendoCodigo(servicio: String): String = "Obteniendo el código de $servicio…"
    open fun qrParaVincular(servicio: String): String = "Código QR para vincular $servicio"
    open fun entraCon(direccion: String, servicio: String): String = "En el móvil, entra en $direccion con tu cuenta de $servicio y escribe:"
    open val oEscanea: String get() = "O escanea el código QR. La cuenta se vincula al aprobarlo."
    open fun vinculado(servicio: String, usuario: String?): String = "$servicio vinculado${usuario?.let { " como $it" }.orEmpty()}."

    // Los servicios y las claves.
    open val obteniendoCodigoTorbox: String get() = "Obteniendo el código de TorBox…"
    open val preparandoPagina: String get() = "Preparando la página para tu clave…"
    open val qrParaClaveMdblist: String get() = "Código QR para pegar tu clave de MDBList"
    open fun qrParaClave(servicio: String): String = "Código QR para pegar tu clave de $servicio"
    open val vuelveAEscanear: String get() = "Vuelve a escanear el código o entra en:"
    open val escaneaOEntra: String get() = "Con el móvil en la misma red que este dispositivo, escanea el código o entra en:"
    open fun dondeEstaTuClave(donde: String): String = "Tu clave está en $donde."
    open val qrParaVincularTorbox: String get() = "Código QR para vincular TorBox"
    open fun entraConTorbox(direccion: String): String = "En el móvil, entra en $direccion con tu cuenta de TorBox y escribe:"

    /** [aviso]: lo que además haya que saber de ese servicio. */
    open fun servicioVinculado(servicio: String, aviso: String?): String =
        "Cuenta de $servicio vinculada." + (if (aviso != null) " $aviso" else "")

    open val sinServicio: String get() = "Sin servicio"

    /** Los servicios vinculados, en orden de prioridad. [nombres] trae dos o más. */
    open fun variosServicios(nombres: List<String>): String =
        nombres.first() + ", luego " + nombres.drop(1).joinToString(", luego ") { it }

    // Cómo ha ido la vinculación de Trakt.
    open val traktNoAbierto: String get() = "Puedes vincularlo más adelante en Ajustes."
    open val traktPista: String get() = "Vuelve a intentarlo o continúa sin Trakt. $traktNoAbierto"
    open val traktDenegado: String get() = "Trakt ha rechazado la vinculación. $traktPista"
    open val traktCaducado: String get() = "El código ha caducado. Pide otro o continúa sin Trakt. $traktNoAbierto"
    open val traktSinCodigo: String get() = "No se ha podido obtener el código de Trakt. Vuelve a intentarlo."

    // Cómo ha ido la de SIMKL.
    open val simklNoAbierto: String get() = "Puedes vincularlo más adelante en Ajustes."
    open val simklPista: String get() = "Vuelve a intentarlo o continúa sin SIMKL. $simklNoAbierto"
    open val simklCaducado: String get() = "El código ha caducado. Pide otro o continúa sin SIMKL. $simklNoAbierto"
    open val simklSinCodigo: String get() = "No se ha podido obtener el código de SIMKL. Vuelve a intentarlo."
    open val simklSinRed: String get() = "SIMKL no responde. Comprueba la conexión a internet y vuelve a intentarlo."
    open val simklSoloLectura: String
        get() = "SIMKL solo ha dado permiso de lectura y BalooTV necesita también guardar lo que ves. Pide otro código."
    open val simklNoDisponible: String get() = "SIMKL no está disponible en esta versión de BalooTV."
    open val simklSesionCaducada: String
        get() = "La sesión de SIMKL ha caducado. Vuelve a vincular la cuenta. Los datos de este dispositivo se conservan."

    // Lo que puede salir en un aviso al usar la cuenta de SIMKL.
    open val simklSinVincular: String get() = "SIMKL sin vincular"
    open val simklHaCaducado: String get() = "La sesión de SIMKL ha caducado"
    open fun simklCuotaGastada(hasta: Long): String = "Cuota de SIMKL gastada hasta $hasta"
    open fun simklRespondio(codigo: Int, error: String?): String = "SIMKL respondió $codigo${error?.let { " ($it)" }.orEmpty()}"
    open val simklRespuestaSinToken: String get() = "respuesta sin token"
    open val simklSinIds: String get() = "Sin ids para SIMKL"
    open val simklYaVisto: String get() = "Está vista o empezada en SIMKL y no se puede añadir a Mi lista"

    /** El nombre de la lista de pendientes de SIMKL. */
    open val simklPendientes: String get() = "Pendientes"

    // Por qué no vale una cuenta o una clave, o no se ha podido guardar.
    open val sinSuscripcion: String get() = "Esta cuenta no tiene una suscripción activa."
    open val claveNoValida: String get() = "La clave no es válida. Cópiala completa."
    open val sinComprobarCuenta: String get() = "No se ha podido comprobar la cuenta. Vuelve a intentarlo."
    open val sinComprobarClave: String get() = "No se ha podido comprobar la clave. Vuelve a intentarlo."
    open val vinculacionCancelada: String get() = "La vinculación se ha cancelado antes de guardar la clave."
    open val sinVincular: String get() = "No se ha podido vincular. Vuelve a intentarlo."
    open val sinRedLocal: String get() = "Este dispositivo no está conectado a la red local."
    open val sinPagina: String get() = "No se ha podido abrir la página para el móvil."
    open val sinPaginaReintentar: String get() = "No se ha podido abrir la página para el móvil. Vuelve a intentarlo."
    open val pegaTuClave: String get() = "Pega tu clave."
    open val cuentaYaVinculada: String get() = "La cuenta ya estaba vinculada."
    open val claveYaGuardada: String get() = "La clave ya estaba guardada."
    open val sinGuardarClave: String get() = "No se ha podido guardar la clave. Vuelve a intentarlo."
    open val cerradaSinGuardar: String get() = "La clave no se ha guardado porque se ha cerrado la pantalla."
}
