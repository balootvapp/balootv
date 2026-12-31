/*
 * Copiado de ARVIO (https://github.com/ProdigyV21/ARVIO, `util/BackgroundThreadPriority.kt`, rama main en e91d7865),
 * con licencia Apache-2.0 (ver NOTICE.md). Cambios: nombre, paquete y comentarios en castellano.
 */
package com.nuvio.tv.balootv.rendimiento

import android.os.Looper
import android.os.Process
import kotlinx.coroutines.ThreadContextElement
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

/**
 * Hace que los hilos que ejecutan una corrutina vayan con prioridad de fondo mientras la ejecutan, y devuelve a cada
 * hilo su prioridad de antes cuando la corrutina se suspende o acaba.
 *
 * Para trabajo que nadie espera fotograma a fotograma (copia de seguridad, parejas de ids, subidas, revalidar
 * imágenes). En la tele, con cuatro núcleos pequeños, ese trabajo competía con el hilo principal y con el de dibujo
 * a la misma prioridad. Con la CPU libre sigue yendo a toda velocidad.
 *
 * Las llamadas anidadas heredan el elemento. El hilo principal nunca se baja: lo que salta a él se deja como está.
 */
object PrioridadFondo :
    AbstractCoroutineContextElement(PrioridadFondo.Clave),
    ThreadContextElement<Int> {

    // Una clave aparte: usar el propio objeto como su clave lo leía mientras aún se construía (null) y la app se
    // caía con ExceptionInInitializerError al primer uso (lo cuenta ARVIO).
    object Clave : CoroutineContext.Key<PrioridadFondo>

    private const val SIN_CAMBIO = Int.MIN_VALUE

    override fun updateThreadContext(context: CoroutineContext): Int {
        return runCatching {
            if (Looper.myLooper() == Looper.getMainLooper()) return SIN_CAMBIO
            val tid = Process.myTid()
            val antes = Process.getThreadPriority(tid)
            if (antes < Process.THREAD_PRIORITY_BACKGROUND) {
                Process.setThreadPriority(tid, Process.THREAD_PRIORITY_BACKGROUND)
                antes
            } else {
                SIN_CAMBIO
            }
        }.getOrDefault(SIN_CAMBIO)
    }

    override fun restoreThreadContext(context: CoroutineContext, oldState: Int) {
        if (oldState == SIN_CAMBIO) return
        runCatching { Process.setThreadPriority(Process.myTid(), oldState) }
    }
}
