package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.fuentes.Motivo
import com.nuvio.tv.balootv.textos.FrasesContenido

/** Ver el contenido en castellano con la aplicación en español latino, donde también se llama «castellano» (`docs/voz.md`). */
open class FrasesContenidoCastellanoLatino : FrasesContenido() {
    override val noEncontrado: String get() = "No se encontró en castellano"
    override val bienvenida: String
        get() = "Películas y series en castellano de España. En tres pasos, vincula tu servicio si tus fuentes lo necesitan, vincula Trakt o SIMKL si usas alguno y agrega tus fuentes."

    override fun porQueNoEmpieza(motivo: Motivo): String = when (motivo) {
        Motivo.SOLO_SIN_CONFIRMAR -> sinConfirmar("castellano")
        else -> super.porQueNoEmpieza(motivo)
    }

    override val fuentesDeSubtitulos: String get() = deDondeSalenLosSubtitulos("castellano")
    override val guiaSubtitulos: String get() = guiaDeSubtitulos("castellano")
    override val ordenSubtitulos: String get() = ordenDeSubtitulos("castellano de España")
    override val explicacionFuenteDeSubtitulos: String get() = subtitulosExternos("castellano")
}

internal fun sinConfirmar(idioma: String): String =
    "Hay $idioma, pero el nombre de estos enlaces no confirma que sean este título. Revisa el título y el año antes de elegir uno."

/** Lo que en latino se dice igual para los dos contenidos salvo el [idioma] que se busca. */
internal fun deDondeSalenLosSubtitulos(idioma: String): String =
    "De dónde se obtienen los subtítulos cuando el video no los incluye en $idioma. BalooTV incluye una fuente y se pueden agregar otras."

internal fun guiaDeSubtitulos(idioma: String): String =
    "Cuando el video no incluye subtítulos en $idioma, BalooTV los busca en estas fuentes. " +
        "Para agregar una, escanea el código con el celular y pega la dirección que da su sitio web " +
        "(termina en manifest.json). Algunas piden antes una clave gratuita en su sitio web. " +
        "De estas fuentes solo se usan los subtítulos, y siempre queda al menos una."

internal fun ordenDeSubtitulos(idioma: String): String =
    "Se consultan en este orden. Entre dos subtítulos de la misma calidad se elige el de más arriba; " +
        "el $idioma y el que coincide con el video van siempre primero."

internal fun subtitulosExternos(idioma: String): String = "Subtítulos externos para cuando el video no los incluye en $idioma."
