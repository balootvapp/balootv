package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.BuildConfig

/**
 * Lista de orígenes configurable al compilar (`origenes.local.txt`, opcional; ver app/build.gradle.kts): nombres que
 * el clasificador reconoce en el texto de los enlaces. Sin ella las listas van vacías y el clasificador se fía solo
 * de las marcas de idioma del nombre («castellano», «esp», «dual»…).
 */
object OrigenesLocales {

    /** Webs españolas: su nombre en un enlace (dominio o grupo) dice castellano seguro. */
    val espanoles: List<String> = BuildConfig.ORIGENES_ES.toList()

    /** Proveedores que también indexan publicaciones de fuera: su etiqueta sola no basta para saber el origen. */
    val etiquetasProveedor: List<String> = BuildConfig.ETIQUETAS_PROVEEDOR.toList()

    /** Orígenes que suman puntos de confianza en el selector. */
    val confianza: List<String> = BuildConfig.ORIGENES_CONFIANZA.toList()

    /** Grupos y webs de publicaciones chinas (subtítulos chinos grabados en la imagen). */
    val gruposChinos: List<String> = BuildConfig.GRUPOS_CHINOS.toList()

    /** Lo que encuentra cualquiera de [nombres] tal cual (sin leerlos como expresión); null si no hay ninguno. */
    fun alternativas(nombres: List<String>): String? =
        nombres.takeIf { it.isNotEmpty() }?.joinToString("|") { Regex.escape(it) }
}
