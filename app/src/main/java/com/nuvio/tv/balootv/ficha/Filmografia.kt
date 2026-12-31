package com.nuvio.tv.balootv.ficha

import com.google.gson.stream.JsonReader
import com.nuvio.tv.balootv.idioma.CamposTmdb
import com.nuvio.tv.balootv.idioma.ReglaFalta
import com.nuvio.tv.balootv.idioma.legible
import java.io.Reader

enum class TipoObra { PELICULA, SERIE }

/** Una película o serie de la pantalla de una persona. [cartel] y [fondo]: rutas de TMDB, sin tamaño. */
data class Obra(
    val id: Int,
    val tipo: TipoObra,
    val titulo: String,
    val cartel: String,
    val fondo: String?,
    val anio: String?,
    val votos: Int,
    /** El título no está en el idioma en que se ha pedido ([ReglaFalta]). Solo se mira donde hay otro en el que buscarlo. */
    val sinTitulo: Boolean = false,
    val original: String? = null,
    val idiomaOriginal: String? = null,
)

/**
 * Lo que sale al pulsar a alguien de la fila «Dirección y reparto» (regla común de las tres apps, la misma
 * que `Reparto.filmografia` del móvil): de quien dirige o crea, las películas que ha dirigido y las series que ha creado
 * (no los episodios sueltos que dirigió); de un intérprete, donde actúa. De más a menos conocida (por votos en TMDB y,
 * si empatan, por popularidad), cada título una vez y solo con cartel, sin programas de entrevistas, noticias ni
 * telerrealidad, sin apariciones como sí mismo y sin series en las que sale menos de [MIN_EPISODIOS] episodios sumando
 * sus papeles. Hasta [MAX] títulos.
 */
object Filmografia {
    const val MAX = 60

    /** Los episodios que hay que tener en una serie para que cuente como «donde actúa» (una voz invitada no cuenta). */
    const val MIN_EPISODIOS = 3
    // Talk, News y Reality de TMDB.
    private val GENEROS_FUERA = setOf(10767, 10763, 10764)
    private val MISMO = listOf("self", "himself", "herself", "themselves", "sí mismo", "si mismo", "él mismo", "el mismo", "ella misma", "sí misma")

    /** «Self», «Self - Host», «Himself», «Él mismo»…: aparece como él mismo, no actúa. */
    fun esElMismo(personaje: String?): Boolean {
        val p = personaje?.trim()?.lowercase() ?: return false
        return MISMO.any { p == it || p.startsWith("$it ") || p.startsWith("$it -") || p.startsWith("$it /") || p.startsWith("$it (") }
    }

    /** De `person/{id}/combined_credits`. */
    fun de(lector: Reader, papel: Papel): List<Obra> {
        val crew = papel != Papel.INTERPRETE
        val obras = ArrayList<Pair<Obra, Double>>()
        // Episodios de cada serie sumando todos sus papeles (sin las apariciones como sí mismo); null si alguno no lo dice.
        val episodios = HashMap<Int, Int?>()
        JsonReader(lector).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                val nombre = r.nextName()
                if ((nombre == "crew" && crew) || (nombre == "cast" && !crew)) {
                    leerLista(r) { e ->
                        if (!crew && esElMismo(e.personaje)) return@leerLista
                        val id = e.id
                        if (!crew && e.tipo == "tv" && id != null) {
                            episodios[id] = if (id in episodios && episodios[id] == null) null
                            else e.episodios?.let { (episodios[id] ?: 0) + it }
                        }
                        obra(e, crew)?.let { obras += it to e.popularidad }
                    }
                } else {
                    r.skipValue()
                }
            }
            r.endObject()
        }
        val vistas = HashSet<Pair<TipoObra, Int>>()
        return obras
            .filter { (o, _) -> o.tipo != TipoObra.SERIE || crew || (episodios[o.id] ?: MIN_EPISODIOS) >= MIN_EPISODIOS }
            .filter { (o, _) -> vistas.add(o.tipo to o.id) }
            .sortedWith(compareByDescending<Pair<Obra, Double>> { it.first.votos }.thenByDescending { it.second })
            .take(MAX)
            .map { it.first }
    }

    /** Las de la primera lista, con el título que les falte sacado de las demás, que son las mismas en los idiomas de vuelta. */
    fun juntar(listas: List<List<Obra>>): List<Obra> {
        if (listas.size == 1) return listas.first()
        val otras = listas.drop(1).map { l -> l.associateBy { it.tipo to it.id } }
        return listas.first().map { o ->
            if (!o.sinTitulo) o
            else otras.firstNotNullOfOrNull { l -> l[o.tipo to o.id]?.takeUnless { it.sinTitulo } }?.let { o.copy(titulo = it.titulo, sinTitulo = false) } ?: o
        }
    }

    private fun obra(e: Entrada, crew: Boolean): Obra? {
        val tipo = when (e.tipo) {
            "movie" -> TipoObra.PELICULA
            "tv" -> TipoObra.SERIE
            else -> return null
        }
        if (crew && e.job != (if (tipo == TipoObra.PELICULA) "Director" else "Creator")) return null
        if (e.adulto || e.generos.orEmpty().any { it in GENEROS_FUERA }) return null
        return Obra(
            id = e.id ?: return null,
            tipo = tipo,
            titulo = e.titulo?.trim()?.takeIf { it.isNotEmpty() } ?: return null,
            cartel = e.cartel?.takeIf { it.isNotBlank() } ?: return null,
            fondo = e.fondo?.takeIf { it.isNotBlank() },
            anio = e.fecha?.take(4)?.takeIf { it.length == 4 },
            votos = e.votos,
            sinTitulo = ReglaFalta.titulo(CamposTmdb(legible(e.titulo), e.original, e.idiomaOriginal, e.sinopsis, e.cartel)),
            original = e.original,
            idiomaOriginal = e.idiomaOriginal,
        )
    }
}
