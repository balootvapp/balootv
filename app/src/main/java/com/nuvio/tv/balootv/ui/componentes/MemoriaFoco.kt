package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.lifecycle.SavedStateHandle

/** Pide el foco cuando el elemento ya está dibujado: pedirlo antes falla en silencio. */
suspend fun FocusRequester.pedirTrasDibujar() {
    withFrameNanos { }
    withFrameNanos { }
    runCatching { requestFocus() }
}

/**
 * Qué se abrió desde una pantalla (fila y elemento) para devolverle el foco al volver de la ficha o del
 * reproductor, como hace tvOS. Vive en el ViewModel de la pantalla, que sobrevive a la navegación. Solo se activa
 * cuando la pantalla se ha cerrado de verdad ([RecordarAlSalir]); si no, se cumpliría al instante de abrir.
 */
class VueltaFoco(
    /**
     * Dónde se guarda para que sobreviva a que Android cierre la app en segundo plano: al volver, la pantalla de
     * encima se rehace pero el ViewModel es nuevo, y sin esto el foco caía en Reproducir y no en lo pulsado.
     */
    private val guardado: SavedStateHandle? = null,
) {
    private var pendiente: Pair<String, String>? by mutableStateOf(
        guardado?.get<String>(CLAVE_FILA)?.let { fila -> guardado.get<String>(CLAVE_ID)?.let { fila to it } },
    )
    private var armada by mutableStateOf(guardado?.get<Boolean>(CLAVE_ARMADA) == true && pendiente != null)

    /** Hay que devolver el foco a algo (y no a la posición inicial de la pantalla). */
    val activa: Boolean get() = armada && pendiente != null

    fun abrir(fila: String, id: String) {
        pendiente = fila to id
        armada = false
        guardar()
    }

    fun salir() {
        if (pendiente != null) armada = true
        guardar()
    }

    /** El id a enfocar en [fila] al volver, o null si no toca. */
    fun en(fila: String): String? = pendiente?.takeIf { armada && it.first == fila }?.second

    /** La fila a la que hay que volver, o null si no toca (para bajar la pantalla hasta ella antes de enfocar). */
    val filaActiva: String? get() = pendiente?.takeIf { armada }?.first

    /** Otro sitio donde guardarse, además de [guardado]: ver [GuardaVuelta]. */
    private var externo: GuardaVuelta? = null

    /**
     * Engancha la vuelta a [guarda]. Si esta vuelta está vacía (ViewModel nuevo tras cerrar Android la app), toma la
     * que había allí; si no, la deja allí escrita.
     */
    fun enlazar(guarda: GuardaVuelta) {
        externo = guarda
        if (pendiente == null) {
            decodificar(guarda.leer())?.let { (p, a) ->
                pendiente = p
                armada = a
                guardar()
            }
        } else {
            guardar()
        }
    }

    fun cumplida() {
        pendiente = null
        armada = false
        guardar()
    }

    private fun guardar() {
        externo?.escribir(codificar(pendiente, armada))
        val g = guardado ?: return
        g[CLAVE_FILA] = pendiente?.first
        g[CLAVE_ID] = pendiente?.second
        g[CLAVE_ARMADA] = armada
    }

    internal companion object {
        const val CLAVE_FILA = "vuelta_fila"
        const val CLAVE_ID = "vuelta_id"
        const val CLAVE_ARMADA = "vuelta_armada"
        private const val SEP = '\u0001'

        fun codificar(pendiente: Pair<String, String>?, armada: Boolean): String? =
            pendiente?.let { (fila, id) -> "${if (armada) 1 else 0}$SEP$fila$SEP$id" }

        fun decodificar(texto: String?): Pair<Pair<String, String>, Boolean>? {
            val partes = texto?.split(SEP, limit = 3)?.takeIf { it.size == 3 } ?: return null
            return (partes[1] to partes[2]) to (partes[0] == "1")
        }
    }
}

/**
 * Dónde guarda su vuelta del foco una pantalla abierta encima de la ficha (la de una persona, o una ficha dentro de
 * otra). Al rehacer la app tras cerrarla Android, esas pantallas se vuelven a abrir como nuevas y su propio
 * estado guardado se pierde; lo guarda la pantalla de debajo, que sí sobrevive ([LocalGuardaVuelta]).
 */
interface GuardaVuelta {
    fun leer(): String?
    fun escribir(valor: String?)
}

/** El [GuardaVuelta] de la pantalla de encima que se está dibujando; null en las demás. */
val LocalGuardaVuelta = staticCompositionLocalOf<GuardaVuelta?> { null }

/** Arma la [VueltaFoco] de una pantalla cuando esta deja de mostrarse. */
@Composable
fun RecordarAlSalir(vuelta: VueltaFoco) {
    // Antes de que la pantalla lea la vuelta: si viene de un cierre de Android, aquí la recupera.
    val guarda = LocalGuardaVuelta.current
    if (guarda != null) remember(vuelta, guarda) { vuelta.enlazar(guarda) }
    DisposableEffect(vuelta) { onDispose { vuelta.salir() } }
}

/** Devuelve el foco a este elemento al componerse (una vez) y avisa para que no se repita. */
@Composable
fun Modifier.devolverFoco(activo: Boolean, onHecho: () -> Unit): Modifier {
    if (!activo) return this
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        foco.pedirTrasDibujar()
        onHecho()
    }
    return focusRequester(foco)
}
