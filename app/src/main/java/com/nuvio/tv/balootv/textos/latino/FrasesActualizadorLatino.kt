package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesActualizador

open class FrasesActualizadorLatino : FrasesActualizador() {
    /** Allí los ajustes del sistema son «Configuración» también en Google TV y Android TV. */
    override val permisoInstalar: String
        get() = "BalooTV necesita permiso para instalar la actualización. En Google TV y Android TV, " +
            "Configuración › Apps › Seguridad y restricciones › Fuentes desconocidas › BalooTV. En Fire TV, Configuración › Mi Fire TV › " +
            "Opciones para desarrolladores › Instalar apps desconocidas › BalooTV. Al volver a BalooTV, la instalación continúa."
    override val abrirAjustes: String get() = "Abrir configuración"

    override val sinDescargar: String get() = "No se pudo descargar. Vuelve a intentarlo."
    override val sinComprobarVersion: String get() = "No se pudo verificar la versión instalada."
}
