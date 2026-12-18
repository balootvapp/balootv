package com.nuvio.tv.balootv.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ajustes.PlataformasActivas
import com.nuvio.tv.balootv.catalogo.CatalogoBalooTV
import com.nuvio.tv.balootv.catalogo.FilaPestana
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.nota.FuenteNota
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.movimiento.AmortiguadorFoco

/** Lo que pinta una portada. */
data class EstadoPortada(
    val portada: Portada,
    val filas: List<CatalogRow> = emptyList(),
    val cargando: Boolean = true,
    val plataformas: List<Plataforma> = emptyList(),
    val plataforma: Plataforma? = null,
    val enfocado: MetaPreview? = null,
    val nota: Float? = null,
    /** Logotipo del título enfocado: null mientras no llega o si no tiene; entonces va el nombre en texto. */
    val logo: String? = null,
    /** Fondo de la cabecera: cambia con la nota, no a cada paso, para no decodificar una imagen grande por cartel. */
    val fondo: String? = null,
) {
    /** El anime se pide sin plataformas: no tiene sentido filtrarlo por ellas. */
    val ofreceFiltro: Boolean get() = portada != Portada.ANIME
}

/**
 * Portada de Películas, Series o Anime: sus filas del catálogo de BalooTV (todas a la vez, sin vacías ni repetidos arriba),
 * el filtro por plataforma y la nota IMDb del título enfocado (tras 400 ms sin moverse, para no pedir
 * notas de cada cartel por el que se pasa).
 */
@HiltViewModel
class PortadaViewModel @Inject constructor(
    estadoGuardado: SavedStateHandle,
    private val catalogo: CatalogoBalooTV,
    private val notas: FuenteNota,
    private val plataformas: PlataformasActivas,
    private val avanzado: com.nuvio.tv.balootv.ajustes.AjustesAvanzados,
    private val logos: com.nuvio.tv.balootv.ficha.LogosDeTitulo,
) : ViewModel() {

    private val portada = runCatching { Portada.valueOf(estadoGuardado.get<String>("portada").orEmpty()) }.getOrDefault(Portada.PELICULAS)
    private val _estado = MutableStateFlow(EstadoPortada(portada, plataformas = plataformas.activas()))
    val estado: StateFlow<EstadoPortada> = _estado.asStateFlow()

    /** El cartel abierto, para devolverle el foco al volver de la ficha. */
    val vuelta = VueltaFoco()

    private var carga: Job? = null
    private var notaPedida: Job? = null

    /** Ajustes › Catálogo; las filas se piden cuando se ha leído y otra vez si cambia. */
    private var ajustes: com.nuvio.tv.balootv.catalogo.AjustesCatalogo? = null

    init {
        viewModelScope.launch {
            avanzado.leidos.collect { a ->
                ajustes = a
                cargar()
            }
        }
    }

    fun elegirPlataforma(p: Plataforma?) {
        if (p == _estado.value.plataforma) return
        _estado.update { it.copy(plataforma = p) }
        if (ajustes != null) cargar()
    }

    private val amortiguador = AmortiguadorFoco()
    private var objetivo: String? = null

    fun enfocar(item: MetaPreview) {
        if (item.id == objetivo) return
        objetivo = item.id
        // En ráfaga la cabecera espera a que se pare (AmortiguadorFoco); la primera vez cambia al momento.
        val espera = amortiguador.espera().takeIf { _estado.value.enfocado != null } ?: 0L
        notaPedida?.cancel()
        // El logotipo ya sabido sale con el título, sin esperar; el que falta se pide con la nota, al quedarse quieto.
        val logoSabido = logos.sabido(item.id, item.apiType)?.takeIf { it != com.nuvio.tv.balootv.ficha.LogosDeTitulo.SIN_LOGO }
        _estado.update { if (espera == 0L) it.copy(enfocado = item, nota = null, logo = logoSabido) else it.copy(nota = null) }
        notaPedida = viewModelScope.launch {
            if (espera > 0) {
                delay(espera)
                _estado.update { it.copy(enfocado = item, logo = logoSabido) }
            }
            delay(ESPERA_NOTA_MS - espera)
            if (logoSabido == null) launch {
                val logo = logos.de(item.id, item.apiType)
                _estado.update { if (it.enfocado?.id == item.id) it.copy(logo = logo) else it }
            }
            val nota = notas.de(item.id, item.apiType)
            _estado.update { if (it.enfocado?.id == item.id) it.copy(nota = nota, fondo = item.background) else it }
        }
    }

    /** Las filas con lo que hace falta para seguirlas; [EstadoPortada.filas] es lo que pintan. */
    private var filas: List<FilaPestana> = emptyList()
    /**
     * La carga de más en curso: una sola a la vez en toda la pestaña, para que dos filas no añadan el mismo título. Se
     * cancela al volver a cargar la pestaña.
     */
    private var alargando: Job? = null
    /** Cuándo falló la última vez cada fila al pedir más: no se reintenta antes de [ESPERA_REINTENTO_MS]. */
    private val fallos = HashMap<String, Long>()

    private fun cargar() {
        val a = ajustes ?: return
        carga?.cancel()
        alargando?.cancel()
        fallos.clear()
        _estado.update { it.copy(cargando = true) }
        val plataforma = _estado.value.plataforma?.id
        carga = viewModelScope.launch {
            // Una carga cancelada (otra plataforma elegida) no escribe nada: si no, salía «sin títulos» hasta la nueva.
            val nuevas = try {
                catalogo.pestana(portada, plataforma, a)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            filas = nuevas
            _estado.update { it.copy(filas = nuevas.map { f -> f.fila }, cargando = false) }
            // Con el foco arriba (pestañas o plataformas) la cabecera enseña el primer título: sin esto quedaba
            // un hueco negro de media pantalla. Al cambiar de plataforma, el anterior puede no estar ya.
            nuevas.firstOrNull()?.fila?.items?.firstOrNull()?.let(::enfocar)
        }
    }

    /**
     * El foco se acerca al final de una fila: se piden más títulos, si los hay. Las listas cerradas (AniList, lo más
     * visto de Trakt) ya están enteras y no piden nada. Mientras la pestaña carga o ya se está pidiendo, nada: el
     * siguiente paso del foco lo vuelve a intentar.
     */
    fun cercaDelFinal(catalogId: String) {
        val a = ajustes ?: return
        if (carga?.isActive == true || alargando?.isActive == true) return
        val fila = filas.firstOrNull { it.fila.catalogId == catalogId } ?: return
        if (fila.siguiente == null) return
        if (fallos[catalogId]?.let { System.currentTimeMillis() - it < ESPERA_REINTENTO_MS } == true) return
        val plataforma = _estado.value.plataforma?.id
        alargando = viewModelScope.launch {
            val alargada = try {
                catalogo.mas(fila, filas.map { it.fila }, plataforma, a)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            if (alargada == null) {
                fallos[catalogId] = System.currentTimeMillis()
                return@launch
            }
            filas = filas.map { if (it.fila.catalogId == catalogId) alargada else it }
            _estado.update { it.copy(filas = filas.map { f -> f.fila }) }
        }
    }

    private companion object {
        const val ESPERA_NOTA_MS = 400L
        const val ESPERA_REINTENTO_MS = 10_000L
    }
}
