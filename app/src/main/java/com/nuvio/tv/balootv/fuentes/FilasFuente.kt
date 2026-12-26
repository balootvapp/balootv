package com.nuvio.tv.balootv.fuentes

/**
 * Las marcas pequeñas de una fila, solo cuando tocan (regla común, sección 2). La duda de idioma ya no lleva marca: lo
 * dudoso solo sale bajo la cabecera «En duda» (sección 4).
 */
enum class AvisoFuente(val texto: String) {
    SUENA("En reproducción"),
    PREPARAR("Sin preparar"),
}

/**
 * Una fila de la lista de fuentes, ya redactada: [linea1] la imagen si aporta y el idioma con el sonido, [linea2] el
 * tipo de copia en llano y, con varios servicios, el servicio (null si no hay nada que decir), [tamano] a la derecha.
 */
data class FilaFuente(
    val linea: LineaFuente,
    val linea1: String,
    val linea2: String?,
    val tamano: String?,
    val avisos: List<AvisoFuente>,
    /** El nombre del fichero, en una tercera línea cortada, si lo pide [VistaEnlaces.fichero]. */
    val linea3: String? = null,
) {
    val suena: Boolean get() = linea.etiqueta == EtiquetaFuente.REPRODUCIENDO
}

/**
 * Un bloque de la lista: [cabecera] null para la recomendada; «4K», «1080p», «Menos de 1080p» y «Sin preparar» con
 * castellano seguro; «En duda» y «Versión original» sin él.
 */
data class GrupoFuentes(val cabecera: String?, val filas: List<FilaFuente>)

/**
 * El orden que se ve dentro de un bloque (regla común, sección 4): primero por imagen (Dolby Vision, HDR10+, HDR10 y
 * sin HDR) y, a igual imagen, de mayor a menor tamaño. Lo comparten la lista y la razón de la recomendada.
 */
object OrdenVista {

    val porCalidad: Comparator<Calidad> =
        compareBy<Calidad> { it.hdr.ordinal }.thenByDescending { it.bytes ?: -1L }

    /** Con la resolución delante, para los bloques que mezclan resoluciones («Sin preparar», «En duda»…). */
    val conResolucion: Comparator<Calidad> =
        compareByDescending<Calidad> { it.alto ?: 0 }.then(porCalidad)

    /** 2 para 4K, 1 para 1080p, 0 para menos: el bloque de resolución. */
    fun bloque(alto: Int?): Int = when {
        (alto ?: 0) >= 2160 -> 2
        (alto ?: 0) >= 1080 -> 1
        else -> 0
    }
}

/**
 * La lista de «Cambiar enlace» por grupos (regla común, secciones 2 y 4).
 * Con castellano seguro: arriba la recomendada, después bloques por resolución con lo preparado y al final «Sin
 * preparar», cada bloque por imagen y tamaño ([OrdenVista]), sin repetir la recomendada y sin bloques vacíos. Sin
 * castellano seguro: «En duda» y «Versión original», sin recomendada. Lógica pura: la pinta `PanelFuentes`.
 */
object FilasFuente {

    const val CUATRO_K = "4K"
    const val MIL = "1080p"
    const val MENOS = "Menos de 1080p"
    const val SIN_PREPARAR = "Sin preparar"
    const val EN_DUDA = "En duda"
    const val VERSION_ORIGINAL = "Versión original"
    const val OCULTAR_EN_DUDA = "Ocultar en duda"

    /** La fila plegada del final (regla común, sección 4): «Ver 3 en duda». */
    fun verEnDuda(n: Int): String = "Ver $n en duda"

    // Regla común, sección 4 bis: lo probable va en la lista principal con lo seguro.
    private val EN_DUDA_IDIOMAS = setOf(Idioma.DUDOSO)
    private fun enDuda(l: LineaFuente) = l.idioma in EN_DUDA_IDIOMAS

    private val porVista = compareBy<FilaFuente, Calidad?>(nullsLast(OrdenVista.porCalidad)) { it.linea.calidad }
    private val porVistaConResolucion = compareBy<FilaFuente, Calidad?>(nullsLast(OrdenVista.conResolucion)) { it.linea.calidad }

    /**
     * Sin ningún castellano seguro en la lista (fuera del anime): el panel avisa «No se ha encontrado en castellano» y
     * enseña lo demás por si se quiere probar.
     */
    fun sinCastellanoSeguro(lineas: List<LineaFuente>, anime: Boolean = false): Boolean =
        !anime && lineas.isNotEmpty() && lineas.none { it.idioma in SelectorBalooTV.CASTELLANO }

    /** [lineas] en el orden de la elección; [anime] cambia cómo se dice el audio. */
    fun agrupar(lineas: List<LineaFuente>, anime: Boolean = false): List<GrupoFuentes> {
        if (sinCastellanoSeguro(lineas, anime)) return sinSeguro(lineas)
        // Lo que está en duda va aparte, en la fila plegada ([plegado]): nunca entre lo seguro.
        @Suppress("NAME_SHADOWING")
        val lineas = lineas.filterNot(::enDuda)
        val recomendada = lineas.firstOrNull { it.recomendada }
        // Tampoco sale debajo la que se vería igual que la recomendada en su bloque (salvo si suena: ahí va «En reproducción»).
        val gemela = recomendada?.let { clave(fila(it, anime)) }
        val resto = sinRepetidas(lineas.filterNot { it === recomendada }.map { fila(it, anime) })
            .filterNot { !it.suena && clave(it) == gemela }
        val (preparadas, porPreparar) = resto.partition { it.linea.enCache }
        val bloques = listOf(CUATRO_K, MIL, MENOS).mapNotNull { cabecera ->
            preparadas.filter { bloque(it.linea) == cabecera }.sortedWith(porVista).takeIf { it.isNotEmpty() }
                ?.let { GrupoFuentes(cabecera, it) }
        }
        // «Sin preparar» mezcla resoluciones: cada fila dice la suya y sobra la marca «Sin preparar».
        val sinPreparar = porPreparar.map { f -> fila(f.linea, anime, conResolucion = true).let { it.copy(avisos = it.avisos - AvisoFuente.PREPARAR) } }
            .sortedWith(porVistaConResolucion)
            .takeIf { it.isNotEmpty() }?.let { GrupoFuentes(SIN_PREPARAR, it) }
        return listOfNotNull(recomendada?.let { GrupoFuentes(null, listOf(fila(it, anime, conResolucion = true))) }) + bloques +
            listOfNotNull(sinPreparar)
    }

    /** Sin castellano seguro: lo que puede ser castellano y la versión original, cada fila con su resolución. */
    private fun sinSeguro(lineas: List<LineaFuente>): List<GrupoFuentes> {
        val filas = sinRepetidas(lineas.map { fila(it, conResolucion = true) })
        val (enDuda, original) = filas.partition { enDuda(it.linea) }
        return listOfNotNull(
            grupoEnDuda(enDuda),
            original.sortedWith(porVistaConResolucion).takeIf { it.isNotEmpty() }?.let { GrupoFuentes(VERSION_ORIGINAL, it) },
        )
    }

    /** Como en la lista principal: primero lo preparado y al final lo que hay que preparar; cada grupo, por resolución, imagen y peso. */
    private val preparadasPrimero = compareBy<FilaFuente> { !it.linea.enCache }.then(porVistaConResolucion)

    private fun grupoEnDuda(filas: List<FilaFuente>): GrupoFuentes? =
        filas.sortedWith(preparadasPrimero).takeIf { it.isNotEmpty() }?.let { GrupoFuentes(EN_DUDA, it) }

    /**
     * La fila plegada «Ver N en duda» (regla común, sección 4): con castellano seguro y algún enlace en duda, el bloque
     * «En duda» que se despliega al final, con las mismas filas y el mismo orden que sin castellano seguro; N es
     * `filas.size`. Null sin castellano seguro (ahí «En duda» ya está a la vista), en anime o sin nada en duda. La
     * versión original y el latino nunca llegan aquí.
     */
    fun plegado(lineas: List<LineaFuente>, anime: Boolean = false): GrupoFuentes? {
        if (anime || sinCastellanoSeguro(lineas, anime) || lineas.none { it.idioma in SelectorBalooTV.CASTELLANO }) return null
        return grupoEnDuda(sinRepetidas(lineas.filter(::enDuda).map { fila(it, conResolucion = true) }))
    }

    /**
     * Dos filas que se leen igual salen una vez (regla común, sección 2, hueco visto por el móvil): sin el sitio, dos
     * publicaciones con la misma imagen, sonido, tipo, servicio, tamaño y avisos parecen una repetida. Queda la
     * primera o, si una suena, esa en el sitio de la primera. Cuentan también el nivel de castellano y el audio que lee
     * el motor, que la fila no enseña: «Castellano» seguro y probable, o dos sonidos distintos, no son la misma.
     */
    private fun clave(f: FilaFuente) =
        listOf(bloque(f.linea), f.linea.enCache, f.linea1, f.linea2, f.linea3, f.tamano, f.avisos - AvisoFuente.SUENA, f.linea.idioma, f.linea.calidad?.audio)

    /** Dos enlaces que en la lista salen una sola vez: al llegar más, uno puede ocupar el sitio del otro. */
    fun seLeenIgual(a: LineaFuente, b: LineaFuente, anime: Boolean = false): Boolean = clave(fila(a, anime)) == clave(fila(b, anime))

    private fun sinRepetidas(filas: List<FilaFuente>): List<FilaFuente> {
        val suenan = filas.filter { it.suena }.associateBy(::clave)
        return filas.groupBy(::clave).map { (k, iguales) -> suenan[k] ?: iguales.first() }
    }

    /** Dónde entra el foco al abrir: la que suena o, si no suena nada, la recomendada; si no, la primera. */
    fun foco(grupos: List<GrupoFuentes>): FilaFuente? {
        val filas = grupos.flatMap { it.filas }
        return filas.firstOrNull { it.suena } ?: filas.firstOrNull { it.linea.recomendada } ?: filas.firstOrNull()
    }

    fun bloque(l: LineaFuente): String {
        val alto = l.calidad?.alto ?: 0
        return when {
            alto >= 2160 -> CUATRO_K
            alto >= 1080 -> MIL
            else -> MENOS
        }
    }

    /**
     * [conResolucion] para la recomendada, que no va bajo una cabecera de resolución («4K Dolby Vision · …»). [vista]
     * dice qué más se ve ([VistaEnlaces]): la fuente y el servicio en la segunda línea, tras el tipo de copia, y el
     * nombre del fichero en una tercera.
     */
    fun fila(
        l: LineaFuente,
        anime: Boolean = false,
        conResolucion: Boolean = false,
        vista: VistaEnlaces = VistaEnlacesAparato.actual,
    ): FilaFuente = FilaFuente(
        linea = l,
        linea1 = linea1(l, anime, conResolucion),
        linea2 = listOfNotNull(
            l.calidad?.let { tipo(it.tipo) },
            l.fuente.takeIf { vista.fuente },
            servicio(l, vista.servicio)?.nombre,
            l.razon.takeIf { conResolucion && l.recomendada },
        ).joinToString(" · ").ifEmpty { null },
        linea3 = l.fichero.takeIf { vista.fichero },
        tamano = l.calidad?.bytes?.let(SelectorBalooTV::tamano),
        avisos = listOfNotNull(
            AvisoFuente.SUENA.takeIf { l.etiqueta == EtiquetaFuente.REPRODUCIENDO },
            AvisoFuente.PREPARAR.takeIf { !l.enCache },
        ),
    )

    /**
     * «Dolby Vision · Castellano DTS»; con SDR, solo el sonido. La resolución la dice la cabecera, salvo con
     * [conResolucion]: «4K Dolby Vision · Castellano DTS», «1080p · Castellano AC-3».
     */
    fun linea1(l: LineaFuente, anime: Boolean = false, conResolucion: Boolean = false): String {
        val imagen = imagen(l.formato.hdr)
        val delante = if (conResolucion) listOfNotNull(resolucion(l), imagen).joinToString(" ").ifEmpty { null } else imagen
        return listOfNotNull(delante, sonido(l, anime)).joinToString(" · ")
    }

    private fun resolucion(l: LineaFuente): String? = l.calidad?.alto?.let { alto ->
        when {
            alto >= 2160 -> "4K"
            alto >= 1080 -> "1080p"
            alto > 0 -> "${alto}p"
            else -> null
        }
    }

    private fun imagen(h: Hdr): String? = when (h) {
        Hdr.DV -> "Dolby Vision"
        Hdr.HDR10_PLUS -> "HDR10+"
        Hdr.HDR10 -> "HDR10"
        Hdr.SDR -> null
    }

    private fun sonido(l: LineaFuente, anime: Boolean): String {
        val codec = l.formato.audio
        return when (l.idioma) {
            // En anime, el audio en llano y sin códec: lo que importa es qué se oye y si hay subtítulos.
            Idioma.JAPONES -> if (l.subtitulos) "Japonés · subtítulos en castellano" else "Japonés"
            Idioma.JAPONES_CASTELLANO -> "Japonés y castellano"
            // Lo probable se ve como lo seguro, sin marca (regla común, sección 4 bis).
            Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> if (anime || codec == null) "Castellano" else "Castellano $codec"
            // Lo dudoso va «En duda» (sección 4): la cabecera dice la duda, y aquí solo va el sonido, para no prometer
            // castellano.
            Idioma.DUDOSO -> codec ?: "Sonido sin datos"
            Idioma.SIN_ESPANOL -> "Versión original"
            else -> l.formato.idioma
        }
    }

    /** El servicio que se enseña según [modo]: con «Solo con varios», el que ya trae la línea si hay varios. */
    fun servicio(l: LineaFuente, modo: MostrarServicio) = when (modo) {
        MostrarServicio.SI_VARIOS -> l.servicio
        MostrarServicio.SIEMPRE -> l.servicioDe ?: l.servicio
        MostrarServicio.NUNCA -> null
    }

    /** El tipo de copia en llano; sin dato, nada. */
    fun tipo(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO -> "Ligero"
        Tipo.RIP -> "Recomprimido"
        // Una grabación de una emisión. «De la tele» se leía como «de este aparato».
        Tipo.HDTV -> "Grabado de TV"
        Tipo.DESCONOCIDO -> null
    }
}
