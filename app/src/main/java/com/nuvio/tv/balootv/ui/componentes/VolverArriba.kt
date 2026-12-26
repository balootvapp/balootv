package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.first

/**
 * Lleva la lista al principio del todo cuando el foco llega a su primera fila enfocable, para que la cabecera de encima
 * (el QR de Fuentes) se vea entera. Espera a que acabe el desplazamiento con que la tele acerca la fila enfocada:
 * si se mueve antes, ese desplazamiento termina después y la deja cortada. Si para entonces la fila ya no tiene el foco
 * ([sigue]), no se mueve: al volver de otra pantalla el foco pasa un instante por la primera y luego va a la suya.
 */
suspend fun LazyListState.alPrincipioTrasEnfocar(sigue: () -> Boolean = { true }) {
    withFrameNanos { }
    snapshotFlow { isScrollInProgress }.first { !it }
    if (sigue()) scrollToItem(0)
}
