package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido

/**
 * Lo que la tele ya oyó al reproducir (regla común, sección 4): los enlaces cuya pista castellana de España se
 * confirmó, por su huella ([Huella]). El selector los cuenta como castellano seguro. Los que resultaron no traerla van
 * a [ListaNegraFuentes], igual que con «No está en castellano». Con tope: se olvidan los más antiguos. Lo confirmado
 * vale solo para el idioma del contenido con el que se comprobó.
 */
object ComprobacionAudio {

    private val porContenido = IdiomaContenido.entries.associateWith { LinkedHashSet<String>() }

    private inline fun <T> con(contenido: IdiomaContenido, hacer: (LinkedHashSet<String>) -> T): T =
        synchronized(porContenido) { hacer(porContenido.getValue(contenido)) }

    fun confirmar(huella: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) = con(contenido) { confirmadas ->
        confirmadas.remove(huella)
        confirmadas += huella
        while (confirmadas.size > MAXIMO) confirmadas.remove(confirmadas.first())
    }

    fun confirmada(c: Candidato, contenido: IdiomaContenido = PreferenciasAparato.contenido): Boolean =
        con(contenido) { it.isNotEmpty() && Huella.de(c) in it }

    fun cargar(guardadas: Collection<String>, contenido: IdiomaContenido = PreferenciasAparato.contenido) = con(contenido) { confirmadas ->
        confirmadas += guardadas.filter { it.isNotBlank() }
        while (confirmadas.size > MAXIMO) confirmadas.remove(confirmadas.first())
    }

    fun huellas(contenido: IdiomaContenido = PreferenciasAparato.contenido): Set<String> = con(contenido) { it.toSet() }

    /** Olvida lo confirmado de [contenido] o, sin decirlo, de todos los idiomas. */
    fun limpiar(contenido: IdiomaContenido? = null) = (contenido?.let(::listOf) ?: IdiomaContenido.entries).forEach { con(it) { confirmadas -> confirmadas.clear() } }

    const val MAXIMO = 500

    private val LATINO = Regex("""\b(lat|latin|latino|latam|latinoamerica|latinoamericano|mexico|mexicano)\b""")
    private val ESPANA = Regex("""castellano|castilian|espana|spain|european|europeo|\(es-es\)""")
    private val REGION = Regex("""^(?:es|spa)[-_](\w+)""")

    /**
     * Lo que dicen las pistas de audio reales (idioma y nombre de cada una) del castellano de España (regla común,
     * sección 4, «Lo que dio la auditoría»): true si alguna se dice de España («Castellano», «España», `es-ES`); false si
     * todas dicen su idioma y ninguna es español de España (otro idioma o solo latino); null si no se puede saber
     * (una pista `spa` a secas, o alguna sin idioma, que en las publicaciones de España suele ser la castellana). Ante
     * la duda, null: no se apunta nada.
     */
    fun veredicto(pistas: List<Pair<String?, String?>>): Boolean? {
        if (pistas.isEmpty()) return null
        var espana = false
        var generica = false
        var sinIdioma = false
        pistas.forEach { (idioma, nombre) ->
            val codigo = idioma?.trim()?.lowercase()?.replace('_', '-').orEmpty()
            val n = nombre?.let(::normalizar).orEmpty()
            val grupo = com.nuvio.tv.balootv.reproductor.IdiomaPista.grupo(codigo)
            val region = REGION.find(codigo)?.groupValues?.get(1)
            when {
                grupo == null -> if (ESPANA.containsMatchIn(n) && !LATINO.containsMatchIn(n)) espana = true else if (!LATINO.containsMatchIn(n)) sinIdioma = true
                grupo != "es" -> Unit
                (region != null && region != "es") || LATINO.containsMatchIn(n) -> Unit
                region == "es" || ESPANA.containsMatchIn(n) -> espana = true
                else -> generica = true
            }
        }
        return when {
            espana -> true
            generica || sinIdioma -> null
            else -> false
        }
    }
}

/**
 * La huella de un enlace: el infohash y el fichero, o la URL si no hay hash. Reconoce la misma publicación venga del
 * addon que venga, y es la misma en la lista que en el reproductor.
 */
object Huella {

    fun de(infoHash: String?, fileIdx: Int?, url: String?): String? =
        infoHash?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.let { "$it#${fileIdx ?: ""}" } ?: url?.takeIf { it.isNotBlank() }

    fun de(c: Candidato): String =
        de(c.stream?.getEffectiveInfoHash() ?: c.infoHash, c.stream?.getEffectiveFileIdx(), c.stream?.url) ?: c.texto

    /**
     * La copia que hay detrás de una [huella], para apartar solo ese fichero y no la temporada entera.
     * - Si es una dirección, el hash del torrent que lleva dentro y el fichero que va detrás de él. Así se reconoce la
     *   misma copia por otro servicio (cambia el principio de la dirección, donde va la clave). Si no lleva hash, o lo
     *   que le sigue no es el nombre de un vídeo, la dirección tal cual.
     * - Si es un hash sin fichero (una temporada entera), se le añade el episodio que se veía.
     */
    fun copia(huella: String, temporada: Int? = null, episodio: Int? = null): String = when {
        huella.startsWith("http") ->
            COPIA_EN_URL.find(huella)?.let { it.groupValues[1].lowercase() + it.groupValues[2] } ?: huella
        huella.endsWith("#") && episodio != null -> "$huella${temporada ?: ""}x$episodio"
        else -> huella
    }

    /** El último hash de 40 cifras de la ruta y lo que le sigue, si acaba en el nombre de un vídeo y no hay consulta. */
    private val COPIA_EN_URL =
        Regex("""^[^?#]*/([0-9a-fA-F]{40})(/[^?#]+\.(?:mkv|mp4|m4v|avi|ts|m2ts|mov|webm))$""", RegexOption.IGNORE_CASE)
}
