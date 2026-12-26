package com.nuvio.tv.balootv.ui.cabecera

import com.nuvio.tv.balootv.ficha.LogoSabido
import com.nuvio.tv.domain.model.MetaPreview

/** Lo que hay en el sitio del título de la cabecera del título enfocado. */
sealed interface HuecoTitulo {
    /** Nada todavía: se está mirando si tiene logotipo o trayéndolo. */
    data object Vacio : HuecoTitulo

    /** Su logotipo, con la imagen ya en memoria. */
    data class Logotipo(val url: String) : HuecoTitulo

    /** El nombre con la letra de la app: no tiene logotipo o no se ha podido saber a tiempo. */
    data object Texto : HuecoTitulo
}

/** Lo que puede pasar mientras un título sigue en la cabecera. */
sealed interface SucesoLogo {
    data class ImagenLista(val url: String) : SucesoLogo
    data object SinLogo : SucesoLogo

    /** Ha fallado la red o la imagen (también al pintarla). */
    data object Fallo : SucesoLogo
    data object GraciaAgotada : SucesoLogo
}

/**
 * Qué se enseña en el sitio del título: su logotipo o, si no lo tiene o no llega a tiempo, el nombre. El nombre nunca
 * sale antes que el logotipo, y si llega a salir se queda mientras ese título siga en la cabecera.
 */
object ReglaHueco {
    /** Lo que se espera al logotipo con el sitio vacío, desde que la cabecera cambia de título. */
    const val GRACIA_MS = 700L

    fun inicial(logo: LogoSabido, enMemoria: Boolean): HuecoTitulo = when (logo) {
        is LogoSabido.Con -> if (enMemoria) HuecoTitulo.Logotipo(logo.url) else HuecoTitulo.Vacio
        LogoSabido.Sin -> HuecoTitulo.Texto
        LogoSabido.NoSeSabe -> HuecoTitulo.Vacio
    }

    fun tras(actual: HuecoTitulo, suceso: SucesoLogo): HuecoTitulo = when (actual) {
        HuecoTitulo.Vacio -> if (suceso is SucesoLogo.ImagenLista) HuecoTitulo.Logotipo(suceso.url) else HuecoTitulo.Texto
        is HuecoTitulo.Logotipo -> if (suceso == SucesoLogo.Fallo) HuecoTitulo.Texto else actual
        HuecoTitulo.Texto -> actual
    }
}

/** Un título, sin confundir una película con la serie que tiene su mismo número en TMDB. */
internal val MetaPreview.claveTitulo: String get() = "$apiType:$id"
