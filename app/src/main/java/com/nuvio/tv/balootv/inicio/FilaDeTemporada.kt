package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.balootv.catalogo.tituloDeAhora
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.CatalogRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.scan

/**
 * La fila de temporada del Inicio («Películas de Navidad»). [pedir]: null si hoy no toca ninguna o está apagada; vacía si
 * no ha llegado (sin red).
 */
class FilaDeTemporada(private val pedir: suspend (AjustesCatalogo) -> CatalogRow?) {
    private val _fila = MutableStateFlow<FilaInicio?>(null)
    val fila: StateFlow<FilaInicio?> = _fila.asStateFlow()

    /** Lo último que llegó del catálogo; null si hoy no hay fila. */
    var ultima: CatalogRow? = null
        private set

    private val _vaciada = MutableStateFlow(0)

    /** La que hubiera ya no vale (era de otro idioma del contenido): se va al momento, también con el foco en las filas. */
    fun vaciar() {
        ultima = null
        _fila.value = null
        _vaciada.value++
    }

    /** Pide la de hoy. Si no llega, deja la que hubiera y lo vuelve a intentar unas pocas veces. */
    suspend fun poner(ajustes: AjustesCatalogo) {
        repeat(Ideas.REINTENTOS_SOLOS + 1) { intento ->
            if (intento > 0) delay(Ideas.ESPERA_REINTENTO_MS)
            val r = pedir(ajustes)
            if (r == null || r.items.isNotEmpty()) {
                ultima = r
                _fila.value = r?.let { FilaInicio(CLAVE, Escrito { Frases.inicio.peliculasDe(it.tituloDeAhora()) }, it.items) }
                return
            }
        }
    }

    /**
     * La que se enseña: con el foco en las filas ([enFilas]) no cambia, porque al aparecer o irse encima de la enfocada la
     * movería. Se pone al día al volver arriba. Al vaciarla, se va ya.
     */
    fun aLaVista(enFilas: Flow<Boolean>): Flow<FilaInicio?> =
        combine(fila, enFilas, _vaciada, ::Triple)
            .scan(null as FilaInicio? to 0) { (puesta, antes), (nueva, dentro, vaciada) -> (if (dentro) puesta.takeIf { antes == vaciada } else nueva) to vaciada }
            .map { it.first }.distinctUntilChanged()

    companion object {
        const val CLAVE = "tema:temporada"
    }
}
