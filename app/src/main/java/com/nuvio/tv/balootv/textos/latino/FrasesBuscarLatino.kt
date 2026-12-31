package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesBuscar

open class FrasesBuscarLatino : FrasesBuscar() {
    override val pulsaParaEscribir: String get() = "Presiona OK para escribir"
    override val noSeHaEntendido: String get() = "No se entendió. Vuelve a intentarlo"
    override val noSeHaPodidoEscuchar: String get() = "No se pudo escuchar"
}
