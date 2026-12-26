package com.nuvio.tv.balootv.reproductor

/**
 * Lo que el reproductor va enseñando de las pistas de texto del vídeo, para leer su texto (las de imagen no dan
 * líneas). Se le pasa cada bloque que sale en pantalla con la clave de su pista ([SubtitulosCastellano.claveInterna])
 * y, en cuanto hay bastante para decidir, [lecturas] dice qué es. Así una pista «Castellano» del vídeo que resulta
 * latina o automática deja de contar como castellana sin bajar nada.
 *
 * Copia de `LecturaEnVivo` del móvil (`balootv-movil`, `cerebro/.../reproduccion/ListaSubtitulos.kt`),
 * con la regla común de subtítulos: latina o automática en cuanto lo parece;
 * castellana solo tras [BASTANTE] bloques (con menos aún no se ve si es automática); a los [TOPE] se deja de leer.
 */
class LecturaEnVivo {
    private val bloques = mutableMapOf<String, MutableList<List<String>>>()
    private val decididas = mutableMapOf<String, LecturaTexto>()

    /** Apunta un bloque de la pista [clave]; true si con él resulta latina o automática. */
    @Synchronized
    fun apuntar(clave: String, lineas: List<String>): Boolean {
        if (clave in decididas) return false
        val limpias = lineas.map { it.trim() }.filter { it.isNotEmpty() }
        if (limpias.isEmpty()) return false
        val lista = bloques.getOrPut(clave) { mutableListOf() }
        if (lista.lastOrNull() == limpias) return false
        lista += limpias
        if (lista.size % CADA != 0 && lista.size < TOPE) return false
        val l = TextoSubtitulo.clasificarBloques(lista)
        val decidido = l.automatica || l.variante == VarianteTexto.LATINO || lista.size >= TOPE ||
            l.variante == VarianteTexto.CASTELLANO && lista.size >= BASTANTE
        if (!decidido) return false
        decididas[clave] = l
        bloques.remove(clave)
        return l.automatica || l.variante == VarianteTexto.LATINO
    }

    val lecturas: Map<String, LecturaTexto> @Synchronized get() = decididas.toMap()

    @Synchronized
    fun olvidar() {
        bloques.clear()
        decididas.clear()
    }

    companion object {
        const val CADA = 20
        const val BASTANTE = 160
        const val TOPE = 300
    }
}
