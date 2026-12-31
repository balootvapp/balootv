package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.textos.Frases
import java.util.Locale

data class Aviso(val cabecera: String, val titulo: String, val texto: String, val botonVO: String, val detalleVO: String)

/** Textos del aviso «No se ha encontrado en castellano», o en el idioma que se busque: las frases salen de `FrasesContenido`. */
object TextoSinCastellano {

    /** Solo cuando de verdad es un estreno: en una película de 1952 prometería algo que no va a pasar. */
    val TRAS_EL_ESTRENO: String get() = Frases.contenido.trasElEstreno

    /** [reciente]: `Peticion.estrenoReciente`. */
    fun de(cabecera: String, idiomaOriginal: String?, motivo: Motivo? = null, reciente: Boolean = false): Aviso {
        val local = Frases.formatos.local
        val idioma = idiomaOriginal?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
            ?.let { Locale.forLanguageTag(it).getDisplayLanguage(local) }
            ?.takeIf { it.isNotBlank() && !it.equals(idiomaOriginal.trim(), ignoreCase = true) }
            ?.replaceFirstChar { it.titlecase(local) }
        val frases = Frases.contenido
        val rodadaEnEspanol = idiomaOriginal?.trim()?.lowercase() == "es"
        return Aviso(
            cabecera = cabecera,
            titulo = if (motivo == Motivo.SOLO_LATINO) frases.soloHayVersionEnLatino else if (rodadaEnEspanol) frases.noEncontradoRodadaEnEspanol else frases.noEncontrado,
            texto = if (motivo == Motivo.SOLO_LATINO) frases.soloDoblajeLatino else if (rodadaEnEspanol) frases.sinAudioRodadaEnEspanol(reciente) else frases.sinAudio(reciente),
            botonVO = frases.verEnVersionOriginal,
            detalleVO = frases.detalleVersionOriginal(idioma),
        )
    }
}
