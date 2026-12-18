package com.nuvio.tv.balootv.ficha

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import java.io.Reader
import java.util.Locale

/** Por qué sale una persona en la ficha: dirige (películas), crea (series) o interpreta. */
enum class Papel { DIRECCION, CREACION, INTERPRETE }

/** Una persona de la fila «Dirección y reparto». [foto]: la ruta de TMDB (`/abc.jpg`), sin tamaño. */
data class Persona(val id: Int, val nombre: String, val foto: String?, val papel: Papel)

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

    /** La segunda línea bajo el nombre: solo la dirección y la creación la llevan. */
    fun segundaLinea(papel: Papel): String? = when (papel) {
        Papel.DIRECCION -> "Dirección"
        Papel.CREACION -> "Creación"
        Papel.INTERPRETE -> null
    }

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

    fun persona(papel: Papel): Persona? {
        val i = id ?: return null
        val n = nombre?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return Persona(i, n, foto?.takeIf { it.isNotBlank() }, papel)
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
