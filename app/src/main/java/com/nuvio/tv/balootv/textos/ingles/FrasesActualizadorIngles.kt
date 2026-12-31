package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesActualizador

open class FrasesActualizadorIngles : FrasesActualizador() {
    override fun disponible(version: String): String = "BalooTV $version is available"
    override val actualizar: String get() = "Update"
    override val ahoraNo: String get() = "Not now"
    override val todosLosCambios: String get() = "All changes, on r/BalooTVes"

    override fun descargando(version: String, porcentaje: Int?): String =
        "Downloading BalooTV $version" + porcentaje?.let { " · $it%" }.orEmpty()

    override val puedesSeguir: String get() = "You can keep using the app. When it’s done, Android will ask you to confirm the installation."

    // El permiso de instalar.
    override val permisoNecesario: String get() = "Permission needed"
    override val permisoInstalar: String
        get() = "BalooTV needs permission to install the update. On Google TV and Android TV, " +
            "Settings › Apps › Security & restrictions › Unknown sources › BalooTV. On Fire TV, Settings › My Fire TV › " +
            "Developer options › Install unknown apps › BalooTV. When you return to BalooTV, the installation continues."
    override val abrirAjustes: String get() = "Open settings"
    override val continuar: String get() = "Continue"
    override val reintentar: String get() = "Try again"

    // Por qué no ha salido.
    override val sinDescargar: String get() = "Couldn’t download the update. Try again."
    override val archivoNoValido: String get() = "The downloaded file isn’t valid."
    override val sinComprobarVersion: String get() = "Couldn’t check the installed version."
    override val noEsBalooTV: String get() = "The downloaded file isn’t BalooTV."
    override val yaInstalada: String get() = "You already have this version or a newer one."
    override val otraFirma: String get() = "The downloaded file isn’t signed by BalooTV."
}
