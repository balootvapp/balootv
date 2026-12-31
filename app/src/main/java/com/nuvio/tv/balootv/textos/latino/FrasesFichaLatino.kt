package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesFicha

open class FrasesFichaLatino : FrasesFicha() {
    override val anadirFuentes: String get() = "Agregar fuentes"
    override val sinEmitir: String get() = "Aún sin emitir"
    override val mirandoLoVisto: String get() = "Buscando lo que ya viste…"
    override val personaSinCargar: String get() = "No se pudo cargar. Vuelve a intentarlo en unos minutos."
}
