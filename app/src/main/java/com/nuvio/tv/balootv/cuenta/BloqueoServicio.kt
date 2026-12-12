package com.nuvio.tv.balootv.cuenta

import java.util.concurrent.ConcurrentHashMap

/**
 * AllDebrid bloquea la clave la primera vez que la usa el servidor de cada fuente (`AUTH_BLOCKED`, «You are logging
 * from a new location, device or app»), hasta que el usuario pulsa el enlace del correo que le manda. Mientras tanto
 * una fuente contesta a la lista con un error que lleva `AUTH_BLOCKED` en el cuerpo, y otras dan la lista bien pero
 * cada enlace acaba en un vídeo de aviso (`blocked_access…mp4`).
 *
 * Aquí se reconoce y se recuerda qué fuentes han contestado con el bloqueo en su última respuesta (global como
 * `ServiciosDeEnlaces`: lo apunta el repositorio heredado de enlaces y lo leen las pantallas).
 */
object BloqueoServicio {

    /** Lo que se le dice al usuario, en la tele y en el reproductor. Uno solo. */
    const val AVISO = "AllDebrid te ha mandado un correo para autorizar el acceso. Ábrelo, pulsa el enlace y vuelve a probar."

    const val TITULO = "AllDebrid pide permiso"

    /** Al vincular AllDebrid: pasa siempre la primera vez con cada fuente. */
    const val AL_VINCULAR = "La primera vez que una fuente use tu clave, AllDebrid te mandará un correo para autorizarla: " +
        "ábrelo y pulsa el enlace."

    /**
     * Qué dice la dirección final de un enlace: [BLOQUEO] (AllDebrid pide autorizar por correo), [PREPARANDO] (el
     * servicio aún está bajando el vídeo o no lo ha podido bajar todavía; suele estar listo en un minuto) o [FALLO]
     * (cualquier otro aviso: ese enlace no sirve).
     */
    enum class Aviso { BLOQUEO, PREPARANDO, FALLO }

    /** Texto cuando no queda otro enlace y el que había aún no está listo. Va con el botón Reintentar. */
    const val PREPARANDO = "Tu servicio aún no tiene listo este vídeo. Suele tardar un minuto: pulsa Reintentar."

    private val CODIGO_BLOQUEO = Regex("""\bAUTH_BLOCKED\b""")

    /**
     * Los vídeos de aviso de las fuentes, comprobados el 07-12-2026:
     * vídeos cortos (18-960 KB) que la fuente pone en lugar de la película. Uno redirige a `/v0/store/_/static/<nombre>.mp4`
     * (todo lo de esa carpeta es un aviso, también `200.mp4`); los otros, a `/videos/<nombre>.mp4` con nombres que dicen
     * qué pasa.
     */
    private val VIDEO_BLOQUEO = Regex("""/blocked_access[^/]*\.mp4$""", RegexOption.IGNORE_CASE)
    private val VIDEO_PREPARANDO = Regex(
        """/(v0/store/_/static|videos?)/(download_failed|downloading)[^/]*\.mp4$""",
        RegexOption.IGNORE_CASE,
    )
    private val VIDEO_FALLO = Regex(
        """/v0/store/_/static/[^/]+\.mp4$|/videos?/(failed|error|limits_exceeded)_[^/]*\.mp4$|/error_unexpected[^/]*\.mp4$""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * Cualquier otro de `/videos/` con nombre de aviso: palabras en minúsculas unidas por guiones bajos, sin cifras salvo
     * una versión final (`inactive_torrent.mp4`, «Torrent inactivo», visto el 07-12-2026; `algo_v2.mp4`). Una película se
     * llama como su fichero (`Pelicula.2024.1080p.mp4`, `the_movie_2024.mp4`), con mayúsculas, puntos o el año, así que no
     * entra.
     */
    private val VIDEO_AVISO_GENERICO = Regex("""/videos?/[a-z]+(_[a-z]+)+(_v\d+)?\.mp4$""")

    /** El cuerpo de una respuesta de error de una fuente dice que AllDebrid ha bloqueado la clave. */
    fun esBloqueo(cuerpo: String?): Boolean = cuerpo != null && CODIGO_BLOQUEO.containsMatchIn(cuerpo)

    /** Si [url] (la dirección a la que acabó llevando un enlace) es un vídeo de aviso en vez de la película. */
    fun aviso(url: String?): Aviso? {
        val camino = url?.substringBefore('?')?.substringBefore('#') ?: return null
        return when {
            VIDEO_BLOQUEO.containsMatchIn(camino) -> Aviso.BLOQUEO
            VIDEO_PREPARANDO.containsMatchIn(camino) -> Aviso.PREPARANDO
            VIDEO_AVISO_GENERICO.containsMatchIn(camino) -> Aviso.FALLO
            VIDEO_FALLO.containsMatchIn(camino) -> Aviso.FALLO
            else -> null
        }
    }

    private val bloqueadas = ConcurrentHashMap.newKeySet<String>()

    /** La fuente [addon] ha contestado; [cuerpoError] es el cuerpo si fue un error, null si contestó bien. */
    fun anotar(addon: String, cuerpoError: String?) {
        if (esBloqueo(cuerpoError)) bloqueadas += addon else bloqueadas -= addon
    }

    /** Las fuentes que en su última respuesta dijeron que AllDebrid ha bloqueado la clave. */
    fun bloqueadas(): Set<String> = bloqueadas.toSet()

    /** ¿Alguna de [caidas] (las fuentes que han fallado en esta búsqueda) está bloqueada? Las de otras búsquedas no cuentan. */
    fun entre(caidas: Collection<String>): Boolean = caidas.any { it in bloqueadas }

    /** Solo para las pruebas. */
    internal fun olvidar() = bloqueadas.clear()
}
