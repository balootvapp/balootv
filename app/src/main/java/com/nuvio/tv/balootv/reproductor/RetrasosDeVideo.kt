package com.nuvio.tv.balootv.reproductor

import com.nuvio.tv.domain.model.Subtitle

/**
 * Un retraso puesto a mano. [subtitulo]: para cuáles ([RetrasosDeVideo.clave]); null, se guardó antes de apuntarlo y vale para todos.
 * [copia]: el fichero que sonaba; null, no se sabe. [correccion]: la que ya llevaban al ponerlo ([SubtitulosAcompasados]); null, ninguna.
 */
data class RetrasoPuesto(
    val ms: Int,
    val subtitulo: String? = null,
    val copia: String? = null,
    val correccion: CorreccionSubtitulos? = null,
)

/**
 * Los retrasos puestos a mano en un vídeo. Cada uno es de unos subtítulos y de una copia, porque lo que arregla unos desajusta los demás.
 * Como en Samsung y LG (`retraso-subtitulos.ts` de `balootv-web`).
 */
data class RetrasosDeVideo(val video: String?, val puestos: List<RetrasoPuesto> = emptyList()) {

    /** El de esos subtítulos en esa copia o, si no hay, el antiguo que valía para todos. */
    fun de(subtitulo: String, copia: String?): RetrasoPuesto? =
        puestos.lastOrNull { it.subtitulo == subtitulo && mismaCopia(it.copia, copia) } ?: puestos.lastOrNull { it.subtitulo == null }

    /** Con lo que se acaba de poner a mano. El antiguo ya no hace falta; 0 es no tener ninguno. */
    fun con(puesto: RetrasoPuesto): RetrasosDeVideo {
        val nuevo = puesto.copy(copia = puesto.copia?.lowercase())
        val otros = puestos.filterNot { it.subtitulo == null || it.subtitulo == nuevo.subtitulo && mismaCopia(it.copia, nuevo.copia) }
        return copy(puestos = (if (nuevo.ms == 0) otros else otros + nuevo).takeLast(MAXIMO))
    }

    /** El antiguo se queda para esos subtítulos: se van a cambiar por otros, que no tienen por qué ir igual. */
    fun conElAntiguoDe(subtitulo: String, copia: String?): RetrasosDeVideo {
        val antiguo = puestos.lastOrNull { it.subtitulo == null } ?: return this
        return con(antiguo.copy(subtitulo = subtitulo, copia = copia))
    }

    private fun mismaCopia(una: String?, otra: String?) = una == null || otra == null || una.equals(otra, ignoreCase = true)

    companion object {
        /** Los que se recuerdan de un mismo vídeo; al pasar, se van los más antiguos. */
        const val MAXIMO = 20

        /** Los que van dentro del vídeo. */
        const val DENTRO = "dentro"

        /** De cuáles es el retraso. Los que trae el enlace cambian de dirección cada vez. */
        fun clave(externo: Subtitle?): String = when {
            externo == null -> DENTRO
            externo.isStreamProvided -> listOf("enlace", externo.lang, externo.id).joinToString("|")
            else -> OrdenSubtitulos.clave(externo)
        }

        private fun limpio(t: String?) = t?.replace(Regex("[\\t\\r\\n]+"), " ").orEmpty()

        /** Una línea por retraso. */
        fun aTexto(puestos: List<RetrasoPuesto>): String = puestos.joinToString("\n") { p ->
            listOf(p.ms.toString(), limpio(p.subtitulo), limpio(p.copia), p.correccion?.ritmo?.toString().orEmpty(), p.correccion?.desplazamientoMs?.toString().orEmpty())
                .joinToString("\t")
        }

        fun deTexto(texto: String?): List<RetrasoPuesto> = texto.orEmpty().lines().mapNotNull { linea ->
            val c = linea.split('\t')
            val ms = c[0].toIntOrNull()?.takeIf { it != 0 } ?: return@mapNotNull null
            val ritmo = c.getOrNull(3)?.toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }
            val despl = c.getOrNull(4)?.toLongOrNull()
            RetrasoPuesto(
                ms = ms,
                subtitulo = c.getOrNull(1)?.takeIf { it.isNotEmpty() },
                copia = c.getOrNull(2)?.takeIf { it.isNotEmpty() },
                correccion = if (ritmo != null && despl != null) CorreccionSubtitulos(ritmo, despl) else null,
            )
        }
    }
}
