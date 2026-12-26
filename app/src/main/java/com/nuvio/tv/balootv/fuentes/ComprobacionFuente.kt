package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.streams.supportsStreamResource
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.domain.model.Stream

/** Lo que pasa con cada dirección que el usuario intenta añadir como fuente. */
sealed interface Comprobacion {
    /** Queda guardada: en uso ([Valida]) o esperando a su servicio ([Guardada]). */
    val aceptada: Boolean get() = this is Valida || this is Guardada || this is Subtitulos

    /** Responde y ofrece enlaces: se añade. */
    data class Valida(val nombre: String) : Comprobacion
    /** Responde y no da enlaces, pero sí subtítulos: se añade como fuente de subtítulos. */
    data class Subtitulos(val nombre: String) : Comprobacion
    /** Es la única fuente de subtítulos que queda: no se quita hasta que haya otra. */
    data class UnicaDeSubtitulos(val nombre: String) : Comprobacion
    data object NoEsDireccion : Comprobacion
    data object Repetida : Comprobacion
    /** Lleva el marcador de [servicio] y no hay ninguna cuenta vinculada. */
    data class NecesitaClave(val servicio: Servicio) : Comprobacion
    /**
     * Está escrita para [pide], que no está activo, y no se puede pasar a los que sí lo están: se guarda sin
     * comprobar y se usará cuando se añada [pide].
     */
    data class Guardada(val pide: Servicio) : Comprobacion
    data object NoResponde : Comprobacion
    data object NoEsAddon : Comprobacion
    /**
     * Es una fuente que se configura en su web (guarda allí la configuración y la clave del servicio) y se ha pegado
     * la dirección sin configurar: su manifiesto no trae enlaces y pide configuración.
     */
    data class SinConfigurar(val nombre: String) : Comprobacion
    /** Es un addon, pero de catálogos o fichas: no ofrece enlaces ni subtítulos. */
    data class SinEnlaces(val nombre: String) : Comprobacion
    /** Se pegó en la pantalla de las fuentes de subtítulos y no los da (de enlaces, catálogos o fichas): no entra. */
    data class SinSubtitulos(val nombre: String) : Comprobacion
    /** Se pegó en la pantalla de las fuentes de subtítulos y da enlaces (aunque traiga también subtítulos): va en Fuentes. */
    data class DeEnlaces(val nombre: String) : Comprobacion
    /**
     * Da enlaces, pero solo de torrent: sin la parte del servicio en la dirección la app no puede reproducirlos (no hay
     * motor de torrents). No se añade, para que nadie se quede con una app que «no reproduce» sin saber por qué.
     */
    /** [servicio] null: no hay ninguno vinculado. */
    data class SinServicio(val nombre: String, val servicio: Servicio?) : Comprobacion
}

/**
 * Las reglas para aceptar una fuente: que sea una dirección, que no esté ya, que responda y que sea un addon de
 * Stremio con enlaces (`stream` entre sus recursos) o con subtítulos (`subtitles`). Los de catálogos o fichas no
 * entran. La parte de red la hace `AddonRepository.fetchAddon`.
 */
object ComprobacionFuente {

    /** Los errores de Moshi al leer algo que no es un manifiesto (una página web, un JSON de otra cosa). */
    private val NO_ES_JSON = Regex("""json|path \$|expected |required value""", RegexOption.IGNORE_CASE)

    /**
     * La dirección del manifiesto a partir de lo que se pega: admite `stremio://`, con o sin `/manifest.json` y con
     * espacios alrededor. Null si no es una dirección web.
     */
    fun normalizar(texto: String): String? {
        var t = texto.trim()
        if (t.isEmpty() || t.any { it.isWhitespace() }) return null
        if (t.startsWith("stremio://", ignoreCase = true)) t = "https://" + t.substring("stremio://".length)
        if (!t.startsWith("https://", ignoreCase = true) && !t.startsWith("http://", ignoreCase = true)) return null
        val sinProtocolo = t.substringAfter("://")
        val host = sinProtocolo.substringBefore('/').substringBefore('?')
        if (host.isBlank() || '.' !in host && !host.startsWith("localhost")) return null
        val (camino, consulta) = t.indexOf('?').let { if (it < 0) t to "" else t.substring(0, it) to t.substring(it) }
        val base = camino.trimEnd('/').removeSuffix("/manifest.json")
        return "$base/manifest.json$consulta"
    }

    /**
     * Antes de ir a la red: dirección, sin ningún servicio para rellenarla, escrita para un servicio que no está y no
     * se adapta a los que hay, o repetida (todas sus fuentes ya instaladas).
     */
    fun antesDeLaRed(plantilla: String?, yaInstaladas: Set<String>, servicios: Servicios): Comprobacion? {
        if (plantilla == null) return Comprobacion.NoEsDireccion
        val pide = PlantillaFuente.pide(plantilla)
        val fuentes = InstaladorFuentes.fuentesPara(servicios, listOf(plantilla))
        return when {
            pide != null && !servicios.hayAlguno -> Comprobacion.NecesitaClave(pide)
            // Ni su servicio está activo ni se puede pasar a los que lo están.
            pide != null && fuentes.isEmpty() -> Comprobacion.Guardada(pide)
            fuentes.all { InstaladorFuentes.base(it.url) in yaInstaladas } -> Comprobacion.Repetida
            else -> null
        }
    }

    /** El veredicto con la respuesta del manifiesto. */
    fun juzgar(respuesta: NetworkResult<Addon>): Comprobacion = when (respuesta) {
        is NetworkResult.Success -> {
            val a = respuesta.data
            val nombre = a.displayName.ifBlank { a.name }.ifBlank { a.id }
            when {
                a.id.isNotBlank() && a.behaviorHints?.configurationRequired == true && a.resources.none { it.name == "stream" } ->
                    Comprobacion.SinConfigurar(nombre)
                a.id.isBlank() || a.resources.isEmpty() -> Comprobacion.NoEsAddon
                a.resources.none { it.name == "stream" } ->
                    if (a.resources.any { it.name == "subtitles" }) Comprobacion.Subtitulos(nombre) else Comprobacion.SinEnlaces(nombre)
                else -> Comprobacion.Valida(nombre)
            }
        }
        // Contesta, pero no con un manifiesto (una web normal, un 404) o con algo que no se entiende.
        is NetworkResult.Error -> if (respuesta.code != null && respuesta.code in 400..499) Comprobacion.NoEsAddon
            else if (respuesta.code == null && NO_ES_JSON.containsMatchIn(respuesta.message)) Comprobacion.NoEsAddon
            else Comprobacion.NoResponde
        NetworkResult.Loading -> Comprobacion.NoResponde
    }

    /**
     * El veredicto [c] en la pantalla de las fuentes de subtítulos: lo que no los declara no entra («X no da
     * subtítulos») y una fuente de enlaces, aunque también los dé, tampoco: se manda a Fuentes.
     */
    fun enSubtitulos(c: Comprobacion, addon: Addon?): Comprobacion = when {
        c is Comprobacion.SinEnlaces -> Comprobacion.SinSubtitulos(c.nombre)
        c is Comprobacion.Valida && addon?.resources?.any { it.name == "subtitles" } == true -> Comprobacion.DeEnlaces(c.nombre)
        c is Comprobacion.Valida -> Comprobacion.SinSubtitulos(c.nombre)
        else -> c
    }

    /** Identificadores de prueba (una película y un episodio) con los que se comprueba una fuente nueva. */
    private val SONDEOS = listOf("movie" to "tt0111161", "series" to "tt0903747:1:1")

    /**
     * Si hay que preguntar a la fuente qué enlaces da antes de aceptarla: solo cuando la dirección no lleva la clave
     * de ningún servicio (con `{torbox}` y compañía los enlaces ya pasan por el servicio). Devuelve el tipo y el identificador a preguntar, o
     * null si no hace falta o si la fuente no admite ninguno (entonces se acepta sin preguntar).
     */
    fun sondeo(plantilla: String, addon: Addon): Pair<String, String>? {
        if (PlantillaFuente.lleva(plantilla)) return null
        return SONDEOS.firstOrNull { (tipo, id) -> addon.supportsStreamResource(tipo, id) }
    }

    /**
     * Si los enlaces de una fuente son todos de torrent (sin dirección web que reproducir). Sin enlaces no se sabe:
     * cuenta como que sí sirve, mejor que rechazar una fuente buena.
     */
    fun soloTorrents(enlaces: List<Stream>): Boolean = enlaces.isNotEmpty() && enlaces.all { it.isTorrent() }

    /** El texto para la tele y la página del móvil. */
    fun texto(c: Comprobacion): String = when (c) {
        is Comprobacion.Valida -> "Añadida: ${c.nombre}"
        is Comprobacion.Subtitulos -> "Añadida como fuente de subtítulos: ${c.nombre}"
        is Comprobacion.UnicaDeSubtitulos -> "${c.nombre} es tu única fuente de subtítulos. Añade otra antes de quitarla"
        Comprobacion.NoEsDireccion -> "La dirección no es válida. Tiene que empezar por https://"
        Comprobacion.Repetida -> "Ya estaba añadida"
        is Comprobacion.NecesitaClave -> "Necesita un servicio. Vincula antes tu cuenta en Ajustes › Servicios"
        is Comprobacion.Guardada -> "Guardada. Se usará cuando vincules ${c.pide.nombre} en Ajustes › Servicios"
        Comprobacion.NoResponde -> "No responde. Comprueba la dirección o prueba más tarde"
        Comprobacion.NoEsAddon -> "La dirección no es de una fuente válida"
        is Comprobacion.SinConfigurar -> "${c.nombre} está sin configurar. Configúrala en su web y pega la dirección que te dé"
        is Comprobacion.SinEnlaces -> "${c.nombre} no ofrece enlaces ni subtítulos"
        is Comprobacion.SinSubtitulos -> "${c.nombre} no ofrece subtítulos"
        is Comprobacion.DeEnlaces -> "${c.nombre} es una fuente de enlaces. Añádela en Ajustes › Fuentes"
        is Comprobacion.SinServicio -> c.servicio?.let { s ->
            "${c.nombre} no está preparada para ${s.nombre}. Falta ${s.marcador} en la dirección"
        } ?: "${c.nombre} solo ofrece torrents. Falta en la dirección la parte de tu servicio ({torbox}, {realdebrid}, {premiumize} o {alldebrid})"
    }

    /** La dirección para enseñarla sin la clave: solo el sitio. */
    fun sitio(url: String): String = url.substringAfter("://").substringBefore('/').substringBefore('?')
}
