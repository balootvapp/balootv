package com.nuvio.tv.balootv.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.inicio.EnCurso
import com.nuvio.tv.balootv.inicio.FilaInicio
import com.nuvio.tv.balootv.inicio.Ideas
import com.nuvio.tv.balootv.inicio.FilasInicio
import com.nuvio.tv.balootv.inicio.InicioGuardado
import com.nuvio.tv.balootv.inicio.RepositorioInicio
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/**
 * Las filas de ideas del Inicio (Parte 1 del diseño del móvil): lo guardado del día cruzado con lo que ahora está en Seguir
 * viendo, que no se enseña como idea. Mi lista no quita nada.
 */
@HiltViewModel
class IdeasViewModel @Inject constructor(
    private val repositorio: RepositorioInicio,
) : ViewModel() {

    private val enCurso = MutableStateFlow<List<EnCurso>>(emptyList())

    private val _listas = MutableStateFlow(false)
    /**
     * Si ya se sabe qué filas hay (lo guardado, o la primera vez, lo pedido a Trakt). Al cambiar de cuenta lo guardado
     * se vacía mientras se rehace: hasta que acabe no se sabe, y el Inicio no debe enseñar «Volver a intentarlo».
     */
    val listas: StateFlow<Boolean> by lazy {
        // Las filas se calculan en otro hilo: hasta que no son las de lo guardado ahora, tampoco se sabe.
        combine(_listas, repositorio.ocupado, repositorio.guardado, calculo) { l, ocupado, g, c -> Ideas.seSabe(l, ocupado, g != null) && c.first === g }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)
    }

    /** Lo guardado y las filas que salen de ello. */
    private val calculo: StateFlow<Pair<InicioGuardado?, List<FilaInicio>>> =
        combine(repositorio.guardado, enCurso) { g, c ->
            g to if (g == null) emptyList() else FilasInicio.de(g, c, LocalDate.now(MADRID))
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null to emptyList())

    val filas: StateFlow<List<FilaInicio>> =
        calculo.map { it.second }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refrescar()
    }

    /** Al volver al Inicio: si lo guardado es de otro día, se rehace. */
    fun refrescar() {
        viewModelScope.launch {
            repositorio.asegurar()
            _listas.value = true
        }
    }

    fun seguirViendo(items: List<EnCurso>) {
        enCurso.value = items
    }

    private companion object {
        val MADRID: ZoneId = ZoneId.of("Europe/Madrid")
    }
}
