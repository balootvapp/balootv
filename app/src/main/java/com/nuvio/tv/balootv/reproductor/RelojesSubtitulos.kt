package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.balootv.fuentes.Candidato
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.model.Subtitle
import java.text.Normalizer

/** De dónde sale un vídeo: cada origen empieza y corta a su manera. */
enum class OrigenDeVideo {
    DISCO, DVD, WEB, TELE, CINE;

    companion object {
        /** El que se guardó con ese nombre; null si no es ninguno. */
        fun de(nombre: String?): OrigenDeVideo? = entries.firstOrNull { it.name == nombre }
    }
}

/**
 * Sin una pista del propio vídeo ([RelojesDelVideo]), qué subtítulos en inglés sirven de reloj para medir si otros van a compás con la copia que suena ([AlineacionSubtitulos]). Como
 * `escogerRelojes` de `balootv-web`, sin los fotogramas por segundo, que aquí no se saben.
 */
object RelojesSubtitulos {

    /** Los relojes que se bajan como mucho. */
    const val MAXIMO = 2

    /** Con menos líneas son unos forzados, y no dicen cuándo se habla. */
    const val LINEAS = 100

    private val DE_CINE = Regex("""\b(?:telesync|telecine|hd ?(?:ts|tc|cam)|cam ?rip|ts ?rip|pre ?dvd(?: ?rip)?|pdvd)\b""")
    private val DE_DISCO = Regex("""\b(?:blu ?ray|bd ?rip|br ?rip|bd ?remux|remux|hd ?dvd)\b""")
    private val DE_DVD = Regex("""\bdvd(?: ?rip| ?[59])?\b""")
    private val DE_WEB = Regex("""\b(?:web ?dl|web ?rip|web ?hd)\b""")
    private val DE_TELE = Regex("""\b(?:hdtv|pdtv|tv ?rip|dsr)\b""")

    // Tan cortas que en un título dicen otra cosa: solo valen tras el año, el episodio o la resolución.
    private val CORTA_DE_CINE = Regex("""\b(?:cam|ts|tc)\b""")
    private val CORTA_DE_WEB = Regex("""\b(?:web|amzn|nf|dsnp|hmax|atvp)\b""")
    private val TRAS_EL_TITULO = Regex("""\b(?:(?:19|20)\d\d|s\d{1,2} ?e\d{1,3}|\d{3,4}p|4k)\b(.*)$""")

    private val EXTENSION = Regex("""\.(?:mkv|mp4|avi|m4v|webm|ts|srt|vtt)$""")
    private val GRUPO = Regex("""-([a-z0-9]+)$""")

    /** El origen que dice un nombre de publicación o de fichero; null si no lo dice. */
    fun origen(nombre: String?): OrigenDeVideo? {
        val t = plano(limpio(nombre ?: return null))
        return when {
            DE_CINE.containsMatchIn(t) -> OrigenDeVideo.CINE
            DE_DISCO.containsMatchIn(t) -> OrigenDeVideo.DISCO
            DE_WEB.containsMatchIn(t) -> OrigenDeVideo.WEB
            DE_DVD.containsMatchIn(t) -> OrigenDeVideo.DVD
            DE_TELE.containsMatchIn(t) -> OrigenDeVideo.TELE
            else -> {
                // Un formato a secas no trae título con el que confundirse.
                val cola = if (' ' !in t) t else TRAS_EL_TITULO.find(t)?.groupValues?.get(1).orEmpty()
                when {
                    CORTA_DE_CINE.containsMatchIn(cola) -> OrigenDeVideo.CINE
                    CORTA_DE_WEB.containsMatchIn(cola) -> OrigenDeVideo.WEB
                    else -> null
                }
            }
        }
    }

    /**
     * El de un enlace de la lista: lo dice el nombre de su fichero o, si no, cualquier otra cosa que cuente la fuente, que es de donde sale
     * el «WEB» o el «BluRay» de «Cambiar enlace».
     */
    fun origen(enlace: Stream): OrigenDeVideo? = origen(enlace.behaviorHints?.filename) ?: origen(Candidato.desde(enlace).texto)

    /**
     * De los de fuera, los que sirven de reloj, del mejor al peor: los de la misma copia y luego los hechos para un vídeo del mismo
     * origen. Si no se sabe el origen de la copia, solo los primeros: con un reloj de otro montaje se descolocarían los buenos.
     * [segunLaLista]: el que decía el enlace en la lista de fuentes, por si el nombre del fichero no lo trae.
     */
    fun escoger(externos: List<Subtitle>, fichero: String?, segunLaLista: OrigenDeVideo?): List<Subtitle> {
        val suyo = origen(fichero) ?: segunLaLista
        return externos
            .filter { IdiomaPista.grupo(it.lang) == "en" && !OrdenSubtitulos.automaticaSinLeer(it) && !SubtitulosCastellano.esForzadoDeFuera(it) }
            .distinctBy { OrdenSubtitulos.clave(it) }
            .filter { OrdenSubtitulos.casaConCopia(it, fichero) || suyo != null && origen(it.nombrePublicacion) == suyo }
            .sortedByDescending { OrdenSubtitulos.casaConCopia(it, fichero) }
    }

    /** De qué publicación son. Dos de la misma llevan el mismo montaje, así que uno no contrasta al otro. */
    fun publicacion(s: Subtitle): String {
        s.grupoPublicacion?.takeIf { it.isNotBlank() }?.let { return normal(it.trim()) }
        val nombre = limpio(s.nombrePublicacion.orEmpty())
        return GRUPO.find(nombre)?.groupValues?.get(1) ?: plano(nombre)
    }

    private fun limpio(nombre: String) = normal(nombre.trim()).replace(EXTENSION, "")

    private fun plano(t: String) = t.replace(Regex("[^a-z0-9]+"), " ").trim()

    private fun normal(t: String) = Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
}

/** Lo medido de los subtítulos de fuera de un vídeo. Es de un vídeo y una copia: con otra se empieza de nuevo. */
class SubtitulosAcompasados(val duracionMs: Long) {

    data class Medida(val alineacion: Alineacion?, val alcance: AlcanceSubtitulos) {
        val fueraDeAlcance: Boolean get() = alcance == AlcanceSubtitulos.CORTO || alcance == AlcanceSubtitulos.IMPOSIBLE

        /** No son para esta copia: van a saltos, o no llegan al final o lo pasan. */
        val noValen: Boolean get() = fueraDeAlcance || alineacion?.veredicto == VeredictoAlineacion.NO_CUADRA

        /** Se sabe que valen: van a compás (o se corrigen) y llegan al final. Sin relojes, basta lo que duran. */
        fun valen(hayRelojes: Boolean): Boolean =
            !fueraDeAlcance && if (hayRelojes) alineacion?.vaACompas == true else alcance == AlcanceSubtitulos.BIEN
    }

    /** Los relojes que hay, los de fuera por su dirección; null, aún no se han pedido. */
    var relojes: Map<String, RelojSubtitulos>? = null

    /** Ya se han pedido los de fuera, o no hacen falta porque el vídeo trae una pista de texto. */
    var sinPedirMas = false
    private val medidas = java.util.concurrent.ConcurrentHashMap<String, Medida>()
    private val correcciones = java.util.concurrent.ConcurrentHashMap<String, CorreccionSubtitulos>()

    fun medida(clave: String): Medida? = medidas[clave]

    /** Mide los de [horas]. Uno de los relojes puede ser el que se mide, que consigo mismo cuadra siempre: ese no cuenta. */
    fun medir(clave: String, horas: DoubleArray): Medida = apuntar(clave, probar(clave, horas))

    /** Desde aquí, los de [clave] no se vuelven a medir. */
    fun apuntar(clave: String, medida: Medida): Medida = medida.also { medidas[clave] = it }

    /** Como [medir], sin darlo por bueno: aún pueden llegar más relojes. */
    fun probar(clave: String, horas: DoubleArray): Medida {
        val otros = relojes.orEmpty().filterKeys { it != clave }.values.toList()
        val alineacion = if (otros.isEmpty()) null else AlineacionSubtitulos.conRelojes(otros, horas)
        return Medida(alineacion, AlineacionSubtitulos.alcance(horas, duracionMs, alineacion?.correccion))
    }

    /** Pone la corrección de los de [clave], si la tienen. Lo puesto a mano se ajusta a ella en [RetrasoSubtitulos.trasCorregir]. */
    fun corregir(clave: String): CorreccionSubtitulos? {
        val medida = medidas[clave] ?: return null
        val c = medida.alineacion?.correccion?.takeUnless { medida.fueraDeAlcance } ?: return null
        correcciones[clave] = c
        return c
    }

    /** La que llevan puesta los de [clave]; null, ninguna. */
    fun correccion(clave: String): CorreccionSubtitulos? = correcciones[clave]

    /** A qué hora de los subtítulos toca la [posicionUs] del vídeo. */
    fun enSubtitulosUs(clave: String?, posicionUs: Long): Long =
        clave?.let { correcciones[it] }?.enSubtitulosUs(posicionUs) ?: posicionUs
}
