package com.nuvio.tv.balootv.carteles

/**
 * En Buscar los títulos son nuevos para la tele y su cartel con estilo tarda un momento en saberse. Mientras, no se pinta el de
 * siempre para cambiarlo enseguida por el compuesto: queda el hueco gris de cualquier imagen que está llegando.
 */
object EsperaDeEstilo {
    /** Lo más que espera un cartel con su hueco. Pasado, sale el de siempre y el compuesto llega cuando llegue. */
    const val TOPE_MS = 2000L

    /**
     * Si el cartel pinta algo (el de siempre o el compuesto) o deja su hueco. [esperaEstilo]: la pantalla lo pide (solo Buscar).
     * [talCual]: con el estilo elegido no se compone nada. [falta]: aún no se sabe lo que va escrito. [fallo]: se pidió y no llegó.
     * [pasado]: lleva esperando más de [TOPE_MS].
     */
    fun pinta(esperaEstilo: Boolean, talCual: Boolean, falta: Boolean, fallo: Boolean, pasado: Boolean): Boolean =
        !esperaEstilo || talCual || !falta || fallo || pasado
}
