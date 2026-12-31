package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.textos.FrasesTamanos
import com.nuvio.tv.balootv.ui.componentes.TamanoDescripcion
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra

open class FrasesTamanosIngles : FrasesTamanos() {
    override fun letra(t: TamanoLetra): String = when (t) {
        TamanoLetra.NORMAL -> "Normal"
        TamanoLetra.GRANDE -> "Large"
        TamanoLetra.MUY_GRANDE -> "Extra large"
    }

    override fun descripcion(t: TamanoDescripcion): String = when (t) {
        TamanoDescripcion.NORMAL -> "Normal"
        TamanoDescripcion.GRANDE -> "Large"
        TamanoDescripcion.MUY_GRANDE -> "Extra large"
    }

    override fun cartel(t: TamanoCartel): String = when (t) {
        TamanoCartel.NORMAL -> "Normal"
        TamanoCartel.GRANDE -> "Large"
        TamanoCartel.MUY_GRANDE -> "Extra large"
    }
}
