package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.ReglasSubtitulos
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.domain.model.Subtitle
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.text.Normalizer

/**
 * Lo que ofrece el panel de subtítulos: solo castellano de España o, viendo en latino, cualquier español. [externos] son
 * todos los de fuera en español, en el orden de `OrdenSubtitulos` (los apartados al final); [completoExterno] es el mejor
 * de ellos que no está apartado.
 */
data class OpcionesSubtitulos(
    val forzados: TrackInfo?,
    val completoInterno: TrackInfo?,
    val completoExterno: Subtitle?,
    val externos: List<Externo> = emptyList(),
    /** Pistas del vídeo que dicen castellano y, leídas mientras sonaban, son traducción automática: solo se ofrecen a mano. Las latinas no salen. */
    val internasApartadas: List<InternaApartada> = emptyList(),
    /** Qué español se sabe que es [completoInterno], para ponerle nombre. */
    val varianteInterna: VarianteTexto = VarianteTexto.NO_SE_SABE,
    /** Si para ponerse solo va antes [completoExterno] que [completoInterno]. Solo en versión original ([SubtitulosEspanol]). */
    val externoPrimero: Boolean = false,
) {
    /** El del vídeo que se pone solo. El panel enseña [completoInterno] aunque vaya detrás. */
    val internoParaPoner: TrackInfo? get() = completoInterno.takeUnless { externoPrimero }

    val hayCastellano: Boolean get() = forzados != null || completoInterno != null || completoExterno != null
}

/** Una pista del vídeo apartada por su texto: traducción automática (lo latino no se ofrece). */
data class InternaApartada(val pista: TrackInfo)

enum class EleccionSubtitulos { FORZADOS, CASTELLANO, DESACTIVADOS }

/**
 * Subtítulos en castellano y nada más, o los que digan las reglas de cada idioma del contenido
 * ([com.nuvio.tv.balootv.fuentes.ReglasContenido]). Muchas pistas latinas van como "spa"/"es" a secas: decide el nombre
 * ("Latino", "LAT", "Latinoamérica", "México") o la región (es-419, es-MX…). Solo es castellano un código
 * español sin región o con región ES.
 */
object SubtitulosCastellano {

    private val CODIGOS = setOf("es", "spa", "spn", "esp", "es-es", "spa-es", "castellano", "spanish", "espanol", "español")
    // "Latin American", "Spanish (Latin America)": así llaman a la pista latina los discos y las plataformas.
    private val LATINO = Regex("""\blat(?:ino|inoamerica(?:no)?|am|am\.|in)?\b|latinoamerica|mexic|\b419\b""")

    /** De cualquier español, diga la región que diga. */
    internal fun esEspanol(idioma: String?): Boolean {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
        return codigo in CODIGOS || IdiomaPista.grupo(codigo) == "es"
    }

    fun esCastellano(idioma: String?, nombre: String?): Boolean {
        val codigo = idioma?.trim()?.lowercase()?.replace('_', '-') ?: return false
        if (codigo !in CODIGOS) return false
        return !LATINO.containsMatchIn(normalizar(nombre.orEmpty()))
    }

    /**
     * [lecturas] es lo leído del texto de los de fuera y [fichero], el nombre del fichero que suena: sin ellos,
     * los de fuera van en el orden del addon, como antes de leerlos.
     */
    fun opciones(
        internas: List<TrackInfo>,
        externos: List<Subtitle>,
        lecturas: Map<String, LecturaTexto> = emptyMap(),
        fichero: String? = null,
        lecturasInternas: Map<String, LecturaTexto> = emptyMap(),
        /** El orden de las fuentes de subtítulos instaladas (sus nombres): desempata y reparte ([OrdenSubtitulos.ordenar]). */
        fuentes: List<String> = emptyList(),
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): OpcionesSubtitulos {
        val reglas = contenido.reglas
        // Una pista del vídeo que dice castellano y, leída en vivo, es latina o automática no cuenta (regla común 3.1). La
        // automática sale apartada; la latina no sale.
        val leidas = internas.filter { reglas.esSubtitulo(it.language, it.name) }.mapNotNull { t -> lecturasInternas[claveInterna(t)]?.let { t to it } }
        val latinas = leidas.filter { reglas.textoApartado(it.second.variante) }.map { it.first }
        val apartadas = leidas.filter { it.second.automatica && it.first !in latinas }.map { InternaApartada(it.first) }
        // Forzados y completos se deciden con todas las castellanas por etiqueta y lo apartado se quita después, para que
        // unos forzados no pasen a ser los completos al apartar la pista completa (como el móvil).
        val fuera = (latinas + apartadas.map { it.pista }).toSet()
        val castellanas = internas.filter { reglas.esSubtitulo(it.language, it.name) }
        // Donde valen varios españoles (en castellano solo hay uno), cada uno trae sus forzados y sus completos: dos pistas
        // sin nombre de regiones distintas son dos completas, no unas forzadas y otras completas. Aquí cuenta lo que dice cada
        // pista y no el nombre del fichero, que las juntaría.
        val porVariante = castellanas.groupBy { reglas.varianteSubtitulo(it.language, it.name, null, deFuera = false) }.toList()
            .sortedByDescending { (dicha, _) -> reglas.puestoSubtitulo(dicha) }
            .map { (_, pistas) -> forzadosYCompletos(pistas, fuera) }
        val completa = porVariante.flatMap { it.second }
            .map { it to variante(it, lecturasInternas[claveInterna(it)]?.variante, fichero, internas, reglas) }
            .maxByOrNull { (_, v) -> reglas.puestoSubtitulo(v) }
        // De fuera ya no vale el primero que dice ser español: latinos y automáticos iban primeros.
        val ordenados = OrdenSubtitulos.ordenar(externos, lecturas, fichero, fuentes, contenido)
        return OpcionesSubtitulos(
            forzados = porVariante.firstNotNullOfOrNull { it.first },
            completoInterno = completa?.first,
            completoExterno = OrdenSubtitulos.mejor(ordenados)?.subtitulo,
            externos = ordenados,
            internasApartadas = apartadas,
            varianteInterna = completa?.second ?: VarianteTexto.NO_SE_SABE,
        )
    }

    /** Entre las [pistas] del mismo español, los forzados y las completas, la mejor primero. Las de [fuera] no se ofrecen. */
    private fun forzadosYCompletos(pistas: List<TrackInfo>, fuera: Set<TrackInfo>): Pair<TrackInfo?, List<TrackInfo>> {
        val sinMarca = pistas.filterNot(::esForzada)
        // Muchas copias españolas traen dos pistas en castellano sin nombre ni marca: la primera, la que se pone sola,
        // son los forzados, y la otra los completos. Visto en el móvil (una película reciente):
        // «Castellano» ponía la de forzados y no salía nada. Regla del móvil (balootv-movil 1d8b0f7).
        // Solo si no se distinguen por el nombre: «Castellano» y «Castellano SDH» (o «… PGS») son dos completos.
        val forzadosSinMarca = sinMarca
            .takeIf { pistas.none(::esForzada) && it.size >= 2 && it.map { t -> normalizar(t.name) }.distinct().size == 1 }
            ?.let { varias -> varias.firstOrNull { it.isDefault } ?: varias.first() }
            ?.takeIf { !COMPLETOS.containsMatchIn(normalizar(it.name)) }
        val completas = sinMarca.filter { it != forzadosSinMarca && it !in fuera }
        // Si el nombre no las distingue, la completa suele ser la última: en una copia española la segunda
        // de tres no tenía ni una línea en los diálogos. Regla del móvil (balootv-movil e3a037e).
        val indistinguibles = completas.size >= 2 && completas.map { normalizar(it.name) }.distinct().size == 1
        return (pistas.firstOrNull(::esForzada) ?: forzadosSinMarca)?.takeIf { it !in fuera } to
            if (indistinguibles) completas.reversed() else completas
    }

    /**
     * Qué español es la pista [t]: lo leído de ella ([leida]), lo que dice o, si no dice nada, lo que diga el nombre del [fichero].
     * Eso último, solo si entre las demás [internas] no hay ya unos completos que se digan de ese español: en un fichero latino con
     * «es-419» y «es», la segunda suele ser la de España.
     */
    internal fun variante(t: TrackInfo, leida: VarianteTexto?, fichero: String?, internas: List<TrackInfo>, reglas: ReglasSubtitulos): VarianteTexto {
        fun dicha(de: TrackInfo, texto: VarianteTexto?) = reglas.varianteSubtitulo(de.language, de.name, texto, deFuera = false)
        dicha(t, leida).let { if (it != VarianteTexto.NO_SE_SABE) return it }
        val delFichero = reglas.varianteDelFichero(fichero)
        if (delFichero == VarianteTexto.NO_SE_SABE) return delFichero
        val yaEsta = internas.any { it != t && !esForzada(it) && reglas.esSubtitulo(it.language, it.name) && dicha(it, null) == delFichero }
        return if (yaEsta) VarianteTexto.NO_SE_SABE else delFichero
    }

    /** La clave de una pista del vídeo para lo leído en vivo ([LecturaEnVivo]). */
    fun claveInterna(t: TrackInfo): String = "${t.index}|${t.trackId}|${t.language}|${t.name}"

    /** Lo que está puesto ahora, en los términos del panel: [seleccionada] es el índice de la pista interna (−1, ninguna). */
    fun eleccion(opciones: OpcionesSubtitulos, internas: List<TrackInfo>, seleccionada: Int, conAddon: Boolean): EleccionSubtitulos = when {
        conAddon -> EleccionSubtitulos.CASTELLANO
        seleccionada < 0 -> EleccionSubtitulos.DESACTIVADOS
        internas.firstOrNull { it.index == seleccionada } == opciones.forzados -> EleccionSubtitulos.FORZADOS
        else -> EleccionSubtitulos.CASTELLANO
    }

    /**
     * Al cambiar de audio en el panel: qué subtítulos poner, o null para dejarlos. Con audio que no es castellano
     * hacen falta los completos (en la 1.1.8 se quedaban «Solo forzados» con audio en inglés); al volver al castellano,
     * los forzados, como al empezar. Si el usuario ha elegido los subtítulos a mano ([aMano]), no se tocan.
     */
    fun alCambiarAudio(audioCastellano: Boolean, actual: EleccionSubtitulos, opciones: OpcionesSubtitulos, aMano: Boolean): EleccionSubtitulos? {
        if (aMano) return null
        val hayCompletos = opciones.completoInterno != null || opciones.completoExterno != null
        return when {
            !audioCastellano && actual != EleccionSubtitulos.CASTELLANO && hayCompletos -> EleccionSubtitulos.CASTELLANO
            audioCastellano && actual == EleccionSubtitulos.CASTELLANO ->
                if (opciones.forzados != null) EleccionSubtitulos.FORZADOS else EleccionSubtitulos.DESACTIVADOS
            else -> null
        }
    }

    /** Unos de fuera que son forzados, por su id, su dirección o su addon (como los busca la elección automática). */
    fun esForzadoDeFuera(s: Subtitle): Boolean =
        listOf(s.id, s.url, s.addonName).any { it.contains("forced", ignoreCase = true) }

    private val FORZADOS = Regex("forzad|forced")
    private val COMPLETOS = Regex("""complet|full|sdh|sordos|\bcc\b""")

    private fun esForzada(t: TrackInfo): Boolean = t.isForced || FORZADOS.containsMatchIn(normalizar(t.name))

    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}
