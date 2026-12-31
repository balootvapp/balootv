package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.fuentes.Tipo
import com.nuvio.tv.balootv.reproductor.DescarteSubtitulos

/**
 * Lo que describe una pista o un enlace concreto: su idioma, su sonido y el tipo de copia. Solo depende del idioma de la
 * aplicación: un enlace en castellano lo está se quiera ver como se quiera.
 */
open class FrasesPistas {
    open val castellano: String get() = "Castellano"
    open fun castellanoCon(codec: String): String = "Castellano $codec"
    open val japones: String get() = "Japonés"
    open val versionOriginal: String get() = "Versión original"
    open val idiomaPorConfirmar: String get() = "Idioma por confirmar"
    open val sonidoSinDatos: String get() = "Sonido sin datos"
    open val latino: String get() = "Latino"

    /** El audio de una obra rodada en español, que no es doblaje de ningún sitio. */
    open val espanol: String get() = "Español"

    /** «Latino AC-3». */
    open fun conCodec(idioma: String, codec: String): String = "$idioma $codec"
    open val estereo: String get() = "estéreo"
    open val mono: String get() = "mono"
    open fun canales(n: Int): String = "$n canales"

    /** «Castellano 2»: cuando hay varios iguales. */
    open fun numerado(nombre: String, n: Int): String = "$nombre $n"

    /** «Surround 5.1 · 2»: lo mismo con el nombre que trae el fichero, que puede acabar en número. */
    open fun nombreNumerado(nombre: String, n: Int): String = "$nombre · $n"

    open fun deLatinoamerica(idioma: String): String = "$idioma (Latinoamérica)"

    /** De dónde sale un subtítulo: del propio vídeo o de una fuente sin nombre. */
    open val delVideo: String get() = "Vídeo"
    open val descargado: String get() = "Descargado"

    /** Unos subtítulos en el idioma en que se leen, traducidos por una máquina. */
    open val traduccionAutomatica: String get() = "Traducción automática"

    /** Lo que sigue a «Hay 8 en español, pero…» cuando no vale ninguno. [todos]: se han mirado todos, o solo algunos. */
    open fun noValen(d: DescarteSubtitulos, uno: Boolean, todos: Boolean): String {
        val verbo = if (d == DescarteSubtitulos.INCOMPLETOS) (if (uno) "está" else "están") else (if (uno) "es" else "son")
        val como = when (d) {
            DescarteSubtitulos.LATINOS -> if (uno) "latino" else "latinos"
            DescarteSubtitulos.AUTOMATICOS -> if (uno) "automático" else "automáticos"
            DescarteSubtitulos.INCOMPLETOS -> if (uno) "incompleto" else "incompletos"
            DescarteSubtitulos.LATINOS_AUTOMATICOS -> "latinos o automáticos"
            DescarteSubtitulos.LATINOS_INCOMPLETOS -> "latinos o incompletos"
            DescarteSubtitulos.AUTOMATICOS_INCOMPLETOS -> "automáticos o incompletos"
            DescarteSubtitulos.TODO -> "latinos, automáticos o incompletos"
        }
        return if (todos) "$verbo $como" else "${mirados(uno)} $verbo $como"
    }

    open fun mirados(uno: Boolean): String = if (uno) "el único que se ha podido mirar" else "los que se han podido mirar"
    open fun sinPoderLeer(uno: Boolean): String = if (uno) "no se ha podido leer" else "no se han podido leer"

    /** Lo que dice el icono del altavoz. */
    open val audio: String get() = "Audio"

    /** El tipo de copia en llano, en cada fila de la lista; sin dato, nada. */
    open fun tipoEnLlano(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO -> "Ligero"
        Tipo.RIP -> "Recomprimido"
        // Una grabación de una emisión. «De la tele» se leía como «de este aparato».
        Tipo.HDTV -> "Grabado de TV"
        Tipo.DESCONOCIDO -> null
    }

    /** El tipo de copia, corto, para su insignia: la resolución ya va en la suya. */
    open fun tipoCorto(t: Tipo): String? = when (t) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
}
