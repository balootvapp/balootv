package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.fuentes.Motivo

/**
 * Las frases de ver el contenido en español latino, escritas en castellano. Cambian todas las que en [FrasesContenido]
 * nombran el castellano. Los subtítulos se dicen «en español», porque sin los latinos valen los de España.
 */
open class FrasesContenidoLatino : FrasesContenido() {
    override val nombreAudio: String get() = "Latino"

    override val noEncontrado: String get() = "No se ha encontrado en español latino"

    /** Aquí el otro español, el que hay sin haberlo pedido, es el castellano. */
    override val soloHayVersionEnLatino: String get() = "Solo hay versión en castellano"
    override val soloDoblajeLatino: String get() = "Tus fuentes solo tienen doblaje en castellano de España, no en español latino."

    override fun sinAudio(reciente: Boolean): String =
        "Tus fuentes no tienen audio en español latino a 1080p o más." +
            if (reciente) " $trasElEstreno" else ""

    override val noEncontradoRodadaEnEspanol: String get() = "No se ha encontrado en español"
    override fun sinAudioRodadaEnEspanol(reciente: Boolean): String =
        "Tus fuentes no tienen audio en español a 1080p o más." +
            if (reciente) " $trasElEstreno" else ""
    override val sinEnlacesTituloRodadaEnEspanol: String get() = "No hay enlaces en español"
    override fun sinEnlacesTextoRodadaEnEspanol(reciente: Boolean): String =
        "No hay audio en español a 1080p o más para este título." +
            if (reciente) " $trasElEstreno" else ""
    override val cabeceraPanelRodadaEnEspanol: String get() = "En español · 1080p o más"
    override val sinOtroEnlaceRodadaEnEspanol: String get() = "No hay otro enlace en español que funcione."
    override val noEstaEnElIdiomaRodadaEnEspanol: String get() = "No está en español"
    override val buscandoRodadaEnEspanol: String get() = "Buscando en español…"
    override val enlaceEnOtroIdiomaRodadaEnEspanol: String get() = "Este enlace no está en español"
    override val descartadoPorElIdiomaRodadaEnEspanol: String get() = "Descartado por no estar en español"

    override fun porQueNoEmpiezaRodadaEnEspanol(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO -> "Ningún enlace confirma el español. Los de «En duda» pueden estar en otro idioma o solo subtitulados."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay español a 1080p, pero ningún servicio lo tiene listo. " +
                "Los enlaces de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay español sin confirmar y por debajo de 1080p, que no se muestra."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay español, pero el nombre de estos enlaces no confirma que sean este título. " +
                "Comprueba el título y el año antes de elegir uno."
        Motivo.SIN_CASTELLANO, Motivo.SOLO_LATINO, Motivo.AUN_EN_CINES -> porQueNoEmpieza(motivo)
    }

    override fun porQueNoEmpiezaCortoRodadaEnEspanol(motivo: Motivo): String = when (motivo) {
        Motivo.SIN_CASTELLANO -> "Sin audio en español"
        Motivo.SIN_CALIDAD -> "Español solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Español aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en español"
        Motivo.SOLO_LATINO, Motivo.AUN_EN_CINES, Motivo.SOLO_SIN_CONFIRMAR -> porQueNoEmpiezaCorto(motivo)
    }

    override fun detalleVersionOriginal(idioma: String?): String =
        if (idioma != null) "$idioma · subtítulos en español" else "Subtítulos en español"

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO ->
            "Ningún enlace confirma el español latino. Los de «En duda» pueden estar en latino, en castellano o solo subtitulados."
        Motivo.SOLO_LATINO -> "Solo hay doblaje en castellano de España. Puedes elegir uno de esos enlaces."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay español latino a 1080p, pero ningún servicio lo tiene listo. " +
                "Los enlaces de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay español latino sin confirmar y por debajo de 1080p, que no se muestra."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay español latino, pero el nombre de estos enlaces no confirma que sean este título. " +
                "Comprueba el título y el año antes de elegir uno."
        Motivo.SIN_CASTELLANO, Motivo.AUN_EN_CINES -> super.porQueNoEmpieza(motivo)
    }

    override fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_LATINO -> "Solo en castellano"
        Motivo.SIN_CASTELLANO -> "Sin español latino"
        Motivo.SIN_CALIDAD -> "Latino solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Latino aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en latino"
        Motivo.AUN_EN_CINES, Motivo.SOLO_SIN_CONFIRMAR -> super.porQueNoEmpiezaCorto(motivo)
    }

    override val bienvenida: String
        get() = "Películas y series en español latino. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y añade tus fuentes."

    override val alPulsar: String
        get() = "Automático reproduce el mejor enlace en español latino y, si falla, el siguiente. Preguntar siempre muestra los enlaces para elegir."
    override val tamanoDeSubtitulos: String get() = "Tamaño de la letra de los subtítulos, que siempre son en español."
    override val fuentesDeSubtitulos: String
        get() = "De dónde se obtienen los subtítulos cuando el vídeo no los incluye en español. BalooTV incluye una fuente y se pueden añadir otras."
    override val enlacesApartados: String
        get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en español latino». Los descartados automáticamente o en versiones anteriores siguen ocultos."

    override val sinEnlacesTitulo: String get() = "No hay enlaces en español latino"

    override fun sinEnlacesTexto(reciente: Boolean): String =
        "No hay español latino a 1080p o más para este título." +
            if (reciente) " $trasElEstreno" else ""

    override val sinOtroEnlace: String get() = "No hay otro enlace en español latino que funcione."
    override val cabeceraPanel: String get() = "En español latino · 1080p o más"
    override val noEstaEnElIdioma: String get() = "No está en español latino"
    override val animePrimeroAudio: String get() = "Anime · 1080p o más · primero con audio en español latino"
    override val animePrimeroSubtitulos: String get() = "Anime · 1080p o más · primero con subtítulos en español"

    override val animeConSubtitulos: String get() = "Japonés · subtítulos en español"
    override val animeConDoblaje: String get() = "Japonés y latino"

    override val buscando: String get() = "Buscando en español latino…"
    override val noHaySubtitulos: String get() = "No hay subtítulos en español"
    override val noHaySubtitulosCompletos: String get() = "No hay subtítulos completos en español"

    override fun animeSinSubtitulos(esEpisodio: Boolean): String {
        val que = if (esEpisodio) "este episodio" else "esta película"
        return "No hay subtítulos en español para $que"
    }

    override val enlaceEnOtroIdioma: String get() = "Este enlace no está en español latino"
    override val descartadoPorElIdioma: String get() = "Descartado por no estar en español latino"

    override val animeDoblado: String get() = "Latino"
    override val ayudaAnimeJapones: String get() = "Con subtítulos en español"

    override val guiaSubtitulos: String
        get() = "Cuando el vídeo no incluye subtítulos en español, BalooTV los busca en estas fuentes. " +
            "Para añadir una, escanea el código con el móvil y pega la dirección que da su web " +
            "(acaba en manifest.json). Algunas piden antes una clave gratuita en su web. " +
            "De estas fuentes solo se usan los subtítulos, y siempre queda al menos una."

    override val ordenSubtitulos: String
        get() = "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; " +
            "el español latino y el que coincide con el vídeo van siempre primero."

    override val explicacionFuenteDeEnlaces: String
        get() = "Ofrece enlaces. BalooTV los clasifica y solo elige los que están en español latino."
    override val explicacionFuenteDeSubtitulos: String
        get() = "Subtítulos externos para cuando el vídeo no los incluye en español."
}
