package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.textos.Frases
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reglas y pesos del selector, los mismos para cualquier aparato (4K con Dolby Vision; `CapacidadesAparato` los
 * ajusta a lo que decodifica de verdad) y la regla de no bajar de 1080p.
 */
data class Preferencias(
    val altoMinimo: Int = 1080,
    /**
     * Lo que el aparato decodifica: por encima de [altoMaximo], o en Dolby Vision sin [dolbyVision], el enlace
     * no se elige solo mientras haya otro en castellano que sí pueda; si no lo hay, se intenta igual.
     */
    val altoMaximo: Int = 2160,
    val dolbyVision: Boolean = true,
    /** Techo de bitrate medio (tamaño ÷ duración) para un Wi-Fi normal en 4K; por encima no se elige solo. */
    val mbpsMaximo: Double = 80.0,
    /** Orígenes que suman [puntosOrigenConfianza] (lista configurable, OrigenesLocales). */
    val origenesConfianza: Set<String> = OrigenesLocales.confianza.toSet(),
    val puntosAlto: Map<Int, Int> = mapOf(2160 to 400, 1080 to 200),
    /**
     * Regla común con el móvil y Windows: Dolby Vision a 30 puntos de HDR10,
     * para que una diferencia de sonido sola (25 como mucho) no le dé la vuelta.
     */
    val puntosHdr: Map<Hdr, Int> = mapOf(Hdr.DV to 80, Hdr.HDR10_PLUS to 60, Hdr.HDR10 to 50, Hdr.SDR to 0),
    /**
     * El multicanal gana a lo estéreo, sin dar ventaja a un formato por una barra de sonido concreta, y lo más pesado
     * (TrueHD, DTS-HD) algo menos, porque no todos los aparatos lo pasan.
     */
    val puntosAudio: Map<Audio?, Int> = mapOf(
        Audio.AC3 to 30, Audio.DTS to 30, Audio.EAC3 to 30, Audio.TRUEHD to 20, Audio.DTSHD to 20,
        Audio.AAC to 10, Audio.OTRO to 5, null to 15,
    ),
    val puntosTipo: Map<Tipo, Int> = mapOf(
        Tipo.WEBDL to 25, Tipo.REMUX to 20, Tipo.BLURAY to 20, Tipo.MICRO to 10, Tipo.RIP to 5,
        Tipo.HDTV to 0, Tipo.DESCONOCIDO to 5,
    ),
    // Lo que suma el idioma que se busca. Mayor que cualquier diferencia de HDR + audio + tipo (máx. 135) y menor que la de resolución (200):
    // a igual resolución manda la certeza del castellano; un 4K probable sigue ganando a un 1080p seguro. En Máxima, antes que
    // todo eso y después de la resolución, va lo que no se ha vuelto a comprimir (sinRecomprimir).
    val puntosCastellanoSeguro: Int = 150,
    val puntosOrigenConfianza: Int = 15,
    /** Ajustes › Configuración avanzada › «Calidad automática»: con Máxima no cuenta [mbpsMaximo]. */
    val calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    /** El sonido sin pérdida (TrueHD, DTS-HD) que el aparato saca sin convertir por donde suena ahora. Solo cuenta en Máxima. */
    val audioSinPerdida: Set<Audio> = emptySet(),
    /** Ajustes › Configuración avanzada › «Audio del anime». */
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    /** Cómo se quiere ver el contenido: qué idioma se busca en los enlaces. */
    val contenido: IdiomaContenido = IdiomaContenido.CASTELLANO,
    /** El de los subtítulos en versión original, que es el de la aplicación. Va aquí para que lo recordado de uno no valga para otro. */
    val idiomaSubtitulos: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO,
) {
    /** Los [origenesConfianza] que cuentan para el idioma que se busca. */
    val origenesQueSuman: Set<String> get() = if (contenido.reglas.cuentaOrigenes) origenesConfianza else emptySet()

    private val maxima: Boolean get() = calidad == CalidadAutomatica.MAXIMA

    /**
     * En Máxima, a igual resolución y antes que los puntos, el remux (2) va por delante del Blu-ray entero (1), que pesa más por lo que
     * no se ve, y los dos por delante de cualquier copia vuelta a comprimir (0), sea cual sea su imagen, su sonido o su origen.
     * En Equilibrada no hay puestos: siempre 0.
     */
    fun puestoDeCopia(q: Calidad, minutos: Int?): Int = when {
        !maxima || !sinRecomprimir(q, minutos) -> 0
        q.tipo == Tipo.REMUX -> 2
        else -> 1
    }

    /**
     * Si [q] es un remux o un Blu-ray entero. «BluRay» lo dicen también las copias vueltas a comprimir: el entero se conoce por lo que
     * pesa por minuto, así que sin tamaño o sin saber los [minutos] que dura no se da por entero, ni si dice con qué se volvió a
     * comprimir. Un remux se cree, salvo que pese tan poco que no pueda serlo.
     */
    fun sinRecomprimir(q: Calidad, minutos: Int?): Boolean {
        val mbps = mbpsMedios(q.bytes, minutos)
        val en4k = (q.alto ?: 0) >= 2160
        return when (q.tipo) {
            Tipo.REMUX -> mbps == null || mbps >= if (en4k) MBPS_REMUX_4K else MBPS_REMUX
            Tipo.BLURAY -> !q.recodificada && mbps != null && mbps >= if (en4k) MBPS_DISCO_4K else MBPS_DISCO
            else -> false
        }
    }

    /**
     * Lo que suma el sonido [audio] en una copia de tipo [tipo]. En Máxima, el que va sin pérdida pasa delante si está en
     * [audioSinPerdida]. Un remux que no dice su sonido cuenta como uno sin pérdida que no se admite, para que callarlo no dé
     * ventaja sobre decirlo, y el TrueHD de un WEB-DL es un «Atmos» a secas, que ahí va en E-AC-3.
     */
    fun puntosDeSonido(audio: Audio?, tipo: Tipo): Int = when {
        !maxima -> puntosAudio[audio] ?: 0
        audio == Audio.TRUEHD && tipo == Tipo.WEBDL -> puntosAudio[Audio.EAC3] ?: 0
        audio in audioSinPerdida -> SIN_PERDIDA_EN_MAXIMA
        audio == null && tipo == Tipo.REMUX -> puntosAudio[Audio.TRUEHD] ?: 0
        else -> puntosAudio[audio] ?: 0
    }

    private companion object {
        // Lo que pesa de media un disco sin tocar; una copia vuelta a comprimir se queda bastante por debajo.
        const val MBPS_DISCO_4K = 50.0
        const val MBPS_DISCO = 25.0
        // Por debajo no hay remux: los que lo dicen con menos son falsos o están vueltos a comprimir.
        const val MBPS_REMUX_4K = 15.0
        const val MBPS_REMUX = 8.0
        const val SIN_PERDIDA_EN_MAXIMA = 34
    }
}

/** Bitrate medio en Mbps de un fichero de [bytes] que dura [minutos], o null si falta uno de los dos. */
internal fun mbpsMedios(bytes: Long?, minutos: Int?): Double? {
    if (bytes == null || minutos == null || minutos <= 0) return null
    return bytes * 8.0 / (minutos * 60.0) / 1e6
}

/** Ajustes › Configuración avanzada › «Audio del anime» (regla común sección 3). Mismo nombre en las tres apps. */
enum class AudioDelAnime {
    /** De fábrica: japonés con subtítulos; los doblajes, solo eligiéndolos en la lista. */
    JAPONES,

    /** Primero lo doblado al idioma que se busca; si no hay, japonés con subtítulos. El nombre va guardado en los ajustes. */
    CASTELLANO;

    val nombre: String
        get() = when (this) {
            JAPONES -> Frases.pistas.japones
            CASTELLANO -> Frases.contenido.animeDoblado
        }

    val ayuda: String
        get() = when (this) {
            JAPONES -> Frases.contenido.ayudaAnimeJapones
            CASTELLANO -> Frases.contenido.ayudaAnimeDoblado
        }

    companion object {
        /** Lo guardado; cualquier otra cosa (o nada), Japonés. */
        fun de(nombre: String?): AudioDelAnime = entries.firstOrNull { it.name == nombre } ?: JAPONES
    }
}

/** Ajustes › Configuración avanzada › «Calidad automática». Mismo nombre y textos en la tele, el móvil y Windows. */
enum class CalidadAutomatica {
    /** De fábrica: lo que pasa del tope de peso del aparato queda de reserva. */
    EQUILIBRADA,

    /** Sin tope de peso; siguen los techos de resolución y Dolby Vision. Gana siempre el remux y, a puntos iguales, la de más tamaño. */
    MAXIMA;

    val nombre: String
        get() = when (this) {
            EQUILIBRADA -> Frases.fuentes.calidadEquilibrada
            MAXIMA -> Frases.fuentes.calidadMaxima
        }

    val ayuda: String
        get() = when (this) {
            EQUILIBRADA -> Frases.fuentes.ayudaEquilibrada
            MAXIMA -> Frases.fuentes.ayudaMaxima
        }

    companion object {
        /** Lo guardado; cualquier otra cosa (o nada), Equilibrada. */
        fun de(nombre: String?): CalidadAutomatica = entries.firstOrNull { it.name == nombre } ?: EQUILIBRADA
    }
}

/**
 * Las preferencias del aparato en el que corre la app. Por defecto, las de la tele (4K y Dolby Vision); al
 * arrancar, `CapacidadesAparato` las ajusta a lo que decodifica de verdad.
 */
object PreferenciasAparato {
    @Volatile
    private var aparato: Preferencias = para(altoMaximo = 2160, dolbyVision = true)

    @Volatile
    private var calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA

    @Volatile
    private var audioSinPerdida: Set<Audio> = emptySet()

    @Volatile
    private var audioAnime: AudioDelAnime = AudioDelAnime.JAPONES

    /** El idioma en el que se ve el contenido, para lo que no recibe unas [Preferencias]. */
    @Volatile
    var contenido: IdiomaContenido = IdiomaContenido.CASTELLANO
        private set

    /** De dónde salen los datos de lo que se ve. Se pone a la vez que [contenido]. */
    @Volatile
    var region: RegionContenido = RegionContenido.CASTELLANO
        private set

    /** En qué idioma van los subtítulos en versión original: el de la aplicación. En castellano y en latino los dice el contenido. */
    @Volatile
    var idiomaSubtitulos: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO
        private set

    /** Lo que decodifica el aparato, con la «Calidad automática», el «Audio del anime» y el idioma del contenido elegidos. */
    val actual: Preferencias get() = combinar(aparato, calidad, audioSinPerdida).copy(audioAnime = audioAnime, contenido = contenido, idiomaSubtitulos = idiomaSubtitulos)

    /** Lo mismo que [actual] para una búsqueda que empezó con [contenido], aunque el ajuste haya cambiado después. */
    fun con(contenido: IdiomaContenido): Preferencias = actual.copy(contenido = contenido)

    /** [aparato] con el ajuste [calidad]: los techos del aparato no cambian. El [sonido] sin pérdida, solo en Máxima. */
    fun combinar(aparato: Preferencias, calidad: CalidadAutomatica, sonido: Set<Audio> = emptySet()): Preferencias =
        aparato.copy(calidad = calidad, audioSinPerdida = if (calidad == CalidadAutomatica.MAXIMA) sonido else emptySet())

    /** Lo pone al día [CapacidadesAparato] cada vez que cambia por dónde suena. */
    fun fijarAudioSinPerdida(a: Set<Audio>) {
        audioSinPerdida = a
    }

    /** Lo pone al día `NuvioApplication` con lo guardado en Ajustes. */
    fun fijarAudioAnime(a: AudioDelAnime) {
        audioAnime = a
    }

    /** Lo pone al día [CambioDeContenido] con lo guardado. */
    fun fijarContenido(c: IdiomaContenido, r: RegionContenido = RegionContenido.de(c, IdiomaAplicacion.CASTELLANO)) {
        contenido = c
        region = r
        Frases.fijarContenido(c, r)
    }

    /** Lo pone al día `IdiomaEnUso` con el idioma de la aplicación. */
    fun fijarIdiomaSubtitulos(i: IdiomaAplicacion) {
        idiomaSubtitulos = i
    }

    /** Mientras se lee lo guardado al abrir la app; null si no se está leyendo. */
    @Volatile
    private var lectura: CompletableDeferred<Unit>? = null

    /** [contenido] ya es el guardado. */
    val contenidoSabido: Boolean get() = lectura == null

    /** Al abrir la app, antes de que nadie pueda elegir un enlace: [contenido] aún no es el guardado. */
    fun leyendoContenido() {
        lectura = CompletableDeferred()
    }

    /** Se ha leído, o no se ha podido y se sigue en castellano. */
    fun contenidoLeido() {
        lectura?.complete(Unit)
        lectura = null
    }

    /**
     * Espera a que [contenido] sea el guardado, para que lo primero que se elija al abrir la app sea del idioma que toca. Lo
     * normal es que ya esté leído y no espere nada; si el disco se atasca, sigue.
     */
    suspend fun esperarContenido() {
        val l = lectura ?: return
        withTimeoutOrNull(ESPERA_CONTENIDO_MS) { l.await() }
    }

    /** Lo más que se espera a leer lo guardado al abrir la app. */
    internal const val ESPERA_CONTENIDO_MS = 3_000L

    /**
     * Lo que corresponde a un aparato que decodifica hasta [altoMaximo] (con o sin Dolby Vision). Un aparato de
     * 1080p, como un Fire TV Stick HD, va con un techo de bitrate más bajo: su Wi-Fi da menos.
     */
    fun para(altoMaximo: Int, dolbyVision: Boolean): Preferencias {
        val base = Preferencias()
        return if (altoMaximo >= 2160 && dolbyVision) base else base.copy(
            altoMaximo = altoMaximo, dolbyVision = dolbyVision,
            mbpsMaximo = if (altoMaximo >= 2160) base.mbpsMaximo else 30.0,
        )
    }

    fun fijar(p: Preferencias) {
        aparato = p
    }

    /** Lo pone al día `NuvioApplication` con lo guardado en Ajustes. */
    fun fijarCalidad(c: CalidadAutomatica) {
        calidad = c
    }
}
