package com.nuvio.tv.balootv.arranque

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.ajustes.Vinculacion
import com.nuvio.tv.balootv.ajustes.Vinculador
import com.nuvio.tv.balootv.cuenta.ClaveServicio
import com.nuvio.tv.balootv.cuenta.CuentaServicio
import com.nuvio.tv.balootv.cuenta.ClaveEnUso
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.cuenta.VinculoTrakt
import com.nuvio.tv.balootv.cuenta.VinculoTorbox
import com.nuvio.tv.balootv.simkl.CuentaSimkl
import com.nuvio.tv.data.local.TraktAuthDataStore
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.data.repository.TraktProgressService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** El primer arranque: la vinculación del servicio, si Trakt está conectado y marcarlo como hecho. */
@HiltViewModel
class PrimerArranqueViewModel @Inject constructor(
    private val vinculo: VinculoTorbox,
    private val claveServicio: ClaveServicio,
    private val almacen: AlmacenPrimerArranque,
    trakt: TraktAuthDataStore,
    private val sesionTrakt: TraktAuthService,
    private val progresoTrakt: TraktProgressService,
    private val simkl: CuentaSimkl,
) : ViewModel() {

    private val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()

    private val vinculador = Vinculador(viewModelScope, vinculo, http, claveServicio::soloEste)
    val vinculacion: StateFlow<Vinculacion?> = vinculador.estado

    private val _estado = MutableStateFlow<EstadoServicio?>(null)
    /** Cómo está la cuenta que hay (null: sin cuenta o comprobando). */
    val estado: StateFlow<EstadoServicio?> = _estado.asStateFlow()

    /** El servicio vinculado y su clave. */
    val cuenta: StateFlow<ClaveEnUso?> = claveServicio.servicios.map { it.principal }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val usuarioTrakt: StateFlow<String?> = trakt.state.map { it.username?.takeIf { _ -> it.isAuthenticated } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        comprobarServicio()
    }

    private fun comprobarServicio() {
        viewModelScope.launch {
            val clave = claveServicio.actuales().principal
            _estado.value = if (!clave.vinculada) null else CuentaServicio(http, clave, BuildConfig.VERSION_NAME).estado()
        }
    }

    /** Empieza (o repite) la vinculación de [servicio]. */
    fun vincular(servicio: Servicio) = vinculador.vincular(servicio) { comprobarServicio() }

    fun cancelarVinculo() {
        vinculador.cancelar()
        vinculandoTrakt?.cancel()
        _trakt.value = null
    }

    private val _trakt = MutableStateFlow<PasoCuenta?>(null)
    /** La vinculación de Trakt dentro de la guía (el código a la vista); null si no se está vinculando. */
    val vinculacionTrakt: StateFlow<PasoCuenta?> = _trakt.asStateFlow()
    private var vinculandoTrakt: Job? = null

    fun vincularTrakt() {
        vinculandoTrakt?.cancel()
        vinculandoTrakt = viewModelScope.launch {
            VinculoTrakt(sesionTrakt::startDeviceAuth, sesionTrakt::pollDeviceToken).vincular().collect { p ->
                _trakt.value = p
                // Un servicio a la vez.
                if (p is PasoCuenta.Hecho && simkl.vinculada.value) simkl.desvincular()
                if (p is PasoCuenta.Hecho) progresoTrakt.refreshNow()
            }
        }
    }

    fun terminar(hecho: () -> Unit) {
        cancelarVinculo()
        viewModelScope.launch {
            almacen.terminar()
            hecho()
        }
    }
}
