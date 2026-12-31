package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesReproductor

open class FrasesReproductorLatino : FrasesReproductor() {
    override fun avisoEscena(escena: String): String =
        "Tiene ${escena.replaceFirstChar(Char::lowercase)}. Presiona Atrás otra vez para salir"

    override val aunNoEstrenado: String get() = "Aún sin estrenar"
    override val okParaVerlo: String get() = "Presiona OK para verlo"
    override val okParaVerloAhora: String get() = "Presiona OK para verlo ahora"

    /** «+0.25 s», con punto, como los demás decimales. */
    override fun segundosDeRetraso(signo: String, segundos: Int, centesimas: String): String = "$signo$segundos.$centesimas s"

    override val subtitulosSinPreguntar: String get() = "No se pudo preguntar por los subtítulos"
    override val okParaSeguir: String get() = "Presiona OK para seguir viendo"
    override val enlaceSinVideo: String get() = "Este enlace no contiene el video"
}
