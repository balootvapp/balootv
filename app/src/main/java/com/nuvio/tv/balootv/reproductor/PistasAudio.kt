package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.AudioLatino
import com.nuvio.tv.balootv.fuentes.AudioOriginal
import com.nuvio.tv.balootv.fuentes.Idioma
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.fuentes.QueEspanol
import com.nuvio.tv.balootv.fuentes.reglas
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.ui.screens.player.TrackInfo
import java.util.Locale

/**
 * Qué pistas de audio enseña el panel «Audio y subtítulos»: todo el castellano y la versión original
 * (en anime, el japonés). Nada de catalán, gallego, euskera, latino ni otros doblajes, salvo que sean la original.
 * Solo decide lo que se ve: la elección automática y las preferencias siguen con la lista entera.
 */
object PistasAudio {

    internal val COMENTARIO = Regex(
        """comment|comentar|audio ?descri|audiodescri|descriptive|visually impaired|\bdescripci""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [idiomaOriginal]: el de la ficha (ISO 639-1, o lo que traiga TMDB), nulo si aún no se sabe. [textoFuente]: nombre
     * de la fuente o del fichero, que decide las pistas sin idioma. [elegida]: `index` de la que suena. [idiomaFuente] y
     * [originalEnEspanol], como en [com.nuvio.tv.balootv.fuentes.ReglasContenido.esAudio]. Conserva el orden y los
     * `index` del fichero.
     */
    fun visibles(
        pistas: List<TrackInfo>,
        idiomaOriginal: String?,
        anime: Boolean,
        textoFuente: String?,
        elegida: Int,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaFuente: Idioma? = null,
        originalEnEspanol: Boolean = false,
    ): List<TrackInfo> {
        if (pistas.size <= 1) return pistas
        val original = if (anime) "ja" else IdiomaPista.grupo(idiomaOriginal)
        val grupos = pistas.map { IdiomaPista.grupo(it.language) }
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) return enOriginal(pistas, grupos, if (anime) listOf("ja") else IdiomaPista.grupos(idiomaOriginal), elegida)
        // Con otro idioma declarado no es castellano aunque el nombre lo diga (catalán, gallego y euskera llamados
        // «European Spanish»): manda el código, como en la etiqueta del panel.
        fun espanolas(vale: (TrackInfo) -> Boolean) = pistas.mapIndexed { i, t -> (grupos[i] == null || grupos[i] == "es") && vale(t) }
        val castellano = espanolas { contenido.reglas.puestoAudio(it.language, it.name, textoFuente, idiomaFuente, originalEnEspanol) > 0 }
            .takeIf { valen -> valen.any { it } }
            ?: espanolas { contenido.reglas.seOfreceSiNoHay(it.language, it.name) }
        val enOriginal = pistas.indices.filter { !castellano[it] && original != null && grupos[it] == original }
        val hayCastellano = castellano.any { it }
        // Red de seguridad: sin castellano ni original reconocibles no hay nada que filtrar con criterio.
        if (!hayCastellano && enOriginal.isEmpty()) return pistas
        val originalSinComentarios = enOriginal.filterNot { COMENTARIO.containsMatchIn(pistas[it].name) }
            .ifEmpty { enOriginal }
            .toSet()
        return pistas.filterIndexed { i, pista ->
            castellano[i] || i in originalSinComentarios || grupos[i] == null || pista.index == elegida
        }
    }

    /**
     * En versión original, la original y además las del idioma de la aplicación, para poder pasarse al doblaje. Los comentarios
     * no salen, salvo que sean lo único de su idioma. Sin saber el original, todas.
     */
    private fun enOriginal(pistas: List<TrackInfo>, grupos: List<String?>, originales: List<String>, elegida: Int): List<TrackInfo> {
        if (originales.isEmpty()) return pistas
        val deLaAplicacion = if (PreferenciasAparato.idiomaSubtitulos == IdiomaAplicacion.INGLES) "en" else "es"
        val valen = (originales + deLaAplicacion).distinct().flatMap { g ->
            val suyas = pistas.indices.filter { grupos[it] == g }
            suyas.filterNot { COMENTARIO.containsMatchIn(pistas[it].name) }.ifEmpty { suyas }
        }.toSet()
        if (valen.isEmpty()) return pistas
        return pistas.filterIndexed { i, pista -> i in valen || grupos[i] == null || pista.index == elegida }
    }

    /**
     * Lo que se decidió del enlace ([idiomaFuente]), para poner nombre a [pista], una de [pistas]. Lo que promete el enlace solo
     * se le puede poner a una: si ya hay otra que se dice latina, el «Latino» era por ella, y si hay varias que no dicen cuál son,
     * no se sabe por cuál era. Las que dicen que son españolas van antes que las que no dicen ningún idioma.
     */
    fun paraNombrar(
        pista: TrackInfo?, pistas: List<TrackInfo>, idiomaFuente: Idioma?, contenido: IdiomaContenido = PreferenciasAparato.contenido,
        idiomaOriginal: String? = null,
    ): Idioma? = when {
        !contenido.reglas.elEnlaceMandaEnPantalla -> idiomaFuente
        pista != null && pista.index == laDelEnlace(pistas, contenido, idiomaOriginal) -> idiomaFuente
        else -> Idioma.DUDOSO
    }

    /** El `index` de la única de [pistas] que puede ser la que promete el enlace, o null si no se sabe ([paraNombrar]). Mira todas. */
    fun laDelEnlace(pistas: List<TrackInfo>, contenido: IdiomaContenido, idiomaOriginal: String? = null): Int? {
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) {
            val originales = IdiomaPista.grupos(idiomaOriginal).ifEmpty { return null }
            if (pistas.any { IdiomaPista.grupo(it.language) in originales }) return null
            return pistas.filter { IdiomaPista.grupo(it.language) == null && !COMENTARIO.containsMatchIn(it.name) }.singleOrNull()?.index
        }
        if (pistas.any { contenido.reglas.diceSuRegion(it.language, it.name) }) return null
        fun que(q: QueEspanol) = pistas.filter { AudioLatino.que(it.language, it.name) == q && !COMENTARIO.containsMatchIn(it.name) }
        return que(QueEspanol.SIN_DECIR_CUAL).ifEmpty { que(QueEspanol.SIN_IDIOMA) }.singleOrNull()?.index
    }

    /**
     * Si el inglés que dicen las pistas puede ser solo que el fichero no dice ninguno: en un MKV, una pista sin idioma se lee
     * como inglesa. Pasa si todas son inglesas y alguna no lleva nombre; si otra dice su idioma, el fichero sí los declara.
     */
    fun sinDeclarar(pistas: List<TrackInfo>, esMkv: Boolean): Boolean =
        esMkv && pistas.isNotEmpty() && pistas.all { IdiomaPista.grupo(it.language) == "en" } && pistas.any { it.sinNombre }
}

/**
 * La pista de audio con la que empieza lo que no es anime (regla común con el móvil): entre las que son castellano,
 * primero la que se dice de España, porque una «spa» sin nombre puede ser la latina (un remux traía dos «spa» sin
 * nombre, latinas las dos, y otro la castellana detrás de una «spa» a secas); luego la de más canales (la 5.1 antes que
 * la estéreo de comentarios) y, a igualdad, la primera. Una que se diga latina, por nombre o por región, nunca cuenta.
 * En latino es al revés, y además cuenta lo que se sabe del enlace. En versión original suena la que se dice en el idioma en que
 * se rodó, aunque no sea la primera, y nunca una de comentarios. El orden lo da cada idioma con
 * [com.nuvio.tv.balootv.fuentes.ReglasContenido.puestoAudio].
 */
object AudioInicial {

    /**
     * El `index` de la pista que tiene que sonar, o null si no hay ninguna que valga. Con otro idioma declarado no es
     * castellano aunque el nombre lo diga, como en [PistasAudio]. [idiomaFuente]: lo que el motor decidió del enlace.
     */
    fun elegir(
        pistas: List<TrackInfo>,
        textoFuente: String?,
        idiomaFuente: Idioma? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        originalEnEspanol: Boolean = false,
        idiomaOriginal: String? = null,
    ): Int? = pistas.map { it to puesto(it, textoFuente, idiomaFuente, contenido, originalEnEspanol, idiomaOriginal) }
        .filter { (_, puesto) -> puesto > 0 }
        .maxWithOrNull(compareBy<Pair<TrackInfo, Int>>({ it.second }, { it.first.channelCount ?: 0 }).thenBy { -it.first.index })
        ?.first?.index

    /**
     * Entre las pistas que son iguales que la que suena ([actual]) en idioma, sonido y nombre, la que el fichero marca para ponerse sola o,
     * si no marca ninguna o las marca todas, la primera, sin contar las que marca como comentarios o audiodescripción. Null si no hay
     * otra igual. El reproductor elige entre ellas por detalles que no se oyen, y se quedaba con la segunda.
     */
    private fun entreIguales(pistas: List<TrackInfo>, actual: Int): Int? {
        val suena = pistas.firstOrNull { it.index == actual } ?: return null
        val iguales = pistas.filter {
            !it.esComentario && IdiomaPista.grupo(it.language) == IdiomaPista.grupo(suena.language) &&
                it.codec == suena.codec && it.channelCount == suena.channelCount && it.name == suena.name
        }
        if (iguales.none { it.index != actual }) return null
        return (iguales.singleOrNull { it.isDefault } ?: iguales.first()).index
    }

    private fun puesto(
        t: TrackInfo, textoFuente: String?, idiomaFuente: Idioma?, contenido: IdiomaContenido, originalEnEspanol: Boolean, idiomaOriginal: String?,
    ): Int =
        if (contenido == IdiomaContenido.VERSION_ORIGINAL && t.esComentario) {
            0
        } else if (!contenido.reglas.soloPistasEnEspanol || IdiomaPista.grupo(t.language).let { it == null || it == "es" }) {
            contenido.reglas.puestoAudio(t.language, t.name, textoFuente, idiomaFuente, originalEnEspanol, idiomaOriginal)
        } else {
            0
        }

    /**
     * Lo que hay que cambiar sobre la que ya eligió el reproductor ([actual]), o null si vale. Solo se cambia por idioma:
     * si la actual no es castellano, o si la mejor se dice de España y la actual no. Entre dos igual de castellanas se
     * deja la del reproductor, que mira además qué formatos pasan a la barra de sonido.
     */
    fun corregir(
        pistas: List<TrackInfo>,
        actual: Int,
        textoFuente: String?,
        idiomaFuente: Idioma? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
        originalEnEspanol: Boolean = false,
        idiomaOriginal: String? = null,
    ): Int? {
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) entreIguales(pistas, actual)?.let { igual ->
            // Solo si no hay otra mejor por idioma, que manda más.
            val mejor = elegir(pistas, textoFuente, idiomaFuente, contenido, originalEnEspanol, idiomaOriginal)
            fun puestoDe(i: Int?) = pistas.firstOrNull { it.index == i }?.let { puesto(it, textoFuente, idiomaFuente, contenido, originalEnEspanol, idiomaOriginal) } ?: 0
            if (puestoDe(igual) > 0 && puestoDe(igual) >= puestoDe(mejor)) return igual.takeIf { it != actual }
        }
        val mejor = elegir(pistas, textoFuente, idiomaFuente, contenido, originalEnEspanol, idiomaOriginal) ?: return null
        if (mejor == actual) return null
        val pista = pistas.firstOrNull { it.index == actual } ?: return mejor
        fun TrackInfo.puesto() = puesto(this, textoFuente, idiomaFuente, contenido, originalEnEspanol, idiomaOriginal)
        return mejor.takeIf { pistas.first { it.index == mejor }.puesto() > pista.puesto() }
    }

    /**
     * Viendo en castellano o en latino, la pista que hay que poner en lugar de [actual] si el vídeo no trae ninguna de las que se
     * buscan, porque la que suena puede ser otro doblaje. Primero el español que se ofrece a falta del que se busca, que en un enlace de
     * versión original viendo en castellano no hay, y luego la del idioma original. Null si vale la que suena, si no la hay o si no se
     * sabe en qué se rodó ([idiomaOriginal], uno o varios separados por comas). La que suena se queda si ya es la original o ese
     * español, y también si no dice su idioma, salvo que el enlace sea de versión original.
     */
    fun laOriginal(
        pistas: List<TrackInfo>,
        actual: Int,
        textoFuente: String?,
        idiomaFuente: Idioma?,
        contenido: IdiomaContenido,
        originalEnEspanol: Boolean,
        idiomaOriginal: String?,
    ): Int? {
        if (contenido == IdiomaContenido.VERSION_ORIGINAL || elegir(pistas, textoFuente, idiomaFuente, contenido, originalEnEspanol) != null) return null
        val suena = pistas.firstOrNull { it.index == actual }
        if (suena != null) {
            val puedeSerEspanola = IdiomaPista.grupo(suena.language).let { it == null || it == "es" }
            if (puedeSerEspanola && idiomaFuente != Idioma.SIN_ESPANOL || contenido.reglas.seOfreceSiNoHay(suena.language, suena.name)) return null
        }
        val originales = IdiomaPista.grupos(idiomaOriginal).ifEmpty { return null }
        fun puesto(t: TrackInfo) = if (t.esComentario) 0 else AudioOriginal.puesto(t.language, t.name, originales, null)
        // Con la tele en español ya lo ha puesto el reproductor; con ella en otro idioma, no.
        if (suena == null || puesto(suena) == 0) {
            pistas.filter {
                !it.esComentario && !PistasAudio.COMENTARIO.containsMatchIn(it.name) && (contenido.reglas.seOfreceSiNoHay(it.language, it.name) ||
                    contenido == IdiomaContenido.CASTELLANO && idiomaFuente != Idioma.SIN_ESPANOL && IdiomaPista.grupo(it.language) == "es")
            }.maxWithOrNull(compareBy<TrackInfo> { it.channelCount ?: 0 }.thenBy { -it.index })?.let { return it.index }
        }
        val mejor = pistas.maxWithOrNull(compareBy<TrackInfo>({ puesto(it) }, { it.channelCount ?: 0 }).thenBy { -it.index }) ?: return null
        return mejor.index.takeIf { puesto(mejor) > (suena?.let(::puesto) ?: 0) }
    }
}

/**
 * Idioma de una pista o de una ficha reducido a un grupo comparable: `eng`, `en-US` y `en` son `en`; `fre`/`fra` son
 * `fr`; `baq`/`eus` son `eu`; el chino (`zh`, `chi`, `zho`, `cmn`, `yue` y el `cn` de TMDB) es `zh`. Nulo si no dice
 * nada (`und`, vacío, `xx`…).
 */
object IdiomaPista {

    private val SIN_IDIOMA = setOf("", "und", "unknown", "mul", "zxx", "mis", "xx", "qaa", "none")

    /** ISO 639-2 bibliográficos y otros alias que `Locale` no traduce. */
    private val ALIAS = mapOf(
        "alb" to "sq", "arm" to "hy", "baq" to "eu", "bur" to "my", "chi" to "zh", "cze" to "cs", "dut" to "nl",
        "fre" to "fr", "geo" to "ka", "ger" to "de", "gre" to "el", "ice" to "is", "mac" to "mk", "mao" to "mi",
        "may" to "ms", "per" to "fa", "rum" to "ro", "slo" to "sk", "tib" to "bo", "wel" to "cy", "scc" to "sr",
        "scr" to "hr", "iw" to "he", "in" to "id", "ji" to "yi", "jw" to "jv", "mo" to "ro",
        // Chino: TMDB llama `cn` al cantonés y `zh` al mandarín; en una pista da igual, es el mismo grupo.
        "cn" to "zh", "zho" to "zh", "cmn" to "zh", "yue" to "zh", "zhs" to "zh", "zht" to "zh",
        "nb" to "no", "nn" to "no", "nob" to "no", "nno" to "no", "nor" to "no",
        "fil" to "tl", "tgl" to "tl",
    )

    /** ISO 639-2/T (tres letras) a 639-1, sacado de la tabla de Java. */
    private val TRES_LETRAS: Map<String, String> by lazy {
        Locale.getISOLanguages().mapNotNull { dos ->
            runCatching { Locale(dos).isO3Language }.getOrNull()?.takeIf { it.length == 3 }?.let { it to dos }
        }.toMap()
    }

    /**
     * Cómo se llama cada idioma en inglés, en español y en el suyo. Sin el español, que tiene sus propias reglas, ni el latín,
     * porque una pista que se llama «Latin» es español de América.
     */
    private val POR_NOMBRE: Map<String, String> by lazy {
        val nombres = HashMap<String, String>()
        for (dos in Locale.getISOLanguages()) {
            val idioma = Locale.forLanguageTag(dos)
            val g = grupo(dos)?.takeIf { it != "es" && it != "la" } ?: continue
            for (en in listOf(Locale.ENGLISH, Locale.forLanguageTag("es"), idioma)) {
                val nombre = idioma.getDisplayLanguage(en).lowercase()
                if (nombre.length > 3) nombres.putIfAbsent(nombre, g)
            }
        }
        nombres
    }

    /** El grupo de una pista que no dice su código pero se llama como un idioma («French», «Portuguese (Brazil)»). */
    fun porNombre(nombre: String?): String? = nombre?.substringBefore('(')?.trim()?.lowercase()?.let(POR_NOMBRE::get)

    /** Los de una lista separada por comas, como la del rodaje («ca,es»), en su orden. Vacía si no se sabe ninguno. */
    fun grupos(codigos: String?): List<String> = codigos?.split(',')?.mapNotNull(::grupo)?.distinct().orEmpty()

    /** De una lista («ca,es»), el primero, que es el principal. */
    fun grupo(codigo: String?): String? {
        val c = codigo?.substringBefore(',')?.trim()?.lowercase()?.replace('_', '-')?.substringBefore('-').orEmpty()
        if (c in SIN_IDIOMA || !c.all { it in 'a'..'z' }) return null
        ALIAS[c]?.let { return it }
        val dos = when (c.length) {
            2 -> c
            3 -> TRES_LETRAS[c] ?: c
            else -> c
        }
        return ALIAS[dos] ?: dos
    }
}
