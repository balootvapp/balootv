package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nuvio.tv.balootv.textos.Frases

/**
 * Ajustes › Catálogo › «Tamaño de la descripción»: la letra de la sinopsis en la ficha, en la ventana que la muestra
 * entera y en la cabecera del Inicio, Películas y Series. En la ficha la caja crece con la letra para que quepa más o
 * menos el mismo texto, sin bajar los botones de la primera pantalla.
 */
enum class TamanoDescripcion(
    /** En la ficha: la letra, el ancho de la caja y las líneas. */
    val letra: TextUnit, val ancho: Dp, val lineas: Int,
    /** Entera, en su ventana: la letra y las líneas que caben. */
    val letraEntera: TextUnit, val lineasEntera: Int,
    /** En la cabecera, que tiene el alto fijo ([ALTO_CABECERA_ENFOCADA]) y dos líneas. */
    val letraCabecera: TextUnit, val interlineadoCabecera: TextUnit = TextUnit.Unspecified,
    val interlineadoEntera: TextUnit = TextUnit.Unspecified,
) {
    NORMAL(EscalaTv.PIE_1, 430.dp, 4, EscalaTv.CUERPO, 18, EscalaTv.PIE_2),
    GRANDE(EscalaTv.LLAMADA, 510.dp, 4, EscalaTv.TITULAR, 16, EscalaTv.CUERPO),
    MUY_GRANDE(EscalaTv.TITULAR, 510.dp, 5, 22.sp, 15, 17.sp, 21.sp, 26.sp);

    val nombre: String get() = Frases.tamanos.descripcion(this)

    companion object {
        /** Lo guardado; sin guardar (quien actualiza) o si no se entiende, Normal. */
        fun de(guardado: String?): TamanoDescripcion = entries.firstOrNull { it.name == guardado } ?: NORMAL
    }
}

/** El tamaño elegido, como estado: lo que lo lee se repinta al cambiarlo. Se carga del almacén al arrancar. */
object DescripcionEnUso {
    var elegido: TamanoDescripcion by mutableStateOf(TamanoDescripcion.NORMAL)

    /** El que se pinta: el elegido, y como poco el que acompaña a «Tamaño del texto» ([TamanoLetra.sueloDescripcion]). */
    val tamano: TamanoDescripcion get() = maxOf(elegido, LetraEnUso.tamano.sueloDescripcion)
}
