package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.Stream

enum class EtiquetaFuente { REPRODUCIENDO, LISTA, DUDOSA, PREPARAR }

/**
 * Una fila de "Cambiar enlace": lo que se ve y se oye arriba ([formato]; [principal] es lo mismo en texto, para el registro y los avisos), abajo el
 * [tipo] de copia en su insignia y de dónde sale ([detalle]), y su estado.
 */
data class LineaFuente(
    val stream: Stream?,
    val principal: String,
    val detalle: String,
    val etiqueta: EtiquetaFuente,
    val formato: Formato,
    val tipo: String? = null,
    /** De qué servicio es; solo con más de uno activo (con uno, la etiqueta no dice nada). */
    val servicio: Servicio? = null,
    /** Lo que el motor leyó del enlace, para agrupar y redactar la fila ([FilasFuente]). */
    val calidad: Calidad? = null,
    val idioma: Idioma? = null,
    /** Anime con subtítulos en español dentro. */
    val subtitulos: Boolean = false,
    /** La que pondría sola la app (la elegida por el motor). */
    val recomendada: Boolean = false,
    val enCache: Boolean = true,
    /** Solo en la recomendada: por qué no es la primera que se ve en la lista (regla común, sección 4). */
    val porQue: Escrito? = null,
    /** La fuente que lo trae, en corto ([NombreFuente.visible]); se ve si lo dice [VistaEnlaces.fuente]. */
    val fuente: String? = null,
    /** El servicio aunque solo haya uno: para [MostrarServicio.SIEMPRE]. */
    val servicioDe: Servicio? = null,
    /** El título original del enlace (el nombre del fichero); se ve si lo dice [VistaEnlaces.fichero]. */
    val fichero: String? = null,
    /** Entre lo que está en duda, cuál sale antes ([Puntuado.puestoEnDuda]). En castellano, siempre 0. */
    val puestoEnDuda: Int = 0,
) {
    val razon: String? get() = porQue?.texto
}

object LineasFuente {

    fun de(
        p: Puntuado,
        actual: Boolean = false,
        servicios: MapaServicios = ServiciosDeEnlaces.actual,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): LineaFuente {
        val q = p.calidad
        val detalle = listOfNotNull(q.bytes?.let(SelectorBalooTV::tamano), SelectorBalooTV.origen(p.candidato)).joinToString(" · ")
        val etiqueta = when {
            actual -> EtiquetaFuente.REPRODUCIENDO
            contenido.reglas.veredicto(p.idioma) == Veredicto.EN_DUDA -> EtiquetaFuente.DUDOSA
            !p.candidato.enCache -> EtiquetaFuente.PREPARAR
            else -> EtiquetaFuente.LISTA
        }
        val formato = SelectorBalooTV.formato(p.idioma, q, p.candidato, contenido, p.originalEnEspanol)
        val servicio = p.candidato.servicio.takeIf { servicios.varios }
        return LineaFuente(
            p.candidato.stream, formato.texto, detalle, etiqueta, formato, tipo(q), servicio,
            calidad = q, idioma = p.idioma, subtitulos = p.puntos >= SelectorBalooTV.PUNTOS_SUBS_ESPANOL,
            enCache = p.candidato.enCache,
            fuente = NombreFuente.visible(p.candidato.addon).ifBlank { null },
            servicioDe = p.candidato.servicio,
            fichero = fichero(p.candidato),
            puestoEnDuda = p.puestoEnDuda,
        )
    }

    /** El nombre del fichero que da la fuente o, si no lo da, la primera línea con texto de su título. */
    fun fichero(c: Candidato): String? {
        val s = c.stream ?: return null
        return s.behaviorHints?.filename?.trim()?.takeIf { it.isNotEmpty() }
            ?: listOfNotNull(s.title, s.description).flatMap { it.lines() }.map { it.trim() }.firstOrNull { it.isNotEmpty() }
    }

    /**
     * La lista del motor (o la versión original si no hay castellano), marcando la que suena. La misma publicación
     * llega a veces de dos addons (o dos configuraciones del mismo): sale una vez, en el sitio de la primera. De dos
     * servicios, en cambio, salen las dos: son dos enlaces distintos. La elegida por el motor va marcada como
     * [LineaFuente.recomendada]. Detrás van las que están en duda ([Eleccion.enDuda]), si las hay: el panel las
     * separa por su idioma para la fila plegada «Ver N en duda» (regla común, sección 4).
     */
    fun de(
        e: Eleccion,
        urlActual: String?,
        servicios: MapaServicios = ServiciosDeEnlaces.actual,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): List<LineaFuente> {
        val mejor = (e as? Eleccion.Elegido)?.mejor
        val porQue = (e as? Eleccion.Elegido)?.porQue
        val seguras = e.lista.groupBy { publicacion(it, contenido) }
        // La misma publicación puede llegar de un addon que dice «Castellano» y de otro que solo dice «spa»: si ya está
        // entre lo seguro, no sale otra vez en duda.
        val enDuda = e.enDuda.groupBy { publicacion(it, contenido) }.filterKeys { it !in seguras }
        return unaVez(seguras, urlActual, servicios, contenido)
            .map { (l, grupo) -> if (mejor != null && grupo.any { it === mejor }) l.copy(recomendada = true, porQue = porQue) else l } +
            unaVez(enDuda, urlActual, servicios, contenido).map { it.first }
    }

    /**
     * Las [lineas] cuando el servicio ha contestado que no tiene preparados los enlaces de [urls], aunque su fuente dijera que sí: su
     * fila lo dice y no es la que suena.
     */
    fun sinPreparar(lineas: List<LineaFuente>, urls: Set<String>): List<LineaFuente> =
        lineas.map { if (it.stream?.url in urls) it.copy(enCache = false, etiqueta = EtiquetaFuente.PREPARAR) else it }

    /** Las [lineas] cuando el enlace de [url] ya suena: deja de decir que está sin preparar. */
    fun yaSuena(lineas: List<LineaFuente>, url: String): List<LineaFuente> =
        lineas.map { if (it.stream?.url == url) it.copy(enCache = true, etiqueta = EtiquetaFuente.REPRODUCIENDO) else it }

    private fun publicacion(p: Puntuado, contenido: IdiomaContenido): String =
        "${p.candidato.servicio?.id}|${p.candidato.publicacion ?: comoSeVe(p, contenido)}"

    /**
     * Sin hash, dos enlaces son la misma publicación si se ven igual. Con valores y no con los textos, para que lo que se
     * junta no cambie con el idioma; el sonido es el del motor y no el de la etiqueta.
     */
    private fun comoSeVe(p: Puntuado, contenido: IdiomaContenido): String {
        val f = SelectorBalooTV.formato(p.idioma, p.calidad, contenido, p.originalEnEspanol)
        val idioma = when (p.idioma) {
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Idioma.CASTELLANO_SEGURO
            else -> p.idioma
        }
        val detalle = listOfNotNull(p.calidad.bytes?.let(SelectorBalooTV::tamano), SelectorBalooTV.origen(p.candidato)).joinToString(" · ")
        return "${f.resolucion}|${f.hdr}|$idioma|${f.audio}|${p.calidad.tipo}|$detalle"
    }

    /** Cada publicación una vez, con la que suena si es una de ellas; junto a las que se juntaron en ella. */
    private fun unaVez(
        grupos: Map<String, List<Puntuado>>,
        urlActual: String?,
        servicios: MapaServicios,
        contenido: IdiomaContenido,
    ): List<Pair<LineaFuente, List<Puntuado>>> =
        grupos.values
            .map { grupo ->
                val suena = grupo.firstOrNull { urlActual != null && it.candidato.stream?.url == urlActual }
                de(suena ?: grupo.first(), actual = suena != null, servicios = servicios, contenido = contenido) to grupo
            }

    /**
     * Lo que se ve y se oye de la fuente que suena, a partir de su texto (para la capa del reproductor). El idioma, el
     * que el motor anotó para esa URL si lo hay; si no, el clasificador. En [anime] no se anota, y su nombre
     * puede contar otra cosa para sus pistas ([ReglasContenido.idiomaEnlaceAnime]).
     */
    fun formatoDe(texto: String?, url: String?, anime: Boolean = false, contenido: IdiomaContenido = PreferenciasAparato.contenido): Formato? {
        if (texto.isNullOrBlank()) return null
        val c = Candidato(texto = texto, addon = "", enCache = true, bytes = null, infoHash = null, bingeGroup = null, stream = null)
        val idioma = RegistroIdioma.idioma(url, contenido = contenido) ?: (if (anime) contenido.reglas.idiomaEnlaceAnime(texto) else null)
            ?: ClasificadorIdioma.clasificar(c, contenido = contenido)
        return SelectorBalooTV.formato(idioma, ClasificadorCalidad.clasificar(c), c, contenido, originalEnEspanol = RegistroIdioma.originalEnEspanol(url, contenido = contenido))
    }

    /** El tipo de copia, corto: la resolución ya va en su insignia, así que UHDmicro y MicroHD son los dos «Micro». */
    private fun tipo(q: Calidad): String? = Frases.pistas.tipoCorto(q.tipo)
}
