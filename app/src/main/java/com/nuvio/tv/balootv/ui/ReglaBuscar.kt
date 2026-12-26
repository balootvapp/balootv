package com.nuvio.tv.balootv.ui

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.carteles.TamanoCartel

/** Medidas de los resultados de Buscar con el teclado a la vista y recogido, y el paso de unas a otras. */
object ReglaBuscar {
    /**
     * Con el teclado a la vista los carteles son algo menores que en el resto de la app: en tamaño Normal, de 80 × 120 dp,
     * y las filas de Películas, Series y Anime (162 dp cada una) caben las tres a la vez en los 540 dp de alto.
     */
    const val CON_TECLADO = 0.8f

    /** Lo que se aplica al tamaño elegido en Ajustes: recogido, el tamaño entero. */
    fun proporcion(recogido: Boolean): Float = if (recogido) 1f else CON_TECLADO

    fun ancho(tamano: TamanoCartel, recogido: Boolean): Dp = tamano.ancho * proporcion(recogido)

    /** Del borde de los resultados al primer cartel: junto al teclado, menos; recogido, el margen de toda la app. */
    fun margen(recogido: Boolean): Dp = if (recogido) TamanoCartel.MARGEN else 26.dp

    /**
     * Los resultados cambian de sitio y de tamaño de una vez, y el paso se hace al dibujar: [avance] va de 0 (con
     * teclado) a 1 (recogido), y la escala y el desplazamiento dejan el primer cartel donde toca en cada momento.
     * [columna] es lo que ocupa el teclado.
     */
    fun escala(recogido: Boolean, avance: Float): Float =
        (CON_TECLADO + (1f - CON_TECLADO) * avance) / proporcion(recogido)

    fun desplazamiento(recogido: Boolean, avance: Float, columna: Dp): Dp {
        val conTeclado = columna + margen(false)
        val primero = conTeclado + (margen(true) - conTeclado) * avance
        val borde = if (recogido) 0.dp else columna
        return primero - borde - margen(recogido) * escala(recogido, avance)
    }
}
