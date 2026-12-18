package com.nuvio.tv.balootv.reproductor

/** Un tramo del vídeo, en milisegundos: de [desdeMs] (incluido) a [hastaMs] (excluido). */
data class Tramo(val desdeMs: Long, val hastaMs: Long) {
    operator fun contains(posMs: Long): Boolean = posMs >= desdeMs && posMs < hastaMs
}

/** Lo que IntroDB sabe de un episodio o una película: intro, resumen, créditos y la escena tras ellos. */
data class Saltos(
    val intro: Tramo? = null,
    val resumen: Tramo? = null,
    val creditos: Tramo? = null,
    val escena: Tramo? = null,
) {
    companion object {
        val NINGUNO = Saltos()
    }
}

/** El botón de saltar que toca: su texto y a dónde lleva. Se ve mientras dura el tramo, de [desdeMs] a [hastaMs]. */
data class Salto(val tipo: Tipo, val desdeMs: Long, val hastaMs: Long) {
    enum class Tipo(val texto: String) {
        INTRO("Saltar intro"),
        RESUMEN("Saltar resumen"),
        CREDITOS("Saltar créditos"),
    }
}

/**
 * La regla común de saltos y final de vídeo, con sus diez casos de prueba. Sin Android: todo depende de la
 * posición, la duración real del vídeo ya cargado (`D`), los tramos de IntroDB y si TMDB dice que hay escena.
 */
object SaltosYFinal {

    /** Con menos de esto (o sin duración) no se aplica nada. */
    const val DURACION_MINIMA_MS = 120_000L

    /** Sin créditos de fiar, la cuenta de «Siguiente» empieza a 30 s del final. */
    const val CUENTA_SIN_CREDITOS_MS = 30_000L

    /** Lo que dura la cuenta de «Siguiente», en segundos. */
    const val CUENTA_S = 10

    /** Lo que se ve el botón de saltar antes de irse solo. */
    const val BOTON_VISIBLE_MS = 10_000L

    /** Los créditos de fiar empiezan después del 80 % del vídeo. */
    private const val CREDITOS_DESDE_FRACCION = 0.80

    /** Los créditos de fiar duran al menos esto. */
    private const val CREDITOS_MINIMO_MS = 15_000L

    /** Los créditos de fiar acaban a menos de esto del final; si no, hay algo detrás. */
    private const val CREDITOS_HUECO_MAXIMO_MS = 60_000L

    private fun duracionValida(duracionMs: Long): Boolean = duracionMs >= DURACION_MINIMA_MS

    /** El tramo de créditos recortado al vídeo, si pasa las dos primeras condiciones (empieza tarde y no es un suspiro). */
    private fun creditosValidos(creditos: Tramo?, duracionMs: Long): Tramo? {
        if (creditos == null || !duracionValida(duracionMs)) return null
        if (creditos.desdeMs < duracionMs * CREDITOS_DESDE_FRACCION || creditos.desdeMs >= duracionMs) return null
        val recortado = Tramo(creditos.desdeMs, creditos.hastaMs.coerceAtMost(duracionMs))
        if (recortado.hastaMs - recortado.desdeMs < CREDITOS_MINIMO_MS) return null
        return recortado
    }

    /** La escena poscréditos de IntroDB, si empieza dentro del vídeo y no antes que los créditos. */
    private fun escenaValida(saltos: Saltos, duracionMs: Long): Tramo? {
        val escena = saltos.escena ?: return null
        if (escena.desdeMs < 0 || escena.desdeMs >= duracionMs || escena.hastaMs <= escena.desdeMs) return null
        val creditos = saltos.creditos
        if (creditos != null && escena.desdeMs < creditos.desdeMs) return null
        return escena
    }

    /**
     * Los créditos son de fiar para adelantar el final: empiezan en el último 20 %, duran al menos 15 s y acaban a
     * menos de un minuto del final (o más allá, y se recortan ahí).
     */
    fun creditosDeFiar(creditos: Tramo?, duracionMs: Long): Boolean {
        val c = creditosValidos(creditos, duracionMs) ?: return false
        return c.hastaMs >= duracionMs - CREDITOS_HUECO_MAXIMO_MS
    }

    /** Créditos de fiar y sin escena conocida detrás: se puede adelantar el final a su inicio. */
    private fun creditosParaElFinal(saltos: Saltos, duracionMs: Long): Tramo? {
        if (!creditosDeFiar(saltos.creditos, duracionMs)) return null
        if (escenaValida(saltos, duracionMs) != null) return null
        return creditosValidos(saltos.creditos, duracionMs)
    }

    /**
     * Dónde empieza la cuenta de «Siguiente» de un episodio: en el inicio de unos créditos de fiar, o 30 s antes del
     * final. Con una escena poscréditos conocida, nunca antes de que acabe: empieza al acabar la escena, y si la escena
     * llega al final del vídeo no hay cuenta (el siguiente entra al terminar). Null si no hay cuenta.
     */
    fun inicioSiguienteMs(duracionMs: Long, saltos: Saltos): Long? {
        if (!duracionValida(duracionMs)) return null
        escenaValida(saltos, duracionMs)?.let { escena ->
            return escena.hastaMs.takeIf { it < duracionMs }
        }
        return creditosParaElFinal(saltos, duracionMs)?.desdeMs ?: (duracionMs - CUENTA_SIN_CREDITOS_MS)
    }

    /**
     * Dónde sale la pantalla de final de una película: en el inicio de unos créditos de fiar si nadie dice que hay
     * escena, o al terminar el vídeo. Nunca un porcentaje. Null si la duración no vale (entonces, solo al terminar).
     */
    fun inicioFinalPeliculaMs(duracionMs: Long, saltos: Saltos, escenaSegunTmdb: Boolean): Long? {
        if (!duracionValida(duracionMs)) return null
        if (escenaSegunTmdb) return duracionMs
        return creditosParaElFinal(saltos, duracionMs)?.desdeMs ?: duracionMs
    }

    /**
     * El botón de saltar que toca en [posMs], o null. Intro y resumen mientras duran; «Saltar créditos» solo cuando
     * los créditos no adelantan el final (hay vídeo detrás o una escena conocida) y lleva a la escena o al fin del tramo.
     */
    fun saltoEn(posMs: Long, duracionMs: Long, saltos: Saltos): Salto? {
        if (!duracionValida(duracionMs) || posMs < 0) return null
        val creditos = creditosValidos(saltos.creditos, duracionMs)
        tramoInicial(saltos.intro, duracionMs, creditos)?.let { if (posMs in it) return Salto(Salto.Tipo.INTRO, it.desdeMs, it.hastaMs) }
        tramoInicial(saltos.resumen, duracionMs, creditos)?.let { if (posMs in it) return Salto(Salto.Tipo.RESUMEN, it.desdeMs, it.hastaMs) }
        if (creditos == null) return null
        val escena = escenaValida(saltos, duracionMs)
        if (escena == null && creditosDeFiar(saltos.creditos, duracionMs)) return null
        // Con escena conocida, el botón lleva a ella aunque haya un hueco tras los créditos (caso D 1440 de la regla).
        val destino = escena?.desdeMs ?: creditos.hastaMs
        val tramo = Tramo(creditos.desdeMs, destino)
        if (tramo.hastaMs <= tramo.desdeMs || posMs !in tramo) return null
        return Salto(Salto.Tipo.CREDITOS, tramo.desdeMs, tramo.hastaMs)
    }

    /**
     * Solo los tramos que pueden dar algo con esta duración (anime): intro y resumen que se ofrecerían y créditos
     * que pasan las dos primeras condiciones. Con AniSkip, si no queda ninguno, «AniSkip no sabe» y se usa IntroDB.
     * Los tramos se devuelven tal cual (sin recortar): las reglas de arriba los vuelven a mirar al usarlos.
     */
    fun tramosUtiles(saltos: Saltos, duracionMs: Long): Saltos {
        if (!duracionValida(duracionMs)) return Saltos.NINGUNO
        val creditos = creditosValidos(saltos.creditos, duracionMs)
        return Saltos(
            intro = saltos.intro?.takeIf { tramoInicial(it, duracionMs, creditos) != null },
            resumen = saltos.resumen?.takeIf { tramoInicial(it, duracionMs, creditos) != null },
            creditos = saltos.creditos?.takeIf { creditos != null },
            escena = saltos.escena?.takeIf { escenaValida(saltos, duracionMs) != null },
        )
    }

    /**
     * Intro o resumen, recortados al vídeo. Si empiezan dentro de unos créditos válidos no se ofrecen: es un error del
     * dato (IntroDB trae una «intro» así en Iron Man, dentro de la escena poscréditos).
     */
    private fun tramoInicial(tramo: Tramo?, duracionMs: Long, creditos: Tramo?): Tramo? {
        if (tramo == null || tramo.desdeMs < 0 || tramo.desdeMs >= duracionMs) return null
        if (creditos != null && tramo.desdeMs >= creditos.desdeMs) return null
        val recortado = Tramo(tramo.desdeMs, tramo.hastaMs.coerceAtMost(duracionMs))
        return recortado.takeIf { it.hastaMs > it.desdeMs }
    }

    /**
     * Si el botón de saltar se ve: dentro del tramo, hasta que se va solo a los 10 s o se descarta con Atrás; con los
     * controles a la vista vuelve siempre (mientras dure el tramo).
     */
    fun botonVisible(hayTramo: Boolean, descartado: Boolean, ocultoSolo: Boolean, controlesVisibles: Boolean): Boolean =
        hayTramo && (controlesVisibles || (!descartado && !ocultoSolo))

    /**
     * Segundos que le quedan a la cuenta de «Siguiente» en [posMs] si se vio por primera vez en [inicioMs] (la posición
     * en que apareció, no su inicio teórico: saltar con la barra o con «Saltar créditos» no cambia de episodio de golpe).
     * Corre con el vídeo, así que en pausa o cargando no avanza. Null por delante de [inicioMs].
     */
    fun cuentaRestante(posMs: Long, inicioMs: Long): Int? {
        if (posMs < inicioMs) return null
        val pasados = ((posMs - inicioMs) / 1_000L).toInt()
        return (CUENTA_S - pasados).coerceAtLeast(0)
    }

    /**
     * Desde dónde cuentan los 10 s de la cuenta en [posMs]: desde donde apareció ([apareciaMs]), o desde [posMs] si
     * aparece ahora o se ha rebobinado por delante de ese punto (sin pasar de su inicio, que la quita).
     */
    fun cuentaDesdeMs(apareciaMs: Long?, posMs: Long): Long = apareciaMs?.takeIf { it <= posMs } ?: posMs
}
