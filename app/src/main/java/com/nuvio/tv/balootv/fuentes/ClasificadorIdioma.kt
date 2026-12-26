package com.nuvio.tv.balootv.fuentes

/**
 * Idioma del audio en castellano, de más a menos fiable. Los dos primeros se eligen solos y salen juntos en la lista
 * principal; DUDOSO va plegado en «Ver N en duda» (regla común, sección 4 bis).
 */
/** JAPONES: solo lo pone el selector en anime (audio japonés en versión original). */
/** [JAPONES_CASTELLANO]: anime en japonés que trae además una pista en castellano (se elige en el reproductor). */
enum class Idioma { CASTELLANO_SEGURO, CASTELLANO_PROBABLE, DUDOSO, LATINO, SIN_ESPANOL, JAPONES, JAPONES_CASTELLANO }

/**
 * Clasifica el idioma de un enlace con las señales de docs/proyecto/investigacion-fuentes.md:
 * marcas de latino (ganan salvo que también haya marca castellana), título hispanoamericano de TMDB,
 * origen español, marcas de castellano, remux multiidioma con "Spa" y "Dual" sin contexto.
 */
object ClasificadorIdioma {

    // También «Latin American», «ES-MX», «latinoamericana» o «hispano», como lo dicen las copias de plataforma.
    private val LATINO = Regex(
        """\b(lat|latino|latam|latinoamerica|latinoamerican[oa]s?|hispano|hispanoamerican[oa]s?|es-419|es[-_]mx|latin\W{0,2}americ(?:a|an))\b|🇲🇽"""
    )
    // Palabras que solo usan las publicaciones de España. "Dream Cast" es un estudio de doblaje ruso.
    private val CASTELLANO = Regex("""castellano|(?<!dream )\bcast\b|\[esp]|\besp\b""")
    // "Spanish"/"Spa": en discos europeos suele ser castellano; en ripeos de plataformas y anime, a menudo latino.
    private val ESPANOL = Regex("""\bspanish\b|\bespanol\b|\bspa\b""")
    private val CASTELLANO_EXPLICITO = Regex("""castellano|\bcast\b""")
    private val LENGUAS_EN_INGLES = Regex("""\b(english|french|german|italian|portuguese|russian|japanese|hindi|polish|czech|hungarian|turkish|ukrainian)\b""")
    private val OTRAS_LENGUAS = Regex("""\b(english|eng|french|fre|fra|german|ger|deu|italian|ita|portuguese|por|russian|rus|japanese|jpn|hindi|multi|dubs?)\b""")
    private val PLATAFORMA = Regex("""\bweb\b|web-?dl|webrip|webmux|dlmux|\b(amzn|nf|dsnp|hmax|atvp|cr)\b""")
    // Listas de subtítulos ("Sub (Rus Eng Esp)", "💬 🇪🇸 🇬🇧"): sus idiomas no son los del audio.
    // También "[Multi Sub] [EN|FR|ESP]": la lista puede ir en otro corchete justo después.
    private val SUBTITULOS = Regex("""\b(multi ?)?(subs?|subtitles|subtitulos|subtitulado)\b[)\]]?\s*[(\[][^)\]]*[)\]]|💬[^/\n|]*|$SUB_SIN_CORCHETES""")
    // "Sub Rus Eng Spa Fra" (publicaciones rusas), sin paréntesis: la lista de lenguas que sigue a "Sub" es de subtítulos.
    // También con códigos de dos letras («Subs: EN, ES», «Sub ES», «Subs ES-EN»).
    private const val SUB_SIN_CORCHETES =
        """\bsubs?\b(?:[ ,/+:.-]+(?:rus|eng|spa|esp|fra|fre|ger|deu|ita|por|ukr|pol|chi|jpn|kor|ara|heb|tur|dut|nld|cze|hun|swe|nor|dan|fin|gre|rum|bul|hrv|srp|tha|vie|ind|hin|es|en|fr|it|de|pt|ru|ja|jp|ko|zh|ar|nl|pl)\b)+"""
    private val DUAL = Regex("""\bdual\b""")
    // «Español Latino», «Spanish (Latin American)», «Español (México)», «Mexican Spanish»: ese «español» es el nombre
    // del latino, no otra pista (regla común, sección 4). «Spa.Lat»
    // son dos pistas y sigue en duda. «México» suelto no cuenta: puede ser parte del título.
    private val ESPANOL_LATINO = Regex(
        """\b(?:espanol|spanish)\W{0,3}(?:latino|latinoamerica|latinoamerican[oa]s?|latin\W{0,2}americ(?:a|an)|latam|hispano|hispanoamerican[oa]s?|mexic(?:o|an[oa]?))\b""" +
            """|\b(?:latin\W{0,2}american|mexican[oa]?|latinoamerican[oa]|hispano)\W{0,3}(?:spanish|espanol)\b"""
    )
    // «Spanish»/«Spa» a secas puede ser latino (la auditoría lo encontró): solo es probable con algo más de España.
    private val ESPANA = Regex("""\bespanol\b|\bcastilian\b|\bspain\b|\bespana\b|\bes-es\b""")
    // «Část» (checo, «parte») se queda en «cast» al quitar los acentos: no es castellano (auditoría, sección 4).
    private val CAST_CHECO = Regex("""(?iu)(?<!\p{L})č[áa]st(?!\p{L})""")
    // Algunos addons listan las pistas de audio reales tras 🎙 (sin el selector de variación, que quita la normalización).
    private val AUDIO_MARCADO = Regex("""🎙([^/
💬]*)""")
    private const val BANDERA_ESPANA = "🇪🇸"
    private const val BANDERA_REINO_UNIDO = "🇬🇧"
    private const val BANDERA_MEXICO = "🇲🇽"
    // Una bandera: dos letras de indicador regional seguidas.
    private val BANDERA = Regex("""[\x{1F1E6}-\x{1F1FF}]{2}""")
    // «ES» en mayúsculas como código de idioma («[ES+EN]», «FR-EN-ES», «ES PCM 5.1»), en el texto sin normalizar: en
    // minúsculas es una palabra o un dominio («.es»). Dentro del título («LA VIDA ES BELLA») no cuenta: se quita antes
    // (ver [diceEs]). «ES-419» y «ES-LAT» los coge antes el latino.
    private val ES_MAYUSCULAS = Regex("""(?<![\p{L}\p{N}])ES(?![\p{L}\p{N}])""")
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
    private val ORIGEN_ES = OrigenesLocales.alternativas(OrigenesLocales.espanoles)?.let(::Regex)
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
     * Lleva 🇲🇽. Se mira solo cuando el latino no ha salido ya en el texto sin subtítulos: ahí la bandera de México es
     * de la lista de subtítulos.
     */
    private fun subtitulosDeMexico(c: Candidato): Boolean = BANDERA_MEXICO in c.normalizado

    /**
     * La 🇪🇸 sale fuera de la lista de pistas que pone el addon tras 🎙. Esa lista traduce la etiqueta de idioma de cada
     * pista a una bandera, y una latina también es «spa»: la bandera de ahí dice lo mismo que «spa» a secas. Un remux
     * 4K de 90,8 GB con solo «🎙 🇪🇸 🇬🇧» traía dos pistas «spa» sin nombre, y las dos eran el doblaje latino.
     */
    private fun banderaFueraDePistas(t: String): Boolean = BANDERA_ESPANA in t.replace(AUDIO_MARCADO, " ")

    /** Lleva 🇪🇸 y ninguna otra bandera salvo la del Reino Unido. */
    private fun soloBanderaEspana(t: String): Boolean {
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

    /** «ES» como código de idioma, fuera de las listas de subtítulos y de los títulos de TMDB que lleven la palabra «es». */
    private fun diceEs(c: Candidato, titulos: TitulosTmdb): Boolean {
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

    fun clasificar(c: Candidato, titulos: TitulosTmdb = TitulosTmdb()): Idioma {
        // Las dos correcciones de la auditoría solo se miran si hace falta: esto corre en la tele con cientos de enlaces.
        val checo = ('č' in c.texto || 'Č' in c.texto) && CAST_CHECO.containsMatchIn(c.texto)
        val base = if (checo) normalizar(c.texto.replace(CAST_CHECO, " ")) else c.normalizado
        val sinSubs = base.replace(SUBTITULOS, " ")
        val t = conLatinoDicho(sinSubs)
        val castellano = CASTELLANO.containsMatchIn(t)
        val spa = ESPANOL.containsMatchIn(t)

        if (LATINO.containsMatchIn(t)) {
            // "Castellano-Ingles-Español Latinoamericano", "Lat-Cast-Ing": trae las dos pistas y el reproductor pone la
            // castellana. Con solo "Spa" o "Esp" junto al latino no se sabe.
            // En duda (plegado): con señales mezcladas, lo mismo que antes de aflojar la regla.
            if (CASTELLANO_EXPLICITO.containsMatchIn(t)) return Idioma.DUDOSO
            return if (castellano || spa) Idioma.DUDOSO else Idioma.LATINO
        }
        val palabras = comoPalabras(c.texto)
        val (tituloEspana, tituloMexico) = titulosDistintos(titulos)
        if (tituloMexico != null && contiene(palabras, tituloMexico) && (tituloEspana == null || !contiene(palabras, tituloEspana))) {
            return Idioma.LATINO
        }
        if (origenEspanol(t)) return Idioma.CASTELLANO_SEGURO
        // Si el addon dice qué pistas lleva y ninguna es de España, el "Esp" del nombre son subtítulos.
        AUDIO_MARCADO.find(t)?.let { if (BANDERA_ESPANA !in it.groupValues[1]) return Idioma.SIN_ESPANOL }
        if (castellano) {
            return if (tituloEspana != null && contiene(palabras, tituloEspana)) Idioma.CASTELLANO_SEGURO else Idioma.CASTELLANO_PROBABLE
        }
        if (spa) {
            if (OTRAS_LENGUAS.containsMatchIn(t) && PLATAFORMA.containsMatchIn(t)) return Idioma.DUDOSO
            // "English French German Italian Spanish" (grupos internacionales): el "Spanish" de los discos de fuera suele
            // ser latino o no estar en el fichero (un estreno que así lo decía solo traía inglés).
            if (LENGUAS_EN_INGLES.findAll(t).map { it.value }.toSet().size >= 2) return Idioma.DUDOSO
            if (tituloEspana != null && contiene(palabras, tituloEspana)) return Idioma.CASTELLANO_SEGURO
            // «Spanish»/«Spa» a secas, sin nada más de España: en duda, que también lo ponen copias en latino.
            // «Español», «Castilian», «Spain», «es-ES», un «ES» propio o la bandera de España lo dejan en probable.
            return when {
                ESPANA.containsMatchIn(t) || diceEs(c, titulos) -> Idioma.CASTELLANO_PROBABLE
                soloBanderaEspana(t) && subtitulosDeMexico(c) -> Idioma.DUDOSO
                soloBanderaEspana(t) && banderaFueraDePistas(t) -> Idioma.CASTELLANO_PROBABLE
                else -> Idioma.DUDOSO
            }
        }
        // «ES» en mayúsculas como código de idioma: lo mismo que «esp».
        if (diceEs(c, titulos)) {
            return if (tituloEspana != null && contiene(palabras, tituloEspana)) Idioma.CASTELLANO_SEGURO else Idioma.CASTELLANO_PROBABLE
        }
        if (DUAL.containsMatchIn(t)) return Idioma.DUDOSO
        // La bandera 🇪🇸 sin más idiomas que el inglés: probable (antes solo con la numeración de
        // capítulos de España, y en duda). Alguna fuente la pone a ficheros solo en inglés:
        // lo corrige la comprobación de pistas al reproducir. Con más banderas (las listas de las publicaciones
        // internacionales) suele ser latino o subtítulos, y no cuenta. Va al final, para que «dual» o una lista de
        // idiomas en inglés sigan en duda.
        // Con 🇲🇽 entre los subtítulos, en duda: hay addons que ponen 🇪🇸 a cualquier pista «spa», también a la latina,
        // y la publicación que trae subtítulos de México suele traer el audio latino.
        // Si la única 🇪🇸 es la de esas pistas, en duda: es la etiqueta «spa», que también llevan las latinas. Con el
        // título de España en el nombre («La jungla de cristal»), probable, como antes.
        if (soloBanderaEspana(t)) {
            val conTituloEspana = tituloEspana != null && contiene(palabras, tituloEspana)
            return when {
                subtitulosDeMexico(c) -> Idioma.DUDOSO
                !banderaFueraDePistas(t) && !conTituloEspana -> Idioma.DUDOSO
                else -> Idioma.CASTELLANO_PROBABLE
            }
        }
        return Idioma.SIN_ESPANOL
    }

    /**
     * Títulos de España y México en palabras, solo si son distintos entre sí (si coinciden no distinguen nada).
     * Se comparan sin palabras de una letra, para que "SPY x FAMILY" y "SPY×FAMILY" cuenten como el mismo.
     */
    private fun titulosDistintos(titulos: TitulosTmdb): Pair<String?, String?> {
        // Sin traducción de España, TMDB usa el título original (cine español); si no se
        // tomara, el título mexicano igual al original delataría un falso latino.
        val es = (titulos.es ?: titulos.original)?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val mx = titulos.mx?.let(::comoPalabras)?.takeIf { it.isNotBlank() }
        val sinLetrasSueltas = { s: String -> s.split(' ').filter { it.length > 1 }.joinToString(" ") }
        return if (es != null && mx != null && sinLetrasSueltas(es) == sinLetrasSueltas(mx)) null to null else es to mx
    }

    /** Origen español fiable: el dominio o el grupo en el nombre, o la etiqueta del proveedor con una marca de España. */
    private fun origenEspanol(t: String): Boolean {
        val origen = ORIGEN_ES ?: return false
        if (!origen.containsMatchIn(t)) return false
        if (origen.containsMatchIn(ETIQUETA_PROVEEDOR?.let { t.replace(it, " ") } ?: t)) return true
        return MARCA_ESPANA.containsMatchIn(t)
    }

    private fun contiene(palabras: String, titulo: String): Boolean = " $palabras ".contains(" $titulo ")
}
