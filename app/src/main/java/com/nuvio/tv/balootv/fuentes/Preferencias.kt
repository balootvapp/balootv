package com.nuvio.tv.balootv.fuentes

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
    // Mayor que cualquier diferencia de HDR + audio + tipo (máx. 135) y menor que la de resolución (200):
    // a igual resolución manda la certeza del castellano; un 4K probable sigue ganando a un 1080p seguro.
    val puntosCastellanoSeguro: Int = 150,
    val puntosOrigenConfianza: Int = 15,
    /** Ajustes › Configuración avanzada › «Calidad automática»: con Máxima no cuenta [mbpsMaximo]. */
    val calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    /** Ajustes › Configuración avanzada › «Audio del anime». */
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
)

/** Ajustes › Configuración avanzada › «Audio del anime» (regla común sección 3). Mismo nombre en las tres apps. */
enum class AudioDelAnime(val nombre: String, val ayuda: String) {
    /** De fábrica: japonés con subtítulos en castellano; los doblajes, solo eligiéndolos en la lista. */
    JAPONES("Japonés", "Con subtítulos en castellano"),

    /** Primero lo que trae audio castellano; si no hay, japonés con subtítulos. */
    CASTELLANO("Castellano", "Doblado si hay doblaje y, si no, en japonés con subtítulos");

    companion object {
        /** Lo guardado; cualquier otra cosa (o nada), Japonés. */
        fun de(nombre: String?): AudioDelAnime = entries.firstOrNull { it.name == nombre } ?: JAPONES
    }
}

/** Ajustes › Configuración avanzada › «Calidad automática». Mismo nombre y textos en la tele, el móvil y Windows. */
enum class CalidadAutomatica(val nombre: String, val ayuda: String) {
    /** De fábrica: lo que pasa del tope de peso del aparato queda de reserva. */
    EQUILIBRADA("Equilibrada", "Buena calidad sin archivos muy grandes"),

    /** Sin tope de peso; siguen los techos de resolución y Dolby Vision. A puntos iguales gana la de más tamaño. */
    MAXIMA("Máxima", "La mejor calidad que admite este dispositivo. Necesita una buena conexión");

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
    private var audioAnime: AudioDelAnime = AudioDelAnime.JAPONES

    /** Lo que decodifica el aparato, con la «Calidad automática» y el «Audio del anime» elegidos. */
    val actual: Preferencias get() = combinar(aparato, calidad).copy(audioAnime = audioAnime)

    /** [aparato] con el ajuste [calidad]: los techos del aparato no cambian. */
    fun combinar(aparato: Preferencias, calidad: CalidadAutomatica): Preferencias = aparato.copy(calidad = calidad)

    /** Lo pone al día `NuvioApplication` con lo guardado en Ajustes. */
    fun fijarAudioAnime(a: AudioDelAnime) {
        audioAnime = a
    }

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
