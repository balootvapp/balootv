package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.nuvio.tv.balootv.textos.Frases

/**
 * Ajustes › Catálogo › «Tamaño del texto»: la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los carteles
 * tienen la suya, y la descripción también ([TamanoDescripcion]), pero nunca va por debajo de [sueloDescripcion].
 */
enum class TamanoLetra(val factor: Float, val sueloDescripcion: TamanoDescripcion) {
    NORMAL(1f, TamanoDescripcion.NORMAL),
    GRANDE(1.15f, TamanoDescripcion.GRANDE),
    MUY_GRANDE(1.30f, TamanoDescripcion.MUY_GRANDE);

    val nombre: String get() = Frases.tamanos.letra(this)

    companion object {
        /** Lo guardado; sin guardar (quien actualiza) o si no se entiende, Normal. */
        fun de(guardado: String?): TamanoLetra = entries.firstOrNull { it.name == guardado } ?: NORMAL
    }
}

/** El tamaño elegido, como estado: lo que lo lee se repinta al cambiarlo. Se carga del almacén al arrancar. */
object LetraEnUso {
    var tamano: TamanoLetra by mutableStateOf(TamanoLetra.NORMAL)
}

object EscalaLetra {
    /** Lo más que crece la letra entre este ajuste y la escala del sistema, que ya llega a 1,15 (MainActivity). */
    const val TOPE = 1.40f

    /** Hasta aquí la letra crece entera; desde [TITULOS], la mitad, que un título ya se lee de lejos. En sp. */
    private const val TEXTOS = 19f
    private const val TITULOS = 24f

    /** [sp] con el aumento de [factor]. Entre el texto y los títulos se reparte, para que ninguno adelante a otro mayor. */
    fun escalar(sp: Float, factor: Float): Float {
        if (factor == 1f) return sp
        val parte = 1f - 0.5f * ((sp - TEXTOS) / (TITULOS - TEXTOS)).coerceIn(0f, 1f)
        return sp * (1f + (factor - 1f) * parte)
    }

    /** El aumento de [tamano] que cabe con la escala del [sistema]. Normal nunca cambia nada. */
    fun factor(tamano: TamanoLetra, sistema: Float): Float =
        if (tamano == TamanoLetra.NORMAL) 1f else minOf(tamano.factor, TOPE / sistema.coerceAtLeast(1f)).coerceAtLeast(1f)
}

/**
 * Cuánto crece la letra aquí. 1 mientras nadie diga otra cosa: solo crecen las pantallas revisadas, que se envuelven en
 * [ConLetraElegida]. Estático porque lo lee cada texto y casi nunca cambia.
 */
val LocalEscalaLetra = staticCompositionLocalOf { 1f }

/** Una pantalla que sigue «Tamaño del texto». Los textos y los iconos crecen solos; los altos fijos, con [conLetra]. */
@Composable
fun ConLetraElegida(contenido: @Composable () -> Unit) =
    CompositionLocalProvider(LocalEscalaLetra provides EscalaLetra.factor(LetraEnUso.tamano, LocalDensity.current.fontScale), content = contenido)

/** Dentro de una pantalla que crece, lo que no sigue este ajuste: los carteles y la descripción. */
@Composable
fun SinEscalaDeLetra(contenido: @Composable () -> Unit) = CompositionLocalProvider(LocalEscalaLetra provides 1f, content = contenido)

/**
 * [contenido], que es solo texto, con la letra elegida o, si así pasa de [alto], con la mayor que cabe, y nunca menos que en Normal. Para
 * las explicaciones largas, que tienen que leerse enteras.
 */
@Composable
fun LetraQueCabe(alto: Dp, contenido: @Composable () -> Unit) {
    val escala = LocalEscalaLetra.current
    if (escala == 1f) return contenido()
    SubcomposeLayout { limites ->
        var f = escala
        var puestas = emptyList<Placeable>()
        while (true) {
            puestas = subcompose(f) { CompositionLocalProvider(LocalEscalaLetra provides f, content = contenido) }
                .map { it.measure(limites.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
            if (f == 1f || puestas.sumOf { it.height } <= alto.roundToPx()) break
            f = (f - PASO).coerceAtLeast(1f)
        }
        layout(puestas.maxOfOrNull { it.width } ?: 0, puestas.sumOf { it.height }) {
            var y = 0
            puestas.forEach { it.place(0, y); y += it.height }
        }
    }
}

private const val PASO = 0.05f

/** Una medida que guarda el sitio de un texto y crece con él. */
@Composable
@ReadOnlyComposable
fun Dp.conLetra(): Dp = this * LocalEscalaLetra.current

/** Un tamaño de letra para lo que no pasa por [Text], como un campo para escribir. */
@Composable
@ReadOnlyComposable
fun TextUnit.conLetra(): TextUnit = escalado(LocalEscalaLetra.current)

/** Lo que no está en sp (sin especificar o relativo a la letra) se queda como está. */
internal fun TextUnit.escalado(factor: Float): TextUnit = if (factor == 1f || !isSp) this else EscalaLetra.escalar(value, factor).sp
