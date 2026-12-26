package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.domain.model.Stream

enum class EtiquetaFuente { REPRODUCIENDO, LISTA, DUDOSA, PREPARAR }

/**
 * Una fila de "Cambiar enlace": lo que se ve y se oye arriba ([formato]; [principal] es lo mismo en texto), abajo el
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
    val razon: String? = null,
    /** La fuente que lo trae, en corto ([NombreFuente.visible]); se ve si lo dice [VistaEnlaces.fuente]. */
    val fuente: String? = null,
    /** El servicio aunque solo haya uno: para [MostrarServicio.SIEMPRE]. */
    val servicioDe: Servicio? = null,
    /** El título original del enlace (el nombre del fichero); se ve si lo dice [VistaEnlaces.fichero]. */
    val fichero: String? = null,
)

object LineasFuente {

    fun de(p: Puntuado, actual: Boolean = false, servicios: MapaServicios = ServiciosDeEnlaces.actual): LineaFuente {
        val q = p.calidad
        val detalle = listOfNotNull(q.bytes?.let(SelectorBalooTV::tamano), SelectorBalooTV.origen(p.candidato)).joinToString(" · ")
        val etiqueta = when {
            actual -> EtiquetaFuente.REPRODUCIENDO
            p.idioma == Idioma.DUDOSO -> EtiquetaFuente.DUDOSA
            !p.candidato.enCache -> EtiquetaFuente.PREPARAR
            else -> EtiquetaFuente.LISTA
        }
        val formato = SelectorBalooTV.formato(p.idioma, q, p.candidato)
        val servicio = p.candidato.servicio.takeIf { servicios.varios }
        return LineaFuente(
            p.candidato.stream, formato.texto, detalle, etiqueta, formato, tipo(q), servicio,
            calidad = q, idioma = p.idioma, subtitulos = p.puntos >= SelectorBalooTV.PUNTOS_SUBS_ESPANOL,
            enCache = p.candidato.enCache,
            fuente = NombreFuente.visible(p.candidato.addon).ifBlank { null },
            servicioDe = p.candidato.servicio,
            fichero = fichero(p.candidato),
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
    fun de(e: Eleccion, urlActual: String?, servicios: MapaServicios = ServiciosDeEnlaces.actual): List<LineaFuente> {
        val mejor = (e as? Eleccion.Elegido)?.mejor
        val razon = (e as? Eleccion.Elegido)?.razon
        val seguras = e.lista.groupBy { publicacion(it, servicios) }
        // La misma publicación puede llegar de un addon que dice «Castellano» y de otro que solo dice «spa»: si ya está
        // entre lo seguro, no sale otra vez en duda.
        val enDuda = e.enDuda.groupBy { publicacion(it, servicios) }.filterKeys { it !in seguras }
        return unaVez(seguras, urlActual, servicios)
            .map { (l, grupo) -> if (mejor != null && grupo.any { it === mejor }) l.copy(recomendada = true, razon = razon) else l } +
            unaVez(enDuda, urlActual, servicios).map { it.first }
    }

    private fun publicacion(p: Puntuado, servicios: MapaServicios): String {
        val publicacion = p.candidato.infoHash?.lowercase()?.let { "$it#${p.candidato.stream?.fileIdx}" }
            // Con el formato del motor y no con el de la etiqueta: lo que se junta no cambia con el texto que se enseña.
            ?: de(p, servicios = servicios).let { "${SelectorBalooTV.formato(p.idioma, p.calidad).texto}|${it.tipo}|${it.detalle}" }
        return "${p.candidato.servicio?.id}|$publicacion"
    }

    /** Cada publicación una vez, con la que suena si es una de ellas; junto a las que se juntaron en ella. */
    private fun unaVez(grupos: Map<String, List<Puntuado>>, urlActual: String?, servicios: MapaServicios): List<Pair<LineaFuente, List<Puntuado>>> =
        grupos.values
            .map { grupo ->
                val suena = grupo.firstOrNull { urlActual != null && it.candidato.stream?.url == urlActual }
                de(suena ?: grupo.first(), actual = suena != null, servicios = servicios) to grupo
            }

    /**
     * Lo que se ve y se oye de la fuente que suena, a partir de su texto (para la capa del reproductor). El idioma, el
     * que el motor anotó para esa URL si lo hay; si no, el clasificador.
     */
    fun formatoDe(texto: String?, url: String?): Formato? {
        if (texto.isNullOrBlank()) return null
        val c = Candidato(texto = texto, addon = "", enCache = true, bytes = null, infoHash = null, bingeGroup = null, stream = null)
        val idioma = RegistroIdioma.idioma(url) ?: ClasificadorIdioma.clasificar(c)
        return SelectorBalooTV.formato(idioma, ClasificadorCalidad.clasificar(c), c)
    }

    /** El tipo de copia, corto: la resolución ya va en su insignia, así que UHDmicro y MicroHD son los dos «Micro». */
    private fun tipo(q: Calidad): String? = when (q.tipo) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
}
