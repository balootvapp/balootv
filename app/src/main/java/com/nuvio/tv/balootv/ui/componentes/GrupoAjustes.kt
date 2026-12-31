package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.iconos.Simbolo

/** Entre un grupo de ajustes y el siguiente: bastante más que entre una etiqueta y su recuadro (8 dp). */
val SEPARACION_GRUPOS = 28.dp

/** Opacidad de la etiqueta de un grupo: apagada frente a las filas, pero legible a tres metros (ContrasteTest). */
internal const val ALFA_ETIQUETA = 0.6f

/**
 * Un grupo de Ajustes, el mismo en todas las secciones: la etiqueta ([simbolo] y [titulo]) fuera y encima, más pequeña y
 * apagada, porque se lee y no se pulsa; dentro del recuadro de cristal, solo filas que se pulsan, con una línea fina
 * entre ellas. Sin [titulo], el recuadro solo (una sección con un único bloque de filas).
 */
@Composable
fun GrupoAjustes(titulo: String? = null, simbolo: Simbolo? = null, filas: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        if (titulo != null) EtiquetaGrupo(titulo, simbolo)
        FilasConLinea(Modifier.fillMaxWidth().cristal(RoundedCornerShape(14.dp)).padding(8.dp), filas)
    }
}

/** El nombre de un grupo, alineado con el texto de sus filas. Suelta solo si entre ella y el recuadro va algo más. */
@Composable
fun EtiquetaGrupo(titulo: String, simbolo: Simbolo? = null) {
    Row(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = Color.White.copy(alpha = ALFA_ETIQUETA)
        if (simbolo != null) Icono(simbolo, tamanoIcono(EscalaTv.PIE_1), Modifier.padding(end = 8.dp), color)
        Text(titulo, color = color, fontSize = EscalaTv.PIE_1, fontWeight = FontWeight.SemiBold)
    }
}

/** Las filas una debajo de otra con una línea fina en medio de cada hueco; la línea se pinta debajo de la fila enfocada. */
@Composable
private fun FilasConLinea(modifier: Modifier, filas: @Composable () -> Unit) {
    val lineas = remember { mutableStateOf(emptyList<Float>()) }
    Layout(
        filas,
        modifier.drawBehind {
            val margen = 16.dp.toPx()
            lineas.value.forEach { y -> drawLine(LINEA, Offset(margen, y), Offset(size.width - margen, y), 1f) }
        },
    ) { medibles, limites ->
        val hueco = HUECO_FILAS.roundToPx()
        val puestas = medibles.map { it.measure(limites.copy(minHeight = 0)) }
        val alto = puestas.sumOf { it.height } + hueco * (puestas.size - 1).coerceAtLeast(0)
        layout(limites.maxWidth, alto) {
            var y = 0
            val nuevas = ArrayList<Float>(puestas.size)
            puestas.forEachIndexed { i, fila ->
                if (i > 0) nuevas += y - hueco / 2f
                fila.placeRelative(0, y)
                y += fila.height + hueco
            }
            if (nuevas != lineas.value) lineas.value = nuevas
        }
    }
}

private val HUECO_FILAS = 5.dp
private val LINEA = Color.White.copy(alpha = 0.10f)
