package com.nuvio.tv.balootv.rendimiento

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.AbstractComposeView
import java.lang.ref.WeakReference

/**
 * Evita que Compose recalcule el árbol de accesibilidad en cada cambio de foco cuando nadie lo va a leer.
 *
 * En la tele puede haber un servicio de accesibilidad activo que no lee la pantalla (el del launcher,
 * `com.gathin.tvhome/.InputKeyService`, solo intercepta el botón Input del mando). Compose considera
 * "accesibilidad activa" en cuanto hay cualquier servicio habilitado y entonces recorre la semántica de toda la
 * pantalla en cada movimiento: una traza lo situó en ~35 % del tiempo del hilo principal al recorrer el Inicio.
 *
 * Compose guarda la lista de servicios en `_enabledServices`. Con compuerta (idea de ARVIO f50afa79,
 * `ComposeAccessibilityGate`, Apache-2.0; escrita aquí): se vacía solo si ningún servicio activo puede leer la
 * pantalla (sin `CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT` el sistema nunca le da el árbol, así que mantenerlo es
 * puro coste). Si hay un lector (TalkBack, Switch Access…), se devuelve a `null` para que Compose vuelva a pedir la
 * lista: Compose 1.12.1 solo la vacía por su cuenta al cambiar la accesibilidad global, la exploración táctil o al
 * volver a montar la vista, y un lector que se enciende con la app abierta sin tocar nada de eso no se vería. Se
 * decide en cada onResume y al cambiar el estado de accesibilidad o la exploración táctil.
 * Las reglas de R8 que conservan estos nombres están en proguard-rules.pro.
 */
object AccesibilidadCompose {

    private const val TAG = "BalooTV/Accesibilidad"

    enum class Accion { SILENCIAR, RESTAURAR, NADA }

    /** Lógica pura de la compuerta. */
    fun decidir(accesibilidadActiva: Boolean, hayLector: Boolean): Accion = when {
        hayLector -> Accion.RESTAURAR
        accesibilidadActiva -> Accion.SILENCIAR
        else -> Accion.NADA
    }

    /** Si alguno de los servicios (por sus capacidades) puede leer la pantalla, o hay exploración táctil. */
    fun hayLector(exploracionTactil: Boolean, capacidades: List<Int>): Boolean =
        exploracionTactil || capacidades.any { it and AccessibilityServiceInfo.CAPABILITY_CAN_RETRIEVE_WINDOW_CONTENT != 0 }

    private var escuchando = false
    private var raizActual = WeakReference<View>(null)

    fun aplicar(raiz: View) {
        val gestor = raiz.context.applicationContext.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return
        raizActual = WeakReference(raiz)
        if (!escuchando) {
            escuchando = true
            // Compose vacía su caché con estos cambios; se vuelve a decidir justo después, en el hilo principal.
            gestor.addAccessibilityStateChangeListener { reaplicar() }
            gestor.addTouchExplorationStateChangeListener { reaplicar() }
        }
        val lector = hayLector(
            gestor.isTouchExplorationEnabled,
            gestor.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK).map { it.capabilities },
        )
        val accion = decidir(gestor.isEnabled, lector)
        if (accion == Accion.NADA) {
            // `tele.py medir` busca esta línea o la de «desactivada»: sin servicios, Compose ya no recorre nada.
            Log.i(TAG, "Semántica de accesibilidad inactiva (sin servicios): nada que desactivar")
            return
        }
        var vistas = 0
        // La vista interna de Compose (AndroidComposeView) es la hija de cada AbstractComposeView, que es API
        // pública: así no dependemos de su nombre de clase, que R8 puede cambiar.
        recorrer(raiz) { vista ->
            if (vista is AbstractComposeView) {
                for (i in 0 until vista.childCount) if (fijar(vista.getChildAt(i), accion == Accion.SILENCIAR)) vistas++
            }
        }
        Log.i(TAG, if (accion == Accion.SILENCIAR) "Semántica de accesibilidad desactivada en $vistas vista(s) Compose"
            else "Hay un servicio que lee la pantalla: accesibilidad devuelta en $vistas vista(s) Compose")
    }

    private fun reaplicar() {
        val raiz = raizActual.get() ?: return
        raiz.post { aplicar(raiz) }
    }

    /** Vacía la lista de servicios de Compose ([silenciar]) o la devuelve a null para que la vuelva a pedir. */
    private fun fijar(vistaCompose: View, silenciar: Boolean): Boolean = runCatching {
        val delegado = vistaCompose.javaClass.getDeclaredField("composeAccessibilityDelegate")
            .apply { isAccessible = true }
            .get(vistaCompose) ?: return false
        delegado.javaClass.getDeclaredField("_enabledServices")
            .apply { isAccessible = true }
            .set(delegado, if (silenciar) emptyList<Any>() else null)
        true
    }.getOrElse { error ->
        // Si una versión futura de Compose cambia estos nombres, la app sigue funcionando, solo más lenta.
        Log.w(TAG, "No se pudo cambiar la semántica: ${error.message}")
        false
    }

    private fun recorrer(vista: View, accion: (View) -> Unit) {
        accion(vista)
        if (vista is ViewGroup) {
            for (i in 0 until vista.childCount) recorrer(vista.getChildAt(i), accion)
        }
    }
}
