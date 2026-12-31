package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.NombreFuente
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.ReglasCastellano
import com.nuvio.tv.balootv.fuentes.ReglasLatino
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.util.Locale

/** Una fila del panel para un subtítulo de fuera: qué es ([texto]) y de dónde sale ([origen], el nombre de su fuente). */
data class FilaSubtitulo(val externo: Externo, val texto: String, val origen: String)

/**
 * Lo que se ofrece y se pone solo, con lo que cambien las reglas de cada idioma ([com.nuvio.tv.balootv.fuentes.ReglasSubtitulos.repasar]). Los
 * parámetros, como en [SubtitulosCastellano.opciones].
 */
fun opcionesDeSubtitulos(
    internas: List<TrackInfo>,
    externos: List<Subtitle>,
    lecturas: Map<String, LecturaTexto> = emptyMap(),
    fichero: String? = null,
    lecturasInternas: Map<String, LecturaTexto> = emptyMap(),
    fuentes: List<String> = emptyList(),
    contenido: IdiomaContenido = PreferenciasAparato.contenido,
): OpcionesSubtitulos =
    contenido.reglas.repasar(SubtitulosCastellano.opciones(internas, externos, lecturas, fichero, lecturasInternas, fuentes, contenido), internas)

/** Unos subtítulos de otro idioma que solo se ponen a mano: del vídeo ([pista]) o de fuera ([externo]), uno de los dos. */
data class SubtituloAMano(val pista: TrackInfo?, val externo: Subtitle?, val texto: String, val origen: String) {
    /** Si es el que está puesto: [externoPuesto], el de fuera, o [internaPuesta], la pista del vídeo. */
    fun puesto(externoPuesto: Subtitle?, internaPuesta: Int): Boolean =
        if (externo != null) externoPuesto?.url == externo.url else externoPuesto == null && pista?.index == internaPuesta
}

/** Lo que dice el panel cuando no hay subtítulos completos: [titulo] y, si se sabe, [porque]. */
data class SinSubtitulos(val titulo: String, val porque: String?)

/** Lo que les pasa a los de fuera que se han mirado, todos juntos. */
enum class DescarteSubtitulos {
    LATINOS, AUTOMATICOS, INCOMPLETOS, LATINOS_AUTOMATICOS, LATINOS_INCOMPLETOS, AUTOMATICOS_INCOMPLETOS, TODO;

    companion object {
        fun de(latinos: Boolean, automaticos: Boolean, incompletos: Boolean): DescarteSubtitulos = when {
            latinos && automaticos -> if (incompletos) TODO else LATINOS_AUTOMATICOS
            latinos -> if (incompletos) LATINOS_INCOMPLETOS else LATINOS
            automaticos -> if (incompletos) AUTOMATICOS_INCOMPLETOS else AUTOMATICOS
            else -> INCOMPLETOS
        }
    }
}

/**
 * Las filas de los subtítulos de fuera en el panel «Audio y subtítulos»: hasta [MAX_DESCARGADOS] en castellano, en el
 * orden de la regla (que ya reparte los huecos entre fuentes, `OrdenSubtitulos.intercalar`), para poder probar otro sin
 * salir del vídeo. La traducción automática solo se ofrece a mano si no hay otra ([aMano]), y lo latino no sale. Viendo en latino salen todos los
 * españoles, y se llaman «Latino» solo los que se sabe que lo son.
 *
 * El origen va en la misma fila, apagado: [VIDEO] para las pistas del fichero y, para lo de fuera, el nombre de
 * la fuente que lo trajo ([NombreFuente.visible]), como sale en Ajustes. Hay fuentes más fiables y
 * menos fiables: así cada uno va sabiendo cuál es cuál.
 */
object FilasSubtitulos {

    val VIDEO: String get() = Frases.pistas.delVideo
    val CASTELLANO: String get() = Frases.pistas.castellano
    const val MAX_DESCARGADOS = 3

    fun de(opciones: OpcionesSubtitulos, contenido: IdiomaContenido = PreferenciasAparato.contenido): List<FilaSubtitulo> {
        val veces = mutableMapOf<String, Int>()
        return opciones.externos.filter { it.elegible }.take(MAX_DESCARGADOS).map { e ->
            val nombre = contenido.reglas.nombreSubtitulo(e.variante)
            val n = (veces[nombre] ?: 0) + 1
            veces[nombre] = n
            FilaSubtitulo(e, if (n == 1) nombre else Frases.pistas.numerado(nombre, n), origen(e))
        }
    }

    /**
     * En versión original, sin ningunos del idioma de la aplicación, los de otro que se pueden poner a mano: con la aplicación en
     * español, los ingleses y, en castellano, antes los latinos de fuera que no se han podido leer; en inglés, ninguno. Los del vídeo van
     * delante. Nunca se ponen solos. Vacía si ya hay de los suyos ([opciones]) o viendo el contenido de otra manera.
     *
     * Además, y siempre la primera, la pista del vídeo que esté puesta ([internaPuesta]) si no sale en otra fila: lo que se ve en
     * pantalla se tiene que ver marcado en el panel. [fichero], el nombre del que suena, por si la pista no dice qué español es.
     *
     * Viendo en castellano o en latino, lo mismo con los que se sabe que son traducción automática al suyo, que lo dicen, los ingleses y
     * después los del [idiomaOriginal], el que se sepa del título. Mientras llegan los de fuera ([cargando]) no se sabe si faltan. Si hay de los suyos, o aún no se sabe, solo sale
     * el que esté puesto. El panel los pliega ([seOfrecenPlegados]).
     */
    fun aMano(
        opciones: OpcionesSubtitulos,
        internas: List<TrackInfo>,
        externos: List<Subtitle>,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaSubtitulos: IdiomaAplicacion = PreferenciasAparato.idiomaSubtitulos,
        internaPuesta: Int = -1,
        fichero: String? = null,
        idiomaOriginal: String? = null,
        externoPuesto: Subtitle? = null,
        cargando: Boolean = false,
    ): List<SubtituloAMano> {
        val haySuyos = opciones.completoInterno != null || opciones.completoExterno != null
        if (seOfrecenPlegados(contenido)) {
            val todos = automaticas(opciones) + otrosAMano(internas, externos, otros(contenido, idiomaSubtitulos, idiomaOriginal), fichero)
            return if (haySuyos || cargando) todos.filter { it.puesto(externoPuesto, internaPuesta) } else todos
        }
        val otros = if (haySuyos) emptyList() else otrosAMano(internas, externos, otros(contenido, idiomaSubtitulos, idiomaOriginal), fichero)
        val puesta = internas.firstOrNull { it.index == internaPuesta } ?: return otros
        if (puesta == opciones.forzados || puesta == opciones.completoInterno || otros.any { it.pista == puesta }) return otros
        return listOf(SubtituloAMano(puesta, null, nombreDePista(puesta, fichero, internas), VIDEO)) + otros
    }

    /**
     * Las de [aMano] que se enseñan. Mientras se leen los de fuera ([leyendo]) no se sabe qué se va a ofrecer, así que solo sale la
     * que está puesta, para que el panel no se quede sin ninguna marcada.
     */
    fun aLaVista(aMano: List<SubtituloAMano>, leyendo: Boolean, externoPuesto: Subtitle?, internaPuesta: Int): List<SubtituloAMano> =
        if (leyendo) aMano.filter { it.puesto(externoPuesto, internaPuesta) } else aMano

    /** Las traducciones automáticas al idioma en que se leen, las del vídeo delante. Viendo en castellano, las latinas no salen. */
    private fun automaticas(opciones: OpcionesSubtitulos): List<SubtituloAMano> {
        val nombre = Frases.pistas.traduccionAutomatica
        val delVideo = opciones.internasApartadas.map { it.pista }.filter { !SubtitulosIngles.forzada(it) && !SubtitulosIngles.noEsElDialogo(it.name) }
            .map { SubtituloAMano(it, null, nombre, VIDEO) }
        val deFuera = opciones.externos.filter { esAutomatica(it) }.take(MAX_DESCARGADOS).map { SubtituloAMano(null, it.subtitulo, nombre, origen(it)) }
        return (delVideo + deFuera).mapIndexed { i, s -> if (i == 0) s else s.copy(texto = Frases.pistas.numerado(nombre, i + 1)) }
    }

    private fun esAutomatica(e: Externo): Boolean =
        e.clase == ClaseExterno.AUTOMATICA && !e.incompleto && !SubtitulosCastellano.esForzadoDeFuera(e.subtitulo)

    /** Si [pista] o [externo] es una traducción automática de las que se ofrecen a mano, que como los de otro idioma no se recuerda. */
    fun esAutomaticaAMano(
        opciones: OpcionesSubtitulos, pista: TrackInfo? = null, externo: Subtitle? = null, contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Boolean = seOfrecenPlegados(contenido) &&
        (pista != null && opciones.internasApartadas.any { it.pista == pista } ||
            externo != null && opciones.externos.any { it.clase == ClaseExterno.AUTOMATICA && it.subtitulo.url == externo.url })

    private fun nombreDePista(t: TrackInfo, fichero: String?, internas: List<TrackInfo>): String {
        val reglas = SubtitulosEspanol.DE_ESPANA
        if (reglas.esSubtitulo(t.language, t.name)) {
            return reglas.nombreSubtitulo(SubtitulosCastellano.variante(t, null, fichero, internas, reglas))
        }
        return IdiomaPista.grupo(t.language)?.let(::nombreDeIdioma) ?: t.name
    }

    /** «Coreano», en el idioma de la aplicación. */
    private fun nombreDeIdioma(grupo: String): String {
        val local = Frases.formatos.local
        return Locale.forLanguageTag(grupo).getDisplayLanguage(local).replaceFirstChar { it.titlecase(local) }
    }

    private fun otrosAMano(internas: List<TrackInfo>, externos: List<Subtitle>, otros: List<Otro>, fichero: String?): List<SubtituloAMano> {
        val veces = mutableMapOf<String, Int>()
        return otros.flatMap { otro ->
            fun fila(pista: TrackInfo?, externo: Subtitle?, origen: String): SubtituloAMano {
                val n = veces.merge(otro.nombre, 1, Int::plus)!!
                return SubtituloAMano(pista, externo, if (n == 1) otro.nombre else Frases.pistas.numerado(otro.nombre, n), origen)
            }
            val delVideo = internas.filter { !SubtitulosIngles.forzada(it) && otro.delVideo(it) }
            // Se enseñan pocos: antes los hechos para la copia que suena.
            val deFuera = externos.filter { otro.esDelIdioma(it.lang) && !SubtitulosCastellano.esForzadoDeFuera(it) && otro.deFuera(it) }
                .distinctBy(OrdenSubtitulos::clave).sortedBy { !OrdenSubtitulos.casaConCopia(it, fichero) }.take(MAX_DESCARGADOS)
            delVideo.map { fila(it, null, VIDEO) } + deFuera.map { fila(null, it, NombreFuente.visible(it.addonName).ifBlank { Frases.pistas.descargado }) }
        }
    }

    /** Un idioma de los que se ofrecen a mano: cómo se llama y qué pistas y subtítulos de fuera son suyos. */
    private class Otro(
        val nombre: String,
        val esDelIdioma: (String?) -> Boolean,
        val delVideo: (TrackInfo) -> Boolean,
        val deFuera: (Subtitle) -> Boolean = { true },
    )

    /** Los otros idiomas que se ofrecen a mano, por orden. */
    private fun otros(contenido: IdiomaContenido, idiomaSubtitulos: IdiomaAplicacion, idiomaOriginal: String?): List<Otro> {
        val ingles = Otro(SubtitulosIngles.nombre, SubtitulosIngles::esDelIdioma, { SubtitulosIngles.esSubtitulo(it.language, it.name) })
        if (seOfrecenPlegados(contenido)) {
            // De otro idioma, lo que se sabe que es traducción automática no se ofrece.
            fun otro(nombre: String, suyo: (String?) -> Boolean) =
                Otro(nombre, suyo, { suyo(it.language) && !SubtitulosIngles.noEsElDialogo(it.name) }, { !OrdenSubtitulos.automaticaSinLeer(it) })
            return listOf(otro(ingles.nombre, ingles.esDelIdioma)) +
                IdiomaPista.grupos(idiomaOriginal).filter { it != "es" && it != "en" }.map { g -> otro(nombreDeIdioma(g)) { IdiomaPista.grupo(it) == g } }
        }
        return when (idiomaSubtitulos) {
            // De los de fuera sin leer solo se ofrecen los que se dicen latinos.
            IdiomaAplicacion.CASTELLANO -> listOf(
                Otro(
                    Frases.pistas.latino, ReglasLatino::esDelIdioma,
                    { ReglasLatino.esSubtitulo(it.language, it.name) && !ReglasCastellano.esSubtitulo(it.language, it.name) },
                    { !ReglasCastellano.esSubtituloDeFuera(it.lang, OrdenSubtitulos.nombre(it)) },
                ),
                ingles,
            )
            IdiomaAplicacion.LATINO -> listOf(ingles)
            IdiomaAplicacion.INGLES -> emptyList()
        }
    }

    /** Si los de otro idioma van plegados al final de la lista: viendo en castellano o en latino. En versión original, a la vista. */
    fun seOfrecenPlegados(contenido: IdiomaContenido): Boolean = contenido != IdiomaContenido.VERSION_ORIGINAL

    /**
     * Si unos de fuera en [idioma] pueden acabar en [aMano]: esos no se tiran al recibirlos. Viendo en castellano o en latino, sin saber
     * aún el [idiomaOriginal], los de cualquiera.
     */
    fun sirveAMano(
        idioma: String?, contenido: IdiomaContenido = PreferenciasAparato.contenido, idiomaSubtitulos: IdiomaAplicacion = PreferenciasAparato.idiomaSubtitulos,
        idiomaOriginal: String? = null,
    ): Boolean = IdiomaPista.grupo(idiomaOriginal) == null && soloParaEsteVideo(idioma, contenido) ||
        otros(contenido, idiomaSubtitulos, idiomaOriginal).any { it.esDelIdioma(idioma) }

    /**
     * Si unos en [idioma], viendo en castellano o en latino, son de otro idioma: se eligieron a mano para ese vídeo y no se recuerdan para el
     * siguiente, porque nunca se ponen solos.
     */
    fun soloParaEsteVideo(idioma: String?, contenido: IdiomaContenido = PreferenciasAparato.contenido): Boolean =
        seOfrecenPlegados(contenido) && IdiomaPista.grupo(idioma) != null && !contenido.reglas.esDelIdioma(idioma)

    /** Cómo se llaman los completos del vídeo. */
    fun delVideo(opciones: OpcionesSubtitulos, contenido: IdiomaContenido = PreferenciasAparato.contenido): String =
        contenido.reglas.nombreSubtitulo(opciones.varianteInterna)

    /**
     * Por qué no hay ninguno completo que ofrecer, o null si lo hay. [sinRespuesta]: ninguna fuente de subtítulos ha contestado, así que no se sabe si
     * los hay. Como `porQueNinguno` de la web. De los que no se han leído no se sabe nada, y no se dice.
     */
    fun porQueNoHay(opciones: OpcionesSubtitulos, sinRespuesta: Boolean, contenido: IdiomaContenido = PreferenciasAparato.contenido): SinSubtitulos? {
        if (opciones.completoInterno != null || opciones.completoExterno != null) return null
        val frases = Frases.contenido(contenido)
        val forzados = opciones.forzados != null
        val hallados = opciones.externos.size
        if (hallados == 0 && sinRespuesta && !forzados) return SinSubtitulos(Frases.reproductor.subtitulosSinPreguntar, null)
        val porque = when {
            hallados > 0 -> frases.hayPeroNoValen(hallados, descarte(opciones.externos))
            sinRespuesta -> Frases.reproductor.subtitulosSinPreguntar
            else -> null
        }
        return SinSubtitulos(if (forzados) frases.noHaySubtitulosCompletos else frases.noHaySubtitulos, porque)
    }

    private fun descarte(externos: List<Externo>): String {
        val leidos = externos.filter { it.clase != ClaseExterno.SIN_LEER }
        if (leidos.isEmpty()) return Frases.pistas.sinPoderLeer(uno = externos.size == 1)
        fun hay(c: ClaseExterno) = leidos.any { it.clase == c }
        val descarte = DescarteSubtitulos.de(hay(ClaseExterno.LATINO), hay(ClaseExterno.AUTOMATICA), hay(ClaseExterno.TROZO))
        return Frases.pistas.noValen(descarte, uno = leidos.size == 1, todos = leidos.size == externos.size)
    }

    /** El nombre de la fuente; sin nombre (no debería pasar), «Descargado». */
    fun origen(e: Externo): String = NombreFuente.visible(e.subtitulo.addonName).ifBlank { Frases.pistas.descargado }
}
