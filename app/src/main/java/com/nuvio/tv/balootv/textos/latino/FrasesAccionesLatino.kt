package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesAcciones

open class FrasesAccionesLatino : FrasesAcciones() {
    override val anadirAMiLista: String get() = "Agregar a Mi lista"

    override val conSimklLoVistoNo: String get() = "Con SIMKL, lo que ya viste no puede estar en Mi lista"
    override val noSeSabeQueEpisodio: String get() = "No se sabe qué episodio sigue"

    override fun anadida(nombre: String): String = "$nombre: agregada a Mi lista"

    override val noSeHaPodidoMarcarVista: String get() = "No se pudo marcar como vista"
    override val noSeHaPodidoMarcarNoVista: String get() = "No se pudo marcar como no vista"
    override val noSeHaPodidoAnadir: String get() = "No se pudo agregar a Mi lista"
    override val noSeHaPodidoQuitar: String get() = "No se pudo quitar de Mi lista"
    override val noSeHaPodidoGuardar: String get() = "No se pudo guardar. Vuelve a intentarlo."
}
