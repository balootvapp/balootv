package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.textos.Frases

/**
 * Ajustes › Catálogo › Carteles › «Tamaño de los carteles». El alto es 1,5 veces el [ancho], y de él sale lo demás:
 * cuántos caben, las columnas de las rejillas y la medida de las marcas. En las filas, el último cartel entero no invade
 * el margen derecho y el siguiente asoma.
 */
enum class TamanoCartel(val ancho: Dp) {
    NORMAL(100.dp), GRANDE(120.dp), MUY_GRANDE(148.dp);

    val nombre: String get() = Frases.tamanos.cartel(this)

    /** Lo que crece todo el cartel respecto a Normal, marcas incluidas. */
    val escala: Float get() = ancho / NORMAL.ancho

    /** Carteles enteros de una fila entre los dos márgenes. */
    val porFila: Int get() = caben(HUECO_FILA)

    /** Columnas de las rejillas (Mi lista y las personas). */
    val columnas: Int get() = caben(HUECO_REJILLA)

    /** Del cartel al nombre que va debajo: el cartel crece con el foco y no debe taparlo ni tocarlo. */
    val huecoNombre: Dp get() = 12.dp * escala

    /** La tarjeta de «Seguir viendo» (16:9) crece lo mismo que los carteles, y es el doble de ancha: 200, 240 y 296 dp. */
    val anchoSeguir: Dp get() = ancho * 2
    val altoSeguir: Dp get() = anchoSeguir * 9 / 16

    /** Entre dos tarjetas de «Seguir viendo»: crece con ellas, para que la enfocada deje siempre el mismo aire con la de al lado. */
    val huecoSeguir: Dp get() = 24.dp * escala

    /** Tarjetas de «Seguir viendo» enteras entre los dos márgenes. */
    val seguirPorFila: Int get() = ((ANCHO_PANTALLA - MARGEN * 2 + huecoSeguir) / (anchoSeguir + huecoSeguir)).toInt()

    private fun caben(hueco: Dp): Int = ((ANCHO_PANTALLA - MARGEN * 2 + hueco) / (ancho + hueco)).toInt()

    companion object {
        /** El ancho de Android TV, en cualquier pantalla. */
        val ANCHO_PANTALLA = 960.dp
        val MARGEN = 50.dp
        val HUECO_FILA = 15.dp
        val HUECO_REJILLA = 17.dp
    }
}

/** El tamaño con que se pintan los carteles aquí: el elegido o, en el ejemplo de Ajustes y la demo, el que se les diga. */
@Composable
fun tamanoDeCarteles(): TamanoCartel = (LocalOpcionesCarteles.current ?: CartelesEnUso.actual).tamano
