package com.nuvio.tv.balootv.ficha

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.nuvio.tv.balootv.idioma.legible
import com.nuvio.tv.balootv.textos.Frases
import java.io.Reader
import java.util.Locale

/** Por qué sale una persona en la ficha: dirige (películas), crea (series) o interpreta. */
enum class Papel { DIRECCION, CREACION, INTERPRETE }

/**
 * Una persona de la fila «Dirección y reparto». [foto]: la ruta de TMDB (`/abc.jpg`), sin tamaño. [personaje]: a quién hace
 * un intérprete, ya listo para enseñar; null si TMDB no lo dice.
 */
data class Persona(val id: Int, val nombre: String, val foto: String?, val papel: Papel, val personaje: String? = null)

/**
 * Quién sale en la última fila de la ficha (regla común, igual en el móvil y Windows): primero
 * la dirección en las películas o la creación en las series (hasta [MAX_DIRECCION]) y después hasta [MAX_INTERPRETES]
 * intérpretes en el orden de TMDB. Un intérprete sin foto no sale; quien dirige sin foto, sí (con sus iniciales).
 * Quien dirige y actúa sale una vez, en la dirección.
 *
 * Las respuestas se leen a trozos ([JsonReader]) y se queda solo lo que se enseña: los créditos de una serie larga
 * pasan de 300 KB y la tele va justa de memoria.
 */
object Reparto {
    const val MAX_DIRECCION = 2
    const val MAX_INTERPRETES = 10

    /** De `movie/{id}/credits`. */
    fun dePelicula(lector: Reader): List<Persona> {
        val direccion = ArrayList<Persona>()
        val interpretes = ArrayList<Persona>()
        JsonReader(lector).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "crew" -> leerLista(r) { o ->
                        if (o.job == "Director" && direccion.size < MAX_DIRECCION) o.persona(Papel.DIRECCION)?.let { p ->
                            if (direccion.none { it.id == p.id }) direccion += p
                        }
                    }
                    // El reparto de una película es corto; se guardan los primeros con foto de sobra (por si alguno dirige).
                    "cast" -> leerLista(r) { o ->
                        if (interpretes.size < MAX_INTERPRETES + MAX_DIRECCION) o.persona(Papel.INTERPRETE)?.takeIf { it.foto != null }?.let { interpretes += it }
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
        }
        return juntar(direccion, interpretes)
    }

    /** De `tv/{id}?append_to_response=aggregate_credits`: `created_by` y el reparto de toda la serie. */
    fun deSerie(lector: Reader): List<Persona> {
        val creacion = ArrayList<Persona>()
        val interpretes = ArrayList<Persona>()
        JsonReader(lector).use { r ->
            r.beginObject()
            while (r.hasNext()) {
                when (r.nextName()) {
                    "created_by" -> leerLista(r) { o ->
                        if (creacion.size < MAX_DIRECCION) o.persona(Papel.CREACION)?.let { p -> if (creacion.none { it.id == p.id }) creacion += p }
                    }
                    "aggregate_credits" -> {
                        if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
                        r.beginObject()
                        while (r.hasNext()) {
                            if (r.nextName() == "cast") leerLista(r) { o ->
                                if (interpretes.size < MAX_INTERPRETES + MAX_DIRECCION) o.persona(Papel.INTERPRETE)?.takeIf { it.foto != null }?.let { interpretes += it }
                            } else r.skipValue()
                        }
                        r.endObject()
                    }
                    else -> r.skipValue()
                }
            }
            r.endObject()
        }
        return juntar(creacion, interpretes)
    }

    private fun juntar(direccion: List<Persona>, interpretes: List<Persona>): List<Persona> {
        val ids = direccion.map { it.id }.toSet()
        return direccion + interpretes.filter { it.id !in ids }.distinctBy { it.id }.take(MAX_INTERPRETES)
    }

    /**
     * Los de la primera lista. TMDB da a veces en español de México los nombres en caracteres japoneses, chinos o coreanos: esos
     * salen de la primera de las demás que los tenga en letras latinas, y si no la hay se quedan como están. El personaje que
     * falte sale también de ellas, pero por él no se pide otra lista.
     */
    fun conNombres(listas: List<List<Persona>>): List<Persona> {
        if (listas.size == 1) return listas.first()
        val otras = listas.drop(1).map { l -> l.associateBy { it.id } }
        return listas.first().map { p ->
            p.copy(
                nombre = legible(p.nombre) ?: otras.firstNotNullOfOrNull { l -> legible(l[p.id]?.nombre) } ?: p.nombre,
                personaje = p.personaje ?: otras.firstNotNullOfOrNull { l -> l[p.id]?.personaje },
            )
        }
    }

    /** Lo que hace alguien que no actúa: «Dirección» o «Creación». */
    fun segundaLinea(papel: Papel): String? = Frases.ficha.segundaLinea(papel)

    /** La línea de debajo del nombre: «Dirección», «Creación» o, en un intérprete, su personaje; null si no se sabe. */
    fun segundaLinea(persona: Persona): String? = segundaLinea(persona.papel) ?: persona.personaje

    // Lo que TMDB apunta detrás del personaje y no es su nombre: «(voice)», «(uncredited)», «(archive footage)»…
    private val NOTAS = Regex("""\s*\([^()]*\b(voice|voz|uncredited|sin acreditar|archive|archivo)\b[^()]*\)""", RegexOption.IGNORE_CASE)

    /** El personaje como se enseña: sin notas, y null si está vacío, si sale como él mismo («Self») o si no se puede leer. */
    internal fun personaje(deTmdb: String?): String? =
        legible(deTmdb?.replace(NOTAS, "")?.trim()?.takeIf { it.isNotEmpty() && !Filmografia.esElMismo(it) })

    /** La primera letra del nombre y la del apellido, en mayúsculas (para quien dirige y no tiene foto), como el móvil. */
    fun iniciales(nombre: String): String {
        val palabras = nombre.trim().split(Regex("[\\s-]+")).filter { it.isNotEmpty() }
        val letras = listOfNotNull(palabras.firstOrNull(), palabras.drop(1).lastOrNull()).mapNotNull { p -> p.firstOrNull { it.isLetter() } }
        return letras.joinToString("").uppercase(Locale.ROOT)
    }
}

/** Lo que interesa de una entrada de créditos de TMDB (de un título o de una persona). */
internal class Entrada {
    var id: Int? = null
    var nombre: String? = null
    var foto: String? = null
    var job: String? = null
    var tipo: String? = null
    var titulo: String? = null
    var cartel: String? = null
    var fondo: String? = null
    var fecha: String? = null
    var votos: Int = 0
    var popularidad: Double = 0.0
    var adulto: Boolean = false
    var generos: MutableList<Int>? = null
    var personaje: String? = null
    var episodios: Int? = null
    /** En una serie, los episodios del papel que se ha quedado en [personaje]. */
    var episodiosDelPapel: Int = -1
    var original: String? = null
    var idiomaOriginal: String? = null
    var sinopsis: String? = null

    fun persona(papel: Papel): Persona? {
        val i = id ?: return null
        val n = nombre?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Persona(i, n, foto?.takeIf { it.isNotBlank() }, papel, if (papel == Papel.INTERPRETE) Reparto.personaje(personaje) else null)
    }

    /** De los papeles de una serie (`roles`), el de más episodios que diga quién es; a igualdad, el primero. */
    fun papeles(r: JsonReader) = leerLista(r) { p ->
        val episodios = p.episodios ?: 0
        if (episodios > episodiosDelPapel && Reparto.personaje(p.personaje) != null) {
            personaje = p.personaje
            episodiosDelPapel = episodios
        }
    }
}

/** Recorre un array de objetos de créditos, de uno en uno, sin guardar la lista entera. */
internal inline fun leerLista(r: JsonReader, alLeer: (Entrada) -> Unit) {
    if (r.peek() != JsonToken.BEGIN_ARRAY) { r.skipValue(); return }
    r.beginArray()
    while (r.hasNext()) {
        if (r.peek() != JsonToken.BEGIN_OBJECT) { r.skipValue(); continue }
        val e = Entrada()
        r.beginObject()
        while (r.hasNext()) {
            val campo = r.nextName()
            if (r.peek() == JsonToken.NULL) { r.nextNull(); continue }
            when (campo) {
                "id" -> e.id = r.nextInt()
                "name" -> r.nextString().let { e.nombre = it; if (e.titulo == null) e.titulo = it }
                "title" -> e.titulo = r.nextString()
                "profile_path" -> e.foto = r.nextString()
                "job" -> e.job = r.nextString()
                "media_type" -> e.tipo = r.nextString()
                "poster_path" -> e.cartel = r.nextString()
                "backdrop_path" -> e.fondo = r.nextString()
                "release_date", "first_air_date" -> e.fecha = r.nextString()
                "vote_count" -> e.votos = r.nextInt()
                "popularity" -> e.popularidad = r.nextDouble()
                "adult" -> e.adulto = r.nextBoolean()
                "character" -> e.personaje = r.nextString()
                "episode_count" -> e.episodios = r.nextInt()
                "roles" -> e.papeles(r)
                "original_title", "original_name" -> e.original = r.nextString()
                "original_language" -> e.idiomaOriginal = r.nextString()
                "overview" -> e.sinopsis = r.nextString()
                "genre_ids" -> {
                    val g = ArrayList<Int>()
                    r.beginArray(); while (r.hasNext()) g += r.nextInt(); r.endArray()
                    e.generos = g
                }
                else -> r.skipValue()
            }
        }
        r.endObject()
        alLeer(e)
    }
    r.endArray()
}
