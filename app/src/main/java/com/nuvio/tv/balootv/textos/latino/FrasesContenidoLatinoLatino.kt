package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenidoLatino

/** Ver el contenido en español latino con la aplicación también en español latino. */
open class FrasesContenidoLatinoLatino : FrasesContenidoLatino() {
    override val noEncontrado: String get() = "No se encontró en español latino"
    override val noEncontradoRodadaEnEspanol: String get() = "No se encontró en español"
    override val bienvenida: String
        get() = "Películas y series en español latino. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y agrega tus fuentes."

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmar("español latino")
        else -> super.porQueNoEmpieza(motivo)
    }

    override fun porQueNoEmpiezaRodadaEnEspanol(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmar("español")
        else -> super.porQueNoEmpiezaRodadaEnEspanol(motivo)
    }

    override val fuentesDeSubtitulos: String get() = deDondeSalenLosSubtitulos("español")
    override val guiaSubtitulos: String get() = guiaDeSubtitulos("español")
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("español latino")
    override val explicacionFuenteDeSubtitulos: String get() = subtitulosExternos("español")
}
