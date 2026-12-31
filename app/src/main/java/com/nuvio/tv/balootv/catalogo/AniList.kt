package com.nuvio.tv.balootv.catalogo

import android.util.Log
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.idioma.RegionContenido
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.Normalizer
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap

/** Las cuatro listas de AniList de la pestaña Anime, una por fila. */
enum class ListaAniList(val tipo: TipoFila) {
    TEMPORADA(TipoFila.SERIE),
    TENDENCIAS(TipoFila.SERIE),
    IMPRESCINDIBLES(TipoFila.SERIE),
    PELICULAS(TipoFila.PELICULA),
}

/** Una obra de AniList: cada temporada de una serie es una obra aparte. [anio]: el de su temporada o su estreno. */
data class ObraAniList(val id: Int, val nativo: String?, val romaji: String?, val ingles: String?, val anio: Int?)

/**
 * Lo que se le pide a AniList (su API pública, sin clave): la misma consulta para las cuatro filas, con 50 obras
 * japonesas y sin contenido para adultos, cambiando las variables.
 */
object ConsultaAniList {
    const val URL = "https://graphql.anilist.co"

    const val CONSULTA = "query(\$season:MediaSeason,\$seasonYear:Int,\$sort:[MediaSort],\$format:[MediaFormat]," +
        "\$minPop:Int,\$antes:FuzzyDateInt){Page(page:1,perPage:50){media(type:ANIME,isAdult:false," +
        "countryOfOrigin:\"JP\",season:\$season,seasonYear:\$seasonYear,sort:\$sort,format_in:\$format," +
        "popularity_greater:\$minPop,startDate_lesser:\$antes){id format seasonYear startDate{year} " +
        "title{romaji english native}}}}"

    /** Popularidad mínima de «Imprescindibles» y de las películas: sin ella entran rarezas con pocas notas. */
    const val POPULARES_SERIES = 100_000
    const val POPULARES_PELICULAS = 50_000

    /** La temporada de AniList de [hoy]: la del trimestre natural (ene–mar invierno… oct–dic otoño). */
    fun temporada(hoy: LocalDate): String = listOf("WINTER", "SPRING", "SUMMER", "FALL")[(hoy.monthValue - 1) / 3]

    fun variables(lista: ListaAniList, hoy: LocalDate): JsonObject = JsonObject().apply {
        fun lista(nombre: String, vararg valores: String) = add(nombre, JsonArray().apply { valores.forEach { add(it) } })
        when (lista) {
            ListaAniList.TEMPORADA -> {
                addProperty("season", temporada(hoy))
                addProperty("seasonYear", hoy.year)
                lista("sort", "POPULARITY_DESC")
                lista("format", "TV", "ONA")
            }
            ListaAniList.TENDENCIAS -> {
                // Solo lo que empezó antes de esta temporada: lo de ahora ya está en «De esta temporada».
                val inicio = ReglasPortada.trimestre(hoy).first
                lista("sort", "TRENDING_DESC")
                lista("format", "TV", "ONA")
                addProperty("antes", inicio.year * 10_000 + inicio.monthValue * 100 + inicio.dayOfMonth)
            }
            ListaAniList.IMPRESCINDIBLES -> {
                lista("sort", "SCORE_DESC")
                lista("format", "TV", "ONA")
                addProperty("minPop", POPULARES_SERIES)
            }
            ListaAniList.PELICULAS -> {
                lista("sort", "SCORE_DESC")
                lista("format", "MOVIE")
                addProperty("minPop", POPULARES_PELICULAS)
            }
        }
    }

    fun cuerpo(lista: ListaAniList, hoy: LocalDate): String =
        JsonObject().apply { addProperty("query", CONSULTA); add("variables", variables(lista, hoy)) }.toString()

    /** Las obras de una respuesta de AniList (`data.Page.media`), en su orden. */
    fun obras(cuerpo: String): List<ObraAniList> {
        val media = JsonParser.parseString(cuerpo).asJsonObject.getAsJsonObject("data")
            ?.getAsJsonObject("Page")?.getAsJsonArray("media") ?: return emptyList()
        return media.mapNotNull { e ->
            val o = e.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val id = o.get("id")?.takeIf { it.isJsonPrimitive }?.asInt ?: return@mapNotNull null
            val t = o.get("title")?.takeIf { it.isJsonObject }?.asJsonObject
            fun texto(campo: String) = t?.get(campo)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
            val anio = o.get("seasonYear")?.takeIf { it.isJsonPrimitive }?.asInt
                ?: o.get("startDate")?.takeIf { it.isJsonObject }?.asJsonObject?.get("year")?.takeIf { it.isJsonPrimitive }?.asInt
            ObraAniList(id, texto("native"), texto("romaji"), texto("english"), anio)
        }
    }
}

/**
 * Cómo se encuentra en TMDB una obra de AniList (para tener su id, su cartel y su ficha en castellano). AniList tiene
 * una obra por temporada; TMDB, una serie con todas: se busca el título sin la marca de temporada y varias obras que
 * dan la misma serie se juntan en una.
 */
object CruceAniList {

    // NFKC ya ha pasado los números y letras de ancho completo a los normales.
    private val SUFIJOS = listOf(
        "第\\s*[0-9一二三四五六七八九十]+\\s*(期|クール|部|章|シリーズ)",
        "(season|シーズン)\\s*[0-9]+",
        "[0-9]+\\s*(st|nd|rd|th)\\s*(season|cour)",
        "(part|cour|パート)\\s*[0-9]+",
        "(final season|ファイナルシーズン|the final|完結編|後編|前編)",
        "\\s(ii|iii|iv|v|vi|2|3|4|5|6)\\s*$",
    ).map { Regex(it, RegexOption.IGNORE_CASE) }
    private val SIGNOS_AL_FINAL = Regex("[\\s:：\\-–—!！?？.。・☆★\"'()（）\\[\\]]+$")
    private val ESPACIOS = Regex("\\s+")
    // Los dos puntos sin espacio solo separan junto a un signo no latino (los de ancho completo ya llegan como «:» tras
    // NFKC); en un título latino, como «Re:Algo», son parte del nombre.
    private val SEPARADOR = Regex("\\s*[:：\\-–—]\\s+|\\s+[-–—]\\s*|：|(?<=[^\\x00-\\x7F]):|:(?=[^\\x00-\\x7F])")
    private val DE_CINE = Regex("^\\s*(劇場版|映画)")
    private val NO_LETRA = Regex("[^\\p{L}\\p{N}]")

    /** El título sin la marca de temporada, de parte o de final, ni signos sueltos al final. */
    fun limpiar(titulo: String?): String {
        if (titulo.isNullOrBlank()) return ""
        var s = Normalizer.normalize(titulo, Normalizer.Form.NFKC).trim()
        SUFIJOS.forEach { s = it.replace(s, " ") }
        s = SIGNOS_AL_FINAL.replace(s.trim(), "")
        return ESPACIOS.replace(s, " ").trim()
    }

    /** Para comparar: NFKC, minúsculas, sin «劇場版» ni «映画» delante y solo letras y números. */
    fun normalizar(titulo: String?): String {
        val s = Normalizer.normalize(titulo.orEmpty(), Normalizer.Form.NFKC).lowercase().trim()
        return NO_LETRA.replace(DE_CINE.replace(s, ""), "")
    }

    /** Lo de antes del primer separador (el subtítulo del arco o de la temporada fuera). */
    fun corto(titulo: String): String = SEPARADOR.split(titulo, 2).first().trim()

    /** Lo que se busca en TMDB, en orden: nativo, romaji e inglés limpios y, después, sus formas cortas. */
    fun consultas(obra: ObraAniList): List<String> {
        val largas = listOf(obra.nativo, obra.romaji, obra.ingles).map(::limpiar).filter { it.isNotEmpty() }.distinct()
        val cortas = largas.map(::corto).filter { it !in largas && normalizar(it).length >= 2 }
        return (largas + cortas).distinct()
    }

    private fun noLatino(s: String) = s.any { it.code > 127 }

    /** 2: mismo título; 1: uno empieza por el otro (o, si no son latinos, los 5 primeros signos iguales); 0: nada. */
    fun parecido(obra: ObraAniList, t: Titulo): Int {
        val deTmdb = listOf(t.nombreOriginal, t.nombre).map(::normalizar).filter { it.isNotEmpty() }.toSet()
        val deObra = listOf(obra.nativo, obra.romaji, obra.ingles).map { normalizar(limpiar(it)) }.filter { it.isNotEmpty() }.toSet()
        if (deTmdb.any { it in deObra }) return 2
        for (a in deObra) for (b in deTmdb) {
            if (a.length >= 2 && b.length >= 2 && (a.startsWith(b) || b.startsWith(a))) return 1
            if (noLatino(a) && noLatino(b) && a.length >= 5 && b.length >= 5 && a.take(5) == b.take(5)) return 1
        }
        return 0
    }

    /**
     * De los resultados de una búsqueda en TMDB, el que es esa obra: anime (16 + `ja`) con fecha; en series, de como
     * mucho un año después (TMDB junta las temporadas en la serie del primer año); en películas, a un año como mucho.
     * Gana el más parecido; a igualdad, el que está en castellano; a igualdad, el primero. Null si ninguno se parece.
     */
    fun elegir(obra: ObraAniList, resultados: List<Titulo>, tipo: TipoFila): Titulo? = resultados
        .filter { r ->
            val anio = r.fecha?.take(4)?.toIntOrNull() ?: return@filter false
            ReglasPortada.esAnime(r) && (obra.anio == null || if (tipo == TipoFila.PELICULA) kotlin.math.abs(anio - obra.anio) <= 1 else anio <= obra.anio + 1)
        }
        .mapIndexed { i, r -> Triple(parecido(obra, r), if (ReglasPortada.enCastellano(r)) 1 else 0, -i) to r }
        .filter { it.first.first > 0 }
        .maxWithOrNull(compareBy<Pair<Triple<Int, Int, Int>, Titulo>>({ it.first.first }, { it.first.second }, { it.first.third }))
        ?.second

    /**
     * Las obras ya cruzadas, en el orden de AniList, sin repetir serie y con las reglas de siempre: en castellano y, en
     * series, sin lo infantil. Si el nombre en castellano viene en japonés, el inglés de AniList (o su romaji).
     */
    fun fila(obras: List<Pair<ObraAniList, Titulo?>>, tipo: TipoFila): List<Titulo> = obras
        .mapNotNull { (obra, t) -> t?.let { obra to it } }
        .distinctBy { it.second.tmdbId }
        .filter { (_, t) -> ReglasPortada.enCastellano(t) && (tipo == TipoFila.PELICULA || !ReglasPortada.esInfantil(t)) }
        .map { (obra, t) -> t.copy(nombre = TituloEspanol.elegir(t.nombre, obra.ingles ?: obra.romaji)) }
}

/** Las filas de Anime que salen de AniList; null si hoy no se puede (entonces, su respaldo). */
fun interface FuenteAnime {
    suspend fun lista(lista: ListaAniList): List<Titulo>?

    companion object {
        val NINGUNA = FuenteAnime { null }
    }
}

/**
 * Las filas de Anime desde AniList: una llamada por fila y día como mucho ([pedir] hace el POST y da el cuerpo, o null
 * si falla), cada obra cruzada con TMDB ([CruceAniList]) y la fila guardada un día ([hoy]). Los cruces se guardan
 * para siempre (una obra que no cruza se vuelve a probar a los [DIAS_REINTENTO] días).
 *
 * La pestaña espera como mucho [limiteMs] (lo mismo que a Trakt); si no llega, sale el respaldo y la lista se termina
 * de preparar en [ambito] para la próxima visita. Una lista vacía no pisa la buena de otro día.
 *
 * Hay una por idioma del [contenido], con su fichero. Lo que contesta AniList y qué título de TMDB es cada obra no dependen del
 * idioma, así que lo sabe la del castellano y las demás se lo piden a ella ([base]): salen las mismas obras y solo cambia su ficha.
 */
class AniListAnime(
    private val pedir: suspend (String) -> String?,
    private val tmdb: FuenteTmdb,
    carpeta: File?,
    private val hoy: () -> LocalDate,
    private val limiteMs: Long = MasVistoMes.LIMITE_MS,
    private val ambito: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
    /** El turno de las consultas a TMDB del cruce, de una en una (lo comparten los carteles, [CartelesAnime]). */
    private val busquedas: Semaphore = Semaphore(1),
    /** Se avisa con cada lista recién preparada (para buscar sus carteles por detrás). No debe esperar. */
    private val alPreparar: (List<Titulo>) -> Unit = {},
    contenido: RegionContenido = RegionContenido.CASTELLANO,
    /** La del castellano, en las de otro contenido; null en la suya. */
    private val base: AniListAnime? = null,
) : FuenteAnime {
    private val fichero = carpeta?.let { File(it, contenido.fichero(FICHERO)) }

    private class Cruce(val titulo: Titulo?, val dia: LocalDate)

    private val listas = ConcurrentHashMap<ListaAniList, Pair<LocalDate, List<Titulo>>>()
    private val intentos = ConcurrentHashMap<ListaAniList, LocalDate>()
    private val enCurso = ConcurrentHashMap<ListaAniList, Deferred<List<Titulo>?>>()
    private val cruces = ConcurrentHashMap<String, Cruce>()
    /** La respuesta de AniList de hoy de cada fila, guardada en cuanto llega. */
    private val respuestas = ConcurrentHashMap<ListaAniList, Pair<LocalDate, String>>()
    private val cerrojo = Mutex()
    private val disco = Mutex()
    private var leido = false

    override suspend fun lista(lista: ListaAniList): List<Titulo>? {
        val dia = hoy()
        val trabajo = cerrojo.withLock {
            cargar()
            listas[lista]?.takeIf { it.first == dia }?.let { return it.second }
            enCurso[lista]?.takeIf { it.isActive } ?: run {
                // Una llamada por fila y día: si hoy ya se intentó y no llegó, lo de otro día o el respaldo. Si llegó
                // pero la app se cerró antes de cruzarla, se cruza la respuesta guardada, sin volver a llamar.
                if (intentos[lista] == dia && llegada(lista, dia) == null) return guardada(lista, dia)
                intentos[lista] = dia
                ambito.async { preparar(lista, dia) }.also { enCurso[lista] = it }
            }
        }
        // `preparar` no lanza: lo que falla sale como null.
        return withTimeoutOrNull(limiteMs) { trabajo.await() } ?: guardada(lista, dia)
    }

    /**
     * La lista de otro día, si aún vale: la de la temporada y la de lo más visto, solo si son de esta misma temporada
     * (la de la anterior ya no lo es; mejor el respaldo); las de siempre, de cuando sean.
     */
    private fun guardada(lista: ListaAniList, dia: LocalDate): List<Titulo>? {
        val (fecha, titulos) = listas[lista] ?: return null
        val porTemporada = lista == ListaAniList.TEMPORADA || lista == ListaAniList.TENDENCIAS
        return titulos.takeIf { !porTemporada || ReglasPortada.trimestre(fecha) == ReglasPortada.trimestre(dia) }
    }

    private suspend fun preparar(lista: ListaAniList, dia: LocalDate): List<Titulo>? {
        val nueva = runCatching { construir(lista, dia) }.onFailure { Log.w(TAG, "AniList no ha dado la lista", it) }.getOrNull()
        disco.withLock {
            if (!nueva.isNullOrEmpty()) listas[lista] = dia to nueva
            // Si AniList no contestó (sin red, caído), no se gasta el intento del día: se vuelve a pedir la próxima vez.
            if (llegada(lista, dia) == null) intentos.remove(lista, dia)
            escribir()
        }
        // Lo que se ha cruzado para esta lista lo sabe la otra, que no se va a preparar: se guarda ahora.
        base?.guardar()
        if (!nueva.isNullOrEmpty()) alPreparar(nueva)
        return nueva?.takeIf { it.isNotEmpty() }
    }

    /** Lo que ha contestado AniList ese [dia], si ya ha contestado. */
    private fun llegada(lista: ListaAniList, dia: LocalDate): String? =
        (base ?: this).respuestas[lista]?.takeIf { it.first == dia }?.second

    private suspend fun respuesta(lista: ListaAniList, dia: LocalDate): String? =
        llegada(lista, dia) ?: if (base != null) base.respuesta(lista, dia) else pedir(ConsultaAniList.cuerpo(lista, dia))?.also { c ->
            // Se guarda en cuanto llega: si la app se cierra a mitad del cruce, no hay que volver a llamar hoy.
            respuestas[lista] = dia to c
            guardar()
        }

    private suspend fun construir(lista: ListaAniList, dia: LocalDate): List<Titulo>? = coroutineScope {
        val cuerpo = respuesta(lista, dia) ?: return@coroutineScope null
        val obras = ConsultaAniList.obras(cuerpo)
        val cruzadas = obras.map { obra -> async { obra to cruzar(obra, lista.tipo, dia) } }.awaitAll()
        CruceAniList.fila(cruzadas, lista.tipo)
    }

    private suspend fun cruzar(obra: ObraAniList, tipo: TipoFila, dia: LocalDate): Titulo? {
        val clave = "${tipo.name}:${obra.id}"
        cruces[clave]?.let { c -> if (c.titulo != null || c.dia.plusDays(DIAS_REINTENTO).isAfter(dia)) return c.titulo }
        if (base != null) {
            // La obra que no está en TMDB la apunta ella; aquí, solo la ficha en este idioma de la que sí.
            val suyo = base.cruzar(obra, tipo, dia) ?: return null
            return busquedas.withPermit { tmdb.detalle(tipo, suyo.tmdbId, dia) }?.also { cruces[clave] = Cruce(it, dia) }
        }
        for (consulta in CruceAniList.consultas(obra)) {
            // De una en una: la primera vez son cientos de búsquedas y TMDB lo comparten las pestañas, que no
            // pueden quedarse esperando detrás.
            val resultados = busquedas.withPermit { tmdb.buscar(tipo, consulta, 1) }
                ?: return null // TMDB falla: no se apunta, se reintenta
            CruceAniList.elegir(obra, resultados, tipo)?.let { cruces[clave] = Cruce(it, dia); return it }
        }
        cruces[clave] = Cruce(null, dia)
        return null
    }

    private suspend fun cargar() {
        base?.cargar()
        disco.withLock { if (!leido) { leer(); leido = true } }
    }

    private suspend fun guardar() = disco.withLock { escribir() }

    private suspend fun leer() = withContext(Dispatchers.IO) {
        val f = fichero?.takeIf { it.exists() } ?: return@withContext
        runCatching {
            val o = JsonParser.parseString(f.readText()).asJsonObject
            ListaAniList.entries.forEach { l ->
                val dia = o.get("dia_${l.name}")?.asString?.let(LocalDate::parse) ?: return@forEach
                val titulos = o.getAsJsonArray(l.name)?.mapNotNull { TmdbCatalogoJson.deGuardado(it.asJsonObject, l.tipo) } ?: return@forEach
                listas[l] = dia to titulos
            }
            o.getAsJsonObject("intentos")?.entrySet()?.forEach { (k, v) ->
                runCatching { intentos[ListaAniList.valueOf(k)] = LocalDate.parse(v.asString) }
            }
            o.getAsJsonObject("respuestas")?.entrySet()?.forEach { (k, v) ->
                runCatching {
                    val r = v.asJsonObject
                    respuestas[ListaAniList.valueOf(k)] = LocalDate.parse(r.get("dia").asString) to r.get("cuerpo").asString
                }
            }
            o.getAsJsonArray("cruces")?.forEach { e ->
                val c = e.asJsonObject
                val clave = c.get("clave").asString
                val tipo = TipoFila.valueOf(clave.substringBefore(':'))
                val titulo = c.get("titulo")?.takeIf { it.isJsonObject }?.let { TmdbCatalogoJson.deGuardado(it.asJsonObject, tipo) }
                cruces[clave] = Cruce(titulo, LocalDate.parse(c.get("dia").asString))
            }
        }.onFailure { Log.w(TAG, "No se pudo leer lo guardado de AniList", it) }
    }

    private suspend fun escribir() = withContext(Dispatchers.IO) {
        val f = fichero ?: return@withContext
        runCatching {
            val o = JsonObject()
            listas.forEach { (l, par) ->
                o.addProperty("dia_${l.name}", par.first.toString())
                o.add(l.name, JsonArray().apply { par.second.forEach { add(TmdbCatalogoJson.aGuardado(it)) } })
            }
            o.add("intentos", JsonObject().apply { intentos.forEach { (l, d) -> addProperty(l.name, d.toString()) } })
            // Solo la de hoy: las de otros días ya no sirven (mañana se vuelve a llamar).
            val hoy = hoy()
            o.add("respuestas", JsonObject().apply {
                respuestas.forEach { (l, r) ->
                    if (r.first == hoy) add(l.name, JsonObject().apply { addProperty("dia", r.first.toString()); addProperty("cuerpo", r.second) })
                }
            })
            o.add("cruces", JsonArray().apply {
                cruces.forEach { (clave, c) ->
                    add(JsonObject().apply {
                        addProperty("clave", clave)
                        addProperty("dia", c.dia.toString())
                        c.titulo?.let { add("titulo", TmdbCatalogoJson.aGuardado(it)) }
                    })
                }
            })
            Ficheros.reemplazar(f, o.toString())
        }.onFailure { Log.w(TAG, "No se pudo guardar lo de AniList", it) }
    }

    companion object {
        private const val TAG = "BalooAniList"
        const val FICHERO = "balootv_anilist.json"
        /** Días tras los que se vuelve a buscar en TMDB una obra que no cruzó (puede que TMDB ya la tenga). */
        const val DIAS_REINTENTO = 7L
    }
}
