package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesInicio

open class FrasesInicioLatino : FrasesInicio() {
    override val noSeHaPodidoQuitar: String get() = "No se pudo quitar de Seguir viendo"
    override val traktNoHaOcultado: String get() = "Trakt no ocultó la serie"
}
