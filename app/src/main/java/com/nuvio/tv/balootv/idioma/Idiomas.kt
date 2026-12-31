package com.nuvio.tv.balootv.idioma

/**
 * En qué idioma están los textos de la aplicación. No dice nada de lo que se ve: eso es [IdiomaContenido], y cada uno se
 * elige por su lado.
 */
enum class IdiomaAplicacion(
    /** Con qué idioma y país se piden los recursos y se escriben las fechas del sistema. */
    val etiqueta: String,
) {
    CASTELLANO("es-ES"), LATINO("es-MX"), INGLES("en-US");

    companion object {
        /** Los que ya funcionan. */
        val DISPONIBLES: Set<IdiomaAplicacion> = setOf(CASTELLANO, LATINO, INGLES)

        /** Lo guardado; sin nada, con algo desconocido o que aún no está disponible, castellano. */
        fun de(nombre: String?): IdiomaAplicacion = DISPONIBLES.firstOrNull { it.name == nombre } ?: CASTELLANO
    }
}

/**
 * Cómo se quiere ver el contenido: el idioma del audio que buscan el clasificador de enlaces, el selector y el
 * reproductor. [VERSION_ORIGINAL] es el idioma original de cada título, sea cual sea.
 */
enum class IdiomaContenido {
    CASTELLANO, LATINO, VERSION_ORIGINAL;

    companion object {
        /**
         * Los que ya tienen reglas: su columna en la tabla del idioma (`TablaIdioma`), sus `ReglasContenido` y sus frases.
         * Tenerlas no basta para poder elegirlo, eso lo dice [DISPONIBLES].
         */
        val CON_REGLAS: Set<IdiomaContenido> = setOf(CASTELLANO, LATINO, VERSION_ORIGINAL)

        /** Los que se pueden elegir en Ajustes › Idioma. */
        val DISPONIBLES: Set<IdiomaContenido> = setOf(CASTELLANO, LATINO, VERSION_ORIGINAL)

        /** Lo guardado; sin nada, con algo desconocido o que aún no está disponible, castellano. */
        fun de(nombre: String?): IdiomaContenido = DISPONIBLES.firstOrNull { it.name == nombre } ?: CASTELLANO
    }
}

/** Lo que se añade a la clave de algo que lleva escritos textos de la aplicación. Vacío en castellano y distinto del del contenido. */
internal val IdiomaAplicacion.enClave: String get() = if (this == IdiomaAplicacion.CASTELLANO) "" else "|app:$name"

/** Lo que se añade a la clave de algo guardado por idioma del contenido. El castellano usa las claves de siempre. */
internal val IdiomaContenido.enClave: String get() = if (this == IdiomaContenido.CASTELLANO) "" else "|$name"
