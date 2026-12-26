package com.nuvio.tv.balootv.fuentes

import java.util.Locale

/** Un enlace ya clasificado, con su puntuación y la línea que se muestra en "Cambiar enlace". */
data class Puntuado(
    val candidato: Candidato,
    val idioma: Idioma,
    val calidad: Calidad,
    val puntos: Int,
    val linea: String,
    /** El validador confirma que es lo pedido. Sin confirmar, nunca se elige solo. */
    val confirmado: Boolean = true,
)

/**
 * Por qué no se puede reproducir nada solo. SOLO_SIN_CONFIRMAR: hay castellano, pero no se
 * puede confirmar que sea lo pedido; AUN_EN_CINES: la película aún no ha salido en casa; SOLO_LATINO: el único español
 * es latino.
 */
enum class Motivo { SIN_CASTELLANO, SOLO_NO_CACHEADO, SIN_CALIDAD, SOLO_DUDOSO, SOLO_SIN_CONFIRMAR, AUN_EN_CINES, SOLO_LATINO }

sealed interface Eleccion {
    val lista: List<Puntuado>

    /**
     * Con castellano seguro en [lista]: lo que está en duda (regla común, sección 4, «Fila plegada»), para la fila
     * «Ver N en duda» de «Cambiar enlace». Nunca se elige solo ni cuenta para la recomendada. Vacío sin castellano
     * seguro (ahí lo dudoso ya va en [lista]) y en anime.
     */
    val enDuda: List<Puntuado>

    /**
     * `cabe`: false si es la de reserva porque todo lo recibido se pasa de lo que aguanta el aparato. `razon`: por qué
     * no es la primera que se ve en la lista (regla común, sección 4), o null si lo es.
     */
    data class Elegido(
        val mejor: Puntuado,
        override val lista: List<Puntuado>,
        val cabe: Boolean = true,
        val razon: String? = null,
        override val enDuda: List<Puntuado> = emptyList(),
    ) : Eleccion
    /** `vose`: versión original ≥ mínimo y en caché (nunca latino), para ofrecerla preguntando. */
    data class SinEleccion(
        val motivo: Motivo,
        override val lista: List<Puntuado>,
        val vose: List<Puntuado> = emptyList(),
        override val enDuda: List<Puntuado> = emptyList(),
    ) : Eleccion
}

/**
 * Elige el enlace que se reproduce solo: castellano seguro (regla común, sección 4), del título pedido, en caché y a
 * `altoMinimo` o más, con la mejor puntuación. Nunca latino; por debajo del mínimo, solo si en castellano no hay
 * nada del mínimo o más (la mayor resolución que haya, con su calidad tal cual en la lista). Lo que el aparato no
 * aguanta (más resolución o bitrate de la cuenta, Dolby Vision sin decodificador) queda de reserva: solo se
 * elige si no hay otra cosa, empezando por lo que menos se pasa.
 * La lista para "Cambiar enlace" lleva solo castellano seguro si lo hay (los elegibles, los que se pasan del aparato,
 * los sin confirmar, los que aún no están en caché y los de menos resolución); si no hay ninguno, lo que está en duda
 * y la versión original, sin elegir nada.
 * `grupoPreferido` (el `bingeGroup` del episodio anterior) gana entre los elegibles, para seguir con la
 * misma publicación de un episodio a otro; nunca saca de la lista algo que no fuera elegible.
 */
object SelectorBalooTV {

    private val ORIGEN = Regex("""(?:⚙️|🌐)\s*([^\n|]+)""")
    // Símbolos (emojis y banderas) y los selectores y uniones que los acompañan.
    private val EMOJI = Regex("""[\p{So}\x{FE0F}\x{200D}\x{20E3}]+""")
    private val ESPACIOS = Regex("""\s+""")

    /** Resultado de clasificar un enlace; null si no es del título pedido. Se recuerda entre llamadas. */
    private data class Analisis(val idioma: Idioma, val calidad: Calidad, val puntos: Int, val linea: String, val confirmado: Boolean = true)

    // La pantalla de fuentes vuelve a elegir cada vez que responde una fuente, con casi los mismos enlaces:
    // recordar el análisis evita repetirlo (en la tele, cada análisis completo cuesta del orden de 1 s).
    private val memoria = object : LinkedHashMap<String, Analisis?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Analisis?>?) = size > 4000
    }

    fun limpiarMemoria() = synchronized(memoria) { memoria.clear() }

    /**
     * Con varios servicios manda el orden de [servicios]: se elige dentro del primer servicio que tenga
     * algún candidato elegible, aunque otro lo tenga mejor; dentro de él, por puntos. Lo que se pasa del aparato solo
     * entra si ningún servicio tiene nada elegible.
     */
    fun elegir(
        candidatos: List<Candidato>,
        p: Peticion,
        pref: Preferencias = PreferenciasAparato.actual,
        grupoPreferido: String? = null,
        servicios: MapaServicios = ServiciosDeEnlaces.actual,
    ): Eleccion {
        val candidatos = servicios.soloPuestos(candidatos)
        if (p.anime) return elegirAnime(candidatos, p, pref, grupoPreferido, servicios)
        val validos = candidatos
            .filter { (ClasificadorIdioma.puedeSerEspanol(it) || ComprobacionAudio.confirmada(it)) && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { conComprobacion(Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea, it.confirmado), pref) } }
            .filter { !it.calidad.camara }
        validos.forEach { x ->
            x.candidato.stream?.let { s -> RegistroIdioma.recordar(listOf(s.url, s.behaviorHints?.filename), x.idioma) }
        }
        val alcanzaMinimo = { x: Puntuado -> (x.calidad.alto ?: 0) >= pref.altoMinimo }
        val porPuntos = porPuntos(pref)
        val puesto = { x: Puntuado -> servicios.puesto(x.candidato.servicio) }

        // Regla común, sección 4 bis: se elige sola la mejor del castellano seguro y el probable juntos, por
        // calidad, y si hay alguno la lista solo enseña eso. Lo dudoso va aparte, en «en duda», y nunca se elige solo.
        val seguros = validos.filter { it.idioma in CASTELLANO }
        val (cacheados, sinConfirmar) = seguros.filter { alcanzaMinimo(it) && it.candidato.enCache }
            .sortedWith(porPuntos).partition { it.confirmado }
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref) == 0 }
        val elegibles = elegiblesPorPuntos.sortedWith(compareBy(puesto).then(porPuntos))
        val pesados = reserva.sortedWith(compareBy(puesto).thenBy { excesos(it, p, pref) }.then(porPuntos))
        val noCacheados = seguros.filter { alcanzaMinimo(it) && !it.candidato.enCache }.sortedWith(porPuntos)
        // Por debajo del mínimo (series y películas antiguas): castellano seguro confirmado y en caché, primero la mayor
        // resolución (sin resolución, al final). Van al final de la lista y solo se eligen solos si en castellano no hay
        // ningún enlace del mínimo o más, ni siquiera sin confirmar o sin caché; con la película en cines, nunca.
        val bajos = if (p.estrenadaEnCasa == false) emptyList() else seguros
            .filter { !alcanzaMinimo(it) && it.candidato.enCache && it.confirmado }
            .sortedWith(compareByDescending<Puntuado> { it.calidad.alto ?: 0 }.then(porPuntos))
        val lista = elegibles + pesados + sinConfirmar + noCacheados + bajos
        // Lo que puede ser castellano pero no se sabe, ≥ mínimo, preparado o no (sección 4): sin castellano seguro va en
        // la lista; con él, aparte, para la fila plegada «Ver N en duda». Ya está analizado: no cuesta nada.
        val dudosos = validos.filter { it.idioma in EN_DUDA && alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.candidato.enCache }.then(porPuntos))

        if (lista.isNotEmpty()) {
            if (elegibles.isNotEmpty()) {
                // El grupo del episodio anterior gana solo dentro del servicio que toca.
                val delServicio = elegibles.filter { puesto(it) == puesto(elegibles.first()) }
                val delGrupo = grupoPreferido?.let { g -> delServicio.firstOrNull { it.candidato.bingeGroup == g } }
                val mejor = delGrupo ?: elegibles.first()
                return Eleccion.Elegido(mejor, lista, razon = razon(mejor, lista, p, pref, puesto, grupoPreferido), enDuda = dudosos)
            }
            // Todo lo castellano se pasa de lo que aguanta el aparato: mejor intentarlo que no reproducir nada.
            if (pesados.isNotEmpty()) return Eleccion.Elegido(pesados.first(), lista, cabe = false, enDuda = dudosos)
            if (bajos.isNotEmpty() && sinConfirmar.isEmpty() && noCacheados.isEmpty()) return Eleccion.Elegido(bajos.first(), lista, enDuda = dudosos)
            val motivo = when {
                p.estrenadaEnCasa == false -> Motivo.AUN_EN_CINES
                sinConfirmar.isNotEmpty() -> Motivo.SOLO_SIN_CONFIRMAR
                noCacheados.isNotEmpty() -> Motivo.SOLO_NO_CACHEADO
                else -> Motivo.SIN_CALIDAD
            }
            return Eleccion.SinEleccion(motivo, lista, enDuda = dudosos)
        }
        // Sin ningún castellano seguro: no se reproduce sola. La lista lleva lo que puede ser castellano («En duda») y
        // la versión original, por si se quiere probar. El latino claro no sale.
        val vose = versionOriginal(candidatos, p, pref, servicios)
        val motivo = when {
            p.estrenadaEnCasa == false && (dudosos.isNotEmpty() || seguros.isNotEmpty()) -> Motivo.AUN_EN_CINES
            dudosos.isNotEmpty() -> Motivo.SOLO_DUDOSO
            seguros.isNotEmpty() -> Motivo.SIN_CALIDAD
            validos.any { it.idioma == Idioma.LATINO } -> Motivo.SOLO_LATINO
            else -> Motivo.SIN_CASTELLANO
        }
        return Eleccion.SinEleccion(motivo, dudosos + vose, vose)
    }

    /**
     * Por qué la recomendada no es la primera que se ve en la lista (regla común, sección 4): se mira la primera de las
     * que la lista enseña por delante de ella (las preparadas de más resolución, o de su resolución con mejor imagen o
     * más tamaño) y se dice en pocas palabras por qué perdió. Null si no hay ninguna por delante.
     */
    private fun razon(
        mejor: Puntuado,
        lista: List<Puntuado>,
        p: Peticion,
        pref: Preferencias,
        puesto: (Puntuado) -> Int,
        grupo: String?,
    ): String? {
        val bloque = { x: Puntuado -> OrdenVista.bloque(x.calidad.alto) }
        val primera = lista.asSequence()
            .filter { it !== mejor && it.candidato.enCache }
            .filter { bloque(it) > bloque(mejor) || (bloque(it) == bloque(mejor) && OrdenVista.porCalidad.compare(it.calidad, mejor.calidad) < 0) }
            .sortedWith(compareByDescending<Puntuado> { bloque(it) }.thenComparator { a, b -> OrdenVista.porCalidad.compare(a.calidad, b.calidad) })
            .firstOrNull() ?: return null
        val q = primera.calidad
        return when {
            (q.alto ?: 0) > pref.altoMaximo -> if ((q.alto ?: 0) >= 2160) "Este dispositivo no reproduce 4K" else "Este dispositivo no reproduce esa resolución"
            !pref.dolbyVision && q.hdr == Hdr.DV -> "Este dispositivo no reproduce Dolby Vision"
            pref.calidad == CalidadAutomatica.EQUILIBRADA && (mbps(primera, p)?.let { it > pref.mbpsMaximo } ?: false) -> "Más ligero"
            !primera.confirmado -> "Título confirmado"
            grupo != null && mejor.candidato.bingeGroup == grupo && primera.candidato.bingeGroup != grupo -> "Igual que el episodio anterior"
            puesto(mejor) < puesto(primera) -> "De tu primer servicio"
            origenFiable(mejor, pref) && !origenFiable(primera, pref) -> "Más fiable"
            (pref.puntosAudio[mejor.calidad.audio] ?: 0) > (pref.puntosAudio[q.audio] ?: 0) -> "Mejor sonido"
            (pref.puntosTipo[mejor.calidad.tipo] ?: 0) > (pref.puntosTipo[q.tipo] ?: 0) -> "Más fiable"
            (mejor.calidad.bytes ?: 0L) < (q.bytes ?: 0L) -> "Más ligero"
            else -> null
        }
    }

    private fun origenFiable(x: Puntuado, pref: Preferencias): Boolean =
        pref.origenesConfianza.any { x.candidato.normalizado.contains(it) }

    /**
     * Lo que se elige solo y sale en la lista principal: el castellano seguro y el probable juntos, que compiten solo por
     * calidad (regla común, sección 4 bis).
     */
    val CASTELLANO = setOf(Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE)

    /** «En duda», plegado: lo que casi nunca resulta castellano («dual» sin más, listas en inglés, mezclas con latino). */
    private val EN_DUDA = setOf(Idioma.DUDOSO)

    /**
     * Lo que la tele ya comprobó al reproducir manda sobre el nombre: un enlace que trajo pista castellana de España
     * cuenta como seguro (con sus puntos). El que no la trajo ni se analiza: está en [ListaNegraFuentes].
     */
    private fun conComprobacion(x: Puntuado, pref: Preferencias): Puntuado =
        if (x.idioma == Idioma.CASTELLANO_SEGURO || !ComprobacionAudio.confirmada(x.candidato)) {
            x
        } else {
            x.copy(
                idioma = Idioma.CASTELLANO_SEGURO,
                // El probable ya suma los puntos del castellano.
                puntos = x.puntos + if (x.idioma in CASTELLANO) 0 else pref.puntosCastellanoSeguro,
                linea = linea(Idioma.CASTELLANO_SEGURO, x.calidad, origen(x.candidato)),
            )
        }

    /**
     * Anime: audio japonés, ≥ mínimo y en caché; nunca un doblaje sin japonés. A igual calidad gana
     * la que trae subtítulos en español dentro. La lista lleva primero las elegibles y luego las que faltan en caché; si
     * alguna trae subtítulos en español, solo esas (y la elegida).
     */
    private fun elegirAnime(
        candidatos: List<Candidato>,
        p: Peticion,
        pref: Preferencias,
        grupoPreferido: String?,
        servicios: MapaServicios,
    ): Eleccion {
        val puesto = { x: Puntuado -> servicios.puesto(x.candidato.servicio) }
        val validos = candidatos.asSequence()
            .filter { !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizarAnime(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea) } }
            .filter { !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(porPuntos(pref))
            .toList()
        val (cacheados, noCacheados) = validos.partition { it.candidato.enCache }
        // En anime no hay techo de bitrate (nunca lo hubo): solo cuenta lo que el aparato decodifica.
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref, red = false) == 0 }
        val elegibles = elegiblesPorPuntos.sortedBy(puesto)
        // Los doblajes al castellano sin japonés van al final de «Cambiar enlace», para quien los quiera: nunca se eligen solos.
        val doblajes = doblajesCastellano(candidatos, p, pref).sortedWith(compareBy(puesto).thenByDescending { it.puntos })
        val lista = elegibles + reserva.sortedWith(compareBy(puesto).thenBy { excesos(it, p, pref, red = false) }) + noCacheados + doblajes
        // Regla común, sección 4: la lista limpia es el japonés con subtítulos en castellano, si hay alguno; si no,
        // todo lo de antes. La que se elige sale siempre.
        val conSubs = { x: Puntuado -> x.puntos >= PUNTOS_SUBS_ESPANOL }
        fun limpia(mejor: Puntuado?): List<Puntuado> =
            if (validos.none(conSubs)) lista else lista.filter { conSubs(it) || it === mejor }
        if (pref.audioAnime == AudioDelAnime.CASTELLANO) {
            // «Audio del anime» en Castellano (regla común, sección 3): primero lo que trae audio castellano, doblaje o
            // japonés y castellano, por las reglas de siempre (sin el empuje de los subtítulos, que aquí no hacen
            // falta). Si nada de eso vale, sigue lo de Japonés. Con audio castellano, la lista es solo eso (sección 4).
            val castellanos = (elegibles.filter { it.idioma == Idioma.JAPONES_CASTELLANO } + doblajes)
                .filter { excesos(it, p, pref, red = false) == 0 }
                .sortedWith(
                    compareBy(puesto).thenByDescending<Puntuado> { it.puntos % PUNTOS_SUBS_ESPANOL }
                        .thenByDescending { if (pref.calidad == CalidadAutomatica.MAXIMA) it.calidad.bytes ?: 0L else 0L },
                )
            if (castellanos.isNotEmpty()) {
                // El grupo del episodio anterior gana dentro del servicio que toca, como siempre.
                val delGrupo = grupoPreferido?.let { g ->
                    castellanos.firstOrNull { puesto(it) == puesto(castellanos.first()) && it.candidato.bingeGroup == g }
                }
                val porPreparar = noCacheados.filter { it.idioma == Idioma.JAPONES_CASTELLANO }
                return Eleccion.Elegido(delGrupo ?: castellanos.first(), castellanos + porPreparar)
            }
        }
        if (elegibles.isEmpty() && reserva.isNotEmpty()) return Eleccion.Elegido(lista.first(), limpia(lista.first()), cabe = false)
        if (elegibles.isNotEmpty()) {
            // El grupo del episodio anterior gana solo si no pierde los subtítulos en español de la mejor, y dentro
            // del servicio que toca.
            val delGrupo = grupoPreferido?.let { g ->
                elegibles.firstOrNull {
                    puesto(it) == puesto(elegibles.first()) && it.candidato.bingeGroup == g && (conSubs(it) || !conSubs(elegibles.first()))
                }
            }
            val mejor = delGrupo ?: elegibles.first()
            return Eleccion.Elegido(mejor, limpia(mejor))
        }
        return Eleccion.SinEleccion(if (noCacheados.isNotEmpty()) Motivo.SOLO_NO_CACHEADO else Motivo.SIN_CALIDAD, limpia(null))
    }

    /** En anime, los subtítulos en español dentro mandan sobre la calidad: sin ellos casi nunca hay castellano. */
    internal const val PUNTOS_SUBS_ESPANOL = 10_000

    /**
     * Anime: los enlaces rara vez llevan año, así que «sin confirmar» vale, salvo con la película aún en cines: ahí,
     * como en el resto, solo lo confirmado. Los homónimos no cuentan: en las pruebas, exigir año en
     * una película de anime dejaba fuera los fansubs japoneses y elegía un doblaje inglés.
     */
    private fun validoParaAnime(c: Candidato, p: Peticion): Boolean = when (ValidadorTitulo.comprobar(c, p)) {
        Confirmacion.CONFIRMADO -> true
        Confirmacion.SIN_CONFIRMAR -> p.estrenadaEnCasa != false
        Confirmacion.DESCARTADO -> false
    }

    /** null si no vale para anime (solo doblaje, china o de otro título). Se recuerda como [analizar]. */
    private fun analizarAnime(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        val clave = "anime|${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val analisis = if (ClasificadorAnime.audio(c) == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.china(c) ||
            !validoParaAnime(c, p)
        ) {
            null
        } else {
            val q = ClasificadorCalidad.clasificar(c)
            val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + (pref.puntosAudio[q.audio] ?: 0) +
                (pref.puntosTipo[q.tipo] ?: 0) + (if (ClasificadorAnime.subtitulosEspanol(c)) PUNTOS_SUBS_ESPANOL else 0)
            val idioma = if (ClasificadorAnime.audioCastellano(c)) Idioma.JAPONES_CASTELLANO else Idioma.JAPONES
            Analisis(idioma, q, puntos, linea(idioma, q, origen(c)))
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Anime doblado al castellano sin japonés: en caché, ≥ mínimo, del título y no latino ni chino. */
    private fun doblajesCastellano(candidatos: List<Candidato>, p: Peticion, pref: Preferencias): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) && ClasificadorAnime.audio(it) == AudioAnime.SOLO_DOBLAJE }
            .filter { !ClasificadorAnime.china(it) && validoParaAnime(it, p) }
            .mapNotNull { c ->
                // Solo el castellano seguro (o el que la tele ya oyó en castellano): lo probable no se elige solo (sección 4).
                if (ClasificadorIdioma.clasificar(c, p.titulos) != Idioma.CASTELLANO_SEGURO && !ComprobacionAudio.confirmada(c)) return@mapNotNull null
                val q = ClasificadorCalidad.clasificar(c)
                if (q.camara || (q.alto ?: 0) < pref.altoMinimo) return@mapNotNull null
                val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + (pref.puntosAudio[q.audio] ?: 0)
                Puntuado(c, Idioma.CASTELLANO_SEGURO, q, puntos, linea(Idioma.CASTELLANO_SEGURO, q, origen(c)))
            }
            .toList()

    /** Solo cuando no hay nada en castellano: enlaces sin español, válidos, ≥ mínimo, en caché y en la red. */
    private fun versionOriginal(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, servicios: MapaServicios): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ClasificadorIdioma.puedeSerEspanol(it) && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea) } }
            .filter { it.idioma == Idioma.SIN_ESPANOL && !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(compareBy<Puntuado> { servicios.puesto(it.candidato.servicio) }.thenByDescending { it.puntos })
            .toList()

    private fun analizar(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        val clave = "${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        val confirmacion = ValidadorTitulo.comprobar(c, p)
        val analisis = if (confirmacion == Confirmacion.DESCARTADO) null else puntuar(c, p, pref).let {
            Analisis(it.idioma, it.calidad, it.puntos, it.linea, confirmacion == Confirmacion.CONFIRMADO)
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Más puntos primero; con «Calidad automática» en Máxima, a puntos iguales la de más tamaño. */
    private fun porPuntos(pref: Preferencias): Comparator<Puntuado> {
        val puntos = compareByDescending<Puntuado> { it.puntos }
        return if (pref.calidad == CalidadAutomatica.MAXIMA) puntos.thenByDescending { it.calidad.bytes ?: 0L } else puntos
    }

    /**
     * Cuántos límites del aparato pasa [x]: resolución, Dolby Vision y, con [red] y la «Calidad automática» en
     * Equilibrada, bitrate. 0, si lo aguanta todo.
     */
    private fun excesos(x: Puntuado, p: Peticion, pref: Preferencias, red: Boolean = true): Int =
        listOf(
            (x.calidad.alto ?: 0) > pref.altoMaximo,
            !pref.dolbyVision && x.calidad.hdr == Hdr.DV,
            red && pref.calidad == CalidadAutomatica.EQUILIBRADA && (mbps(x, p)?.let { it > pref.mbpsMaximo } ?: false),
        ).count { it }

    /** Bitrate medio estimado en Mbps, o null si falta el tamaño o la duración. */
    private fun mbps(x: Puntuado, p: Peticion): Double? {
        val bytes = x.calidad.bytes ?: return null
        val minutos = p.duracionMin?.takeIf { it > 0 } ?: return null
        return bytes * 8.0 / (minutos * 60.0) / 1e6
    }

    fun puntuar(c: Candidato, p: Peticion, pref: Preferencias = PreferenciasAparato.actual): Puntuado {
        val idioma = ClasificadorIdioma.clasificar(c, p.titulos)
        val q = ClasificadorCalidad.clasificar(c)
        val origen = origen(c)
        val puntos = (pref.puntosAlto[q.alto] ?: 0) +
            (pref.puntosHdr[q.hdr] ?: 0) +
            (pref.puntosAudio[q.audio] ?: 0) +
            (pref.puntosTipo[q.tipo] ?: 0) +
            (if (idioma in CASTELLANO) pref.puntosCastellanoSeguro else 0) +
            (if (pref.origenesConfianza.any { c.normalizado.contains(it) }) pref.puntosOrigenConfianza else 0)
        return Puntuado(c, idioma, q, puntos, linea(idioma, q, origen))
    }

    /** De dónde sale el enlace, sin los emojis que ponen los addons («SGF 🔍 Proveedor» → «SGF Proveedor»). */
    internal fun origen(c: Candidato): String =
        ORIGEN.findAll(c.texto).lastOrNull()?.groupValues?.get(1)
            ?.replace(EMOJI, " ")?.replace(ESPACIOS, " ")?.trim()?.takeIf { it.isNotEmpty() } ?: c.addon

    private fun linea(idioma: Idioma, q: Calidad, origen: String): String {
        val partes = mutableListOf(principal(idioma, q))
        q.bytes?.let { partes += tamano(it) }
        partes += origen
        return partes.joinToString(" · ")
    }

    /** "4K HDR10 · Castellano DTS": lo que se ve y se oye. */
    internal fun principal(idioma: Idioma, q: Calidad): String = formato(idioma, q).texto

    /** Lo mismo por partes, para las insignias. El códec solo va con el castellano y el japonés. */
    internal fun formato(idioma: Idioma, q: Calidad): Formato {
        val audio = nombreAudio(q.audio)
        val (nombre, codec) = when (idioma) {
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> "Castellano" to audio
            Idioma.SIN_ESPANOL -> "Versión original" to null
            Idioma.JAPONES -> "Japonés" to audio
            Idioma.JAPONES_CASTELLANO -> "Japonés y castellano" to audio
            else -> "Idioma por confirmar" to null
        }
        val resolucion = when (q.alto) { 2160 -> "4K"; null -> null; else -> "${q.alto}p" }
        return Formato(resolucion, q.hdr, nombre, codec)
    }

    /**
     * Lo que enseña la lista de una fuente: como [formato], pero con el castellano el códec solo va si el nombre lo
     * atribuye sin duda a esa pista ([ClasificadorCalidad.audioEtiqueta]); si no, «Castellano» a secas. Solo cambia el
     * texto: el orden, la elección y las repetidas siguen con [formato].
     */
    internal fun formato(idioma: Idioma, q: Calidad, c: Candidato): Formato {
        val f = formato(idioma, q)
        if (idioma != Idioma.CASTELLANO_SEGURO && idioma != Idioma.CASTELLANO_PROBABLE) return f
        return f.copy(audio = nombreAudio(ClasificadorCalidad.audioEtiqueta(c)))
    }

    private fun nombreAudio(a: Audio?): String? = when (a) {
        Audio.AC3 -> "AC-3"; Audio.DTS -> "DTS"; Audio.EAC3 -> "E-AC-3"; Audio.TRUEHD -> "TrueHD"
        Audio.DTSHD -> "DTS-HD"; Audio.AAC -> "AAC"; Audio.OTRO, null -> null
    }

    internal fun tamano(bytes: Long): String = String.format(Locale("es", "ES"), "%.1f GB", bytes / 1e9)
}
