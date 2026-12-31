package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.ui.componentes.TamanoDescripcion
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra

/** Los nombres de los tamaños que se eligen en Ajustes. */
open class FrasesTamanos {
    open fun letra(t: TamanoLetra): String = when (t) {
        TamanoLetra.NORMAL -> "Normal"
        TamanoLetra.GRANDE -> "Grande"
        TamanoLetra.MUY_GRANDE -> "Muy grande"
    }

    open fun descripcion(t: TamanoDescripcion): String = when (t) {
        TamanoDescripcion.NORMAL -> "Normal"
        TamanoDescripcion.GRANDE -> "Grande"
        TamanoDescripcion.MUY_GRANDE -> "Muy grande"
    }

    open fun cartel(t: TamanoCartel): String = when (t) {
        TamanoCartel.NORMAL -> "Normal"
        TamanoCartel.GRANDE -> "Grande"
        TamanoCartel.MUY_GRANDE -> "Muy grande"
    }
}
