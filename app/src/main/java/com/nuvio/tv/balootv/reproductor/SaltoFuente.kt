package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.fuentes.Candidato
import com.nuvio.tv.balootv.fuentes.Eleccion
import com.nuvio.tv.balootv.fuentes.MapaServicios
import com.nuvio.tv.balootv.fuentes.Peticion
import com.nuvio.tv.balootv.fuentes.Preferencias
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.Puntuado
import com.nuvio.tv.balootv.fuentes.SelectorBalooTV
import com.nuvio.tv.balootv.fuentes.ServiciosDeEnlaces
import com.nuvio.tv.balootv.fuentes.comoPalabras

/**
 * Si un enlace falla al abrir o se corta al principio, se pasa solo al siguiente bueno en vez de devolver a la
 * lista. "Al principio" son los primeros minutos de esta sesión; más tarde se reintenta como
 * siempre. Como mucho tres saltos seguidos y un minuto probando, para no encadenar fuentes rotas sin fin.
 *
 * Con varios servicios: primero el siguiente del mismo servicio; con [FALLOS_POR_SERVICIO] fallos en
 * uno (o sin más enlaces buenos en él), el siguiente servicio, donde el mismo fichero sí vale. Un fallo de la cuenta
 * salta el servicio entero a la primera. Sin red no se salta: otro enlace tampoco cargaría.
 */
object SaltoFuente {
    const val MAX_SALTOS = 3
    const val PRINCIPIO_MS = 180_000L
    const val SIN_IMAGEN_MS = 20_000L
    /** Desde el primer fallo: con 3 saltos de hasta 20 s cada uno ya se llega al minuto. */
    const val TOPE_PROBANDO_MS = 60_000L
    /** Fallos en un servicio antes de pasar al siguiente aunque le queden enlaces: así cabe un salto de servicio. */
    const val FALLOS_POR_SERVICIO = 2

    enum class Fallo { FUENTE, CUENTA, SIN_RED }

    /** Respuestas del servicio que dicen que la cuenta no sirve: clave rechazada, sin pagar, bloqueada o de más. */
    private val DE_CUENTA = setOf(401, 402, 403, 429)

    /** Qué ha fallado, con el código HTTP de la respuesta (si lo hubo) y si el aparato tiene red. */
    fun fallo(codigoHttp: Int?, hayRed: Boolean): Fallo = when {
        !hayRed -> Fallo.SIN_RED
        codigoHttp in DE_CUENTA -> Fallo.CUENTA
        else -> Fallo.FUENTE
    }

    /** [probandoMs]: lo que va desde el primer salto de esta tanda (0 si es el primero). */
    fun debeSaltar(
        reproducidoEnSesionMs: Long,
        saltosHechos: Int,
        modoBalooTV: Boolean,
        probandoMs: Long = 0L,
        fallo: Fallo = Fallo.FUENTE,
    ): Boolean =
        modoBalooTV && fallo != Fallo.SIN_RED && saltosHechos < MAX_SALTOS && reproducidoEnSesionMs < PRINCIPIO_MS &&
            probandoMs < TOPE_PROBANDO_MS

    /** `PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED`: el reproductor no reconoce el formato del fichero. */
    const val ERROR_FORMATO_NO_RECONOCIDO = 3003

    /**
     * Un formato que no se reconoce al abrir viene del propio fichero: reintentar el mismo enlace solo retrasa el salto
     * (idea de ARVIO, commit dbe561b2, escrita aparte). Antes se prueba, como siempre, a leer de nuevo el formato.
     */
    fun saltarSinReintentar(codigoError: Int, primeraImagen: Boolean): Boolean =
        !primeraImagen && codigoError == ERROR_FORMATO_NO_RECONOCIDO

    /**
     * Si todo lo que ha fallado en esta tanda ([fallidas] y [actual], el que suena) contestó con algo que no era el
     * vídeo ([sinVideo]): con uno solo que fallara por otra cosa, no se puede decir eso.
     */
    fun todosSinVideo(actual: String, fallidas: Set<String>, sinVideo: Set<String>): Boolean =
        actual in sinVideo && sinVideo.containsAll(fallidas)

    /** El servicio del enlace de [url] entre [candidatos]; null si no es de ninguno o no está. */
    fun servicioDe(candidatos: List<Candidato>, url: String?): Servicio? =
        candidatos.firstOrNull { url != null && it.stream?.url == url }?.servicio

    /**
     * La mejor elegible (en el idioma de [pref], ≥ mínimo, en caché) que no esté entre las URLs que ya han fallado, ni sea de un
     * servicio caído, ni el mismo fichero en el mismo servicio que uno que falló: si un .mkv no da imagen por un
     * camino, tampoco por otro del mismo servicio; en otro servicio sí puede.
     */
    fun siguiente(
        candidatos: List<Candidato>,
        p: Peticion,
        fallidas: Set<String>,
        serviciosCaidos: Set<Servicio> = emptySet(),
        servicios: MapaServicios = ServiciosDeEnlaces.actual,
        pref: Preferencias = PreferenciasAparato.actual,
    ): Puntuado? {
        val fallidos = candidatos.filter { it.stream?.url in fallidas }
        val ficherosFallidos = fallidos.mapNotNull { c -> fichero(c)?.let { c.servicio to it } }.toSet()
        val quedan = candidatos.filter { c ->
            c.stream?.url !in fallidas && (c.servicio == null || c.servicio !in serviciosCaidos) &&
                fichero(c)?.let { (c.servicio to it) in ficherosFallidos } != true
        }
        val agotados = fallidos.distinctBy { it.stream?.url }.groupingBy { it.servicio }.eachCount()
            .filterValues { it >= FALLOS_POR_SERVICIO }.keys
        fun mejor(lista: List<Candidato>) = (SelectorBalooTV.elegir(lista, p, pref, servicios = servicios) as? Eleccion.Elegido)?.mejor
        // Si fuera del servicio agotado no hay nada, se sigue con lo que le quede (con un solo servicio, como antes).
        return mejor(quedan.filter { it.servicio !in agotados }) ?: mejor(quedan)
    }

    private val EXTENSION_VIDEO = Regex("""\.(mkv|mp4|avi|m2ts|ts)$""", RegexOption.IGNORE_CASE)

    /** Nombre del fichero de vídeo, del addon o del final de la URL, para reconocerlo venga de donde venga. */
    private fun fichero(c: Candidato): String? {
        val stream = c.stream ?: return null
        val nombre = stream.behaviorHints?.filename
            ?: stream.url?.substringBefore('?')?.substringAfterLast('/')
                ?.let { runCatching { java.net.URLDecoder.decode(it.replace("+", "%2B"), "UTF-8") }.getOrNull() }
                ?.takeIf { EXTENSION_VIDEO.containsMatchIn(it) }
        return nombre?.let(::comoPalabras)?.takeIf { it.length >= 8 }
    }
}
