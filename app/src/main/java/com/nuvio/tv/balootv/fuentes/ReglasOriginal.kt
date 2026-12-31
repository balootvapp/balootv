package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.reproductor.IdiomaPista
import com.nuvio.tv.balootv.reproductor.SubtitulosEspanol
import com.nuvio.tv.balootv.reproductor.SubtitulosIngles
import com.nuvio.tv.balootv.textos.Frases

/**
 * La versión original: suena el idioma en que se rodó cada título, nunca un doblaje, con subtítulos en el de la aplicación. Hay
 * una pieza por idioma de los subtítulos: cualquier español, con el de la aplicación delante ([SubtitulosEspanol]), o los ingleses
 * ([SubtitulosIngles]).
 *
 * Aquí los nombres de [Idioma] solo llevan el veredicto: [Idioma.SIN_ESPANOL] es que trae el original, los dos del castellano
 * que solo nombra otro idioma, [Idioma.DUDOSO] que no se sabe y [Idioma.LATINO] que no lo trae.
 */
internal class ReglasOriginal private constructor(
    private val idiomaSubtitulos: IdiomaAplicacion,
    private val subtitulos: ReglasSubtitulos,
) : ReglasContenido, ReglasSubtitulos by subtitulos {

    override fun veredicto(idioma: Idioma): Veredicto? = veredictoOriginal(idioma)

    override val confirmado: Idioma get() = Idioma.SIN_ESPANOL

    /** Un nombre sin marcas de idioma suele ser el original, así que por el nombre no se puede descartar nada antes de mirarlo. */
    override fun puedeValer(c: Candidato): Boolean = true

    override fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean = ::puedeValer

    override val juntaFuentes: Boolean get() = true

    override val cuentaOrigenes: Boolean get() = false

    override val soloPistasEnEspanol: Boolean get() = false

    override fun esAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?): Boolean =
        puestoAudio(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol, idiomaOriginal) > 0

    override fun diceSuRegion(idioma: String?, nombre: String?): Boolean = false

    override fun puestoAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?): Int =
        AudioOriginal.puesto(idioma, nombre, originales(idiomaOriginal, originalEnEspanol), idiomaFuente)

    private fun originales(idiomaOriginal: String?, originalEnEspanol: Boolean): List<String> =
        IdiomaPista.grupos(idiomaOriginal).ifEmpty { listOfNotNull("es".takeIf { originalEnEspanol }) }

    override fun seOfreceSiNoHay(idioma: String?, nombre: String?): Boolean = false

    override val nombreAudio: String get() = Frases.contenido(IdiomaContenido.VERSION_ORIGINAL).nombreAudio

    /** Una «spa» que no dice cuál es se llama «Español», como viendo en latino. */
    override fun nombrePista(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): String? =
        if (IdiomaPista.grupo(idioma) != "es") null else when (AudioLatino.que(idioma, nombre)) {
            QueEspanol.LATINO -> if (originalEnEspanol) Frases.pistas.espanol else Frases.pistas.latino
            QueEspanol.CASTELLANO -> if (originalEnEspanol) Frases.pistas.espanol else Frases.pistas.castellano
            else -> Frases.pistas.espanol
        }

    override val elEnlaceMandaEnPantalla: Boolean get() = true

    override val corrigeEnMpv: Boolean get() = true

    override fun veredictoPistas(
        pistas: List<Pair<String?, String?>>, originalEnEspanol: Boolean, sinDeclarar: Boolean, idiomaOriginal: String?, comentarios: Set<Int>,
    ): Boolean? =
        AudioOriginal.veredicto(pistas, originales(idiomaOriginal, originalEnEspanol), sinDeclarar, comentarios)

    /** Lo que no prometía el original lo puso alguien a mano sabiendo lo que era. */
    override fun seAparta(veredicto: Veredicto): Boolean = veredicto == Veredicto.BUENO

    /** El castellano busca los del idioma del aparato, que con la aplicación en castellano puede no ser el español. */
    override val objetivoSubtitulos: String get() = subtitulos.objetivoSubtitulos ?: "es"

    override val objetivoSubtitulosMpv: String get() = subtitulos.objetivoSubtitulosMpv ?: "es-ES,es,spa"

    /** Si lo que suena ya está en el idioma de los subtítulos, sea el original o un doblaje puesto a mano. */
    override fun bastanForzados(
        idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?,
    ): Boolean {
        val suyo = if (idiomaSubtitulos == IdiomaAplicacion.INGLES) "en" else "es"
        val suena = IdiomaPista.grupo(idioma)
            ?: originales(idiomaOriginal, originalEnEspanol).firstOrNull().takeIf { idiomaFuente?.let(::veredicto) == Veredicto.BUENO }
        return suena == suyo
    }

    override fun audioAnime(c: Candidato): AudioAnime = AnimeOriginal.audio(c)

    /** Siempre en japonés: que además traiga un doblaje no cambia nada. */
    override fun traeDoblajeAnime(c: Candidato): Boolean = false

    /** El doblaje es la reserva, se diga en el idioma que se diga. */
    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma = Idioma.CASTELLANO_SEGURO

    override fun puestoDoblajeAnime(idioma: String?, nombre: String?, textoFuente: String?, pedido: Boolean, sinJapones: Boolean): Int = 0

    override fun idiomaEnlaceAnime(texto: String): Idioma =
        if (AnimeOriginal.audio(Candidato(texto, "", true, null, null, null, null)) == AudioAnime.SOLO_DOBLAJE) Idioma.CASTELLANO_SEGURO else Idioma.JAPONES

    companion object {
        private val CASTELLANO = ReglasOriginal(IdiomaAplicacion.CASTELLANO, SubtitulosEspanol.DE_ESPANA)
        private val LATINO = ReglasOriginal(IdiomaAplicacion.LATINO, SubtitulosEspanol.DE_AMERICA)
        private val INGLES = ReglasOriginal(IdiomaAplicacion.INGLES, SubtitulosIngles)

        /** Las de quien lee los subtítulos en [idioma]. */
        fun con(idioma: IdiomaAplicacion): ReglasOriginal = when (idioma) {
            IdiomaAplicacion.CASTELLANO -> CASTELLANO
            IdiomaAplicacion.LATINO -> LATINO
            IdiomaAplicacion.INGLES -> INGLES
        }
    }
}
