package com.nuvio.tv.balootv.ui

import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.enClave
import com.nuvio.tv.balootv.rendimiento.CacheCorta
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.MetaPreview
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Teclado QWERTY español para el mando, en una columna estrecha a la izquierda de la pantalla: los números arriba,
 * como en un teclado de ordenador, las tres filas de letras con la ñ, borrar tras la «m» y abajo el espacio y «Borrar
 * todo». Diez columnas alineadas, cinco filas, sin huecos. Solo minúsculas (la búsqueda no las distingue):
 *
 * ```
 * 1 2 3 4 5 6 7 8 9 0
 * q w e r t y u i o p
 * a s d f g h j k l ñ
 * z x c v b n m ⌫ ⌫ ⌫
 * ␣ ␣ ␣ ␣ ␣ ␣ ⌧ ⌧ ⌧ ⌧
 * ```
 *
 * Si la tele sabe reconocer la voz, la última fila empieza por el micrófono (dos columnas) y el espacio ocupa cuatro
 * ([teclas] con `voz`): `🎙 🎙 ␣ ␣ ␣ ␣ ⌧ ⌧ ⌧ ⌧`.
 *
 * Arriba y Abajo llevan la columna de la que se viene, también a través de las teclas anchas: desde la «b» se baja
 * al espacio y se vuelve a subir a la «b». En los bordes el foco se para; no da la vuelta (lo que hay a la derecha y
 * debajo, los resultados y las sugerencias, lo decide la pantalla).
 */
object TecladoQwerty {
    const val ESPACIO = "␣"
    const val BORRAR = "⌫"
    const val BORRAR_TODO = "⌧"
    /** Dictar: escucha y escribe lo dicho (lo hace la pantalla, ver `Dictado`). */
    const val VOZ = "🎙"
    const val COLUMNAS = 10

    /** Una tecla: su fila, la primera columna que ocupa y cuántas ocupa. */
    data class Tecla(val texto: String, val fila: Int, val columna: Int, val ancho: Int = 1) {
        val columnas: IntRange get() = columna until columna + ancho
    }

    enum class Direccion { ARRIBA, ABAJO, IZQUIERDA, DERECHA }

    private fun sueltas(s: String) = s.map { it.toString() to 1 }

    private fun filas(voz: Boolean): List<List<Pair<String, Int>>> = listOf(
        sueltas("1234567890"),
        sueltas("qwertyuiop"),
        sueltas("asdfghjklñ"),
        sueltas("zxcvbnm") + (BORRAR to 3),
        if (voz) listOf(VOZ to 2, ESPACIO to 4, BORRAR_TODO to 4) else listOf(ESPACIO to 6, BORRAR_TODO to 4),
    )

    private fun disponer(voz: Boolean): List<Tecla> = filas(voz).flatMapIndexed { f, fila ->
        var c = 0
        fila.map { (texto, ancho) -> Tecla(texto, f, c, ancho).also { c += ancho } }
    }

    /** Las teclas sin micrófono. */
    val teclas: List<Tecla> = disponer(voz = false)
    private val teclasConVoz: List<Tecla> = disponer(voz = true)

    /** Las teclas, con el micrófono si [voz]. */
    fun teclas(voz: Boolean): List<Tecla> = if (voz) teclasConVoz else teclas

    val numeroFilas: Int get() = 5

    /** La tecla que cubre la casilla ([fila], [columna]), o null fuera del teclado. */
    fun en(fila: Int, columna: Int, voz: Boolean = false): Tecla? =
        teclas(voz).firstOrNull { it.fila == fila && columna in it.columnas }

    /** La columna que lleva el foco al quedarse en [t]: la de antes si cae dentro de la tecla; si no, la primera de [t]. */
    fun columnaEn(t: Tecla, columna: Int): Int = if (columna in t.columnas) columna else t.columna

    /** Adónde va el foco desde [t] en la dirección [d], con [columna] la que lleva el foco (ver [columnaEn]); null en el borde. */
    fun vecina(t: Tecla, d: Direccion, columna: Int = t.columna, voz: Boolean = false): Tecla? = when (d) {
        Direccion.ARRIBA -> en(t.fila - 1, columnaEn(t, columna), voz)
        Direccion.ABAJO -> en(t.fila + 1, columnaEn(t, columna), voz)
        Direccion.IZQUIERDA -> en(t.fila, t.columna - 1, voz)
        Direccion.DERECHA -> en(t.fila, t.columna + t.ancho, voz)
    }

    fun pulsar(texto: String, tecla: String): String = when (tecla) {
        ESPACIO -> if (texto.isEmpty() || texto.endsWith(" ")) texto else "$texto "
        BORRAR -> texto.dropLast(1)
        BORRAR_TODO -> ""
        VOZ -> texto
        else -> texto + tecla
    }
}

/** Agrupa los resultados en Películas, Series y Anime (la animación japonesa, de las dos búsquedas), siempre en ese orden. */
object Resultados {
    /** La sección en sí: con ella (y no con su título, que cambia con el idioma) se recuerdan el foco y cada fila. */
    enum class Seccion {
        PELICULAS, SERIES, ANIME;

        val titulo: String
            get() = when (this) {
                PELICULAS -> Frases.buscar.peliculas
                SERIES -> Frases.buscar.series
                ANIME -> Frases.buscar.anime
            }
    }

    /** Una sección con lo que tiene: [first], su título, y [second], sus resultados. */
    data class Grupo(val seccion: Seccion, val second: List<MetaPreview>) {
        val first: String get() = seccion.titulo
    }

    private fun esAnime(m: MetaPreview) = m.language == "ja" && m.genres.any { it.equals("Animación", ignoreCase = true) }

    /** Las secciones en orden fijo; una sección sale solo si tiene algo. */
    fun agrupar(peliculas: List<MetaPreview>, series: List<MetaPreview>): List<Grupo> = listOf(
        Grupo(Seccion.PELICULAS, peliculas.filterNot(::esAnime)),
        Grupo(Seccion.SERIES, series.filterNot(::esAnime)),
        Grupo(Seccion.ANIME, (series + peliculas).filter(::esAnime)),
    ).filter { it.second.isNotEmpty() }
}

/**
 * Las sugerencias bajo el teclado: títulos de lo que ya ha llegado (sin pedir nada más), los que más se parecen a lo
 * escrito primero. Dentro de cada parecido manda el orden de TMDB, alternando películas y series (la primera película,
 * la primera serie, la segunda película…), así que el anime, que viene en las dos, se mezcla solo. Sin repetir títulos
 * (sin distinguir mayúsculas ni tildes) y sin nada si no hay nada escrito.
 */
object Sugerencias {
    const val MAXIMO = 6

    fun de(peliculas: List<MetaPreview>, series: List<MetaPreview>, texto: String, maximo: Int = MAXIMO): List<String> {
        val t = normal(texto)
        if (t.isEmpty()) return emptyList()
        val alternados = (0 until maxOf(peliculas.size, series.size)).flatMap { i -> listOfNotNull(peliculas.getOrNull(i), series.getOrNull(i)) }
        return alternados.map { it.name.trim() }.filter { it.isNotEmpty() }
            .distinctBy(::normal)
            .sortedByDescending { parecido(normal(it), t) }
            .take(maximo)
    }

    /** Minúsculas, sin tildes y con los espacios de uno en uno. */
    private fun normal(s: String) = java.text.Normalizer.normalize(s.lowercase(), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").trim().replace(Regex("\\s+"), " ")

    /** 3 si es lo escrito, 2 si empieza por ello, 1 si alguna palabra empieza por ello y 0 si no. */
    private fun parecido(nombre: String, texto: String): Int = when {
        nombre == texto -> 3
        nombre.startsWith(texto) -> 2
        nombre.split(Regex("[^\\p{L}\\p{N}]+")).any { it.startsWith(texto) } -> 1
        else -> 0
    }
}

data class EstadoBusqueda(
    val texto: String = "",
    /** El texto al que responde lo que se enseña: va por detrás de [texto] mientras llega lo nuevo. */
    val respondido: String = "",
    /** Lo último que llegó de cada búsqueda. */
    val peliculas: List<MetaPreview> = emptyList(),
    val series: List<MetaPreview> = emptyList(),
    val grupos: List<Resultados.Grupo> = emptyList(),
) {
    /** Lo escrito ya tiene respuesta y no hay nada: solo entonces se dice «Sin resultados». */
    val sinResultados: Boolean get() = texto.isNotBlank() && respondido == texto && grupos.isEmpty()
}

/**
 * La búsqueda mientras se escribe: espera [espera] ms entre pulsaciones, pide películas y series a la vez y enseña
 * las dos respuestas juntas, cuando han llegado las dos (si no, las filas bailarían: una sección nueva y la otra aún
 * de lo anterior). Mientras tanto se mantiene lo que había.
 *
 * - Una respuesta de un texto anterior nunca pisa a la del actual (cada búsqueda lleva su turno).
 * - [buscar] devuelve null si falla (TMDB caído, límite de peticiones): se reintenta una vez y, si sigue fallando,
 *   esa búsqueda se queda con lo que tenía. Una sección solo desaparece si su búsqueda responde que no hay nada.
 * - Con [cache], lo ya buscado hace poco sale de ella y dos búsquedas iguales a la vez preguntan una sola vez
 *   ([CacheCorta], idea de NuvioTV Lite). El idioma del contenido va en la clave.
 * - Al cambiar el idioma del contenido ([enContenido]) lo que había se quita y lo escrito se busca otra vez.
 */
class MotorBusqueda(
    private val ambito: CoroutineScope,
    private val buscar: suspend (series: Boolean, texto: String, contenido: RegionContenido) -> List<MetaPreview>?,
    private val espera: Long = 300,
    private val reintento: Long = 600,
    private val cache: CacheCorta<Pair<Boolean, String>, List<MetaPreview>>? = null,
    private var contenido: RegionContenido = RegionContenido.CASTELLANO,
) {
    private val _estado = MutableStateFlow(EstadoBusqueda())
    val estado: StateFlow<EstadoBusqueda> = _estado.asStateFlow()
    private var trabajo: Job? = null
    private var turno = 0L

    fun escribir(texto: String) {
        if (texto == _estado.value.texto) return
        val mio = ++turno
        trabajo?.cancel()
        if (texto.isBlank()) {
            _estado.value = EstadoBusqueda(texto = texto)
            return
        }
        _estado.update { it.copy(texto = texto) }
        lanzar(texto, mio)
    }

    /** Lo escrito se queda y se busca en [nuevo]; ni lo que se enseñaba ni lo que venga de camino valen ya. */
    fun enContenido(nuevo: RegionContenido) {
        if (nuevo == contenido) return
        contenido = nuevo
        val mio = ++turno
        trabajo?.cancel()
        val texto = _estado.value.texto
        _estado.value = EstadoBusqueda(texto = texto)
        if (texto.isNotBlank()) lanzar(texto, mio)
    }

    private fun lanzar(texto: String, mio: Long) {
        val en = contenido
        trabajo = ambito.launch {
            delay(espera)
            val consulta = texto.trim()
            val (peliculas, series) = coroutineScope {
                val p = async { intentar(false, consulta, en) }
                val s = async { intentar(true, consulta, en) }
                p.await() to s.await()
            }
            _estado.update { e -> if (mio != turno) e else combinar(e, texto, peliculas, series) }
        }
    }

    private suspend fun intentar(series: Boolean, consulta: String, en: RegionContenido): List<MetaPreview>? =
        pedir(series, consulta, en) ?: run { delay(reintento); pedir(series, consulta, en) }

    private suspend fun pedir(series: Boolean, consulta: String, en: RegionContenido): List<MetaPreview>? = try {
        val c = cache
        // El sufijo lleva mayúsculas y lo escrito no, así que nunca se confunde con un texto.
        if (c != null) c.obtener(series to consulta.lowercase() + en.enClave) { buscar(series, consulta, en) } else buscar(series, consulta, en)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    companion object {
        /** La de la búsqueda de la app: compartida entre visitas al buscador, 40 textos durante 5 minutos. */
        val CACHE_BUSQUEDA = CacheCorta<Pair<Boolean, String>, List<MetaPreview>>()

        /** El estado con las respuestas de [texto]; la que falló (null) se queda con lo que había. */
        fun combinar(e: EstadoBusqueda, texto: String, peliculas: List<MetaPreview>?, series: List<MetaPreview>?): EstadoBusqueda {
            if (peliculas == null && series == null) return e
            val p = peliculas ?: e.peliculas
            val s = series ?: e.series
            return e.copy(respondido = texto, peliculas = p, series = s, grupos = Resultados.agrupar(p, s))
        }
    }
}
