package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.fuentes.Motivo

/**
 * Las frases que dependen de los dos ajustes: el idioma de la aplicación (en qué se escriben) y cómo se quiere ver el
 * contenido (qué idioma dicen que se busca, se encuentra o falta). Estas son las de ver en castellano, escritas en
 * castellano. El nombre del idioma de una pista o de un enlace concreto no va aquí, sino en [FrasesPistas].
 */
open class FrasesContenido {
    /** Cómo se llama ese audio en pantalla cuando la pista no lo dice. */
    open val nombreAudio: String get() = "Castellano"

    // El aviso de que no está en el idioma pedido.
    open val noEncontrado: String get() = "No se ha encontrado en castellano"
    open val soloHayVersionEnLatino: String get() = "Solo hay versión en latino"
    open val soloDoblajeLatino: String get() = "Tus fuentes solo tienen doblaje latino, no castellano de España."

    /** Solo cuando de verdad es un estreno: en una película de 1952 prometería algo que no va a pasar. */
    open val trasElEstreno: String get() = "Suele estar disponible unas semanas después del estreno."

    open fun sinAudio(reciente: Boolean): String =
        "Tus fuentes no tienen audio en castellano de España a 1080p o más." +
            if (reciente) " $trasElEstreno" else ""

    // Lo mismo de una obra rodada en español. Buscando latino vale cualquier audio español, así que no falta «el latino».
    open val noEncontradoRodadaEnEspanol: String get() = noEncontrado
    open fun sinAudioRodadaEnEspanol(reciente: Boolean): String = sinAudio(reciente)
    open val sinEnlacesTituloRodadaEnEspanol: String get() = sinEnlacesTitulo
    open fun sinEnlacesTextoRodadaEnEspanol(reciente: Boolean): String = sinEnlacesTexto(reciente)
    open val cabeceraPanelRodadaEnEspanol: String get() = cabeceraPanel
    open val sinOtroEnlaceRodadaEnEspanol: String get() = sinOtroEnlace
    open val noEstaEnElIdiomaRodadaEnEspanol: String get() = noEstaEnElIdioma
    open val buscandoRodadaEnEspanol: String get() = buscando
    open val enlaceEnOtroIdiomaRodadaEnEspanol: String get() = enlaceEnOtroIdioma
    open val descartadoPorElIdiomaRodadaEnEspanol: String get() = descartadoPorElIdioma
    open fun porQueNoEmpiezaRodadaEnEspanol(motivo: Motivo): String = porQueNoEmpieza(motivo)
    open fun porQueNoEmpiezaCortoRodadaEnEspanol(motivo: Motivo): String = porQueNoEmpiezaCorto(motivo)

    open val verEnVersionOriginal: String get() = "Ver en versión original"

    /** Bajo «Ver en versión original»: [idioma] es el nombre del original, o null si no se sabe. */
    open fun detalleVersionOriginal(idioma: String?): String =
        if (idioma != null) "$idioma · subtítulos en castellano" else "Subtítulos en castellano"

    /** Por qué no ha empezado solo, para la cabecera de «Cambiar enlace». */
    open fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_DUDOSO ->
            "Ningún enlace confirma el castellano. Los de «En duda» pueden estar en castellano, en latino o solo subtitulados."
        Motivo.SIN_CASTELLANO -> "Puedes elegir un enlace en versión original."
        Motivo.SOLO_LATINO -> "Solo hay doblaje latino, que no se muestra. Puedes elegir un enlace en versión original."
        Motivo.SOLO_NO_CACHEADO ->
            "Hay castellano a 1080p, pero ningún servicio lo tiene listo. " +
                "Los enlaces de «Sin preparar» tardan unos minutos en estar disponibles."
        Motivo.SIN_CALIDAD -> "Solo hay castellano sin confirmar y por debajo de 1080p, que no se muestra."
        Motivo.SOLO_SIN_CONFIRMAR ->
            "Hay castellano, pero el nombre de estos enlaces no confirma que sean este título. " +
                "Comprueba el título y el año antes de elegir uno."
        Motivo.AUN_EN_CINES ->
            "Esta película solo está en cines. " +
                "Estos enlaces pueden ser de otra película o una grabación."
    }

    /** El porqué en pocas palabras, bajo el botón Reproducir de la ficha. */
    open fun porQueNoEmpiezaCorto(motivo: Motivo): String = when (motivo) {
        Motivo.AUN_EN_CINES -> "Aún en cines"
        Motivo.SOLO_LATINO -> "Solo en latino"
        Motivo.SIN_CASTELLANO -> "Sin castellano"
        Motivo.SIN_CALIDAD -> "Castellano solo por debajo de 1080p"
        Motivo.SOLO_NO_CACHEADO -> "Castellano aún sin preparar"
        Motivo.SOLO_DUDOSO -> "No encontrado en castellano"
        Motivo.SOLO_SIN_CONFIRMAR -> "Enlaces sin confirmar"
    }

    /** La presentación del primer arranque. */
    open val bienvenida: String
        get() = "Películas y series en castellano de España. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y añade tus fuentes."

    // Ajustes.
    open val alPulsar: String
        get() = "Automático reproduce el mejor enlace en castellano y, si falla, el siguiente. Preguntar siempre muestra los enlaces para elegir."
    open val tamanoDeSubtitulos: String get() = "Tamaño de la letra de los subtítulos, que siempre son en castellano."
    open val fuentesDeSubtitulos: String
        get() = "De dónde se obtienen los subtítulos cuando el vídeo no los incluye en castellano. BalooTV incluye una fuente y se pueden añadir otras."
    open val enlacesApartados: String
        get() = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en castellano». Los descartados automáticamente o en versiones anteriores siguen ocultos."

    // La lista de enlaces y el reproductor.
    open val sinEnlacesTitulo: String get() = "No hay enlaces en castellano"

    open fun sinEnlacesTexto(reciente: Boolean): String =
        "No hay castellano a 1080p o más para este título." +
            if (reciente) " $trasElEstreno" else ""

    open val sinOtroEnlace: String get() = "No hay otro enlace en castellano que funcione."
    open val cabeceraPanel: String get() = "En castellano · 1080p o más"
    open val noEstaEnElIdioma: String get() = "No está en castellano"
    open val animePrimeroAudio: String get() = "Anime · 1080p o más · primero con audio en castellano"
    open val animePrimeroSubtitulos: String get() = "Anime · 1080p o más · primero con subtítulos en castellano"

    /** Un enlace de anime en japonés que trae dentro subtítulos que valen, y el que trae además el doblaje que se busca. */
    open val animeConSubtitulos: String get() = "Japonés · subtítulos en castellano"
    open val animeConDoblaje: String get() = "Japonés y castellano"

    open val buscando: String get() = "Buscando en castellano…"
    open val noHaySubtitulos: String get() = "No hay subtítulos en castellano"
    open val noHaySubtitulosCompletos: String get() = "No hay subtítulos completos en castellano"

    /** Se han hallado, pero no vale ninguno. [pero], de [FrasesPistas.noValen] o [FrasesPistas.sinPoderLeer]. «Español», porque aún no se sabe cuál. */
    open fun hayPeroNoValen(n: Int, pero: String): String = "Hay $n en español, pero $pero"

    /** El aviso del anime, antes de empezar. */
    open fun animeSinSubtitulos(esEpisodio: Boolean): String {
        val que = if (esEpisodio) "este episodio" else "esta película"
        return "No hay subtítulos en castellano para $que"
    }

    // Por qué se cambia de enlace.
    open val enlaceEnOtroIdioma: String get() = "Este enlace no está en castellano"
    open val descartadoPorElIdioma: String get() = "Descartado por no estar en castellano"

    // «Audio del anime».
    /** La opción de buscar primero el doblaje: nombra el idioma que se busca, no el de una pista. */
    open val animeDoblado: String get() = "Castellano"
    open val ayudaAnimeJapones: String get() = "Con subtítulos en castellano"
    open val ayudaAnimeDoblado: String get() = "Doblado si hay doblaje y, si no, en japonés con subtítulos"

    // Las pantallas de fuentes.
    /** Qué es una fuente de subtítulos y cómo se añade, sin nombrar ninguna. */
    open val guiaSubtitulos: String
        get() = "Cuando el vídeo no incluye subtítulos en castellano, BalooTV los busca en estas fuentes. " +
            "Para añadir una, escanea el código con el móvil y pega la dirección que da su web " +
            "(acaba en manifest.json). Algunas piden antes una clave gratuita en su web. " +
            "De estas fuentes solo se usan los subtítulos, y siempre queda al menos una."

    open val ordenSubtitulos: String
        get() = "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; " +
            "el castellano de España y el que coincide con el vídeo van siempre primero."

    open val explicacionFuenteDeEnlaces: String
        get() = "Ofrece enlaces. BalooTV los clasifica y solo elige los que están en castellano."
    open val explicacionFuenteDeSubtitulos: String
        get() = "Subtítulos externos para cuando el vídeo no los incluye en castellano."
}
