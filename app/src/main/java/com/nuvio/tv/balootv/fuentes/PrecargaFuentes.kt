package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.model.Stream
import com.nuvio.tv.domain.repository.StreamRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Singleton

/**
 * Pide las fuentes de lo que se reproduciría en cuanto se abre la ficha. La búsqueda queda en la caché de
 * sesiones de [StreamRepository], así que al pulsar Reproducir la pantalla de fuentes recoge lo ya recibido
 * en vez de empezar de cero. Con la petición de BalooTV, además clasifica cada tanda en segundo plano: el
 * selector recuerda el análisis y al pulsar Reproducir elige al momento.
 *
 * El resultado de cada título o episodio se guarda con tope de [MAXIMO_RESULTADOS] y caducidad de [CADUCIDAD_MS],
 * la de la caché de sesiones (idea de Nuvio Arc, `StreamPrefetchCache`): volver a una ficha dentro de [VENTANA_MS]
 * lo reutiliza sin buscar otra vez. Una precarga en marcha nunca se corta: volver a su ficha (A → B → C → A) la deja
 * seguir y no lanza otra. Lo que lee la ficha (la línea bajo el botón o el motivo) no caduca, porque una ficha que
 * sigue atrás en la navegación no vuelve a pedirlo; solo se recorta pasadas [MAXIMO_VISIBLES] fichas. Solo [vaciar], al
 * cambiar el idioma del contenido, corta lo que está en marcha y lo olvida todo.
 */
class PrecargaFuentes(
    private val repositorio: StreamRepository,
    private val ambito: CoroutineScope,
    private val ahora: () -> Long = System::currentTimeMillis,
    private val calentar: (List<Stream>, Peticion) -> Eleccion = { enlaces, p ->
        SelectorBalooTV.elegir(enlaces.map(Candidato::desde), p)
    },
) {
    /** [vale]: lo que vale la búsqueda según lo que trajo ([CaducidadFuentes]), lo mismo que en la caché de búsquedas. */
    private class Resultado(val formato: Formato?, val motivo: Motivo?, val en: Long, val vale: Long = CADUCIDAD_MS)

    private val cerrojo = Any()
    /** Clave → resultado de la última precarga acabada, del más viejo al más usado. */
    private val resultados = LinkedHashMap<String, Resultado>(16, 0.75f, true)
    private val enCurso = HashMap<String, Job>()
    private val _lineaElegida = MutableStateFlow<Map<String, Formato>>(emptyMap())

    /** Clave `tipo|videoId|temporada|episodio` → formato de la fuente que arrancaría (bajo el botón de la ficha). */
    val lineaElegida: StateFlow<Map<String, Formato>> = _lineaElegida.asStateFlow()

    private val _motivos = MutableStateFlow<Map<String, Motivo>>(emptyMap())

    /**
     * Misma clave → por qué no arrancaría solo (la ficha lo dice bajo el botón). Solo con la búsqueda
     * acabada: una tanda temprana sin castellano no es motivo mientras faltan fuentes por contestar.
     */
    val motivos: StateFlow<Map<String, Motivo>> = _motivos.asStateFlow()

    private val _vaciados = MutableStateFlow(0)

    /** Cuántas veces se ha vaciado: la ficha abierta vuelve a pedir lo suyo. */
    val vaciados: StateFlow<Int> = _vaciados.asStateFlow()

    /** Olvida todo y corta lo que está en marcha. Lo que aún conteste una búsqueda cortada ya no se apunta. */
    fun vaciar() {
        val cortados = synchronized(cerrojo) {
            _vaciados.value++
            resultados.clear()
            _lineaElegida.value = emptyMap()
            _motivos.value = emptyMap()
            enCurso.values.toList().also { enCurso.clear() }
        }
        cortados.forEach { it.cancel() }
    }

    /** Hace [apuntar] si no se ha vaciado desde [vuelta]. */
    private inline fun siSigue(vuelta: Int, apuntar: () -> Unit) = synchronized(cerrojo) { if (_vaciados.value == vuelta) apuntar() }

    fun precargar(
        tipo: String,
        videoId: String,
        temporada: Int?,
        episodio: Int?,
        peticion: (suspend () -> Peticion?)? = null,
    ) {
        val clave = "$tipo|$videoId|$temporada|$episodio"
        val t = ahora()
        synchronized(cerrojo) {
            podar(t)
            if (enCurso[clave]?.isActive == true) return
            val previo = resultados[clave]
            // Dentro de la ventana no se vuelve a precargar, salvo que la búsqueda ya haya caducado en la caché de
            // búsquedas (enlaces con token o sin enlaces): entonces se precarga otra vez.
            if (previo != null && t - previo.en < minOf(VENTANA_MS, previo.vale)) return
            val vuelta = _vaciados.value
            val trabajo = ambito.launch(start = CoroutineStart.LAZY) { buscar(vuelta, clave, tipo, videoId, temporada, episodio, peticion) }
            enCurso[clave] = trabajo
            trabajo.invokeOnCompletion { synchronized(cerrojo) { if (enCurso[clave] === trabajo) enCurso.remove(clave) } }
            trabajo.start()
        }
    }

    private suspend fun buscar(
        vuelta: Int, clave: String, tipo: String, videoId: String, temporada: Int?, episodio: Int?, peticion: (suspend () -> Peticion?)?,
    ) {
        var formato: Formato? = null
        var motivo: Motivo? = null
        var vale = CADUCIDAD_MS
        withTimeoutOrNull(LIMITE_MS) {
            runCatching {
                val p = peticion?.invoke()
                if (p != null) PreferenciasAparato.esperarContenido()
                var ultima: Eleccion? = null
                repositorio.getStreamsFromAllAddons(tipo, videoId, temporada, episodio).collect { r ->
                    if (r is NetworkResult.Success) vale = CaducidadFuentes.de(r.data.flatMap { g -> g.streams.map { it.url } })
                    if (p != null && r is NetworkResult.Success) {
                        val e = calentar(r.data.flatMap { it.streams }, p)
                        ultima = e
                        if (e is Eleccion.Elegido) {
                            formato = LineasFuente.de(e.mejor).formato
                            siSigue(vuelta) { _lineaElegida.update { it + (clave to formato!!) } }
                        }
                    }
                }
                // Lo que ya se pintó como elegido no se cambia por un motivo (el selector lo recuerda).
                val sin = ultima as? Eleccion.SinEleccion
                motivo = if (sin != null && formato == null) sin.motivo else null
                siSigue(vuelta) { _motivos.update { if (motivo != null) it + (clave to motivo!!) else it - clave } }
                // En versión original la lista se calcula al mirarla: se mira aquí, con la ficha ya puesta, para que al abrir las
                // fuentes salga del recuerdo del selector.
                ultima?.let { it.lista.size + it.enDuda.size }
            }
        }
        siSigue(vuelta) {
            resultados[clave] = Resultado(formato, motivo, ahora(), vale)
            podar(ahora())
            _lineaElegida.update { recortar(it, clave) }
            _motivos.update { recortar(it, clave) }
        }
    }

    /** Quita de los resultados guardados lo caducado y lo que pasa del tope. Con [cerrojo]. */
    private fun podar(t: Long) {
        resultados.entries.removeAll { t - it.value.en >= minOf(CADUCIDAD_MS, it.value.vale) }
        while (resultados.size > MAXIMO_RESULTADOS) resultados.remove(resultados.keys.first())
    }

    /** Lo que lee la ficha, sin pasar de [MAXIMO_VISIBLES]: se van las más viejas que no estén buscando. Con [cerrojo]. */
    private fun <T> recortar(mapa: Map<String, T>, actual: String): Map<String, T> {
        if (mapa.size <= MAXIMO_VISIBLES) return mapa
        val sobran = mapa.size - MAXIMO_VISIBLES
        val fuera = mapa.keys.asSequence().filter { it != actual && it !in enCurso }.take(sobran).toSet()
        return mapa - fuera
    }

    internal companion object {
        const val VENTANA_MS = 5 * 60_000L
        const val LIMITE_MS = 90_000L
        const val CADUCIDAD_MS = CaducidadFuentes.NORMAL_MS
        const val MAXIMO_RESULTADOS = 12
        const val MAXIMO_VISIBLES = 40
    }
}

@Module
@InstallIn(SingletonComponent::class)
object ModuloPrecargaFuentes {
    @Provides
    @Singleton
    fun precargaFuentes(repositorio: StreamRepository): PrecargaFuentes =
        PrecargaFuentes(repositorio, CoroutineScope(SupervisorJob() + Dispatchers.Default))
}
