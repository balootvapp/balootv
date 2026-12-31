package com.nuvio.tv.balootv.reproductor

import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/*
 * BalooTV: saltos de anime con AniSkip. La regla es la común de las tres apps (sección «Anime»),
 * con su tabla de casos.
 * Del id de IMDb y el episodio de la ficha (numeración de Cinemeta) se llega a MyAnimeList por ARM y AniList, y se
 * pide a AniSkip con la duración real del vídeo. Ante la duda, nada: cualquier paso dudoso termina en «AniSkip no
 * sabe» y se usa IntroDB. Aquí no hay red ni Android (salvo el registro): la red la pone [ClienteAniSkip.pedir].
 */

/** Una fila de ARM: una entrada de MyAnimeList con su obra de AniList y su temporada de TheTVDB. */
data class FilaArm(val myAnimeList: Int, val aniList: Int, val temporadaTvdb: Int?)

/** Una obra de AniList (una temporada o un «cour»). Fechas incompletas: sin año, null. */
data class ObraAni(
    val id: Int,
    val idMal: Int?,
    val estado: String?,
    val episodios: Int?,
    val inicio: LocalDate?,
    val fin: LocalDate?,
)

/** Una emisión de AniList en la ventana de la fecha del episodio. */
data class EmisionAni(val obra: Int, val episodio: Int)

/** El episodio en MyAnimeList: la entrada y su número dentro de ella. */
data class EpisodioMal(val idMal: Int, val episodio: Int)

object ReglaAniSkip {
    const val URL_ARM = "https://arm.haglund.dev/api/v2/imdb?id="
    const val URL_ANILIST = "https://graphql.anilist.co"
    const val URL_ANISKIP = "https://api.aniskip.com/v2/skip-times/"

    /** La consulta de la regla común, una sola petición: las obras y las emisiones de la ventana. */
    const val CONSULTA = "query(\$ids:[Int],\$a:Int,\$b:Int){obras:Page(perPage:50){media(id_in:\$ids,type:ANIME){" +
        "id idMal format status episodes startDate{year month day} endDate{year month day}}} " +
        "emisiones:Page(perPage:10){airingSchedules(mediaId_in:\$ids,airingAt_greater:\$a,airingAt_lesser:\$b){" +
        "mediaId episode airingAt}}}"

    /** Margen de la ventana de emisión: de la medianoche UTC del día − 36 h a esa medianoche + 60 h. */
    private const val ANTES_S = 36 * 3_600L
    private const val DESPUES_S = 60 * 3_600L

    /** Margen de días entre la fecha del episodio y las fechas de la obra (camino A). */
    private const val MARGEN_DIAS = 2L

    /**
     * ¿Se pregunta a AniSkip? Solo episodios de series de anime con id de IMDb y episodio de la ficha. Una película de
     * anime va con IntroDB, como cualquier película (AniSkip tiene un «op» para *Your Name*). Los especiales
     * (temporada 0) tampoco: por fecha podrían caer en un episodio normal emitido esos días.
     */
    fun aplica(serie: Boolean, anime: Boolean, imdb: String?, temporada: Int?, episodio: Int?): Boolean =
        serie && anime && imdb != null && temporada != null && temporada >= 1 && episodio != null && episodio >= 1

    /** El día de `released` de Cinemeta («2023-10-06T14:00:00.000Z» o «2023-10-06»). Null si no se entiende. */
    fun dia(released: String?): LocalDate? =
        released?.trim()?.takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }

    /** ¿Ya ha salido? Sin fecha, o con fecha posterior a [ahora], no se sigue (paso 0). */
    fun emitido(released: String?, ahora: Instant): Boolean {
        val texto = released?.trim() ?: return false
        val instante = runCatching { Instant.parse(texto) }.getOrNull()
            ?: dia(texto)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()
            ?: return false
        return !instante.isAfter(ahora)
    }

    /**
     * Las filas útiles de ARM: sin películas, sin especiales (temporada 0) y con MyAnimeList y AniList. Null si no se
     * entiende o si ninguna es de [imdb]: su caché llegó a dar la lista de otra serie, y con ella los saltos de
     * otro episodio.
     */
    fun filasArm(json: String, imdb: String): List<FilaArm>? {
        val lista = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonArray }?.asJsonArray ?: return null
        val suyas = lista.mapNotNull { e -> e.takeIf { it.isJsonObject }?.asJsonObject?.takeIf { it.texto("imdb") == imdb } }
        if (suyas.isEmpty() && !lista.isEmpty) return null
        return suyas.mapNotNull { o ->
            if (o.texto("media").equals("MOVIE", ignoreCase = true)) return@mapNotNull null
            val temporada = o.entero("thetvdb-season")
            if (temporada == 0) return@mapNotNull null
            FilaArm(o.entero("myanimelist") ?: return@mapNotNull null, o.entero("anilist") ?: return@mapNotNull null, temporada)
        }
    }

    /** El cuerpo del POST a AniList para las obras [ids] y el día [dia] del episodio. */
    fun cuerpoAniList(ids: List<Int>, dia: LocalDate): String {
        val medianoche = dia.atStartOfDay(ZoneOffset.UTC).toEpochSecond()
        val variables = JsonObject().apply {
            add("ids", JsonArray().apply { ids.forEach { add(it) } })
            addProperty("a", medianoche - ANTES_S)
            addProperty("b", medianoche + DESPUES_S)
        }
        return JsonObject().apply {
            addProperty("query", CONSULTA)
            add("variables", variables)
        }.toString()
    }

    /** Las obras y las emisiones de la respuesta de AniList. Null si es un error (un 429 viene con `data: null`). */
    fun respuestaAniList(json: String): Pair<List<ObraAni>, List<EmisionAni>>? {
        val raiz = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val data = raiz.get("data")?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val media = data.objeto("obras")?.lista("media") ?: return null
        val horario = data.objeto("emisiones")?.lista("airingSchedules") ?: return null
        val obras = media.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            ObraAni(
                id = o.entero("id") ?: return@mapNotNull null,
                idMal = o.entero("idMal"),
                estado = o.texto("status"),
                episodios = o.entero("episodes"),
                inicio = o.objeto("startDate")?.fecha(),
                fin = o.objeto("endDate")?.fecha(),
            )
        }
        val emisiones = horario.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            EmisionAni(o.entero("mediaId") ?: return@mapNotNull null, o.entero("episode") ?: return@mapNotNull null)
        }
        return obras to emisiones
    }

    /**
     * Pasos 3 y 4 de la regla: el episodio en MyAnimeList, o null si no hay una respuesta segura. [temporada] y
     * [episodio] son los de la ficha; [dia], el de emisión en Cinemeta; [episodiosTemporada], los que Cinemeta tiene
     * en esa temporada.
     */
    fun episodioMal(
        temporada: Int,
        episodio: Int,
        dia: LocalDate,
        filas: List<FilaArm>,
        obras: List<ObraAni>,
        emisiones: List<EmisionAni>,
        episodiosTemporada: Int,
    ): EpisodioMal? = porFecha(obras, emisiones) ?: porTemporada(temporada, episodio, dia, filas, obras, episodiosTemporada)

    /** Camino B: exactamente una emisión en la ventana, y que no pase de los episodios de su obra. */
    private fun porFecha(obras: List<ObraAni>, emisiones: List<EmisionAni>): EpisodioMal? {
        val unica = emisiones.singleOrNull() ?: return null
        val obra = obras.firstOrNull { it.id == unica.obra } ?: return null
        val mal = obra.idMal ?: return null
        if (unica.episodio < 1) return null
        if (obra.episodios != null && unica.episodio > obra.episodios) return null
        return EpisodioMal(mal, unica.episodio)
    }

    /** Camino A: las obras de la temporada [temporada] de TheTVDB, en orden, restando episodios hasta caer en una. */
    private fun porTemporada(
        temporada: Int,
        episodio: Int,
        dia: LocalDate,
        filas: List<FilaArm>,
        obras: List<ObraAni>,
        episodiosTemporada: Int,
    ): EpisodioMal? {
        if (episodio < 1) return null
        val porId = obras.associateBy { it.id }
        val delaTemporada = filas.filter { it.temporadaTvdb == temporada }.map { it.aniList }.distinct()
        if (delaTemporada.isEmpty()) return null
        // Una fila de ARM sin su obra en AniList deja un hueco en la cuenta: no se adivina.
        val candidatas = delaTemporada.map { porId[it] ?: return null }
            .sortedWith(compareBy(nullsLast()) { it.inicio })
        if (candidatas.all { it.estado == "FINISHED" && it.episodios != null } &&
            candidatas.sumOf { it.episodios!! } != episodiosTemporada
        ) return null
        var resto = episodio
        candidatas.forEachIndexed { i, obra ->
            val elegida = when (val n = obra.episodios) {
                null -> if (i == candidatas.lastIndex && obra.estado == "RELEASING") obra else return null
                else -> if (resto <= n) obra else null
            }
            if (elegida == null) {
                resto -= obra.episodios!!
                return@forEachIndexed
            }
            val mal = elegida.idMal ?: return null
            val inicio = elegida.inicio ?: return null
            if (dia.isBefore(inicio.minusDays(MARGEN_DIAS))) return null
            if (elegida.fin != null && dia.isAfter(elegida.fin.plusDays(MARGEN_DIAS))) return null
            return EpisodioMal(mal, resto)
        }
        return null
    }

    /** La URL de AniSkip con la duración real (en segundos, con decimales). */
    fun urlAniSkip(ep: EpisodioMal, duracionMs: Long): String =
        "$URL_ANISKIP${ep.idMal}/${ep.episodio}?types=op&types=ed&types=mixed-op&types=mixed-ed&types=recap" +
            "&episodeLength=${String.format(java.util.Locale.ROOT, "%.3f", duracionMs / 1_000.0)}"

    /**
     * Los tramos de una respuesta de AniSkip: `op` (o `mixed-op`) es la intro, `recap` el resumen y `ed` (o
     * `mixed-ed`) los créditos; de cada tipo, el primero. Un resumen que se solapa con el opening no se ofrece. Null
     * si no se entiende.
     */
    fun tramos(json: String): Saltos? {
        val raiz = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val resultados = raiz.lista("results") ?: return if (raiz.get("found")?.asBooleanOrNull() == false) Saltos.NINGUNO else null
        val porTipo = linkedMapOf<String, Tramo>()
        resultados.forEach { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val tipo = o.texto("skipType") ?: return@forEach
            val intervalo = o.objeto("interval") ?: return@forEach
            val desde = intervalo.decimal("startTime") ?: return@forEach
            val hasta = intervalo.decimal("endTime") ?: return@forEach
            if (desde < 0 || hasta <= desde) return@forEach
            porTipo.putIfAbsent(tipo, Tramo(Math.round(desde * 1_000), Math.round(hasta * 1_000)))
        }
        val intro = porTipo["op"] ?: porTipo["mixed-op"]
        val resumen = porTipo["recap"]?.takeUnless { r -> intro != null && r.desdeMs < intro.hastaMs && intro.desdeMs < r.hastaMs }
        val creditos = porTipo["ed"] ?: porTipo["mixed-ed"]
        return Saltos(intro = intro, resumen = resumen, creditos = creditos)
    }

    private fun JsonObject.texto(campo: String): String? =
        get(campo)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }

    private fun JsonObject.entero(campo: String): Int? =
        get(campo)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asInt

    private fun JsonObject.decimal(campo: String): Double? =
        get(campo)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble?.takeIf { it.isFinite() }

    private fun JsonObject.objeto(campo: String): JsonObject? = get(campo)?.takeIf { it.isJsonObject }?.asJsonObject

    private fun JsonObject.lista(campo: String): JsonArray? = get(campo)?.takeIf { it.isJsonArray }?.asJsonArray

    private fun JsonElement.asBooleanOrNull(): Boolean? =
        takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }?.asBoolean

    /** Una fecha de AniList; sin día ni mes, el primero (inicio) o el último (fin) posible. Sin año, null. */
    private fun JsonObject.fecha(): LocalDate? {
        // Una fecha sin día (Frieren T3 trae `2027-10-null`) cuenta como sin fecha: ante la duda, nada.
        val anio = entero("year") ?: return null
        val mes = entero("month") ?: return null
        val dia = entero("day") ?: return null
        return runCatching { LocalDate.of(anio, mes, dia) }.getOrNull()
    }
}

/** Una respuesta HTTP: su código y su cuerpo. */
data class RespuestaHttp(val codigo: Int, val cuerpo: String?)

/**
 * Pide a ARM, AniList y AniSkip con caché en memoria mientras la app está abierta. [pedir] hace la petición (GET si
 * el cuerpo es null, POST con JSON si no) con su tope de 2,5 s, y da null si falla o se agota la espera. Lo que no
 * se pudo saber (error, 429, espera agotada) no se guarda; un «no hay» sí.
 */
class ClienteAniSkip(
    private val pedir: suspend (url: String, cuerpo: String?) -> RespuestaHttp?,
    private val ahora: () -> Instant = Instant::now,
) {
    private val arm = ConcurrentHashMap<String, List<FilaArm>>()
    private val episodios = ConcurrentHashMap<String, Resultado<EpisodioMal>>()
    private val saltos = ConcurrentHashMap<String, Saltos>()

    /** Un resultado guardado: el valor, o «no hay» (null). */
    private class Resultado<T>(val valor: T?)

    /**
     * El episodio en MyAnimeList de [imdb] T[temporada] E[episodio] (numeración de la ficha), con su fecha de emisión
     * en Cinemeta ([released]) y los episodios que Cinemeta tiene en esa temporada. Null si no hay respuesta segura.
     */
    suspend fun episodio(imdb: String, temporada: Int, episodio: Int, released: String?, episodiosTemporada: Int): EpisodioMal? {
        if (!ReglaAniSkip.emitido(released, ahora())) return null
        val dia = ReglaAniSkip.dia(released) ?: return null
        val clave = "$imdb:$temporada:$episodio"
        episodios[clave]?.let { return it.valor }
        return try {
            val filas = filasArm(imdb) ?: return null
            if (filas.isEmpty()) return guardar(clave, null)
            val r = pedir(ReglaAniSkip.URL_ANILIST, ReglaAniSkip.cuerpoAniList(filas.map { it.aniList }.distinct(), dia))
            val (obras, emisiones) = r?.takeIf { it.codigo == 200 }?.cuerpo?.let(ReglaAniSkip::respuestaAniList) ?: return null
            guardar(clave, ReglaAniSkip.episodioMal(temporada, episodio, dia, filas, obras, emisiones, episodiosTemporada))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Sin episodio de MyAnimeList: ${e.javaClass.simpleName}")
            null
        }
    }

    /**
     * Todo el camino de un episodio de anime: el episodio de MyAnimeList se busca ya, y AniSkip se pide en cuanto
     * [duracion] da la duración real del vídeo. Lo que no llegue [ESPERA_MS] después de saber la duración se ignora.
     * Da los tramos útiles de AniSkip, o null si «AniSkip no sabe» (entonces se usa IntroDB).
     */
    suspend fun saltosAnime(
        imdb: String,
        temporada: Int,
        episodio: Int,
        released: String?,
        episodiosTemporada: Int,
        duracion: suspend () -> Long,
    ): Saltos? = coroutineScope {
        val ep = async { episodio(imdb, temporada, episodio, released, episodiosTemporada) }
        val d = duracion()
        val encontrados = withTimeoutOrNull(ESPERA_MS) { ep.await()?.let { tramos(it, d) } }
        ep.cancel()
        encontrados?.let { SaltosYFinal.tramosUtiles(it, d) }?.takeIf { it != Saltos.NINGUNO }
    }

    /** Los tramos de AniSkip para [ep] con la duración real [duracionMs]. [Saltos.NINGUNO] si no sabe; null si falló. */
    suspend fun tramos(ep: EpisodioMal, duracionMs: Long): Saltos? {
        if (duracionMs <= 0) return null
        val clave = "${ep.idMal}:${ep.episodio}:${duracionMs / 1_000}"
        saltos[clave]?.let { return it }
        return try {
            val r = pedir(ReglaAniSkip.urlAniSkip(ep, duracionMs), null) ?: return null
            val encontrados = when (r.codigo) {
                200 -> r.cuerpo?.let(ReglaAniSkip::tramos)
                404 -> Saltos.NINGUNO
                else -> null
            } ?: return null
            encontrados.also { saltos[clave] = it }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Sin datos de AniSkip: ${e.javaClass.simpleName}")
            null
        }
    }

    /** La lista de ARM (ya filtrada). Lista vacía si ARM no lo conoce (404); null si falló. */
    private suspend fun filasArm(imdb: String): List<FilaArm>? {
        arm[imdb]?.let { return it }
        val r = pedir(ReglaAniSkip.URL_ARM + imdb, null) ?: return null
        val filas = when (r.codigo) {
            200 -> r.cuerpo?.let { ReglaAniSkip.filasArm(it, imdb) }
            404 -> emptyList()
            else -> null
        } ?: return null
        return filas.also { arm[imdb] = it }
    }

    private fun guardar(clave: String, valor: EpisodioMal?): EpisodioMal? {
        episodios[clave] = Resultado(valor)
        return valor
    }

    companion object {
        private const val TAG = "AniSkip"

        /** Tope de cada petición y de la respuesta de AniSkip desde que se sabe la duración (la regla: 2,5 s). */
        const val ESPERA_MS = 2_500L
    }
}
