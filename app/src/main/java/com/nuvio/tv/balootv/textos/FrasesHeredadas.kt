package com.nuvio.tv.balootv.textos

/**
 * Los textos heredados de Nuvio que siguen en los recursos (`values-es/strings.xml`) y que en otro idioma de la aplicación
 * se dicen distinto. En castellano son null y quien los pinta sigue con su recurso, `Frases.heredadas.x ?: <el recurso>`,
 * que va con el idioma del sistema. Aquí solo están los que suenan de España y se ven.
 */
open class FrasesHeredadas {
    open val atrasParaCerrar: String? get() = null
    open val atrasParaSalir: String? get() = null
    open val anadidoAMiLista: String? get() = null
    open val sinAnadirAMiLista: String? get() = null
    open val sinAnadirALaLista: String? get() = null
    open val sinActualizarMiLista: String? get() = null
    open val sinActualizarElEpisodio: String? get() = null

    // Al preparar un enlace y en el reproductor.
    open val preparandoElVideo: String? get() = null
    open val preparandoYoutube: String? get() = null
    open val youtubeSinAbrir: String? get() = null
    open val enlaceCaducado: String? get() = null
    open val enlaceCaducadoAlReproducir: String? get() = null
    open val enlaceRetirado: String? get() = null
    open val comprobandoElFormato: String? get() = null
    open val servicioSinPreparar: String? get() = null

    /** [codigo]: el del fallo, que va al final entre corchetes, o vacío. */
    open fun contenidoNoValido(codigo: String): String? = null
    open fun formatoNoAdmitido(codigo: String): String? = null

    /** La cabecera del vídeo en la información del enlace. */
    open val apartadoVideo: String? get() = null

    // Lo que dice Trakt de Mi lista y de las listas.
    open val traktHaFallado: String? get() = null
    open val sinCrearLaLista: String? get() = null
    open val sinActualizarLaLista: String? get() = null
    open val sinEliminarLaLista: String? get() = null
    open val sinOrdenarLasListas: String? get() = null
    open val sinPeliculasDeMiLista: String? get() = null
    open val sinSeriesDeMiLista: String? get() = null
    open val sinListasDeTrakt: String? get() = null
    open val sinTitulosDeLaLista: String? get() = null
    open val sinQuitarDeMiLista: String? get() = null
    open val sinQuitarDeLaLista: String? get() = null
    open val traktCaducado: String? get() = null
    open val traktSinMasListas: String? get() = null

    // Los géneros en inglés que traduce `GenreLabelFormatter`.
    open val belica: String? get() = null
    open val suspense: String? get() = null
    open val thriller: String? get() = null
}
