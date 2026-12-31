package com.nuvio.tv.balootv.fuentes

import android.util.Log
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.textos.FrasesContenidoOriginal
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Un enlace ya clasificado, con su puntuación y la línea que se muestra en "Cambiar enlace". */
data class Puntuado(
    val candidato: Candidato,
    val idioma: Idioma,
    val calidad: Calidad,
    val puntos: Int,
    val escrita: Escrito,
    /** El validador confirma que es lo pedido. Sin confirmar, nunca se elige solo. */
    val confirmado: Boolean = true,
    /** Entre lo que está en duda, cuál sale antes ([TablaIdioma.puestoEnDuda]). En castellano, siempre 0. */
    val puestoEnDuda: Int = 0,
    /** Bueno por ser una obra original en español: su audio se llama «Español», no «Latino». */
    val originalEnEspanol: Boolean = false,
    /** En versión original, va detrás de los que nombran la lengua principal del rodaje ([SenalesOriginal.sinElPrincipal]). */
    val sinElPrincipal: Boolean = false,
) {
    val linea: String get() = escrita.texto
}

/**
 * Por qué no se puede reproducir nada solo, contado desde el idioma que se busca ([Preferencias.contenido]), aunque los
 * nombres vengan del castellano. SOLO_SIN_CONFIRMAR: lo hay, pero no se puede confirmar que sea lo pedido; AUN_EN_CINES:
 * la película aún no ha salido en casa; SOLO_LATINO: solo está el otro español. Buscando castellano, el otro es el latino,
 * que no se enseña; buscando latino, el castellano, que sale en la lista de reserva ([Veredicto.RESERVA]). En versión original,
 * que solo están los doblajes.
 */
enum class Motivo { SIN_CASTELLANO, SOLO_NO_CACHEADO, SIN_CALIDAD, SOLO_DUDOSO, SOLO_SIN_CONFIRMAR, AUN_EN_CINES, SOLO_LATINO }

sealed interface Eleccion {
    val lista: List<Puntuado>

    /**
     * Con castellano seguro en [lista]: lo que está en duda (regla común, sección 4, «Fila plegada»), para la fila
     * «Ver N en duda» de «Cambiar enlace». Nunca se elige solo ni cuenta para la recomendada. Vacío sin castellano
     * seguro (ahí lo dudoso ya va en [lista]) y en anime. En versión original van detrás los que solo nombran otro idioma.
     */
    val enDuda: List<Puntuado>

    /**
     * `cabe`: false si es la de reserva porque todo lo recibido se pasa de lo que aguanta el aparato. `porQue`: por qué
     * no es la primera que se ve en la lista (regla común, sección 4), o null si lo es.
     */
    data class Elegido(
        val mejor: Puntuado,
        override val lista: List<Puntuado>,
        val cabe: Boolean = true,
        val porQue: Escrito? = null,
        override val enDuda: List<Puntuado> = emptyList(),
    ) : Eleccion {
        val razon: String? get() = porQue?.texto
    }
    /** `vose`: versión original ≥ mínimo y en caché (nunca latino), para ofrecerla preguntando. */
    data class SinEleccion(
        val motivo: Motivo,
        override val lista: List<Puntuado>,
        val vose: List<Puntuado> = emptyList(),
        override val enDuda: List<Puntuado> = emptyList(),
    ) : Eleccion
}

/**
 * Está contado para el castellano. Para otro idioma del contenido, «castellano» es el que se busca y lo que cambia lo dicen
 * sus [ReglasContenido]; con reserva (el castellano, buscando latino), sale en la lista si no hay nada en el que se busca.
 *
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
    private data class Analisis(
        val idioma: Idioma, val calidad: Calidad, val puntos: Int, val linea: Escrito, val confirmado: Boolean = true,
        /** La fila de [TablaIdioma] que decidió el idioma. En anime no hay. */
        val regla: String = "",
        val sinElPrincipal: Boolean = false,
    )

    // La pantalla de fuentes vuelve a elegir cada vez que responde una fuente, con casi los mismos enlaces:
    // recordar el análisis evita repetirlo (en la tele, cada análisis completo cuesta del orden de 1 s).
    private val memoria = object : LinkedHashMap<String, Analisis?>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Analisis?>?) = size > 4000
    }

    fun limpiarMemoria() = synchronized(memoria) { memoria.clear() }

    /** Cuántos enlaces se han analizado enteros desde que se abrió la app, sin contar los recordados. Para el registro. */
    internal val analisisHechos = AtomicInteger()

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
        if (pref.contenido == IdiomaContenido.VERSION_ORIGINAL) return elegirOriginal(candidatos, p, pref, grupoPreferido, servicios)
        val puedeValer = pref.contenido.reglas.filtro(p.titulos)
        val juntas = if (pref.contenido.reglas.juntaFuentes) juntarFuentes(candidatos, p, pref, puedeValer) else emptyMap()
        val validos = validos(candidatos, p, pref, juntas)
        return entre(validos, p, pref, grupoPreferido, servicios) { versionOriginal(candidatos, p, pref, servicios, juntas) }
    }

    /**
     * Elige en versión original. Es la única que no puede descartar nada por el nombre, porque lo normal es que no diga el idioma,
     * así que para no analizar cientos de enlaces, en este orden,
     * 1. fuera, antes de analizarlo, lo que no dice 1080p o más ([diceDefinicion]), salvo que no haya otra cosa;
     * 2. las copias de un mismo fichero se analizan una vez ([unaPorFichero]);
     * 3. para elegir solo se mira lo que está preparado y, de eso, primero lo que dice 4K ([masPuntosQueNadie]). Lo demás, cuando alguien
     *    pide la lista o si no hay nada bueno preparado.
     */
    private fun elegirOriginal(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, grupoPreferido: String?, servicios: MapaServicios): Eleccion {
        val inicio = System.nanoTime()
        val analizados = analisisHechos.get()
        fun apuntar(que: String) = Log.i(
            "BalooTV",
            "Version original, $que: entran ${candidatos.size}, analizados ${analisisHechos.get() - analizados}, ${(System.nanoTime() - inicio) / 1_000_000} ms",
        )
        fun elegidos(lista: List<Candidato>, unicos: Map<String, Lazy<Candidato>>) = validos(lista, p, pref, emptyMap()) { analizarCopia(it, unicos, p, pref) }
        fun decidir(validos: List<Puntuado>) = entre(validos, p, pref, grupoPreferido, servicios) { emptyList() }

        val altos = candidatos.filter(::diceDefinicion)
        val unicos = unaPorFichero(altos, p.titulos)
        val (preparados, sinPreparar) = altos.partition { it.enCache }
        val (en4k, resto) = preparados.partition { pref.altoMaximo >= 2160 && EN_4K.containsMatchIn(it.texto) }
        var buenos = elegidos(en4k, unicos)
        var pendientes = resto
        var eleccion = decidir(buenos)
        if (!masPuntosQueNadie(eleccion, resto, grupoPreferido, servicios)) {
            buenos = buenos + elegidos(resto, unicos)
            pendientes = emptyList()
            eleccion = decidir(buenos)
        }
        if (eleccion is Eleccion.Elegido && (eleccion.mejor.calidad.alto ?: 0) >= pref.altoMinimo) {
            apuntar("elegido")
            val entera by lazy { decidir(buenos + elegidos(pendientes + sinPreparar, unicos)).also { apuntar("lista") } }
            return eleccion.copy(lista = AlPedirla { entera.lista }, enDuda = AlPedirla { entera.enDuda })
        }
        val todos = buenos + elegidos(sinPreparar, unicos)
        val hayBuenos = todos.any { pref.contenido.reglas.veredicto(it.idioma) == Veredicto.BUENO && (it.calidad.alto ?: 0) >= pref.altoMinimo }
        return decidir(if (hayBuenos) todos else todos + elegidos(candidatos.filterNot(::diceDefinicion), emptyMap())).also { apuntar("todo") }
    }

    /**
     * Si [e] ya no la puede mejorar nada de [resto], que no dice 4K: la resolución suma más que todo lo demás junto ([Preferencias.puntosAlto]).
     * No vale si allí hay algo de un servicio que va antes o de la publicación del episodio anterior, que ganan sin mirar los puntos, ni si
     * a [e] le puede ganar uno que nombre la lengua principal ([Puntuado.sinElPrincipal]).
     */
    private fun masPuntosQueNadie(e: Eleccion, resto: List<Candidato>, grupoPreferido: String?, servicios: MapaServicios): Boolean {
        val mejor = (e as? Eleccion.Elegido)?.takeIf { it.cabe && (it.mejor.calidad.alto ?: 0) >= 2160 }?.mejor?.takeIf { !it.sinElPrincipal }?.candidato ?: return false
        if (grupoPreferido != null && mejor.bingeGroup != grupoPreferido && resto.any { it.bingeGroup == grupoPreferido }) return false
        return resto.none { servicios.puesto(it.servicio) < servicios.puesto(mejor.servicio) }
    }

    /** Una lista que se calcula si alguien la mira: quien solo quiere el elegido no paga lo demás. */
    private class AlPedirla(calcular: () -> List<Puntuado>) : AbstractList<Puntuado>() {
        private val lista by lazy(calcular)
        override val size: Int get() = lista.size
        override fun get(index: Int): Puntuado = lista[index]
    }

    internal val EN_4K = Regex("""\b(?:2160p|4k|uhd)""", RegexOption.IGNORE_CASE)
    internal val DEFINICION = Regex("""\b(?:2160p|4k|uhd)|\b1080[pi]\b""", RegexOption.IGNORE_CASE)

    /** Dice 1080p o más, como lo lee [ClasificadorCalidad]. Sin normalizar el texto, que es lo que cuesta. */
    private fun diceDefinicion(c: Candidato): Boolean = DEFINICION.containsMatchIn(c.texto)

    /** De cada fichero que llega por varias fuentes, la copia que se analiza ([laQueMasSabe]). Se decide cuando hace falta. */
    private fun unaPorFichero(candidatos: List<Candidato>, titulos: TitulosTmdb): Map<String, Lazy<Candidato>> =
        candidatos.filter { it.publicacion != null }.groupBy { it.publicacion!! }.mapValues { (_, copias) -> lazy { laQueMasSabe(copias, titulos) } }

    /**
     * La que dice qué pistas lleva. Si no lo dice ninguna, la que decide una fila de antes en [TablaIdioma], como al juntar las del
     * latino: con el nombre más largo mandaba una que no decía nada sobre otra con la bandera de España. A igual fila, la que
     * nombra la lengua principal del rodaje y, si no, la más larga.
     */
    private fun laQueMasSabe(copias: List<Candidato>, titulos: TitulosTmdb): Candidato {
        val conPistas = copias.filter { PISTAS in it.texto }
        val largas = conPistas.ifEmpty { copias }.sortedByDescending { it.texto.length }
        if (conPistas.isNotEmpty() || largas.size == 1) return largas.first()
        return largas.distinctBy { it.texto }.map { it to ClasificadorIdioma.decidir(it, titulos, IdiomaContenido.VERSION_ORIGINAL) }
            .minWith(compareBy({ TablaIdioma.puesto(it.second.regla) }, { it.second.sinElPrincipal })).first
    }

    private const val PISTAS = "🎙"

    /** El análisis de [c], hecho sobre la copia de su fichero que toca. De [c] son el tamaño y de dónde sale. */
    private fun analizarCopia(c: Candidato, unicos: Map<String, Lazy<Candidato>>, p: Peticion, pref: Preferencias): Analisis? {
        val unica = c.publicacion?.let(unicos::get)?.value ?: c
        val a = analizar(unica, p, pref) ?: return if (unica === c) null else analizar(c, p, pref)
        if (unica === c) return a
        val calidad = a.calidad.copy(bytes = c.bytes ?: a.calidad.bytes)
        return a.copy(calidad = calidad, linea = linea(a.idioma, calidad, origen(c), pref.contenido))
    }

    /** Los enlaces que son del título pedido, con su análisis. [analizar]: cómo se saca. */
    private fun validos(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, juntas: Map<String, Decision>,
        analizar: (Candidato) -> Analisis? = { analizar(it, p, pref) },
    ): List<Puntuado> {
        val reglas = pref.contenido.reglas
        val puedeValer = reglas.filtro(p.titulos)
        val validos = candidatos
            .filter { c ->
                (puedeValer(c) || juntas.vale(c, reglas) || ComprobacionAudio.confirmada(c, pref.contenido)) &&
                    !ListaNegraFuentes.contiene(c, p.temporada, p.episodio, pref.contenido)
            }
            .mapNotNull { c -> analizar(c)?.let { conComprobacion(puntuado(c, it, juntas[c.publicacion], pref), p, pref) } }
            .filter { !it.calidad.camara }
        validos.forEach { x ->
            x.candidato.stream?.let { s -> RegistroIdioma.recordar(listOf(s.url, s.behaviorHints?.filename), x.idioma, x.originalEnEspanol, pref.contenido) }
        }
        return validos
    }

    /** Lo que se elige entre los [validos] y las listas que lo acompañan. [original]: lo que se ofrece si no hay nada en el idioma que se busca. */
    private fun entre(
        validos: List<Puntuado>, p: Peticion, pref: Preferencias, grupoPreferido: String?, servicios: MapaServicios, original: () -> List<Puntuado>,
    ): Eleccion {
        val reglas = pref.contenido.reglas
        val alcanzaMinimo = { x: Puntuado -> (x.calidad.alto ?: 0) >= pref.altoMinimo }
        val porPuntos = porPuntos(p, pref)
        val puesto = { x: Puntuado -> servicios.puesto(x.candidato.servicio) }
        // Antes que el servicio y los puntos: rodada en catalán, un «Castellano» con mejor imagen puede ser el doblaje.
        val porPrincipal = compareBy<Puntuado> { it.sinElPrincipal }

        // Regla común, sección 4 bis: se elige sola la mejor del castellano seguro y el probable juntos, por
        // calidad, y si hay alguno la lista solo enseña eso. Lo dudoso va aparte, en «en duda», y nunca se elige solo.
        val seguros = validos.filter { reglas.veredicto(it.idioma) == Veredicto.BUENO }
        val (cacheados, sinConfirmar) = seguros.filter { alcanzaMinimo(it) && it.candidato.enCache }
            .sortedWith(porPuntos).partition { it.confirmado }
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref) == 0 }
        val elegibles = elegiblesPorPuntos.sortedWith(porPrincipal.thenBy(puesto).then(porPuntos))
        val pesados = reserva.sortedWith(porPrincipal.thenBy(puesto).thenBy { excesos(it, p, pref) }.then(porPuntos))
        val noCacheados = seguros.filter { alcanzaMinimo(it) && !it.candidato.enCache }.sortedWith(porPuntos)
        // Por debajo del mínimo (series y películas antiguas): castellano seguro confirmado y en caché, primero la mayor
        // resolución (sin resolución, al final). Van al final de la lista y solo se eligen solos si en castellano no hay
        // ningún enlace del mínimo o más, ni siquiera sin confirmar o sin caché; con la película en cines, nunca.
        val bajos = if (p.estrenadaEnCasa == false) emptyList() else seguros
            .filter { !alcanzaMinimo(it) && it.candidato.enCache && it.confirmado }
            .sortedWith(porPrincipal.thenByDescending { it.calidad.alto ?: 0 }.then(porPuntos))
        val lista = elegibles + pesados + sinConfirmar + noCacheados + bajos
        // Lo que puede ser castellano pero no se sabe, ≥ mínimo, preparado o no (sección 4): sin castellano seguro va en
        // la lista; con él, aparte, para la fila plegada «Ver N en duda». Ya está analizado: no cuesta nada.
        val dudosos = validos.filter { reglas.veredicto(it.idioma) == Veredicto.EN_DUDA && alcanzaMinimo(it) }
            .sortedWith(compareBy<Puntuado> { it.puestoEnDuda }.thenByDescending { it.candidato.enCache }.then(porPuntos))
        val deReserva = validos.filter { reglas.veredicto(it.idioma) == Veredicto.RESERVA && alcanzaMinimo(it) }
            .sortedWith(compareByDescending<Puntuado> { it.candidato.enCache }.then(porPuntos))
        // En versión original la reserva también va plegada al final: los demás idiomas.
        val plegados = if (pref.contenido == IdiomaContenido.VERSION_ORIGINAL) dudosos + deReserva else dudosos

        if (lista.isNotEmpty()) {
            if (elegibles.isNotEmpty()) {
                // El grupo del episodio anterior gana solo dentro del servicio que toca.
                val delServicio = elegibles.filter { puesto(it) == puesto(elegibles.first()) }
                val delGrupo = grupoPreferido?.let { g -> delServicio.firstOrNull { it.candidato.bingeGroup == g } }
                val mejor = delGrupo ?: elegibles.first()
                return Eleccion.Elegido(mejor, lista, porQue = razon(mejor, lista, p, pref, puesto, grupoPreferido), enDuda = plegados)
            }
            // Todo lo castellano se pasa de lo que aguanta el aparato: mejor intentarlo que no reproducir nada.
            if (pesados.isNotEmpty()) return Eleccion.Elegido(pesados.first(), lista, cabe = false, enDuda = plegados)
            if (bajos.isNotEmpty() && sinConfirmar.isEmpty() && noCacheados.isEmpty()) return Eleccion.Elegido(bajos.first(), lista, enDuda = plegados)
            val motivo = when {
                p.estrenadaEnCasa == false -> Motivo.AUN_EN_CINES
                sinConfirmar.isNotEmpty() -> Motivo.SOLO_SIN_CONFIRMAR
                noCacheados.isNotEmpty() -> Motivo.SOLO_NO_CACHEADO
                else -> Motivo.SIN_CALIDAD
            }
            return Eleccion.SinEleccion(motivo, lista, enDuda = plegados)
        }
        // Sin ningún castellano seguro: no se reproduce sola. La lista lleva lo que puede ser castellano («En duda») y
        // la versión original, por si se quiere probar. El latino claro no sale. Con reserva (el castellano, si se busca
        // latino), va entre las dos.
        val vose = original()
        // Solo está el otro español: el que se enseña de reserva o, si se busca castellano, el latino que no sale. En versión original,
        // solo hay otros idiomas.
        val hayOtroIdioma = deReserva.isNotEmpty() || pref.contenido == IdiomaContenido.CASTELLANO && validos.any { it.idioma == Idioma.LATINO }
        val motivo = when {
            p.estrenadaEnCasa == false && (dudosos.isNotEmpty() || seguros.isNotEmpty() || deReserva.isNotEmpty()) -> Motivo.AUN_EN_CINES
            dudosos.isNotEmpty() -> Motivo.SOLO_DUDOSO
            seguros.isNotEmpty() -> Motivo.SIN_CALIDAD
            hayOtroIdioma -> Motivo.SOLO_LATINO
            else -> Motivo.SIN_CASTELLANO
        }
        return Eleccion.SinEleccion(motivo, dudosos + deReserva + vose, vose)
    }

    /**
     * Lo que se sabe de cada fichero que llega por varias fuentes, si alguna puede valer: manda la fila que va antes en
     * [TablaIdioma]. Un fichero solo tiene un audio, así que si una fuente dice «Latino» y otra no dice nada, es latino en las
     * dos. No cuenta lo que diga un enlace apartado o de otro título.
     */
    private fun juntarFuentes(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, puedeValer: (Candidato) -> Boolean,
    ): Map<String, Decision> {
        val salida = HashMap<String, Decision>()
        candidatos.filter { it.publicacion != null }.groupBy { it.publicacion!! }.forEach { (publicacion, copias) ->
            if (copias.size < 2 || copias.none(puedeValer)) return@forEach
            copias.filterNot { ListaNegraFuentes.contiene(it, p.temporada, p.episodio, pref.contenido) }
                .mapNotNull { analizar(it, p, pref) }
                .minByOrNull { TablaIdioma.puesto(it.regla) }
                ?.let { salida[publicacion] = Decision(it.idioma, it.regla) }
        }
        return salida
    }

    /** Otra fuente dice de este fichero algo que lo hace valer. */
    private fun Map<String, Decision>.vale(c: Candidato, reglas: ReglasContenido): Boolean =
        isNotEmpty() && this[c.publicacion]?.let { reglas.veredicto(it.idioma) != Veredicto.FUERA } ?: false

    /** El enlace con su análisis. Con [junta], el idioma es el que se sabe por otra fuente del mismo fichero. */
    private fun puntuado(c: Candidato, a: Analisis, junta: Decision?, pref: Preferencias): Puntuado {
        val regla = junta?.regla ?: a.regla
        val x = Puntuado(
            c, a.idioma, a.calidad, a.puntos, a.linea, a.confirmado,
            puestoEnDuda = TablaIdioma.puestoEnDuda(regla, pref.contenido), originalEnEspanol = regla == TablaIdioma.ORIGINAL_EN_ESPANOL,
            sinElPrincipal = a.sinElPrincipal,
        )
        return if (junta == null || junta.regla == a.regla) x else conIdioma(x, junta.idioma, pref)
    }

    /** [x] con otro [idioma]: cambian los puntos que da el idioma que se busca y la línea. */
    private fun conIdioma(x: Puntuado, idioma: Idioma, pref: Preferencias): Puntuado = x.copy(
        idioma = idioma,
        puntos = x.puntos + puntosIdioma(idioma, pref) - puntosIdioma(x.idioma, pref),
        escrita = linea(idioma, x.calidad, origen(x.candidato), pref.contenido, x.originalEnEspanol),
    )

    private fun puntosIdioma(idioma: Idioma, pref: Preferencias): Int =
        if (pref.contenido.reglas.veredicto(idioma) == Veredicto.BUENO) pref.puntosCastellanoSeguro else 0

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
    ): Escrito? {
        val bloque = { x: Puntuado -> OrdenVista.bloque(x.calidad.alto) }
        val primera = lista.asSequence()
            .filter { it !== mejor && it.candidato.enCache }
            .filter { bloque(it) > bloque(mejor) || (bloque(it) == bloque(mejor) && OrdenVista.porCalidad.compare(it.calidad, mejor.calidad) < 0) }
            .sortedWith(compareByDescending<Puntuado> { bloque(it) }.thenComparator { a, b -> OrdenVista.porCalidad.compare(a.calidad, b.calidad) })
            .firstOrNull() ?: return null
        val q = primera.calidad
        return when {
            (q.alto ?: 0) > pref.altoMaximo -> Escrito { if ((q.alto ?: 0) >= 2160) Frases.fuentes.noReproduce4k else Frases.fuentes.noReproduceEsaResolucion }
            !pref.dolbyVision && q.hdr == Hdr.DV -> Escrito { Frases.fuentes.noReproduceDolbyVision }
            pref.calidad == CalidadAutomatica.EQUILIBRADA && (mbps(primera, p)?.let { it > pref.mbpsMaximo } ?: false) -> Escrito { Frases.fuentes.masLigero }
            !primera.confirmado -> Escrito { Frases.fuentes.tituloConfirmado }
            grupo != null && mejor.candidato.bingeGroup == grupo && primera.candidato.bingeGroup != grupo -> Escrito { Frases.fuentes.igualQueElAnterior }
            mejor.sinElPrincipal != primera.sinElPrincipal -> null
            puesto(mejor) < puesto(primera) -> Escrito { Frases.fuentes.dePrimerServicio }
            esMenosComprimido(mejor.calidad, q, p, pref) -> Escrito { Frases.fuentes.menosComprimido }
            // Gana por ser un remux: ni el peso, ni el sonido, ni el origen son el motivo. Ante el disco entero sí, porque pesa menos.
            pref.puestoDeCopia(mejor.calidad, p.duracionMin) > pref.puestoDeCopia(q, p.duracionMin) -> when {
                sinRecomprimir(q, p, pref) && (mejor.calidad.bytes ?: Long.MAX_VALUE) < (q.bytes ?: 0L) -> Escrito { Frases.fuentes.masLigero }
                mejor.calidad.tipo == Tipo.REMUX -> Escrito { Frases.pistas.tipoCorto(Tipo.REMUX).orEmpty() }
                else -> null
            }
            origenFiable(mejor, pref) && !origenFiable(primera, pref) -> Escrito { Frases.fuentes.masFiable }
            suenaMejor(mejor.calidad, q, pref) -> Escrito { Frases.fuentes.mejorSonido }
            // En Máxima un remux o un disco entero no ganan por fiables.
            !sinRecomprimir(mejor.calidad, p, pref) && puntosDeTipo(mejor.calidad, pref) > puntosDeTipo(q, pref) ->
                Escrito { Frases.fuentes.masFiable }
            // En Máxima el peso no deja fuera a nadie: a puntos iguales gana la que más pesa.
            pref.calidad != CalidadAutomatica.MAXIMA && (mejor.calidad.bytes ?: 0L) < (q.bytes ?: 0L) -> Escrito { Frases.fuentes.masLigero }
            else -> null
        }
    }

    /**
     * En Máxima, un remux o un disco entero ante una copia que no lo es ni pesa más. Un Blu-ray puede ser el disco entero sin que se
     * sepa, así que ante él hacen falta los dos tamaños.
     */
    private fun esMenosComprimido(mejor: Calidad, otra: Calidad, p: Peticion, pref: Preferencias): Boolean {
        if (!sinRecomprimir(mejor, p, pref) || sinRecomprimir(otra, p, pref)) return false
        val suyo = mejor.bytes
        val delOtro = otra.bytes
        return if (suyo == null || delOtro == null) otra.tipo != Tipo.BLURAY else suyo > delOtro || suyo == delOtro && otra.tipo != Tipo.BLURAY
    }

    private fun sinRecomprimir(q: Calidad, p: Peticion, pref: Preferencias): Boolean =
        pref.calidad == CalidadAutomatica.MAXIMA && pref.sinRecomprimir(q, p.duracionMin)

    private fun puntosDeTipo(q: Calidad, pref: Preferencias): Int = pref.puntosTipo[q.tipo] ?: 0

    /** En Máxima no vale con sumar más: el sonido de las dos se tiene que saber y el de la [otra] no puede ir sin pérdida. */
    private fun suenaMejor(mejor: Calidad, otra: Calidad, pref: Preferencias): Boolean =
        pref.puntosDeSonido(mejor.audio, mejor.tipo) > pref.puntosDeSonido(otra.audio, otra.tipo) &&
            (pref.calidad != CalidadAutomatica.MAXIMA || mejor.audio != null && otra.audio != null && otra.audio != Audio.TRUEHD && otra.audio != Audio.DTSHD)

    private fun origenFiable(x: Puntuado, pref: Preferencias): Boolean =
        pref.origenesQueSuman.any { x.candidato.normalizado.contains(it) }

    /**
     * Lo que la tele ya comprobó al reproducir manda sobre el nombre: un enlace que trajo pista castellana de España
     * cuenta como seguro (con sus puntos). El que no la trajo ni se analiza: está en [ListaNegraFuentes].
     */
    private fun conComprobacion(x: Puntuado, p: Peticion, pref: Preferencias): Puntuado {
        val confirmado = pref.contenido.reglas.confirmado
        if (x.idioma == confirmado || !ComprobacionAudio.confirmada(x.candidato, pref.contenido)) return x
        return conIdioma(x.copy(puestoEnDuda = 0, originalEnEspanol = p.titulos.idiomaOriginal == "es"), confirmado, pref)
    }

    /**
     * Anime: audio japonés, ≥ mínimo y en caché; nunca un doblaje sin japonés. El doblaje pedido y los subtítulos que valen
     * los dicen las [ReglasContenido]; aquí se cuentan los del castellano. A igual calidad gana la que trae subtítulos en español dentro. La lista lleva primero las elegibles y luego las que faltan en caché; si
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
        val porPuntos = porPuntos(p, pref)
        val validos = candidatos.asSequence()
            .filter { !ListaNegraFuentes.contiene(it, p.temporada, p.episodio, pref.contenido) }
            .mapNotNull { c -> analizarAnime(c, p, pref)?.let { Puntuado(c, it.idioma, it.calidad, it.puntos, it.linea) } }
            .filter { !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(porPuntos)
            .toList()
        val (cacheados, noCacheados) = validos.partition { it.candidato.enCache }
        // En anime no hay techo de bitrate (nunca lo hubo): solo cuenta lo que el aparato decodifica.
        val (elegiblesPorPuntos, reserva) = cacheados.partition { excesos(it, p, pref, red = false) == 0 }
        val elegibles = elegiblesPorPuntos.sortedBy(puesto)
        // Los doblajes al idioma que se busca sin japonés van al final de «Cambiar enlace», para quien los quiera: nunca se eligen solos.
        val doblajes = doblajes(candidatos, p, pref) { it == pref.contenido.reglas.confirmado }.sortedWith(compareBy(puesto).then(porPuntos))
        val lista = elegibles + reserva.sortedWith(compareBy(puesto).thenBy { excesos(it, p, pref, red = false) }) + noCacheados + doblajes
        // Regla común, sección 4: la lista limpia es el japonés con subtítulos en castellano, si hay alguno; si no,
        // todo lo de antes. La que se elige sale siempre.
        val conSubs = { x: Puntuado -> x.puntos >= PUNTOS_SUBS_ESPANOL }
        fun limpia(mejor: Puntuado?): List<Puntuado> =
            if (validos.none(conSubs)) lista else lista.filter { conSubs(it) || it === mejor }
        if (pref.audioAnime == AudioDelAnime.CASTELLANO && pref.contenido != IdiomaContenido.VERSION_ORIGINAL) {
            // «Audio del anime» en Castellano (regla común, sección 3): primero lo que trae audio castellano, doblaje o
            // japonés y castellano, por las reglas de siempre (sin el empuje de los subtítulos, que aquí no hacen
            // falta). Si nada de eso vale, sigue lo de Japonés. Con audio castellano, la lista es solo eso (sección 4).
            val castellanos = (elegibles.filter { it.idioma == Idioma.JAPONES_CASTELLANO } + doblajes)
                .filter { excesos(it, p, pref, red = false) == 0 }
                .sortedWith(compareBy(puesto).then(porPuntos(p, pref) { it.puntos % PUNTOS_SUBS_ESPANOL }))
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
        // Sin nada que enseñar, el doblaje de reserva (el castellano, buscando latino) se ofrece para ponerlo a mano.
        if (lista.isEmpty()) {
            val deReserva = doblajes(candidatos, p, pref) { pref.contenido.reglas.veredicto(it) == Veredicto.RESERVA }
            if (deReserva.isNotEmpty()) {
                return Eleccion.SinEleccion(Motivo.SOLO_LATINO, deReserva.sortedWith(compareBy(puesto).then(porPuntos)))
            }
        }
        return Eleccion.SinEleccion(if (noCacheados.isNotEmpty()) Motivo.SOLO_NO_CACHEADO else Motivo.SIN_CALIDAD, limpia(null))
    }

    /**
     * En anime, los subtítulos en español dentro mandan sobre la calidad: sin ellos casi nunca hay castellano. Entre los que
     * valen, el puesto que les dan las reglas solo desempata.
     */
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
        val analisis = if (pref.contenido.reglas.audioAnime(c) == AudioAnime.SOLO_DOBLAJE || ClasificadorAnime.china(c) ||
            !validoParaAnime(c, p)
        ) {
            null
        } else {
            val q = ClasificadorCalidad.clasificar(c)
            val subtitulos = pref.contenido.reglas.puestoSubtitulosAnime(c)
            val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + pref.puntosDeSonido(q.audio, q.tipo) +
                puntosDeTipo(q, pref) + (if (subtitulos > 0) PUNTOS_SUBS_ESPANOL + subtitulos - 1 else 0)
            val idioma = if (pref.contenido.reglas.traeDoblajeAnime(c)) Idioma.JAPONES_CASTELLANO else Idioma.JAPONES
            Analisis(idioma, q, puntos, linea(idioma, q, origen(c), pref.contenido))
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /** Anime doblado, sin japonés, en un idioma que [vale]: en caché, ≥ mínimo, del título y no chino. */
    private fun doblajes(candidatos: List<Candidato>, p: Peticion, pref: Preferencias, vale: (Idioma) -> Boolean): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio, pref.contenido) && pref.contenido.reglas.audioAnime(it) == AudioAnime.SOLO_DOBLAJE }
            .filter { !ClasificadorAnime.china(it) && validoParaAnime(it, p) }
            .mapNotNull { c ->
                // Solo el seguro (o el que la tele ya oyó): lo probable no se elige solo (sección 4).
                val reglas = pref.contenido.reglas
                val idioma = if (ComprobacionAudio.confirmada(c, pref.contenido)) reglas.confirmado else reglas.idiomaDoblajeAnime(c, p.titulos)
                if (!vale(idioma)) return@mapNotNull null
                val q = ClasificadorCalidad.clasificar(c)
                if (q.camara || (q.alto ?: 0) < pref.altoMinimo) return@mapNotNull null
                val puntos = (pref.puntosAlto[q.alto] ?: 0) + (pref.puntosHdr[q.hdr] ?: 0) + pref.puntosDeSonido(q.audio, q.tipo) +
                    (if (pref.calidad == CalidadAutomatica.MAXIMA) puntosDeTipo(q, pref) else 0)
                Puntuado(c, idioma, q, puntos, linea(idioma, q, origen(c), pref.contenido))
            }
            .toList()

    /** Solo cuando no hay nada en el idioma que se busca: enlaces sin español, válidos, ≥ mínimo, en caché y en la red. */
    private fun versionOriginal(
        candidatos: List<Candidato>, p: Peticion, pref: Preferencias, servicios: MapaServicios, juntas: Map<String, Decision>,
    ): List<Puntuado> =
        candidatos.asSequence()
            .filter { it.enCache && !pref.contenido.reglas.puedeValer(it) && !ListaNegraFuentes.contiene(it, p.temporada, p.episodio, pref.contenido) }
            .mapNotNull { c -> analizar(c, p, pref)?.let { puntuado(c, it.copy(confirmado = true), juntas[c.publicacion], pref) } }
            .filter { it.idioma == Idioma.SIN_ESPANOL && !it.calidad.camara && (it.calidad.alto ?: 0) >= pref.altoMinimo }
            .sortedWith(compareBy<Puntuado> { servicios.puesto(it.candidato.servicio) }.then(porPuntos(p, pref)))
            .toList()
            // Para la pista con la que empieza. Solo por su dirección, porque otro enlace con el mismo fichero puede decir más.
            .onEach { x -> x.candidato.stream?.let { s -> RegistroIdioma.recordar(listOf(s.url), x.idioma, contenido = pref.contenido) } }

    private fun analizar(c: Candidato, p: Peticion, pref: Preferencias): Analisis? {
        val clave = "${p.hashCode()}|${pref.hashCode()}|${c.addon}|${c.enCache}|${c.bytes}|${c.texto}"
        synchronized(memoria) { if (memoria.containsKey(clave)) return memoria[clave] }
        analisisHechos.incrementAndGet()
        val confirmacion = ValidadorTitulo.comprobar(c, p)
        val analisis = if (confirmacion == Confirmacion.DESCARTADO) null else {
            val decision = ClasificadorIdioma.decidir(c, p.titulos, pref.contenido)
            puntuar(c, p, decision, pref).let {
                Analisis(it.idioma, it.calidad, it.puntos, it.escrita, confirmacion == Confirmacion.CONFIRMADO, decision.regla, decision.sinElPrincipal)
            }
        }
        synchronized(memoria) { memoria[clave] = analisis }
        return analisis
    }

    /**
     * Más puntos primero. Con «Calidad automática» en Máxima, antes de los puntos manda la resolución y, a igual resolución, lo que no
     * se ha vuelto a comprimir ([Preferencias.puestoDeCopia]); a puntos iguales, la de más tamaño. En anime, los subtítulos en español
     * siguen por delante de todo.
     */
    private fun porPuntos(p: Peticion, pref: Preferencias, puntos: (Puntuado) -> Int = { it.puntos }): Comparator<Puntuado> {
        if (pref.calidad != CalidadAutomatica.MAXIMA) return compareByDescending(puntos)
        return compareByDescending<Puntuado> { puntos(it) >= PUNTOS_SUBS_ESPANOL }
            .thenByDescending { pref.puntosAlto[it.calidad.alto] ?: 0 }
            .thenByDescending { pref.puestoDeCopia(it.calidad, p.duracionMin) }
            .thenByDescending(puntos)
            .thenByDescending { it.calidad.bytes ?: 0L }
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
    private fun mbps(x: Puntuado, p: Peticion): Double? = mbpsMedios(x.calidad.bytes, p.duracionMin)

    fun puntuar(c: Candidato, p: Peticion, pref: Preferencias = PreferenciasAparato.actual): Puntuado =
        puntuar(c, p, ClasificadorIdioma.decidir(c, p.titulos, pref.contenido), pref)

    private fun puntuar(c: Candidato, p: Peticion, decision: Decision, pref: Preferencias): Puntuado {
        val idioma = decision.idioma
        val q = ClasificadorCalidad.clasificar(c)
        val origen = origen(c)
        val puntos = (pref.puntosAlto[q.alto] ?: 0) +
            (pref.puntosHdr[q.hdr] ?: 0) +
            pref.puntosDeSonido(q.audio, q.tipo) +
            puntosDeTipo(q, pref) +
            puntosIdioma(idioma, pref) +
            (if (pref.origenesQueSuman.any { c.normalizado.contains(it) }) pref.puntosOrigenConfianza else 0)
        val originalEnEspanol = decision.regla == TablaIdioma.ORIGINAL_EN_ESPANOL
        return Puntuado(
            c, idioma, q, puntos, linea(idioma, q, origen, pref.contenido, originalEnEspanol),
            puestoEnDuda = TablaIdioma.puestoEnDuda(decision.regla, pref.contenido), originalEnEspanol = originalEnEspanol,
        )
    }

    /** De dónde sale el enlace, sin los emojis que ponen los addons («SGF 🔍 Proveedor» → «SGF Proveedor»). */
    internal fun origen(c: Candidato): String =
        ORIGEN.findAll(c.texto).lastOrNull()?.groupValues?.get(1)
            ?.replace(EMOJI, " ")?.replace(ESPACIOS, " ")?.trim()?.takeIf { it.isNotEmpty() } ?: c.addon

    private fun linea(idioma: Idioma, q: Calidad, origen: String, contenido: IdiomaContenido, originalEnEspanol: Boolean = false) = Escrito {
        val partes = mutableListOf(formato(idioma, q, contenido, originalEnEspanol).texto)
        q.bytes?.let { partes += tamano(it) }
        partes += origen
        partes.joinToString(" · ")
    }

    /** "4K HDR10 · Castellano DTS": lo que se ve y se oye. */
    internal fun principal(idioma: Idioma, q: Calidad): String = formato(idioma, q).texto

    /**
     * Lo mismo por partes, para las insignias. El códec solo va con el español que se dice cuál es y con el japonés. El latino
     * solo se nombra si es lo que se busca ([contenido]); [originalEnEspanol], como en [Puntuado.originalEnEspanol].
     */
    internal fun formato(
        idioma: Idioma, q: Calidad, contenido: IdiomaContenido = PreferenciasAparato.contenido, originalEnEspanol: Boolean = false,
    ): Formato {
        val audio = nombreAudio(q.audio)
        val (nombre, codec) = if (contenido == IdiomaContenido.VERSION_ORIGINAL) enVersionOriginal(idioma, audio) else when (idioma) {
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Escrito { Frases.pistas.castellano } to audio
            Idioma.SIN_ESPANOL -> Escrito { Frases.pistas.versionOriginal } to null
            Idioma.JAPONES -> Escrito { Frases.pistas.japones } to audio
            Idioma.JAPONES_CASTELLANO -> Escrito { Frases.contenido(contenido).animeConDoblaje } to audio
            Idioma.LATINO if contenido.reglas.veredicto(idioma) == Veredicto.BUENO ->
                Escrito { if (originalEnEspanol) Frases.pistas.espanol else Frases.pistas.latino } to audio
            else -> Escrito { Frases.pistas.idiomaPorConfirmar } to null
        }
        val resolucion = when (q.alto) { 2160 -> "4K"; null -> null; else -> "${q.alto}p" }
        return Formato(resolucion, q.hdr, nombre, codec)
    }

    /** Lo mismo buscando la versión original, donde el [idioma] solo dice si la trae ([ReglasOriginal]). */
    private fun enVersionOriginal(idioma: Idioma, audio: String?): Pair<Escrito, String?> = when (idioma) {
        Idioma.SIN_ESPANOL -> Escrito { Frases.pistas.versionOriginal } to audio
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE, Idioma.LATINO -> Escrito { frasesOriginal().otrosIdiomas } to null
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> Escrito { Frases.pistas.japones } to audio
        Idioma.DUDOSO -> Escrito { Frases.pistas.idiomaPorConfirmar } to null
    }

    private fun frasesOriginal() = Frases.contenido(IdiomaContenido.VERSION_ORIGINAL) as FrasesContenidoOriginal

    /** El idioma que nombra un enlace de la reserva de la versión original, si nombra uno solo: «Francés». */
    private fun unicoIdioma(c: Candidato): String? = IdiomasDelNombre.leer(c.texto, TitulosTmdb()).idiomas.singleOrNull()?.let { codigo ->
        val local = Frases.formatos.local
        Locale.forLanguageTag(codigo).getDisplayLanguage(local).takeIf { codigo != MarcasOriginal.OTRO && it.isNotBlank() && it != codigo }
            ?.replaceFirstChar { it.titlecase(local) }
    }

    /**
     * Lo que enseña la lista de una fuente: como [formato], pero con el castellano (y el latino) el códec solo va si el nombre
     * lo atribuye sin duda a esa pista ([ClasificadorCalidad.audioEtiqueta]); si no, «Castellano» a secas. Solo cambia el
     * texto: el orden, la elección y las repetidas siguen con [formato].
     */
    internal fun formato(
        idioma: Idioma, q: Calidad, c: Candidato, contenido: IdiomaContenido = PreferenciasAparato.contenido, originalEnEspanol: Boolean = false,
    ): Formato {
        val f = formato(idioma, q, contenido, originalEnEspanol)
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) return when (contenido.reglas.veredicto(idioma)) {
            Veredicto.BUENO -> f.copy(audio = nombreAudio(ClasificadorCalidad.audioEtiqueta(c)))
            Veredicto.RESERVA -> f.copy(nombre = Escrito { unicoIdioma(c) ?: frasesOriginal().otrosIdiomas })
            else -> f
        }
        val audio = when {
            idioma == Idioma.CASTELLANO_SEGURO || idioma == Idioma.CASTELLANO_PROBABLE -> ClasificadorCalidad.audioEtiqueta(c)
            idioma != Idioma.LATINO || f.audio == null -> return f
            // Obra original en español: su pista la dicen las mismas palabras que al castellano.
            originalEnEspanol -> ClasificadorCalidad.audioEtiqueta(c)
            else -> ClasificadorCalidad.audioEtiquetaLatino(c)
        }
        return f.copy(audio = nombreAudio(audio))
    }

    private fun nombreAudio(a: Audio?): String? = when (a) {
        Audio.AC3 -> "AC-3"; Audio.DTS -> "DTS"; Audio.EAC3 -> "E-AC-3"; Audio.TRUEHD -> "TrueHD"
        Audio.DTSHD -> "DTS-HD"; Audio.AAC -> "AAC"; Audio.OTRO, null -> null
    }

    internal fun tamano(bytes: Long): String = Frases.formatos.gigas(bytes / 1e9)
}
