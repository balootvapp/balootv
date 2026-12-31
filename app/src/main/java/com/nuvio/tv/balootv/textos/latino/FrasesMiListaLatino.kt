package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesMiLista
import com.nuvio.tv.balootv.ui.FiltroMiLista

open class FrasesMiListaLatino : FrasesMiLista() {
    override fun vacia(filtro: FiltroMiLista, conCuenta: Boolean): String = when (filtro) {
        FiltroMiLista.TODO ->
            if (conCuenta) "Tu lista está vacía. Agrega títulos desde su ficha con «+»."
            else "Tu lista está vacía. Abre una película o una serie y presiona «Mi lista» para guardarla aquí."
        else -> super.vacia(filtro, conCuenta)
    }
}
