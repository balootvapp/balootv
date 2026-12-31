package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AnimeOriginal
import com.nuvio.tv.balootv.fuentes.Candidato
import com.nuvio.tv.balootv.fuentes.ReglasSubtitulos
import com.nuvio.tv.balootv.fuentes.normalizar
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.util.Locale

/**
 * Los subtítulos en inglés, para la versión original con la aplicación en inglés. Vale cualquiera, sea de donde sea. Lo que se
 * lee de su texto solo dice si está entero: ni las palabras de España o de América ni las señales de traducción automática,
 * que son del español, dicen nada de uno en inglés.
 */
internal object SubtitulosIngles : ReglasSubtitulos {

    private val CODIGOS = setOf("english", "ingles", "ing")

    /** En anime, la pista que solo traduce carteles y canciones; y la de los comentarios del director. */
    internal val NO_ES_EL_DIALOGO = Regex("""\bsigns?\b|\bsongs?\b|karaoke|comment""")

    override fun esDelIdioma(idioma: String?): Boolean {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
        return codigo in CODIGOS || IdiomaPista.grupo(codigo) == "en"
    }

    /** En el nombre de una publicación, «Song» puede ser del título. */
    override fun esSubtituloDeFuera(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma)

    override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = esDelIdioma(idioma) && !noEsElDialogo(nombre)

    fun noEsElDialogo(nombre: String?): Boolean = NO_ES_EL_DIALOGO.containsMatchIn(normalizar(nombre.orEmpty()))

    override val textoEnEspanol: Boolean get() = false

    override fun textoApartado(variante: VarianteTexto): Boolean = false

    override fun textoConfirmado(variante: VarianteTexto): Boolean = true

    override fun varianteSubtitulo(idioma: String?, nombre: String?, leida: VarianteTexto?, deFuera: Boolean): VarianteTexto = VarianteTexto.NO_SE_SABE

    override fun puestoSubtitulo(variante: VarianteTexto): Int = 0

    override fun subtituloDeAqui(idioma: String?): Boolean = false

    override fun nombreSubtitulo(variante: VarianteTexto): String = nombre

    /** El nombre del inglés en el idioma de la aplicación. */
    val nombre: String
        get() = Locale.ENGLISH.getDisplayLanguage(Frases.formatos.local).replaceFirstChar { it.titlecase(Frases.formatos.local) }

    private val FORZADOS = Regex("forced|forzad")
    private val PARA_SORDOS = Regex("""\bsdh\b|\bcc\b|hearing""")

    /** Lo dice el fichero o lo dice su nombre. */
    fun forzada(t: TrackInfo): Boolean = t.isForced || FORZADOS.containsMatchIn(normalizar(t.name))

    /**
     * Dos pistas en español que se llaman igual suelen ser los forzados y los completos, y eso da por hecho [SubtitulosCastellano].
     * En inglés no: son dos completas, así que solo es forzada la que lo dice, y la completa es la primera que no es para sordos.
     */
    override fun repasar(opciones: OpcionesSubtitulos, internas: List<TrackInfo>): OpcionesSubtitulos {
        val suyas = internas.filter { esSubtitulo(it.language, it.name) }
        return opciones.copy(
            forzados = suyas.firstOrNull(::forzada),
            completoInterno = suyas.filterNot(::forzada).minByOrNull { if (PARA_SORDOS.containsMatchIn(normalizar(it.name))) 1 else 0 },
        )
    }

    override val bastaUnSubtituloConfirmado: Boolean get() = true

    override val objetivoSubtitulos: String get() = "en"

    override val objetivoSubtitulosMpv: String get() = "en-US,en,eng,en-GB"

    override fun puestoSubtitulosAnime(c: Candidato): Int = AnimeOriginal.subtitulosIngleses(c)
}
