package com.nuvio.tv.balootv.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.carteles.EjemploCartel
import com.nuvio.tv.balootv.carteles.EjemplosCarteles
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.CartelDeEjemplo
import com.nuvio.tv.balootv.ui.componentes.IMAGEN_CARTEL_GRANDE
import com.nuvio.tv.balootv.ui.componentes.LocalUltimaFila
import com.nuvio.tv.balootv.ui.componentes.UltimaFila

/**
 * La vista previa de Ajustes › Catálogo › Carteles: un cartel grande, para ver bien lo que cambia cada opción, y debajo el
 * [boton] que abre el Inicio de ejemplo. El cartel mide siempre lo mismo: el «Tamaño de los carteles» no cambia las proporciones
 * del dibujo y se ve en el Inicio de ejemplo. Sin [ejemplos] (sin conexión y sin nada guardado) queda su hueco, nunca un título inventado.
 */
@Composable
internal fun CartelesDeEjemplo(ejemplos: EjemplosCarteles?, caso: EjemploCartel, o: OpcionesCarteles, boton: (@Composable () -> Unit)? = null) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        CartelDeEjemplo(ejemplos?.de(caso), caso, o, ancho = ANCHO_CARTEL_GRANDE, tamanoImagen = IMAGEN_CARTEL_GRANDE)
        boton?.invoke()
    }
}

/**
 * El foco entre la lista de Ajustes y el botón de la vista previa. Al botón se llega con Izquierda desde cualquier fila, y Derecha
 * devuelve a la fila de la que se salió. El foco nunca cae en el botón solo: únicamente puede cogerlo viniendo de la lista, o al
 * cerrarse el Inicio de ejemplo.
 */
@Stable
internal class FocoVistaPrevia {
    val boton = FocusRequester()
    /** La fila de la que se salió: cada fila de la lista se apunta aquí al coger el foco ([LocalUltimaFila]). */
    val ultima = UltimaFila()
    // Sin estado de Compose, a propósito: al pasar el foco de la lista al botón hay un instante en que no está en ninguno de los
    // dos, y si el botón lo observara dejaría de poder enfocarse justo entonces y lo soltaría.
    var enLista = false
    var enBoton = false
    /** El Inicio de ejemplo se acaba de cerrar y el foco tiene que quedar en el botón. */
    var vuelveAlBoton by mutableStateOf(false)
    val botonEnfocable: Boolean get() = enLista || enBoton || vuelveAlBoton

    /** A la fila de la que se salió; si ya no está, a [porDefecto], la que recibe el foco en ese nivel. */
    fun aLaFila(porDefecto: FocusRequester) {
        val vuelto = ultima.foco?.let { runCatching { it.requestFocus() }.getOrDefault(false) } ?: false
        if (!vuelto) runCatching { porDefecto.requestFocus() }
    }
}

/** La lista de la derecha, con [contenido] dentro: sabe si tiene el foco y qué fila lo tuvo la última, para volver a la misma. */
@Composable
internal fun ListaConVistaPrevia(f: FocoVistaPrevia, contenido: @Composable (Modifier) -> Unit) {
    CompositionLocalProvider(LocalUltimaFila provides f.ultima) { contenido(Modifier.onFocusChanged { f.enLista = it.hasFocus }) }
}

/** El botón de debajo del cartel, que abre el Inicio de ejemplo. Arriba, Abajo e Izquierda no hacen nada en él. */
@Composable
internal fun BotonVerEnPantalla(f: FocoVistaPrevia, porDefecto: FocusRequester, onAbrir: () -> Unit) {
    LaunchedEffect(f.vuelveAlBoton) {
        if (!f.vuelveAlBoton) return@LaunchedEffect
        withFrameNanos { }
        runCatching { f.boton.requestFocus() }
        f.vuelveAlBoton = false
    }
    BotonCristal(
        TextosVistaPrevia.BOTON, onAbrir,
        Modifier
            .onFocusChanged { f.enBoton = it.isFocused }
            .onKeyEvent { e ->
                if (e.key != Key.DirectionRight) return@onKeyEvent false
                if (e.type == KeyEventType.KeyDown) f.aLaFila(porDefecto)
                true
            }
            .focusRequester(f.boton)
            .focusProperties {
                canFocus = f.botonEnfocable
                up = FocusRequester.Cancel
                down = FocusRequester.Cancel
                left = FocusRequester.Cancel
            },
    )
}

/** Los textos de la vista previa de los carteles. */
object TextosVistaPrevia {
    val BOTON: String get() = Frases.carteles.verEnPantalla
    val SIN_CONEXION: String get() = Frases.carteles.vistaSinConexion
    val SIN_CONEXION_INICIO: String get() = Frases.carteles.inicioSinConexion
    val PIE: String get() = Frases.carteles.pieVistaPrevia
    val SEGUIR: String get() = Frases.carteles.seguirViendo
    val PARA_TI: String get() = Frases.carteles.paraTi
    val MAS_VISTO: String get() = Frases.carteles.masVisto
    val IMPRESCINDIBLES: String get() = Frases.carteles.imprescindibles
}

/** Casi el doble del Normal: lo más que cabe con el botón y la explicación más larga debajo. */
internal val ANCHO_CARTEL_GRANDE = 190.dp
