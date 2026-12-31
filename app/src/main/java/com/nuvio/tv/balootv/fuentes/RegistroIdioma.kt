package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido

/**
 * Idioma que el motor asignó a cada enlace, por URL y por nombre de fichero, para que el reproductor lo
 * consulte: el nombre del fichero no siempre dice "Castellano" (lo decía el título del enlace). Va por idioma del
 * contenido, para que una búsqueda que acaba tarde no diga nada de otro.
 */
object RegistroIdioma {

    private class Anotado(val idioma: Idioma, val originalEnEspanol: Boolean)

    private class Anotados : LinkedHashMap<String, Anotado>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Anotado>?) = size > 4000
    }

    private val porContenido = HashMap<IdiomaContenido, Anotados>()

    /** [originalEnEspanol]: como en [Puntuado.originalEnEspanol], para que el reproductor lo llame igual que la lista. */
    fun recordar(
        claves: List<String?>,
        idioma: Idioma,
        originalEnEspanol: Boolean = false,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ) = synchronized(porContenido) {
        val idiomas = porContenido.getOrPut(contenido) { Anotados() }
        claves.filterNotNull().filter { it.isNotBlank() }.forEach { idiomas[it.trim()] = Anotado(idioma, originalEnEspanol) }
    }

    fun idioma(vararg claves: String?, contenido: IdiomaContenido = PreferenciasAparato.contenido): Idioma? =
        anotado(claves, contenido)?.idioma

    fun originalEnEspanol(vararg claves: String?, contenido: IdiomaContenido = PreferenciasAparato.contenido): Boolean =
        anotado(claves, contenido)?.originalEnEspanol ?: false

    /** Al cambiar el idioma del contenido. */
    fun vaciar() = synchronized(porContenido) { porContenido.clear() }

    private fun anotado(claves: Array<out String?>, contenido: IdiomaContenido): Anotado? = synchronized(porContenido) {
        val idiomas = porContenido[contenido] ?: return null
        claves.filterNotNull().firstNotNullOfOrNull { idiomas[it.trim()] }
    }
}
