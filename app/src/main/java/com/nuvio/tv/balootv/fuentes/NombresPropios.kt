package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.domain.model.Addon

/**
 * El nombre que cada uno le pone a una fuente (Ajustes › Fuentes › «Cambiar nombre»). Se guarda junto a su plantilla
 * ([AlmacenFuentes]), así que vale para todas sus variantes, una por servicio, y sigue ahí si cambia la clave.
 *
 * Solo cambia lo que se enseña: por dentro la fuente se sigue conociendo por el nombre con el que llega (`addonName`),
 * que es con el que casan los servicios, los subtítulos elegidos y los enlaces agrupados.
 */
object NombresPropios {

    /** Lo que cabe en la fila de un enlace sin empujar los demás datos. */
    const val MAXIMO = 24

    /**
     * El nombre propio de cada fuente instalada, por el nombre con el que llegan sus enlaces y sus subtítulos. Lo pone
     * al día `NuvioApplication`; global como [VistaEnlacesAparato].
     */
    @Volatile var actual: Map<String, String> = emptyMap()

    /** Lo escrito, sin saltos ni espacios de más y sin pasar de [MAXIMO]. Vacío: vuelve el de origen. */
    fun limpiar(escrito: String): String {
        val limpio = escrito.replace(ESPACIOS, " ").trim()
        if (limpio.length <= MAXIMO) return limpio
        // Sin partir un emoji por la mitad.
        val corte = if (limpio[MAXIMO - 1].isHighSurrogate()) MAXIMO - 1 else MAXIMO
        return limpio.take(corte).trim()
    }

    /** Lo que se guarda de lo [escrito]. Vacío si es el nombre [original], aunque ese pase de [MAXIMO]. */
    fun propio(escrito: String, original: String): String =
        if (escrito.trim() == original.trim()) "" else limpiar(escrito).takeIf { it != original.trim() }.orEmpty()

    /** Con qué se guarda el nombre de la fuente instalada en [baseUrl]: su plantilla o, si no sale de ninguna, su dirección. */
    fun clave(baseUrl: String, fuentes: List<FuenteEnUso>): String {
        val base = InstaladorFuentes.base(baseUrl)
        return fuentes.firstOrNull { InstaladorFuentes.base(it.url) == base }?.plantilla ?: base
    }

    /** [actual] a partir de lo instalado, de qué plantilla sale cada cosa y los nombres guardados. */
    fun mapa(instaladas: List<Addon>, fuentes: List<FuenteEnUso>, guardados: Map<String, String>): Map<String, String> {
        if (guardados.isEmpty()) return emptyMap()
        return instaladas.mapNotNull { a -> guardados[clave(a.baseUrl, fuentes)]?.let { a.displayName to it } }.toMap()
    }

    private val ESPACIOS = Regex("""[\s\p{Cntrl}]+""")
}
