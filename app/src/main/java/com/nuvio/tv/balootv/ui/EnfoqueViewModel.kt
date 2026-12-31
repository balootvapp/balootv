package com.nuvio.tv.balootv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ficha.LogosDeTitulo
import com.nuvio.tv.balootv.nota.FuenteNota
import com.nuvio.tv.domain.model.MetaPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.nuvio.tv.balootv.ui.cabecera.BuscadorLogo
import com.nuvio.tv.balootv.ui.cabecera.HuecoTitulo
import com.nuvio.tv.balootv.ui.cabecera.ImagenesDeLogo
import com.nuvio.tv.balootv.ui.cabecera.PrecargaLogos
import com.nuvio.tv.balootv.ui.cabecera.SeguimientoTitulo
import com.nuvio.tv.balootv.ui.cabecera.claveTitulo
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.movimiento.AmortiguadorFoco

/**
 * Título enfocado en el Inicio, con su nota IMDb y su fondo (tras 400 ms quieto, como en las portadas). [hueco]: su
 * logotipo, el nombre si no lo tiene o no llega, o vacío mientras se mira.
 */
data class EstadoEnfoque(
    val enfocado: MetaPreview? = null,
    val nota: Float? = null,
    val fondo: String? = null,
    val hueco: HuecoTitulo = HuecoTitulo.Vacio,
)

@HiltViewModel
class EnfoqueViewModel @Inject constructor(
    private val notas: FuenteNota,
    logos: LogosDeTitulo,
    imagenes: ImagenesDeLogo,
) : ViewModel() {

    /** Qué se abrió (cartel, Seguir viendo o cabecera) para devolverle el foco al volver. */
    val vuelta = VueltaFoco()

    private val _estado = MutableStateFlow(EstadoEnfoque())
    val estado: StateFlow<EstadoEnfoque> = _estado.asStateFlow()
    private var pedida: Job? = null

    internal var amortiguador = AmortiguadorFoco()
    private val buscador = BuscadorLogo(logos, imagenes)
    private val precarga = PrecargaLogos(viewModelScope, buscador)
    private val seguimiento = SeguimientoTitulo(viewModelScope, buscador) { clave, hueco ->
        _estado.update { if (it.enfocado?.claveTitulo == clave) it.copy(hueco = hueco) else it }
    }
    private var objetivo: String? = null
    /** El último cartel enfocado de [objetivo]: el mismo título puede estar en dos filas con otro texto. */
    private var ultimo: MetaPreview? = null

    /** La imagen del logotipo ya no está en memoria: se trae otra vez. Falso si no llega, y entonces sale el nombre. */
    suspend fun recuperarLogo(url: String): Boolean = seguimiento.recuperar(url)

    /** El foco está en el cartel [indice] de [items], la fila [clave]: se traen los logotipos de los cercanos. */
    fun cerca(clave: String, items: List<MetaPreview>, indice: Int, abajo: List<MetaPreview>) = precarga.parada(clave, items, indice, abajo)

    /** Con el Inicio abierto y el mando quieto, antes de bajar a las filas: los logotipos de los primeros. */
    fun antesDeBajar(primeraFila: List<MetaPreview>) = precarga.alAbrirInicio(primeraFila)

    /** Se sale del Inicio (a una ficha, al reproductor, a otra pestaña). */
    fun alSalir() = precarga.vaciar()

    /** La cabecera pasa a [item], con su logotipo si ya está: nunca con el del anterior. */
    private fun mostrar(item: MetaPreview, esperaLogo: Long) {
        seguimiento.mostrar(item, esperaLogo)
        _estado.update { it.copy(enfocado = item, hueco = seguimiento.hueco) }
    }

    fun enfocar(item: MetaPreview) {
        if (item.claveTitulo == objetivo) {
            // El mismo título en otra fila («Temporada 2» y «Sábado · T2 E4»): cambia su texto.
            ultimo = item
            _estado.update { if (it.enfocado?.claveTitulo == item.claveTitulo) it.copy(enfocado = item) else it }
            return
        }
        objetivo = item.claveTitulo
        ultimo = item
        // En ráfaga la cabecera espera a que se pare; al bajar desde arriba (sin título) cambia siempre al momento, y
        // también el fondo: si no, el de la cabecera se fundía a negro mientras llegaba el del cartel.
        val desdeArriba = _estado.value.enfocado == null
        val espera = amortiguador.espera().takeIf { !desdeArriba } ?: 0L
        pedida?.cancel()
        _estado.update { if (desdeArriba) it.copy(nota = null, fondo = item.background) else it.copy(nota = null) }
        if (espera == 0L) mostrar(item, SeguimientoTitulo.ESPERA_PEDIR_MS)
        pedida = viewModelScope.launch {
            if (espera > 0) {
                delay(espera)
                mostrar(ultimo?.takeIf { it.claveTitulo == item.claveTitulo } ?: item, 0)
            }
            delay(400 - espera)
            val nota = notas.de(item.id, item.apiType)
            _estado.update { if (it.enfocado?.claveTitulo == item.claveTitulo) it.copy(nota = nota, fondo = item.background) else it }
        }
    }

    /** El foco ha vuelto a la cabecera o a Seguir viendo: se vuelve a la vista de arriba. */
    fun limpiar() {
        pedida?.cancel()
        seguimiento.soltar()
        precarga.vaciar()
        objetivo = null
        ultimo = null
        _estado.value = EstadoEnfoque()
    }
}
