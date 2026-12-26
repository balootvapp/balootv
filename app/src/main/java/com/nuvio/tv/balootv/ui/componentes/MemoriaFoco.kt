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
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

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

    /** El elemento al que hay que volver ya está puesto en la pantalla y va a pedir el foco. */
    private var puesto = false

    fun alPonerse(si: Boolean) {
        puesto = si
    }

    /**
     * El foco no debe entrar en [fila]: va camino de otra. Al cerrarse la ficha, Compose le busca sitio por su cuenta un
     * instante antes, y si caía en la fila de encima, esa pedía subir la lista y la lista acababa arriba, con el cartel
     * bueno enfocado y cortado abajo. Solo mientras el elemento está puesto: si no aparece, el foco queda libre.
     */
    fun vaAOtra(fila: String): Boolean = puesto && filaActiva.let { it != null && it != fila }

    /** Hay que devolver el foco a algo (y no a la posición inicial de la pantalla). */
    val activa: Boolean get() = armada && pendiente != null

    fun abrir(fila: String, id: String) {
        pendiente = fila to id
        armada = false
        puesto = false
        guardar()
    }

    fun salir() {
        if (pendiente != null) armada = true
        guardar()
    }

    /**
     * El foco pasa a otro cartel sin salir de la pantalla: al quitar de una fila el que lo tiene. Queda armada desde ya, y
     * [devolverFoco] se lo da. Solo con un cartel que está en pantalla: si no, nadie la cumpliría.
     */
    fun pasarA(fila: String, id: String) {
        pendiente = fila to id
        armada = true
        puesto = false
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
        puesto = false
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

/** Para una fila enfocable: no deja entrar al foco mientras va camino de otra ([VueltaFoco.vaAOtra]). Va el primero, delante de su grupo. */
fun Modifier.cederVuelta(vuelta: VueltaFoco?, fila: String): Modifier = if (vuelta == null) this else focusProperties {
    if (vuelta.vaAOtra(fila)) onEnter = { cancelFocusChange() }
}

/** Arma la [VueltaFoco] de una pantalla cuando esta deja de mostrarse. */
@Composable
fun RecordarAlSalir(vuelta: VueltaFoco) {
    // Antes de que la pantalla lea la vuelta: si viene de un cierre de Android, aquí la recupera.
    val guarda = LocalGuardaVuelta.current
    if (guarda != null) remember(vuelta, guarda) { vuelta.enlazar(guarda) }
    DisposableEffect(vuelta) { onDispose { vuelta.salir() } }
}

/**
 * Devuelve el foco a este elemento al componerse (una vez) y avisa para que no se repita. [alPonerse]: verdadero desde que
 * está puesto y falso si se quita antes ([VueltaFoco.vaAOtra]).
 */
@Composable
fun Modifier.devolverFoco(activo: Boolean, onHecho: () -> Unit, alPonerse: (Boolean) -> Unit = {}): Modifier {
    if (!activo) return this
    val foco = remember { FocusRequester() }
    DisposableEffect(Unit) {
        alPonerse(true)
        onDispose { alPonerse(false) }
    }
    LaunchedEffect(Unit) {
        foco.pedirTrasDibujar()
        onHecho()
    }
    return focusRequester(foco)
}

/**
 * Quita de la pantalla el cartel que tiene el foco sin que el foco se pierda: primero pasa a [foco] y, con él ya allí, [quitar] lo
 * saca de las filas. Así los de su derecha ocupan el sitio y ni la fila ni la lista de filas se mueven. Sin ningún cartel al que
 * ir, o si el de destino no está en pantalla para cogerlo, [sinNada] (a las pestañas). [sigue]: si aún hay algo que quitar; la marca
 * puede haberse deshecho mientras el menú se cerraba, y entonces no se mueve nada.
 */
suspend fun pasarFocoYQuitar(
    vuelta: VueltaFoco, foco: com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar, quitar: () -> Unit, sigue: () -> Boolean = { true }, sinNada: suspend () -> Unit,
) {
    // El menú se está cerrando: hasta que el foco vuelve a su ventana no se mueve nada.
    withFrameNanos { }
    withFrameNanos { }
    if (!sigue()) return
    var sinDueno = foco == com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar.Fuera
    if (foco is com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar.A) {
        vuelta.pasarA(foco.fila, foco.id)
        // Si no llega a cogerlo (ya no está en pantalla), no se queda armada, y el foco no puede quedarse en el cartel que se va.
        if (withTimeoutOrNull(ESPERA_PASO_MS) { snapshotFlow { vuelta.activa }.first { !it } } == null) {
            vuelta.cumplida()
            sinDueno = true
        }
    }
    quitar()
    if (sinDueno) sinNada()
}

private const val ESPERA_PASO_MS = 600L
