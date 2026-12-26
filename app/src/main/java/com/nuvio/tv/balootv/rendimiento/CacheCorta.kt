package com.nuvio.tv.balootv.rendimiento

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Caché corta en memoria con tope y caducidad, y sin lanzar dos veces la misma petición a la vez (idea de NuvioTV
 * Lite, c4d114ac6, en sus filas de catálogo; escrita de nuevo). Para la búsqueda: al borrar una letra o volver a
 * escribir lo mismo, lo ya buscado sale al momento en vez de preguntar otra vez a TMDB.
 *
 * - Solo se guarda lo que salió bien (no null): un fallo se vuelve a pedir la próxima vez.
 * - Pasado [caducidadMs] se pide de nuevo; con más de [tope] entradas se va la que lleva más tiempo sin usarse.
 * - Si llega la misma clave mientras su petición sigue en marcha, espera a esa en vez de lanzar otra. Si la que la
 *   lanzó se cancela (se ha seguido escribiendo), la siguiente que espere la vuelve a lanzar.
 */
class CacheCorta<K : Any, V : Any>(
    private val tope: Int = 40,
    private val caducidadMs: Long = 5 * 60_000L,
    private val ahora: () -> Long = System::currentTimeMillis,
) {
    private class Entrada<V>(val valor: V, val hasta: Long)

    private val cerrojo = Mutex()
    private val guardadas = LinkedHashMap<K, Entrada<V>>(16, 0.75f, true)
    private val enMarcha = HashMap<K, Deferred<V?>>()

    suspend fun obtener(clave: K, pedir: suspend () -> V?): V? {
        while (true) {
            val (enCurso, mia) = cerrojo.withLock {
                guardadas[clave]?.let { e ->
                    if (ahora() < e.hasta) return e.valor
                    guardadas.remove(clave)
                }
                enMarcha[clave]?.let { return@withLock it to null }
                val nueva = CompletableDeferred<V?>()
                enMarcha[clave] = nueva
                nueva to nueva
            }
            if (mia == null) {
                // Otra igual en marcha: se espera a ella; si se canceló, se vuelve a mirar (y quizá se lanza).
                val r = runCatching { enCurso.await() }
                if (r.isSuccess) return r.getOrNull()
                currentCoroutineContext().ensureActive() // si la cancelada es esta, se acaba aquí
                continue
            }
            try {
                val valor = pedir()
                // La limpieza no se puede cancelar: si no, quien espera se quedaría colgado para siempre.
                withContext(NonCancellable) { cerrojo.withLock {
                    if (valor != null) {
                        guardadas[clave] = Entrada(valor, ahora() + caducidadMs)
                        while (guardadas.size > tope) guardadas.remove(guardadas.keys.first())
                    }
                    enMarcha.remove(clave)
                } }
                mia.complete(valor)
                return valor
            } catch (e: Throwable) {
                withContext(NonCancellable) { cerrojo.withLock { enMarcha.remove(clave) } }
                mia.completeExceptionally(e)
                throw e
            }
        }
    }
}
