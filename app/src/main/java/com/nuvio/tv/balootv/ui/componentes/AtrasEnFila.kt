package com.nuvio.tv.balootv.ui.componentes

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester
import kotlinx.coroutines.launch

/**
 * Atrás dentro de una fila de carteles: con el foco lejos del principio, Atrás lo
 * lleva al primero; en el primero, hace lo de siempre (subir a las pestañas, cerrar la ficha…).
 */
object AtrasEnFila {
    /** [indice]: el puesto del elemento enfocado en la fila (0 el primero; -1 si no se sabe). */
    fun alPrincipio(indice: Int): Boolean = indice > 0
}

/**
 * Atrás en una fila: con [conFoco] y el foco en el puesto [indice] (no el primero), lleva la fila al principio y da el
 * foco a [primero]. Va por el `BackHandler` y no por las teclas: con Android 16 (el emulador, `targetSdk` 36) la tecla
 * Atrás no llega a la interfaz, solo el gesto de volver.
 */
@Composable
fun AtrasAlPrincipio(conFoco: Boolean, indice: Int, estado: LazyListState, primero: () -> FocusRequester?) {
    val alcance = rememberCoroutineScope()
    // Gana el último BackHandler registrado. Se vuelve a registrar cada vez que se enciende (foco en la fila y fuera del
    // primero) para ganar también al de la barra del Inicio, que se recompone al subir desde las filas.
    val activo = conFoco && AtrasEnFila.alPrincipio(indice)
    key(activo) { BackHandler(enabled = activo) {
        alcance.launch {
            estado.scrollToItem(0)
            // El primero puede no estar compuesto hasta el fotograma siguiente al desplazamiento.
            repeat(3) {
                withFrameNanos { }
                if (primero()?.let { runCatching { it.requestFocus() }.isSuccess } == true) return@launch
            }
        }
    } }
}
