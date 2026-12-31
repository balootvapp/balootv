package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AudioLatino
import com.nuvio.tv.balootv.fuentes.QueEspanol
import com.nuvio.tv.balootv.fuentes.normalizar

/**
 * Qué español dicen ser unos subtítulos, para ver el contenido en español latino. Valen todos, así que equivocarse no quita
 * ninguno: solo cambia el orden y el nombre. Ante la duda no se dice latino.
 */
internal object SubtitulosLatino {

    /** Los códigos de algunas fuentes que dicen de dónde son sin ser de la norma. */
    private val DE_AMERICA = setOf("ea", "spl", "es-lat", "spa-lat")

    /**
     * En el nombre de una publicación «Mexico», «America» o «Latin» pueden ser del título: hace falta algo más claro que en el
     * nombre de una pista.
     */
    private val LATINO = Regex("""\blatino|\blatam\b|\blatin\W{0,2}americ|\bhispanoameric|\b(?:spanish|espanol)\W{0,3}(?:latin|lat\b|mexic)""")
    private val ESPANA = Regex("""castellano|castilian|\b(?:spanish|espanol)\W{0,3}(?:de )?(?:spain|espana|europe)""")

    /** De cualquier español, diga la región que diga y con cualquiera de los códigos que se ven. */
    fun esEspanol(idioma: String?): Boolean = SubtitulosCastellano.esEspanol(idioma) || OrdenSubtitulos.esEspanol(idioma)

    /** Lo que dicen el código y el nombre, sin leer el texto. [deFuera]: el nombre lleva el de la publicación. */
    fun dicha(idioma: String?, nombre: String?, deFuera: Boolean): VarianteTexto {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        val norma = when {
            codigo in DE_AMERICA -> "es-419"
            OrdenSubtitulos.deEspana(codigo) || codigo == "castellano" -> "es-es"
            IdiomaPista.grupo(codigo) == "es" -> codigo
            else -> "es"
        }
        val dice = if (deFuera) loClaro(nombre) else nombre
        return when (AudioLatino.que(norma, dice)) {
            QueEspanol.LATINO -> VarianteTexto.LATINO
            QueEspanol.CASTELLANO -> VarianteTexto.CASTELLANO
            else -> VarianteTexto.NO_SE_SABE
        }
    }

    private fun loClaro(nombre: String?): String {
        val n = normalizar(nombre.orEmpty()).replace('_', ' ')
        return listOfNotNull("latino".takeIf { LATINO.containsMatchIn(n) }, "castellano".takeIf { ESPANA.containsMatchIn(n) }).joinToString(" ")
    }
}
