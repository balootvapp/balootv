package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.Candidato
import com.nuvio.tv.balootv.fuentes.ClasificadorIdioma
import com.nuvio.tv.balootv.fuentes.Idioma
import com.nuvio.tv.balootv.fuentes.ReglasCastellano
import com.nuvio.tv.balootv.fuentes.ReglasLatino
import com.nuvio.tv.balootv.fuentes.ReglasSubtitulos
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.ui.screens.player.TrackInfo

/**
 * Los subtítulos en español de la versión original. Ahí son para entender lo que se oye, así que valen los de cualquier sitio: primero
 * los de la región de la aplicación ([propia]) y, si solo hay de la otra, esos. Cada uno se llama como lo que es, y «Español» si no se
 * sabe. Cuál es cada uno se decide como viendo en latino ([SubtitulosLatino]): manda su texto y, si no aclara, su código y su nombre; las
 * pistas del vídeo que no lo dicen siguen al nombre del fichero.
 */
internal class SubtitulosEspanol private constructor(
    private val propia: VarianteTexto,
    deSiempre: ReglasSubtitulos,
) : ReglasSubtitulos by deSiempre {

    override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = SubtitulosLatino.esEspanol(idioma)

    override fun esSubtituloDeFuera(idioma: String?, nombre: String?): Boolean = esSubtitulo(idioma, nombre)

    override fun textoApartado(variante: VarianteTexto): Boolean = false

    override fun textoAjeno(variante: VarianteTexto): Boolean = variante != propia && variante != VarianteTexto.NO_SE_SABE

    override fun textoConfirmado(variante: VarianteTexto): Boolean = variante == propia

    override fun varianteSubtitulo(idioma: String?, nombre: String?, leida: VarianteTexto?, deFuera: Boolean): VarianteTexto =
        ReglasLatino.varianteSubtitulo(idioma, nombre, leida, deFuera)

    override fun varianteDelFichero(fichero: String?): VarianteTexto = delFichero(fichero)

    override fun puestoSubtitulo(variante: VarianteTexto): Int = when (variante) {
        propia -> 2
        VarianteTexto.NO_SE_SABE -> 1
        else -> 0
    }

    override fun nombreSubtitulo(variante: VarianteTexto): String = when (variante) {
        VarianteTexto.LATINO -> Frases.pistas.latino
        VarianteTexto.CASTELLANO -> Frases.pistas.castellano
        VarianteTexto.NO_SE_SABE -> Frases.pistas.espanol
    }

    /**
     * Los del vídeo van antes que los de fuera, que pueden ir desacompasados, salvo que sean de la otra región y fuera los haya mejores.
     * Con la aplicación en latino también se adelantan los que se sabe que son latinos a unos del vídeo que no dicen cuáles son; en
     * castellano no, porque «español» a secas siempre ha contado como de España.
     */
    override fun repasar(opciones: OpcionesSubtitulos, internas: List<TrackInfo>): OpcionesSubtitulos {
        if (opciones.completoInterno == null) return opciones
        val fuera = opciones.externos.firstOrNull { it.elegible }?.variante ?: return opciones
        val dentro = opciones.varianteInterna
        val cambian = textoAjeno(dentro) || propia == VarianteTexto.LATINO
        return opciones.copy(externoPrimero = cambian && puestoSubtitulo(fuera) > puestoSubtitulo(dentro))
    }

    companion object {
        val DE_ESPANA = SubtitulosEspanol(VarianteTexto.CASTELLANO, ReglasCastellano)
        val DE_AMERICA = SubtitulosEspanol(VarianteTexto.LATINO, ReglasLatino)

        /** El último leído: el panel lo pregunta cada vez que se pinta. */
        @Volatile
        private var ultimo: Pair<String, VarianteTexto>? = null

        private fun delFichero(fichero: String?): VarianteTexto {
            if (fichero.isNullOrBlank()) return VarianteTexto.NO_SE_SABE
            ultimo?.takeIf { it.first == fichero }?.let { return it.second }
            val idioma = ClasificadorIdioma.clasificar(Candidato(fichero, "", true, null, null, null, null), contenido = IdiomaContenido.LATINO)
            val variante = when (idioma) {
                Idioma.LATINO -> VarianteTexto.LATINO
                Idioma.CASTELLANO_SEGURO -> VarianteTexto.CASTELLANO
                else -> VarianteTexto.NO_SE_SABE
            }
            ultimo = fichero to variante
            return variante
        }
    }
}
