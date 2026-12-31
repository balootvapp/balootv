package com.nuvio.tv.balootv.textos

/** El aviso de versión nueva: la tarjeta, la descarga, el permiso de instalar y por qué no se instala. */
open class FrasesActualizador {
    open fun disponible(version: String): String = "BalooTV $version disponible"
    open val actualizar: String get() = "Actualizar"
    open val ahoraNo: String get() = "Ahora no"
    open val todosLosCambios: String get() = "Todos los cambios, en r/BalooTVes"

    /** [porcentaje]: null si no se sabe cuánto pesa. */
    open fun descargando(version: String, porcentaje: Int?): String {
        val avance = porcentaje?.let { " · $it %" }.orEmpty()
        return "Descargando BalooTV $version$avance"
    }

    open val puedesSeguir: String get() = "Puedes seguir usando la app. Al terminar, Android pide confirmar la instalación."

    // El permiso de instalar.
    open val permisoNecesario: String get() = "Permiso necesario"

    /** Cómo se da según el aparato (cada sistema lo esconde en un sitio). */
    open val permisoInstalar: String
        get() = "BalooTV necesita permiso para instalar la actualización. En Google TV y Android TV, " +
            "Ajustes › Apps › Seguridad y restricciones › Fuentes desconocidas › BalooTV. En Fire TV, Configuración › Mi Fire TV › " +
            "Opciones para desarrolladores › Instalar apps desconocidas › BalooTV. Al volver a BalooTV, la instalación continúa."
    open val abrirAjustes: String get() = "Abrir ajustes"
    open val continuar: String get() = "Continuar"
    open val reintentar: String get() = "Reintentar"

    // Por qué no ha salido.
    open val sinDescargar: String get() = "No se ha podido descargar. Vuelve a intentarlo."
    open val archivoNoValido: String get() = "El archivo descargado no es válido."
    open val sinComprobarVersion: String get() = "No se ha podido comprobar la versión instalada."
    open val noEsBalooTV: String get() = "El archivo descargado no es de BalooTV."
    open val yaInstalada: String get() = "Ya tienes instalada esta versión o una posterior."
    open val otraFirma: String get() = "La firma del archivo descargado no es la de BalooTV."
}
