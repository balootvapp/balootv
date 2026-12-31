package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesPistas

open class FrasesPistasLatino : FrasesPistas() {
    override val delVideo: String get() = "Video"
    override fun mirados(uno: Boolean): String = if (uno) "el único que se pudo revisar" else "los que se pudieron revisar"
    override fun sinPoderLeer(uno: Boolean): String = if (uno) "no se pudo leer" else "no se pudieron leer"
}
