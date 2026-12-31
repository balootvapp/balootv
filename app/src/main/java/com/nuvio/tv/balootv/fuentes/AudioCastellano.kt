package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido

/**
 * ¿La pista de audio que suena es castellano? Sirve al reproductor para poner solo subtítulos forzados
 * cuando el audio ya está en castellano. Muchas publicaciones españolas no etiquetan el idioma de la pista
 * ("und"): entonces decide el nombre del fichero, con el mismo clasificador que eligió la fuente.
 */
object AudioCastellano {

    // «Spanish [Latinoamericano]», «Latin American», «Español (México)», «Mexicano», «Hispano»: la latina se llama de
    // muchas formas.
    private val LATINO = Regex("""\blat\b|\blatin|\blatam\b|mexic|\bamerica|\bhispano""")
    private val DE_ESPANA = Regex("""castellano|espana|\bspain\b|european|europeo|castilian""")
    private val CASTELLANO = Regex("""castellano|castilian|espana|\bespanol\b|\bspanish\b""")
    private val REGION = Regex("""^(?:es|spa)[-_](\w+)""")
    private val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx")

    /** `idiomaFuente`: lo que el motor decidió de este enlace (RegistroIdioma), si lo sabe; manda sobre el nombre. */
    fun esCastellano(idiomaPista: String?, nombrePista: String?, textoFuente: String?, idiomaFuente: Idioma? = null): Boolean {
        val idioma = idiomaPista?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        val nombre = nombrePista?.let(::normalizar).orEmpty()
        // Español con región que no es España (es-419, es-MX, es-AR, es-US…): latino, se llame como se llame la pista.
        val region = REGION.find(idioma)?.groupValues?.get(1)
        val regionNoEspana = region != null && region != "es"
        if (LATINO.containsMatchIn(nombre) || regionNoEspana) return false
        if (idioma == "es" || idioma == "spa" || idioma == "es-es" || idioma == "spa-es") return true
        if (CASTELLANO.containsMatchIn(nombre)) return true
        if (idioma !in SIN_IDIOMA) return false
        if (idiomaFuente != null) return idiomaFuente == Idioma.CASTELLANO_SEGURO || idiomaFuente == Idioma.CASTELLANO_PROBABLE
        if (textoFuente.isNullOrBlank()) return false
        val fuente = Candidato(textoFuente, "", true, null, null, null, null)
        // Aquí se pregunta si es castellano, se vea el contenido como se vea.
        return ClasificadorIdioma.clasificar(fuente, contenido = IdiomaContenido.CASTELLANO) in setOf(Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE)
    }

    /**
     * La pista se dice de España por su idioma (`es-ES`) o su nombre («Castellano», «España», «Spain», «European»,
     * «Castilian»). Entre varias en español, esta gana a una «spa» sin nombre, que puede ser la latina.
     */
    fun deEspana(idiomaPista: String?, nombrePista: String?): Boolean {
        val idioma = idiomaPista?.trim()?.lowercase()?.replace('_', '-').orEmpty()
        return idioma == "es-es" || idioma == "spa-es" || DE_ESPANA.containsMatchIn(nombrePista?.let(::normalizar).orEmpty())
    }
}
