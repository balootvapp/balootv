package com.nuvio.tv.balootv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.LazyListPrefetchScope
import androidx.compose.foundation.lazy.LazyListPrefetchStrategy
import androidx.compose.foundation.lazy.layout.LazyLayoutPrefetchState
import androidx.compose.foundation.lazy.layout.NestedPrefetchScope
import com.nuvio.tv.balootv.carteles.TamanoCartel

/**
 * Carteles de una fila que se construyen por adelantado cuando se precarga la fila entera: una pantalla de la tele, con
 * los que se cortan en el borde (9 en tamaño Normal). Idea de ARVIO 9bdddf70 (Apache-2.0).
 */
internal fun cartelesPrecargaFila(tamano: TamanoCartel): Int = tamano.porFila + 2

/**
 * Precarga propia de las listas de filas del Inicio y de Películas/Series. Tras cada disposición deja pedida la fila
 * que hay justo debajo de la última visible, para que se componga y se mida en el tiempo libre de los fotogramas y no
 * en el que la descubre. La precarga normal solo reacciona a desplazamientos y precarga lo justo.
 *
 * Copiado de ARVIO 29152d5d (`NetflixNextRowPrefetchStrategy`, Copyright ProdigyV21 y colaboradores,
 * Apache License 2.0; aviso en NOTICE.md), con los nombres en castellano.
 */
@OptIn(ExperimentalFoundationApi::class)
internal class PrecargaSiguienteFila : LazyListPrefetchStrategy {
    private var pedida = -1
    private var asa: LazyLayoutPrefetchState.PrefetchHandle? = null

    override fun LazyListPrefetchScope.onScroll(delta: Float, layoutInfo: LazyListLayoutInfo) = Unit

    override fun LazyListPrefetchScope.onVisibleItemsUpdated(layoutInfo: LazyListLayoutInfo) {
        val siguiente = (layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: return) + 1
        if (siguiente == pedida || siguiente >= layoutInfo.totalItemsCount) return
        asa?.cancel()
        pedida = siguiente
        asa = schedulePrefetch(siguiente)
    }

    override fun NestedPrefetchScope.onNestedPrefetch(firstVisibleItemIndex: Int) = Unit
}
