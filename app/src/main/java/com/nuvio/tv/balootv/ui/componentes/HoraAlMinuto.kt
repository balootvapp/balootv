package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.time.LocalTime
import kotlinx.coroutines.delay

/** De dónde sale la hora de ahora. Solo las capturas del PC ponen otro, parado, para que salgan siempre iguales. */
internal var relojDeAhora: () -> LocalTime = { LocalTime.now() }

/** La hora de ahora, que cambia al cambiar de minuto (con el reloj real: la tele tiene las animaciones a 0,5x). */
@Composable
fun rememberHoraAlMinuto(): LocalTime {
    var ahora by remember { mutableStateOf(relojDeAhora()) }
    LaunchedEffect(Unit) {
        while (true) {
            ahora = relojDeAhora()
            delay(((60 - ahora.second) * 1000L).coerceAtLeast(1_000L))
        }
    }
    return ahora
}
