package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesCatalogo

open class FrasesCatalogoLatino : FrasesCatalogo() {
    override fun tituloDeFila(id: String): String? = when (id) {
        "thriller" -> "Suspenso"
        "tema-atracos-peliculas" -> "Robos y asaltos"
        else -> super.tituloDeFila(id)
    }
}
