package com.nuvio.tv.balootv.inicio

import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.domain.model.CatalogRow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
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

    /** Pide la de hoy. Si no llega, deja la que hubiera y lo vuelve a intentar unas pocas veces. */
    suspend fun poner(ajustes: AjustesCatalogo) {
        repeat(Ideas.REINTENTOS_SOLOS + 1) { intento ->
            if (intento > 0) delay(Ideas.ESPERA_REINTENTO_MS)
            val r = pedir(ajustes)
            if (r == null || r.items.isNotEmpty()) {
                ultima = r
                _fila.value = r?.let { FilaInicio(CLAVE, "Películas de ${it.catalogName}", it.items) }
                return
            }
        }
    }

    /**
     * La que se enseña: con el foco en las filas ([enFilas]) no cambia, porque al aparecer o irse encima de la enfocada la
     * movería. Se pone al día al volver arriba.
     */
    fun aLaVista(enFilas: Flow<Boolean>): Flow<FilaInicio?> =
        combine(fila, enFilas, ::Pair).scan(null as FilaInicio?) { puesta, (nueva, dentro) -> if (dentro) puesta else nueva }.distinctUntilChanged()

    companion object {
        const val CLAVE = "tema:temporada"
    }
}
