package com.nuvio.tv.balootv.fuentes

/** Qué audio trae una publicación de anime, a efectos de verlo en japonés. */
enum class AudioAnime { JAPONES, DUAL, SOLO_DOBLAJE, SIN_DATOS }

/**
 * Anime en versión original: vale lo que trae japonés (sola o junto a un doblaje) y lo que no dice
 * nada (las publicaciones "raw" o de fansubs no lo ponen); nunca un doblaje sin japonés. Las marcas de los
 * addons que listan pistas (🎙 audio / 💬 subtítulos) mandan sobre las palabras del nombre.
 */
object ClasificadorAnime {

    private val AUDIO_MARCADO = Regex("🎙([^/\n💬]*)")
    private val SUBS_MARCADOS = Regex("💬([^\n]*)")
    private val ORIGEN_MARCADO = Regex("🌐([^/\n💬⚙]*)")
    private const val JAPON = "🇯🇵"
    private const val ESPANA = "🇪🇸"

    private val DUAL = Regex("""\b(dual|multi audio|multi|dublado)\b""")
    private val SUBTITULADO = Regex("""\b(multiple subtitles?|multi subs?|multisubs?|vose|vos|subtitulado|subbed|sub|subs)\b""")
    private val JAPONES = Regex("""\b(japanese|japones|jap|jpn|japonais|raw|raws)\b""")
    private val FANSUBS = Regex("""\b(subsplease|erai raws|horriblesubs|judas|ember|asw|yameii|varyg|tsundere|anime time|smallsizedanimations)\b""")
    private val DOBLAJE = Regex("""\b(castellano|espanol|spanish|latino|lat|esp|spa|cast)\b""")
    private val SUBS_ESPANOL = Regex("""\b(vose|subtitulado|subs? esp(anol)?|sub spa|subs? castellano)\b""")
    private val VARIOS_SUBS = Regex("""\b(multiple subtitles?|multi subs?|multisubs?)\b""")
    private val LATINA = Regex("""\b(lat|latino|latam)\b""")
    private val ESPANOL = Regex("""\b(spa|esp|spanish|espanol|castellano)\b""")
    // Dos pistas «Spa» (Crunchyroll: España y Latinoamérica) o la palabra castellano. «Spanish» a secas suele ser latino.
    private val AUDIO_CASTELLANO = Regex("""\b(castellano|spa spa)\b""")

    fun audio(c: Candidato): AudioAnime {
        AUDIO_MARCADO.find(c.texto)?.groupValues?.get(1)?.let { banderas ->
            val japones = JAPON in banderas
            val otro = banderas(banderas).any { it != JAPON }
            return when {
                japones && otro -> AudioAnime.DUAL
                japones -> AudioAnime.JAPONES
                otro -> AudioAnime.SOLO_DOBLAJE
                else -> AudioAnime.SIN_DATOS
            }
        }
        // Sin 🎙, algunos addons ponen tras 🌐 el idioma de la publicación: si no es japonés, es un doblaje (una película de
        // anime con 🌐 🇬🇧 y solo inglés en la cabecera).
        ORIGEN_MARCADO.find(c.texto)?.groupValues?.get(1)?.let { banderas ->
            val todas = banderas(banderas)
            if (todas.isNotEmpty() && JAPON !in todas) return AudioAnime.SOLO_DOBLAJE
        }
        val t = ClasificadorIdioma.palabras(c.texto)
        return when {
            DUAL.containsMatchIn(t) -> AudioAnime.DUAL
            SUBTITULADO.containsMatchIn(t) || JAPONES.containsMatchIn(t) || FANSUBS.containsMatchIn(t) -> AudioAnime.JAPONES
            DOBLAJE.containsMatchIn(t) -> AudioAnime.SOLO_DOBLAJE
            else -> AudioAnime.SIN_DATOS
        }
    }

    // Rangos y no \p{IsHan}…: el ICU de Android 9 (Fire TV Stick HD) no acepta el prefijo Is.
    private val HAN = Regex("""[\u3400-\u4DBF\u4E00-\u9FFF\uF900-\uFAFF]""")
    private val KANA = Regex("""[\u3040-\u30FF\u31F0-\u31FF\uFF66-\uFF9F]""")
    // Grupos chinos conocidos (lista configurable, OrigenesLocales); sin ella, quedan las otras señales.
    private val GRUPOS_CHINOS = OrigenesLocales.alternativas(OrigenesLocales.gruposChinos)?.let { Regex("""\b(?:$it)\b""") }
    private val ORIGEN_CHINO = Regex("""🌐\s*🇨🇳""")

    /**
     * Publicación china: título en chino (ideogramas sin kana), doblaje chino (中配), origen 🇨🇳 en la marca 🌐 o grupos
     * chinos conocidos. Suelen llevar los subtítulos chinos grabados en la imagen: nunca valen para anime.
     */
    fun china(c: Candidato): Boolean =
        "中配" in c.texto ||
            ORIGEN_CHINO.containsMatchIn(c.texto) ||
            GRUPOS_CHINOS?.containsMatchIn(comoPalabras(c.texto)) == true ||
            (HAN.containsMatchIn(c.texto) && !KANA.containsMatchIn(c.texto))

    /** Las banderas (pares de letras de indicador regional, U+1F1E6–U+1F1FF) de un texto. */
    internal fun banderas(texto: String): List<String> = texto.codePoints().toArray()
        .filter { it in 0x1F1E6..0x1F1FF }
        .chunked(2)
        .filter { it.size == 2 }
        .map { par -> String(par.toIntArray(), 0, 2) }

    /** Lo que la fuente pone tras 🎙 (el audio), o null si no lo dice. */
    internal fun pistasMarcadas(c: Candidato): String? = AUDIO_MARCADO.find(c.texto)?.groupValues?.get(1)

    /** Lo que pone tras 💬 (los subtítulos), o null si no lo dice. */
    internal fun subtitulosMarcados(c: Candidato): String? = SUBS_MARCADOS.find(c.texto)?.groupValues?.get(1)

    /** Las banderas de tras 🌐, el idioma de la publicación. */
    internal fun origenMarcado(c: Candidato): List<String> = ORIGEN_MARCADO.find(c.texto)?.groupValues?.get(1)?.let(::banderas).orEmpty()

    /**
     * ¿Trae una pista de audio en castellano (de España)? Por la marca 🎙 (🇪🇸; el latino va con 🇲🇽) o por el nombre.
     * Nunca en una publicación latina («Dual-Lat»), que marca 🇪🇸 al latino. Conservador: ante la duda, no.
     */
    fun audioCastellano(c: Candidato): Boolean {
        // «Spanish (Latin America)» cuenta como latino (auditoría de la regla común, sección 4).
        val t = ClasificadorIdioma.palabras(c.texto)
        if (LATINA.containsMatchIn(t)) return false
        AUDIO_MARCADO.find(c.texto)?.groupValues?.get(1)?.let { return ESPANA in it }
        // Fuentes en español que listan las pistas en palabras tras 🔊 («🔊 Japonés - Español»): ahí «Español» es el de
        // España, porque el latino lo escriben «Latino» (y entonces ya ha salido arriba).
        AUDIO_ALTAVOZ.find(c.texto)?.groupValues?.get(1)?.let { if (ESPANOL_ALTAVOZ.containsMatchIn(comoPalabras(it))) return true }
        return AUDIO_CASTELLANO.containsMatchIn(t)
    }

    private val AUDIO_ALTAVOZ = Regex("🔊([^\n]*)")
    private val ESPANOL_ALTAVOZ = Regex("""\b(espanol|castellano)\b""")

    /** ¿Trae subtítulos en español (de España) dentro? Para preferirla a igual calidad. */
    fun subtitulosEspanol(c: Candidato): Boolean {
        // En una publicación latina ("Dual-Lat"), el 🇪🇸 de los subtítulos suele ser español latinoamericano.
        val t = ClasificadorIdioma.palabras(c.texto)
        if (LATINA.containsMatchIn(t)) return false
        SUBS_MARCADOS.find(c.texto)?.groupValues?.get(1)?.let { return ESPANA in it }
        return SUBS_ESPANOL.containsMatchIn(t) || (VARIOS_SUBS.containsMatchIn(t) && ESPANOL.containsMatchIn(t))
    }
}
