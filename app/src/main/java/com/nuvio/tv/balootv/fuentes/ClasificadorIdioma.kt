package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido

/**
 * Idioma del audio en castellano, de más a menos fiable. Los dos primeros se eligen solos y salen juntos en la lista
 * principal; DUDOSO va plegado en «Ver N en duda» (regla común, sección 4 bis).
 */
/** JAPONES: solo lo pone el selector en anime (audio japonés en versión original). */
/** [JAPONES_CASTELLANO]: anime en japonés que trae además el doblaje pedido, el castellano o, viendo el contenido en latino, el latino
 * (se elige en el reproductor). El nombre es el del castellano porque va guardado. */
enum class Idioma { CASTELLANO_SEGURO, CASTELLANO_PROBABLE, DUDOSO, LATINO, SIN_ESPANOL, JAPONES, JAPONES_CASTELLANO }

/**
 * El [idioma] de un enlace y la [regla] que lo decide, por su número en [TablaIdioma]. [sinElPrincipal], solo en versión original
 * ([SenalesOriginal.sinElPrincipal]).
 */
data class Decision(val idioma: Idioma, val regla: String, val sinElPrincipal: Boolean = false)

/**
 * Clasifica el idioma de un enlace con las señales de docs/proyecto/investigacion-fuentes.md:
 * marcas de latino (ganan salvo que también haya marca castellana), título hispanoamericano de TMDB,
 * origen español, marcas de castellano, remux multiidioma con "Spa" y "Dual" sin contexto. Aquí están las expresiones;
 * las señales de cada enlace, en [SenalesEnlace], y qué se decide con ellas y en qué orden, en [TablaIdioma].
 */
object ClasificadorIdioma {

    // También «Latin American», «ES-MX», «latinoamericana» o «hispano», como lo dicen las copias de plataforma.
    internal val LATINO = Regex(
        """\b(lat|latino|latam|latinoamerica|latinoamerican[oa]s?|hispano|hispanoamerican[oa]s?|es-419|es[-_]mx|latin\W{0,2}americ(?:a|an))\b|🇲🇽"""
    )
    // Palabras que solo usan las publicaciones de España. "Dream Cast" es un estudio de doblaje ruso.
    internal val CASTELLANO = Regex("""castellano|(?<!dream )\bcast\b|\[esp]|\besp\b""")
    // "Spanish"/"Spa": en discos europeos suele ser castellano; en ripeos de plataformas y anime, a menudo latino.
    internal val ESPANOL = Regex("""\bspanish\b|\bespanol\b|\bspa\b""")
    internal val CASTELLANO_EXPLICITO = Regex("""castellano|\bcast\b""")
    internal val LENGUAS_EN_INGLES = Regex("""\b(english|french|german|italian|portuguese|russian|japanese|hindi|polish|czech|hungarian|turkish|ukrainian)\b""")
    internal val OTRAS_LENGUAS = Regex("""\b(english|eng|french|fre|fra|german|ger|deu|italian|ita|portuguese|por|russian|rus|japanese|jpn|hindi|multi|dubs?)\b""")
    internal val PLATAFORMA = Regex("""\bweb\b|web-?dl|webrip|webmux|dlmux|\b(amzn|nf|dsnp|hmax|atvp|cr)\b""")
    // Listas de subtítulos ("Sub (Rus Eng Esp)", "💬 🇪🇸 🇬🇧"): sus idiomas no son los del audio.
    // También "[Multi Sub] [EN|FR|ESP]": la lista puede ir en otro corchete justo después.
    private val SUBTITULOS = Regex("""\b(multi ?)?(subs?|subtitles|subtitulos|subtitulado)\b[)\]]?\s*[(\[][^)\]]*[)\]]|💬[^/\n|]*|$SUB_SIN_CORCHETES""")
    // "Sub Rus Eng Spa Fra" (publicaciones rusas), sin paréntesis: la lista de lenguas que sigue a "Sub" es de subtítulos.
    // También con códigos de dos letras («Subs: EN, ES», «Sub ES», «Subs ES-EN»).
    private const val SUB_SIN_CORCHETES =
        """\bsubs?\b(?:[ ,/+:.-]+(?:rus|eng|spa|esp|fra|fre|ger|deu|ita|por|ukr|pol|chi|jpn|kor|ara|heb|tur|dut|nld|cze|hun|swe|nor|dan|fin|gre|rum|bul|hrv|srp|tha|vie|ind|hin|es|en|fr|it|de|pt|ru|ja|jp|ko|zh|ar|nl|pl)\b)+"""
    internal val DUAL = Regex("""\bdual\b""")
    // «Español Latino», «Spanish (Latin American)», «Español (México)», «Mexican Spanish»: ese «español» es el nombre
    // del latino, no otra pista (regla común, sección 4). «Spa.Lat»
    // son dos pistas y sigue en duda. «México» suelto no cuenta: puede ser parte del título.
    private val ESPANOL_LATINO = Regex(
        """\b(?:espanol|spanish)\W{0,3}(?:latino|latinoamerica|latinoamerican[oa]s?|latin\W{0,2}americ(?:a|an)|latam|hispano|hispanoamerican[oa]s?|mexic(?:o|an[oa]?))\b""" +
            """|\b(?:latin\W{0,2}american|mexican[oa]?|latinoamerican[oa]|hispano)\W{0,3}(?:spanish|espanol)\b"""
    )
    // «Spanish»/«Spa» a secas puede ser latino (la auditoría lo encontró): solo es probable con algo más de España.
    internal val ESPANA = Regex("""\bespanol\b|\bcastilian\b|\bspain\b|\bespana\b|\bes-es\b""")
    // «Část» (checo, «parte») se queda en «cast» al quitar los acentos: no es castellano (auditoría, sección 4).
    private val CAST_CHECO = Regex("""(?iu)(?<!\p{L})č[áa]st(?!\p{L})""")
    // Algunos addons listan las pistas de audio reales tras 🎙 (sin el selector de variación, que quita la normalización).
    private val AUDIO_MARCADO = Regex("""🎙([^/
💬]*)""")
    private const val BANDERA_ESPANA = "🇪🇸"
    private const val BANDERA_REINO_UNIDO = "🇬🇧"
    internal const val BANDERA_MEXICO = "🇲🇽"
    // Una bandera: dos letras de indicador regional seguidas.
    private val BANDERA = Regex("""[\x{1F1E6}-\x{1F1FF}]{2}""")
    // «ES» en mayúsculas como código de idioma («[ES+EN]», «FR-EN-ES», «ES PCM 5.1»), en el texto sin normalizar: en
    // minúsculas es una palabra o un dominio («.es»). Dentro del título («LA VIDA ES BELLA») no cuenta: se quita antes
    // (ver [diceEs]). «ES-419» y «ES-LAT» los coge antes el latino.
    internal val ES_MAYUSCULAS = Regex("""(?<![\p{L}\p{N}])ES(?![\p{L}\p{N}])""")
    // «DTS-ES» es un formato de sonido, no castellano.
    private val DTS_ES = Regex("""(?i)\bdts[-. ]?es\b""")
    // «ES» con algo que lo delata como código de idioma: entre corchetes, junto a otro código («ES-EN», «FR/ES») o
    // delante del sonido («ES AC3»). En un nombre todo en mayúsculas es lo que hace falta (ver [diceEs]).
    private const val CODIGOS = "EN|ENG|FR|FRE|FRA|IT|ITA|DE|GER|DEU|PT|POR|JP|JA|JAP|JPN|RU|RUS|CAT|EUS|GL|PL|NL|KO|ZH"
    private val ES_CODIGO = Regex(
        """[\[(]\s*ES\s*[\])]|(?<![\p{L}\p{N}])ES\s*[-+/|,]\s*(?:$CODIGOS)(?![\p{L}\p{N}])|(?<![\p{L}\p{N}])(?:$CODIGOS)\s*[-+/|,]\s*ES(?![\p{L}\p{N}])""" +
            """|(?<![\p{L}\p{N}])ES\s+(?:PCM|AC-?3|E-?AC-?3|DD\+?|DDP|DTS|AAC|FLAC|TRUE-?HD|OPUS|MP3)(?![\p{L}\p{N}])"""
    )
    private val PALABRA = Regex("""[\p{L}\p{N}]+""")
    private val SUBTITULOS_SIN_NORMALIZAR = Regex(SUBTITULOS.pattern, RegexOption.IGNORE_CASE)
    // Orígenes españoles, por su dominio o su grupo en el nombre (lista configurable, OrigenesLocales). Sin ella,
    // mandan las marcas de idioma.
    internal val ORIGEN_ES = OrigenesLocales.alternativas(OrigenesLocales.espanoles)?.let(::Regex)
    // Algunos addons ponen la etiqueta del proveedor ("⚙️ Proveedor", "🌐 Proveedor") y eso no basta: hay proveedores
    // españoles que también indexan publicaciones internacionales sin castellano. Solo cuenta como origen español si
    // el nombre lleva además alguna marca de las publicaciones de España.
    // Sin el selector de variación: la normalización lo quita.
    private val ETIQUETA_PROVEEDOR = OrigenesLocales.alternativas(OrigenesLocales.etiquetasProveedor)
        ?.let { Regex("""(?:⚙|🌐)\x{FE0F}?\s*(?:$it)""") }
    private val MARCA_ESPANA = Regex("""castellano|\bcast\b|\besp\b|\bspa\b|spanish|espanol|\bdual\b|\bcap\.?\s?\d{3,4}\b""")

    // Cualquier pista de español (o de latino, para que el latino se clasifique como tal). Sin ninguna, el
    // resultado es SIN_ESPANOL y se puede saltar todo lo demás: la mayoría de enlaces globales están en inglés.
    // También los nombres de las webs españolas, si los hay.
    private val PISTA = Regex(
        listOfNotNull("""castellano|\bcast\b|\besp|\bspa|espanol|\bdual\b|\blat|es-419|es[-_]mx|hispan|🇲🇽""", OrigenesLocales.alternativas(OrigenesLocales.espanoles))
            .joinToString("|")
    )

    /** El texto con los nombres del latino («Español (México)», «Spanish (Latin American)») dichos «latino». */
    private fun conLatinoDicho(t: String): String =
        if ("latin" in t || "mexic" in t || "hispan" in t) t.replace(ESPANOL_LATINO, " latino ") else t

    /**
     * La 🇪🇸 sale fuera de la lista de pistas que pone el addon tras 🎙. Esa lista traduce la etiqueta de idioma de cada
     * pista a una bandera, y una latina también es «spa»: la bandera de ahí dice lo mismo que «spa» a secas. Un remux
     * 4K de 90,8 GB con solo «🎙 🇪🇸 🇬🇧» traía dos pistas «spa» sin nombre, y las dos eran el doblaje latino.
     */
    internal fun banderaFueraDePistas(t: String): Boolean = BANDERA_ESPANA in t.replace(AUDIO_MARCADO, " ")

    /** Lleva 🇪🇸 y ninguna otra bandera salvo la del Reino Unido. */
    internal fun soloBanderaEspana(t: String): Boolean {
        val banderas = BANDERA.findAll(t).map { it.value }.toSet()
        return BANDERA_ESPANA in banderas && banderas.all { it == BANDERA_ESPANA || it == BANDERA_REINO_UNIDO }
    }

    /**
     * El texto en palabras con las dos correcciones de la auditoría (sección 4): sin el «část» checo y con
     * «español latino» dicho «latino». Para el clasificador del anime, que trabaja en palabras.
     */
    internal fun palabras(texto: String): String {
        val sinCheco = if (('č' in texto || 'Č' in texto)) texto.replace(CAST_CHECO, " ") else texto
        return conLatinoDicho(comoPalabras(sinCheco))
    }

    fun puedeSerEspanol(c: Candidato): Boolean =
        PISTA.containsMatchIn(c.normalizado) || soloBanderaEspana(c.normalizado) || ES_MAYUSCULAS.containsMatchIn(c.texto)

    /** Lo mismo para el latino. «Dual» a secas no basta, porque en latino no vale. */
    fun puedeSerLatino(c: Candidato): Boolean =
        MarcasLatino.PISTA.containsMatchIn(c.normalizado) || ES_MAYUSCULAS.containsMatchIn(c.texto) ||
            ORIGEN_ES?.containsMatchIn(c.normalizado) == true || FirmasLatinas.alFinal?.containsMatchIn(c.normalizado) == true

    /** «ES» como código de idioma, fuera de las listas de subtítulos y de los títulos de TMDB que lleven la palabra «es». */
    internal fun diceEs(c: Candidato, titulos: TitulosTmdb): Boolean {
        var texto = c.texto.replace(SUBTITULOS_SIN_NORMALIZAR, " ")
        if (!ES_MAYUSCULAS.containsMatchIn(texto)) return false
        texto = texto.replace(DTS_ES, " ")
        listOfNotNull(titulos.es, titulos.mx, titulos.original, titulos.en)
            .map { t -> PALABRA.findAll(t).map { it.value }.toList() }
            .filter { palabras -> palabras.any { it.equals("es", ignoreCase = true) } }
            .forEach { palabras ->
                val titulo = Regex(palabras.joinToString("""[\W_]+""") { Regex.escape(it) }, RegexOption.IGNORE_CASE)
                texto = texto.replace(titulo, " ")
            }
        // En una línea toda en mayúsculas «ES» puede ser una palabra del título («ES», título alemán): ahí solo cuenta
        // si algo lo delata como código de idioma.
        return texto.lineSequence().any { l ->
            ES_MAYUSCULAS.containsMatchIn(l) && (l.any { it.isLowerCase() } || ES_CODIGO.containsMatchIn(l))
        }
    }

    /** El idioma de un enlace para quien quiere ver el contenido en [contenido]. */
    fun clasificar(
        c: Candidato,
        titulos: TitulosTmdb = TitulosTmdb(),
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Idioma = SenalesEnlace(c, titulos).let { TablaIdioma.decide(it, contenido).idioma(it) }

    /** Lo mismo, diciendo también la fila de [TablaIdioma] que lo decide. */
    fun decidir(
        c: Candidato,
        titulos: TitulosTmdb = TitulosTmdb(),
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Decision {
        val senales = SenalesEnlace(c, titulos)
        val fila = TablaIdioma.decide(senales, contenido)
        return Decision(fila.idioma(senales), fila.id, contenido == IdiomaContenido.VERSION_ORIGINAL && senales.enOriginal.sinElPrincipal)
    }

    /** El texto normalizado sin las listas de subtítulos y con las dos correcciones de la auditoría. */
    internal fun textoDelAudio(c: Candidato): String {
        // Las dos correcciones de la auditoría solo se miran si hace falta: esto corre en la tele con cientos de enlaces.
        val checo = ('č' in c.texto || 'Č' in c.texto) && CAST_CHECO.containsMatchIn(c.texto)
        val base = if (checo) normalizar(c.texto.replace(CAST_CHECO, " ")) else c.normalizado
        return conLatinoDicho(base.replace(SUBTITULOS, " "))
    }

    /**
     * El mismo texto, ya sin ningún «latino» que no sea del audio. El de los subtítulos se quita antes que sus listas: si se
     * borrara primero «Subs Eng», el «Lat» de «Subs Eng Lat» se quedaría suelto y parecería del audio.
     */
    internal fun textoDelAudioSinOtroLatino(c: Candidato): String {
        val sinTitulo = if ("lat" in c.texto) c.texto.replace(MarcasLatino.LAT_DEL_TITULO, " ") else c.texto
        val base = if (sinTitulo == c.texto && 'č' !in c.texto && 'Č' !in c.texto) c.normalizado else normalizar(sinTitulo.replace(CAST_CHECO, " "))
        val sinLatinoAjeno = base.replace(MarcasLatino.NO_DICE_IDIOMA, " ")
            .replace(MarcasLatino.SUBTITULOS_LATINOS, " ")
            .replace(MarcasLatino.LATINO_SUBTITULADO, " ")
        // Otra vez al final, por «Latin American Spanish Subs», que hasta ahí no se dice «latino».
        return conLatinoDicho(sinLatinoAjeno.replace(SUBTITULOS, " ")).replace(MarcasLatino.SUBTITULOS_LATINOS, " ")
    }

    /** Lo que el addon pone tras 🎙 en el texto del audio, o null si no dice qué pistas lleva. */
    internal fun pistasDichas(t: String): String? = AUDIO_MARCADO.find(t)?.groupValues?.get(1)

    /** Entre las banderas de [texto] está la de España. */
    internal fun banderaDeEspana(texto: String): Boolean = BANDERA.findAll(texto).any { it.value == BANDERA_ESPANA }

    /** El addon dice qué pistas de audio lleva (🎙) y no está la bandera de España. */
    internal fun pistasSinEspanol(t: String): Boolean = AUDIO_MARCADO.find(t)?.let { BANDERA_ESPANA !in it.groupValues[1] } ?: false

    /**
     * Títulos de España y México en palabras, solo si son distintos entre sí (si coinciden no distinguen nada).
     * Se comparan sin palabras de una letra, para que "SPY x FAMILY" y "SPY×FAMILY" cuenten como el mismo.
     */
    internal fun titulosDistintos(titulos: TitulosTmdb): Pair<String?, String?> {
        // Sin traducción de España, TMDB usa el título original (cine español); si no se
        // tomara, el título mexicano igual al original delataría un falso latino.
        val es = (titulos.es ?: titulos.original)?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val mx = titulos.mx?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val sinLetrasSueltas = { s: String -> s.split(' ').filter { it.length > 1 }.joinToString(" ") }
        return if (es != null && mx != null && sinLetrasSueltas(es) == sinLetrasSueltas(mx)) null to null else es to mx
    }

    /** Origen español fiable: el dominio o el grupo en el nombre, o la etiqueta del proveedor con una marca de España. */
    internal fun origenEspanol(t: String): Boolean {
        val origen = ORIGEN_ES ?: return false
        if (!origen.containsMatchIn(t)) return false
        if (origen.containsMatchIn(ETIQUETA_PROVEEDOR?.let { t.replace(it, " ") } ?: t)) return true
        return MARCA_ESPANA.containsMatchIn(t)
    }

    internal fun contiene(palabras: String, titulo: String): Boolean = " $palabras ".contains(" $titulo ")
}
