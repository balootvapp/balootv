package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.fuentes.Motivo

/**
 * Las frases de ver el contenido en versión original, escritas en castellano. Cambian todas las que en [FrasesContenido]
 * nombran el castellano como idioma del audio; los subtítulos siguen siendo los de la aplicación. «Versión original» vale para
 * cualquier título y no obliga a saber en qué idioma se rodó.
 */
open class FrasesContenidoOriginal : FrasesContenido() {
    override val nombreAudio: String get() = "Versión original"

    /** La cabecera de los enlaces que solo nombran otro idioma, y cómo se llama su audio si nombran varios. */
    open val otrosIdiomas: String get() = "Otros idiomas"

    /** La fila plegada del final, con lo que está en duda y lo que está en otros idiomas. */
    open fun verMasEnlaces(n: Int): String = if (n == 1) "Ver 1 enlace más, en duda o en otro idioma" else "Ver $n enlaces más, en duda o en otros idiomas"
    open val ocultarMasEnlaces: String get() = "Ocultar los enlaces en duda o en otros idiomas"

    override val noEncontrado: String get() = "No se ha encontrado en versión original"
    override val soloHayVersionEnLatino: String get() = "Solo hay versión en otros idiomas"
    override val soloDoblajeLatino: String get() = "Tus fuentes solo tienen doblajes, no la versión original."

    override fun sinAudio(reciente: Boolean): String =
        "Tus fuentes no tienen la versión original a 1080p o más." +
            if (reciente) " $trasElEstreno" else ""

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO -> "Ningún enlace confirma la versión original. Los de «En duda» pueden ser un doblaje."
        Motivo.SIN_CASTELLANO -> "Ningún enlace está en versión original."
        Motivo.SOLO_LATINO -> "Solo hay doblajes. Puedes elegir uno de esos enlaces."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay versión original a 1080p, pero ningún servicio la tiene lista. " +
                "Los enlaces de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay versión original sin confirmar y por debajo de 1080p, que no se muestra."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay versión original, pero el nombre de estos enlaces no confirma que sean este título. " +
                "Comprueba el título y el año antes de elegir uno."
        Motivo.AUN_EN_CINES -> super.porQueNoEmpieza(motivo)
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_LATINO -> "Solo en otros idiomas"
        Motivo.SIN_CASTELLANO -> "Sin versión original"
        Motivo.SIN_CALIDAD -> "Versión original solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Versión original aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en versión original"
        Motivo.AUN_EN_CINES, Motivo.SOLO_SIN_CONFIRMAR -> super.porQueNoEmpiezaCorto(motivo)
    }

    override val bienvenida: String
        get() = "Películas y series en versión original. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y añade tus fuentes."

    override val alPulsar: String
        get() = "Automático reproduce el mejor enlace en versión original y, si falla, el siguiente. Preguntar siempre muestra los enlaces para elegir."
    override val tamanoDeSubtitulos: String
        get() = "Tamaño de la letra de los subtítulos, que son en castellano. Los títulos rodados en español solo los llevan en las partes en otro idioma."
    override val enlacesApartados: String
        get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en versión original». Los descartados automáticamente o en versiones anteriores siguen ocultos."

    override val sinEnlacesTitulo: String get() = "No hay enlaces en versión original"

    override fun sinEnlacesTexto(reciente: Boolean): String =
        "No hay versión original a 1080p o más para este título." +
            if (reciente) " $trasElEstreno" else ""

    override val sinOtroEnlace: String get() = "No hay otro enlace en versión original que funcione."
    override val cabeceraPanel: String get() = "En versión original · 1080p o más"
    override val noEstaEnElIdioma: String get() = "No está en versión original"
    override val animePrimeroAudio: String get() = "Anime · 1080p o más · en japonés"

    /** En versión original no se ofrece doblaje: el nombre es el del japonés a secas. */
    override val animeConDoblaje: String get() = "Japonés"

    override val buscando: String get() = "Buscando la versión original…"
    override val enlaceEnOtroIdioma: String get() = "Este enlace no está en versión original"
    override val descartadoPorElIdioma: String get() = "Descartado por no estar en versión original"

    override val explicacionFuenteDeEnlaces: String
        get() = "Ofrece enlaces. BalooTV los clasifica y solo elige los que están en versión original."
}
