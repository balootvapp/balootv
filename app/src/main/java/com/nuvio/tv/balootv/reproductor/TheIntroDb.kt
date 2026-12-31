package com.nuvio.tv.balootv.reproductor

import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlinx.coroutines.CancellationException

/*
 * BalooTV: la última fuente de los saltos del anime, TheIntroDB (otra web, no es IntroDB). Solo se le pregunta cuando ni
 * AniSkip ni IntroDB dan nada, que pasa sobre todo en series antiguas (Slam Dunk, Captain Tsubasa). Es pública y sin
 * clave para aplicaciones gratuitas que la llaman desde el aparato de cada uno, y sus condiciones solo dejan guardar
 * la respuesta mientras dura la sesión: aquí, en memoria. Sin red ni Android, salvo el registro: la red la pone
 * [ClienteTheIntroDb.pedir].
 */
object ReglaTheIntroDb {
    const val URL = "https://api.theintrodb.org/v4/media"

    /**
     * Lo más que puede separarse la duración que declara el dato de la del vídeo. Medido contra AniSkip en
     * 199 episodios: hasta 5 s, 11 de cada 12 intros coinciden; de 10 a 20 s ya falla más de una de cada tres.
     */
    const val TOLERANCIA_MS = 5_000L

    /** Un opening dura cerca de 90 s. Fuera de aquí es un rótulo suelto o un resumen con la intro dentro. */
    private val INTRO_MS = 20_000L..150_000L
    private val RESUMEN_MS = 20_000L..300_000L

    /** Lo que contesta, con un error 500, cuando su lista de episodios no tiene ese número. */
    private const val SIN_EPISODIO = "Failed to resolve episode mapping"

    /**
     * La petición: con la duración real, para que elija la versión que más se parece, con la duración de esa versión en
     * la respuesta (`details`) y sin mezclar los datos que no la declaran (`merge_unknown=false`).
     */
    fun url(imdb: String, temporada: Int, episodio: Int, duracionMs: Long): String =
        "$URL?imdb_id=$imdb&season=$temporada&episode=$episodio&duration_ms=$duracionMs&details=true&merge_unknown=false"

    /** ¿Es un «no lo tengo» (se puede guardar) y no un fallo pasajero? */
    fun noLoTiene(r: RespuestaHttp): Boolean =
        r.codigo == 404 || (r.codigo == 500 && r.cuerpo?.contains(SIN_EPISODIO) == true)

    /**
     * Los tramos que valen para un vídeo de [duracionMs]. Si la versión no declara su duración o no cuadra, ninguno. Un
     * tramo tiene que caer entero en el vídeo; de cada tipo, el primero que valga. Null si no se entiende.
     */
    fun tramos(json: String, duracionMs: Long): Saltos? {
        val raiz = runCatching { JsonParser.parseString(json) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val declarada = raiz.entero("group_duration_ms") ?: return Saltos.NINGUNO
        if (declarada <= 0 || abs(declarada - duracionMs) > TOLERANCIA_MS) return Saltos.NINGUNO
        val intro = raiz.tramos("intro", duracionMs).firstOrNull { it.hastaMs - it.desdeMs in INTRO_MS }
        val resumen = raiz.tramos("recap", duracionMs).firstOrNull { r ->
            r.hastaMs - r.desdeMs in RESUMEN_MS && (intro == null || r.desdeMs >= intro.hastaMs || intro.desdeMs >= r.hastaMs)
        }
        // En los créditos hay entradas con el opening dentro (0–89 s): se busca la que cumple la regla común.
        val creditos = raiz.tramos("credits", duracionMs)
            .firstOrNull { SaltosYFinal.tramosUtiles(Saltos(creditos = it), duracionMs).creditos != null }
        return SaltosYFinal.tramosUtiles(Saltos(intro = intro, resumen = resumen, creditos = creditos), duracionMs)
    }

    /** Los tramos de un tipo. Sin inicio, desde el principio; sin fin, hasta el final. */
    private fun JsonObject.tramos(tipo: String, duracionMs: Long): List<Tramo> {
        val lista: JsonArray = get(tipo)?.takeIf { it.isJsonArray }?.asJsonArray ?: return emptyList()
        return lista.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val desde = o.entero("start_ms") ?: 0L
            // El final puede pasarse lo que se admite de diferencia entre las dos duraciones, y se recorta.
            val hasta = (o.entero("end_ms") ?: duracionMs).takeIf { it <= duracionMs + TOLERANCIA_MS } ?: return@mapNotNull null
            if (desde < 0 || hasta <= desde || desde >= duracionMs) null else Tramo(desde, hasta.coerceAtMost(duracionMs))
        }
    }

    private fun JsonObject.entero(campo: String): Long? =
        get(campo)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asDouble?.takeIf { it.isFinite() }?.toLong()
}

/**
 * Pregunta a TheIntroDB, con caché en memoria mientras la app está abierta. [pedir] es la misma llamada que usa AniSkip:
 * con su tope de 2,5 s, y null si falla.
 */
class ClienteTheIntroDb(private val pedir: suspend (url: String, cuerpo: String?) -> RespuestaHttp?) {
    private val cache = ConcurrentHashMap<String, Saltos>()

    /**
     * Los saltos de un episodio de anime cuando [deIntroDb] no da nada que sirva con esa duración. Si sirve, no se pide
     * nada. Null si no hay que cambiar lo que ya había.
     */
    suspend fun siFaltan(deIntroDb: Saltos, imdb: String, temporada: Int, episodio: Int, duracionMs: Long): Saltos? {
        if (duracionMs < SaltosYFinal.DURACION_MINIMA_MS) return null
        if (SaltosYFinal.tramosUtiles(deIntroDb, duracionMs) != Saltos.NINGUNO) return null
        val clave = "$imdb:$temporada:$episodio:${duracionMs / 1_000}"
        val encontrados = cache[clave] ?: preguntar(imdb, temporada, episodio, duracionMs)?.also { cache[clave] = it }
        return encontrados?.takeIf { it != Saltos.NINGUNO }
    }

    /** [Saltos.NINGUNO] si no lo tiene o no cuadra; null si no se pudo saber, y entonces no se guarda. */
    private suspend fun preguntar(imdb: String, temporada: Int, episodio: Int, duracionMs: Long): Saltos? = try {
        val r = pedir(ReglaTheIntroDb.url(imdb, temporada, episodio, duracionMs), null)
        when {
            r == null -> null
            r.codigo == 200 -> r.cuerpo?.let { ReglaTheIntroDb.tramos(it, duracionMs) }
            ReglaTheIntroDb.noLoTiene(r) -> Saltos.NINGUNO
            else -> null
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.d("TheIntroDb", "Sin datos de TheIntroDB: ${e.javaClass.simpleName}")
        null
    }
}
