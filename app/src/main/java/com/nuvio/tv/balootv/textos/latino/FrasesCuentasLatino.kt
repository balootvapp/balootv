package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesCuentas

open class FrasesCuentasLatino : FrasesCuentas() {
    override fun entraCon(direccion: String, servicio: String): String = "En el celular, entra en $direccion con tu cuenta de $servicio y escribe:"
    override val escaneaOEntra: String get() = "Con el celular en la misma red que este dispositivo, escanea el código o entra en:"
    override fun entraConTorbox(direccion: String): String = "En el celular, entra en $direccion con tu cuenta de TorBox y escribe:"

    // Cómo ha ido la vinculación de Trakt.
    override val traktDenegado: String get() = "Trakt rechazó la vinculación. $traktPista"
    override val traktCaducado: String get() = "El código caducó. Pide otro o continúa sin Trakt. $traktNoAbierto"
    override val traktSinCodigo: String get() = "No se pudo obtener el código de Trakt. Vuelve a intentarlo."

    // Cómo ha ido la de SIMKL.
    override val simklCaducado: String get() = "El código caducó. Pide otro o continúa sin SIMKL. $simklNoAbierto"
    override val simklSinCodigo: String get() = "No se pudo obtener el código de SIMKL. Vuelve a intentarlo."
    override val simklSinRed: String get() = "SIMKL no responde. Revisa la conexión a internet y vuelve a intentarlo."
    override val simklSoloLectura: String
        get() = "SIMKL solo dio permiso de lectura y BalooTV necesita también guardar lo que ves. Pide otro código."
    override val simklSesionCaducada: String
        get() = "La sesión de SIMKL caducó. Vuelve a vincular la cuenta. Los datos de este dispositivo se conservan."
    override val simklHaCaducado: String get() = "La sesión de SIMKL caducó"
    override val simklYaVisto: String get() = "Está vista o empezada en SIMKL y no se puede agregar a Mi lista"

    // Por qué no sirve una cuenta o una clave, o no se pudo guardar.
    override val sinComprobarCuenta: String get() = "No se pudo verificar la cuenta. Vuelve a intentarlo."
    override val sinComprobarClave: String get() = "No se pudo verificar la clave. Vuelve a intentarlo."
    override val vinculacionCancelada: String get() = "La vinculación se canceló antes de guardar la clave."
    override val sinVincular: String get() = "No se pudo vincular. Vuelve a intentarlo."
    override val sinPagina: String get() = "No se pudo abrir la página para el celular."
    override val sinPaginaReintentar: String get() = "No se pudo abrir la página para el celular. Vuelve a intentarlo."
    override val sinGuardarClave: String get() = "No se pudo guardar la clave. Vuelve a intentarlo."
    override val cerradaSinGuardar: String get() = "La clave no se guardó porque se cerró la pantalla."
}
