package com.nuvio.tv.balootv.catalogo

import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.idioma.CamposTmdb
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.conVueltas
import com.nuvio.tv.balootv.idioma.juntarPorId
import com.nuvio.tv.balootv.idioma.legible
import java.time.LocalDate

/**
 * Un título tal como lo da TMDB en `discover`, `search` o su ficha (rutas de imagen sin tamaño). [estrenoDigital]: en
 * las películas que vienen de su ficha, si ya se han estrenado en digital o en disco en algún país (null si no se sabe).
 * [ultimaEmision] y [proximaEmision]: en las series que vienen de su ficha, el día del último episodio emitido y el del
 * siguiente (null si no se sabe). [nombreOriginal]: el de su idioma original (para cruzarlo con otras listas).
 */
data class Titulo(
    val tmdbId: Int,
    val tipo: TipoFila,
    val nombre: String,
    val poster: String?,
    val fondo: String?,
    val sinopsis: String?,
    val fecha: String?,
    val nota: Double?,
    val votos: Int?,
    val popularidad: Double?,
    val generos: List<Int> = emptyList(),
    val idiomaOriginal: String? = null,
    val estrenoDigital: Boolean? = null,
    val ultimaEmision: String? = null,
    val proximaEmision: String? = null,
    val nombreOriginal: String? = null,
    /** En latino, si su cartel es el de España y no se ha podido saber si allí se llama igual: quien lo guarda, por poco tiempo. */
    val cartelSinMirar: Boolean = false,
) {
    /** Lo que mira `ReglaFalta`. Un nombre en japonés cuenta como que falta. */
    internal val campos: CamposTmdb get() = CamposTmdb(legible(nombre), nombreOriginal, idiomaOriginal, sinopsis, poster)

    /** Este, con el nombre, la sinopsis y el cartel de [c] donde los haya. */
    internal fun con(c: CamposTmdb): Titulo = copy(nombre = c.titulo ?: nombre, sinopsis = c.sinopsis ?: sinopsis, poster = c.cartel ?: poster)
}

/**
 * [titulos], en su orden, con el nombre, la sinopsis y el cartel que les falten sacados de la misma página en los idiomas de vuelta de
 * [region]. Se pide la página entera ([pedir]) y no título a título, y solo si a alguno le [falta] algo. En castellano no se pide nada.
 */
internal suspend fun conLoQueFalta(
    region: RegionContenido, titulos: List<Titulo>, falta: (CamposTmdb) -> Boolean, pedir: suspend (idioma: String) -> List<Titulo>?,
): List<Titulo> {
    fun juntos(porOrden: List<List<Titulo>>) = juntarPorId(porOrden, { it.tmdbId }, { it.campos })
    val vueltas = conVueltas(region, titulos, { hasta -> juntos(hasta).values.any(falta) }, pedir)
    if (vueltas.porOrden.size == 1) return titulos
    val campos = juntos(vueltas.porOrden)
    return titulos.map { t -> campos[t.tmdbId]?.let(t::con) ?: t }
}

/** Traduce las respuestas JSON de TMDB (`discover`, `search` y la ficha) a [Titulo], y lo guardado en disco. */
object TmdbCatalogoJson {

    fun titulos(cuerpo: String, tipo: TipoFila): List<Titulo> =
        JsonParser.parseString(cuerpo).asJsonObject.getAsJsonArray("results").orEmpty()
            .mapNotNull { e -> titulo(e.asJsonObject, tipo, e.asJsonObject.getAsJsonArray("genre_ids")?.enteros().orEmpty()) }

    /**
     * La ficha (`movie|tv/{id}`, en películas con `append_to_response=release_dates`). Sus géneros vienen
     * como objetos; el estreno digital, de las fechas de tipo 4 (digital) o 5 (disco) hasta [hoy] en cualquier país.
     */
    fun detalle(cuerpo: String, tipo: TipoFila, hoy: LocalDate): Titulo? {
        val o = JsonParser.parseString(cuerpo).asJsonObject
        val generos = o.getAsJsonArray("genres")?.mapNotNull { g -> g.takeIf { it.isJsonObject }?.asJsonObject?.numero("id")?.toInt() }.orEmpty()
        val t = titulo(o, tipo, generos) ?: return null
        if (tipo != TipoFila.PELICULA) return t.copy(
            ultimaEmision = o.texto("last_air_date")?.takeIf { it.isNotBlank() },
            proximaEmision = o.get("next_episode_to_air")?.takeIf { it.isJsonObject }?.asJsonObject?.texto("air_date")?.takeIf { it.isNotBlank() },
        )
        val fechas = o.getAsJsonObject("release_dates")?.getAsJsonArray("results").orEmpty()
            .flatMap { pais -> pais.asJsonObject.getAsJsonArray("release_dates").orEmpty() }
            .map { it.asJsonObject }
        val digital = fechas.any { f ->
            val clase = f.numero("type")?.toInt()
            val dia = f.texto("release_date")?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            (clase == 4 || clase == 5) && dia != null && !dia.isAfter(hoy)
        }
        return t.copy(estrenoDigital = digital)
    }

    /** Los carteles que vienen en la ficha pedida con `images`. */
    fun cartelesDeLaFicha(cuerpo: String): List<ImagenTmdb> =
        runCatching { ReglaCartel.imagenes(JsonParser.parseString(cuerpo).asJsonObject.getAsJsonObject("images")) }.getOrDefault(emptyList())

    private fun titulo(o: JsonObject, tipo: TipoFila, generos: List<Int>): Titulo? {
        val serie = tipo == TipoFila.SERIE
        val id = o.get("id")?.takeIf { it.isJsonPrimitive }?.asInt ?: return null
        val nombre = o.texto(if (serie) "name" else "title") ?: return null
        return Titulo(
            tmdbId = id,
            tipo = tipo,
            nombre = nombre,
            poster = o.texto("poster_path"),
            fondo = o.texto("backdrop_path"),
            sinopsis = o.texto("overview")?.takeIf { it.isNotBlank() },
            fecha = o.texto(if (serie) "first_air_date" else "release_date")?.takeIf { it.isNotBlank() },
            nota = o.numero("vote_average"),
            votos = o.numero("vote_count")?.toInt(),
            popularidad = o.numero("popularity"),
            generos = generos,
            idiomaOriginal = o.texto("original_language"),
            nombreOriginal = o.texto(if (serie) "original_name" else "original_title"),
        )
    }

    /** Un [Titulo] para guardarlo en disco (lo más visto del mes, un día). */
    fun aGuardado(t: Titulo): JsonObject = JsonObject().apply {
        addProperty("id", t.tmdbId)
        addProperty("nombre", t.nombre)
        t.poster?.let { addProperty("poster", it) }
        t.fondo?.let { addProperty("fondo", it) }
        t.sinopsis?.let { addProperty("sinopsis", it) }
        t.fecha?.let { addProperty("fecha", it) }
        t.nota?.let { addProperty("nota", it) }
        t.votos?.let { addProperty("votos", it) }
        t.popularidad?.let { addProperty("popularidad", it) }
        add("generos", JsonArray().apply { t.generos.forEach { add(it) } })
        t.idiomaOriginal?.let { addProperty("idioma", it) }
        t.estrenoDigital?.let { addProperty("digital", it) }
        t.ultimaEmision?.let { addProperty("ultima", it) }
        t.proximaEmision?.let { addProperty("proxima", it) }
        t.nombreOriginal?.let { addProperty("original", it) }
    }

    fun deGuardado(o: JsonObject, tipo: TipoFila): Titulo? = runCatching {
        Titulo(
            tmdbId = o.get("id").asInt,
            tipo = tipo,
            nombre = o.texto("nombre") ?: return null,
            poster = o.texto("poster"),
            fondo = o.texto("fondo"),
            sinopsis = o.texto("sinopsis"),
            fecha = o.texto("fecha"),
            nota = o.numero("nota"),
            votos = o.numero("votos")?.toInt(),
            popularidad = o.numero("popularidad"),
            generos = o.getAsJsonArray("generos")?.enteros().orEmpty(),
            idiomaOriginal = o.texto("idioma"),
            estrenoDigital = o.get("digital")?.takeIf { it.isJsonPrimitive }?.asBoolean,
            ultimaEmision = o.texto("ultima"),
            proximaEmision = o.texto("proxima"),
            nombreOriginal = o.texto("original"),
        )
    }.getOrNull()

    private fun JsonArray?.orEmpty(): List<JsonElement> = this?.toList() ?: emptyList()

    private fun JsonArray.enteros(): List<Int> = mapNotNull { g -> g.takeIf { it.isJsonPrimitive }?.asInt }

    private fun JsonObject.texto(campo: String): String? = get(campo)?.takeIf { it.isJsonPrimitive }?.asString

    private fun JsonObject.numero(campo: String): Double? = get(campo)?.takeIf { it.isJsonPrimitive }?.asDouble
}
