package com.nuvio.tv.balootv.rendimiento

/**
 * El cartel al tamaño de la tarjeta (idea de Nuvio Arc, 99c948c80 y e9531f85d, `sizedHomeArtworkUrl`; escrita de
 * nuevo). Un cartel de TMDB pedido más grande de lo que se pinta (`original`, `w780`, `w500`) se cambia por el
 * tamaño de TMDB más pequeño que sigue cubriendo la tarjeta **enfocada**, que crece: si se eligiera por la tarjeta en
 * reposo, al enfocarla se vería borrosa. Solo se baja, nunca se sube: un cartel ya pequeño se deja como viene. Lo que
 * no es de TMDB, también.
 */
object TamanoImagen {
    /** Anchos de cartel que da TMDB (`/t/p/w…/`), de menor a mayor. */
    val ANCHOS_CARTEL = listOf(92, 154, 185, 342, 500, 780)

    private val TMDB = Regex("""(image\.tmdb\.org/t/p/)(original|w(\d+))/""")

    /**
     * [url] con el tamaño de TMDB más pequeño de ancho ≥ [anchoPx] (los píxeles de la tarjeta enfocada), si el que
     * trae es mayor. Sin ancho sabido (≤ 0) o más ancho que el mayor, se deja como está.
     */
    fun cartel(url: String?, anchoPx: Int): String? {
        if (url == null || anchoPx <= 0) return url
        val m = TMDB.find(url) ?: return url
        val actual = m.groupValues[3].toIntOrNull() ?: Int.MAX_VALUE // «original»: el mayor
        val justo = ANCHOS_CARTEL.firstOrNull { it >= anchoPx } ?: return url
        if (justo >= actual) return url
        return url.replaceRange(m.groups[2]!!.range, "w$justo")
    }
}
