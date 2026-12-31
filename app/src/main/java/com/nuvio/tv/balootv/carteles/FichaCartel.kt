package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.Immutable
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.nuvio.tv.balootv.ficha.TextosFicha
import com.nuvio.tv.balootv.idioma.CamposTmdb
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.ImagenConLetras
import com.nuvio.tv.balootv.idioma.ReglaEspana
import com.nuvio.tv.balootv.idioma.legible
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.textos.FrasesGeneros
import java.io.Reader
import java.util.Locale

/**
 * Lo que un cartel puede necesitar además de su imagen de siempre. Lo que ya trae la lista (el catálogo, el Inicio)
 * viene puesto en `MetaPreview.ficha`; lo que falta lo busca [FichasCarteles], una sola petición por título.
 * [limpio]: el cartel sin letras. [logo]: el logotipo del título. Las dos, rutas de TMDB («/abc.jpg») o direcciones enteras.
 * [conImagenes]: si ya se ha mirado si tiene cartel sin letras y logotipo (null es entonces «no tiene»).
 * [nota]: la de TMDB, para cuando no hay de IMDb.
 * [conFechas]: si ya se han mirado las de abajo, que solo hacen falta para las novedades y lo que está por salir ([ReglaEtiquetas]).
 */
@Immutable
data class FichaCartel(
    val genero: String? = null,
    val ano: String? = null,
    val nota: Float? = null,
    val limpio: String? = null,
    val logo: String? = null,
    val conImagenes: Boolean = false,
    val imdbId: String? = null,
    /** El estreno («2026-12-23»): en cines el de una película, y el primer episodio de una serie. */
    val estreno: String? = null,
    /** Desde cuándo se puede ver en casa: lo primero que salga en digital, en disco o en la televisión, en cualquier país. */
    val enCasa: String? = null,
    /** El estreno de sus últimas temporadas, sin la primera. */
    val temporadas: List<String> = emptyList(),
    val conFechas: Boolean = false,
    /** False si no se ha podido saber si su logotipo, que es el de España, vale en latino: sirve para enseñarla, no para guardarla. */
    val entera: Boolean = true,
) {
    /** Esta con lo que le falta tomado de [otra]. */
    fun mas(otra: FichaCartel?): FichaCartel = if (otra == null) this else FichaCartel(
        genero = genero ?: otra.genero,
        ano = ano ?: otra.ano,
        nota = nota ?: otra.nota,
        limpio = if (conImagenes) limpio else otra.limpio,
        logo = if (conImagenes) logo else otra.logo,
        conImagenes = conImagenes || otra.conImagenes,
        imdbId = imdbId ?: otra.imdbId,
        estreno = if (conFechas) estreno else otra.estreno,
        enCasa = if (conFechas) enCasa else otra.enCasa,
        temporadas = if (conFechas) temporadas else otra.temporadas,
        conFechas = conFechas || otra.conFechas,
    )

    /**
     * Si con [o] hay que preguntar a TMDB por este título. La nota que hace de reserva de la de IMDb va aparte; la de «Tus
     * webs» sí cuenta.
     */
    fun incompleta(o: OpcionesCarteles): Boolean =
        (o.arte == ArteCartel.LOGOTIPO && !conImagenes) ||
            (o.aspecto.genero != GeneroEnCartel.NO && genero == null) ||
            (o.aspecto.ano && ano == null) ||
            (o.aspecto.nota.conWebs && WebNota.TMDB in o.webs && nota == null) ||
            (o.conFechas && !conFechas)
}

/**
 * El género que se escribe en un cartel: el primero de TMDB, entero o abreviado. Lo que se guarda y se compara es su nombre en
 * castellano, que hace de clave; lo que se pinta se pide al catálogo en [texto].
 */
object GenerosCartel {
    // Lo primero: las tablas de abajo lo usan al crearse.
    private val ESPANA = Locale("es", "ES")
    /** El castellano, sea cual sea el catálogo en uso: de aquí salen las claves. */
    private val CASTELLANO = FrasesGeneros()

    /** Los de TMDB por su número (los de películas y los de series). */
    private val POR_ID = mapOf(
        28 to "Acción", 12 to "Aventura", 16 to "Animación", 35 to "Comedia", 80 to "Crimen", 99 to "Documental",
        18 to "Drama", 10751 to "Familia", 14 to "Fantasía", 36 to "Historia", 27 to "Terror", 10402 to "Música",
        9648 to "Misterio", 10749 to "Romance", 878 to "Ciencia ficción", 10770 to "Película de TV", 53 to "Suspense",
        10752 to "Bélica", 37 to "Western", 10759 to "Acción y aventura", 10762 to "Infantil", 10763 to "Noticias",
        10764 to "Reality", 10765 to "Ciencia ficción y fantasía", 10766 to "Telenovela", 10767 to "Entrevistas",
        10768 to "Bélica y política",
    )

    /** El nombre en el catálogo de cada clave. */
    private val NOMBRES: Map<String, (FrasesGeneros) -> String> = listOf<(FrasesGeneros) -> String>(
        FrasesGeneros::accionYAventura, FrasesGeneros::cienciaFiccionYFantasia, FrasesGeneros::belicaYPolitica, FrasesGeneros::infantil,
        FrasesGeneros::noticias, FrasesGeneros::reality, FrasesGeneros::telenovela, FrasesGeneros::entrevistas, FrasesGeneros::accion,
        FrasesGeneros::aventura, FrasesGeneros::animacion, FrasesGeneros::comedia, FrasesGeneros::crimen, FrasesGeneros::documental,
        FrasesGeneros::drama, FrasesGeneros::familia, FrasesGeneros::fantasia, FrasesGeneros::historia, FrasesGeneros::terror,
        FrasesGeneros::musica, FrasesGeneros::misterio, FrasesGeneros::romance, FrasesGeneros::cienciaFiccion, FrasesGeneros::peliculaDeTv,
        FrasesGeneros::suspense, FrasesGeneros::belica, FrasesGeneros::western, FrasesGeneros::biografia,
    ).associateBy { it(CASTELLANO) }

    private val CONOCIDOS: Map<String, String> = buildMap {
        POR_ID.values.forEach { put(it.lowercase(ESPANA), it) }
        put("biografía", "Biografía")
        TextosFicha.traduccionGeneros(CASTELLANO).forEach { (ingles, es) -> put(ingles.lowercase(ESPANA), es) }
        // Como los escribe Trakt («science-fiction»).
        put("science fiction", "Ciencia ficción")
        put("sci fi", "Ciencia ficción")
        put("superhero", "Acción")
        put("anime", "Animación")
        put("children", "Infantil")
        put("biography", "Biografía")
    }

    fun deIds(ids: List<Int>): String? = ids.firstNotNullOfOrNull { POR_ID[it] }

    /** El primero de [nombres] que se conoce, venga en castellano (TMDB) o en inglés (TMDB o Trakt). */
    fun deNombres(nombres: List<String>): String? =
        nombres.firstNotNullOfOrNull { CONOCIDOS[it.trim().lowercase(ESPANA)] ?: CONOCIDOS[it.trim().lowercase(ESPANA).replace('-', ' ')] }

    fun texto(genero: String?, como: GeneroEnCartel): String? = when (como) {
        GeneroEnCartel.NO -> null
        GeneroEnCartel.ENTERO -> genero?.let(::escrito)
        GeneroEnCartel.ABREVIADO -> genero?.let { val entero = escrito(it); Frases.generos.abreviado(entero) ?: entero }
    }

    private fun escrito(clave: String): String = NOMBRES[clave]?.invoke(Frases.generos) ?: clave
}

/**
 * Qué se elige de la respuesta de TMDB (`movie|tv/{id}?append_to_response=images,external_ids`, y `release_dates` en las películas).
 */
object LectorFichaCartel {
    private class Imagen(val ruta: String, val idioma: String?, val region: String?, val nota: Double, val votos: Int)

    /**
     * Lee la respuesta de corrido y se salta los fondos, que son cientos y aquí no pintan nada (leerlos enteros en la
     * tele cuesta más que la petición). Null si no se entiende.
     */
    fun de(entrada: Reader, region: RegionContenido = RegionContenido.CASTELLANO): FichaCartel? = leer(entrada, region)?.ficha

    /**
     * La [ficha] y, si su logotipo es el de España, lo que hace falta para saber si vale ([ReglaEspana]): cómo se llama aquí y el
     * logotipo que iría en su lugar. En castellano, [dudosa] es siempre false.
     */
    class Leida(val ficha: FichaCartel, val dudosa: Boolean, private val campos: CamposTmdb, private val otroLogo: String?) {
        fun sabiendo(enEspana: String?): FichaCartel = if (ReglaEspana.otroNombre(campos, enEspana)) ficha.copy(logo = otroLogo) else ficha
    }

    fun leer(entrada: Reader, region: RegionContenido): Leida? = runCatching {
        var genero: String? = null
        var ano: String? = null
        var nota: Float? = null
        var imdb: String? = null
        var carteles = emptyList<Imagen>()
        var logos = emptyList<Imagen>()
        var estreno: String? = null
        var enCasa: String? = null
        val temporadas = ArrayList<String>()
        var titulo: String? = null
        var original: String? = null
        var idiomaOriginal: String? = null
        var sinopsis: String? = null
        val r = JsonReader(entrada)
        r.objeto { campo ->
            when (campo) {
                "genres" -> {
                    val ids = ArrayList<Int>()
                    r.lista { r.objeto { c -> if (c == "id") r.numero()?.let { ids += it.toInt() } else r.skipValue() } }
                    genero = GenerosCartel.deIds(ids)
                }
                "release_date", "first_air_date" -> r.texto()?.takeIf { it.length == 10 }?.let {
                    ano = it.take(4)
                    estreno = it
                    // Una serie se ve en casa desde el primer día.
                    if (campo == "first_air_date") enCasa = it
                }
                "release_dates" -> r.fechas { tipo, dia -> if (tipo in EN_CASA && enCasa.let { it == null || dia < it }) enCasa = dia }
                "seasons" -> r.lista {
                    var dia: String? = null
                    var numero = 0
                    r.objeto { c -> when (c) { "air_date" -> dia = r.texto(); "season_number" -> numero = r.numero()?.toInt() ?: 0; else -> r.skipValue() } }
                    if (numero > 1) dia?.let { temporadas += it }
                }
                "vote_average" -> nota = r.numero()?.toFloat()?.takeIf { it > 0f }
                "imdb_id" -> imdb = r.texto()?.takeIf { it.startsWith("tt") } ?: imdb
                "title", "name" -> titulo = r.texto()
                "original_title", "original_name" -> original = r.texto()
                "original_language" -> idiomaOriginal = r.texto()
                "overview" -> sinopsis = r.texto()
                "external_ids" -> r.objeto { c -> if (c == "imdb_id") imdb = r.texto()?.takeIf { it.startsWith("tt") } ?: imdb else r.skipValue() }
                "images" -> r.objeto { c ->
                    when (c) {
                        "posters" -> carteles = r.imagenes()
                        "logos" -> logos = r.imagenes()
                        else -> r.skipValue()
                    }
                }
                else -> r.skipValue()
            }
        }
        val conLetras = logos.filter { it.idioma == null || it.idioma == "es" || it.idioma == "en" }.map { ImagenConLetras(it.ruta, it.idioma, it.region) }
        // El logotipo, con la regla de la cabecera y la ficha: el del país, en español, en inglés o sin idioma.
        val ficha = FichaCartel(genero, ano, nota, limpio(carteles), ReglaEspana.mejor(conLetras, region, otroNombre = false), conImagenes = true, imdbId = imdb, estreno, enCasa, temporadas.sorted().takeLast(3), conFechas = true)
        val campos = CamposTmdb(legible(titulo), original, idiomaOriginal, sinopsis, null)
        Leida(ficha, ReglaEspana.hayQueMirar(campos, conLetras, null, emptyList(), region), campos, ReglaEspana.mejor(conLetras, region, otroNombre = true))
    }.getOrNull()

    /** Los tipos de estreno de TMDB que se ven en casa: digital, disco y televisión. */
    private val EN_CASA = setOf(4, 5, 6)

    /** El tipo y el día («2026-12-23») de cada estreno, de todos los países. */
    private inline fun JsonReader.fechas(uno: (Int, String) -> Unit) = objeto { campo ->
        if (campo != "results") skipValue()
        else lista {
            objeto { c ->
                if (c != "release_dates") skipValue()
                else lista {
                    var tipo = 0
                    var dia: String? = null
                    objeto { d -> when (d) { "type" -> tipo = numero()?.toInt() ?: 0; "release_date" -> dia = texto()?.take(10); else -> skipValue() } }
                    dia?.let { uno(tipo, it) }
                }
            }
        }
    }

    /** El cartel sin letras mejor votado. */
    private fun limpio(l: List<Imagen>): String? =
        l.filter { it.idioma == null }.maxWithOrNull(compareBy<Imagen>({ it.nota }, { it.votos }))?.ruta

    private fun JsonReader.imagenes(): List<Imagen> {
        val l = ArrayList<Imagen>()
        lista {
            var ruta: String? = null
            var idioma: String? = null
            var region: String? = null
            var nota = 0.0
            var votos = 0
            objeto { c ->
                when (c) {
                    "file_path" -> ruta = texto()
                    "iso_639_1" -> idioma = texto()
                    "iso_3166_1" -> region = texto()
                    "vote_average" -> nota = numero() ?: 0.0
                    "vote_count" -> votos = numero()?.toInt() ?: 0
                    else -> skipValue()
                }
            }
            ruta?.let { l += Imagen(it, idioma, region, nota, votos) }
        }
        return l
    }

    private inline fun JsonReader.objeto(campo: (String) -> Unit) {
        if (peek() != JsonToken.BEGIN_OBJECT) return skipValue()
        beginObject()
        while (hasNext()) campo(nextName())
        endObject()
    }

    private inline fun JsonReader.lista(uno: () -> Unit) {
        if (peek() != JsonToken.BEGIN_ARRAY) return skipValue()
        beginArray()
        while (hasNext()) uno()
        endArray()
    }

    private fun JsonReader.texto(): String? = if (peek() == JsonToken.STRING) nextString() else { skipValue(); null }

    private fun JsonReader.numero(): Double? = if (peek() == JsonToken.NUMBER) nextDouble() else { skipValue(); null }
}
