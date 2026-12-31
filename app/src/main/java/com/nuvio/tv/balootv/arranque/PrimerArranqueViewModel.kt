package com.nuvio.tv.balootv.arranque

import androidx.lifecycle.SavedStateHandle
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
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.idioma.AlmacenIdioma
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.IdiomaEnUso
import com.nuvio.tv.balootv.simkl.CuentaSimkl
import com.nuvio.tv.balootv.simkl.SincronizacionSimkl
import com.nuvio.tv.core.tracking.TrackingRefreshIntent
import com.nuvio.tv.data.local.TraktAuthDataStore
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.data.repository.TraktProgressService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Las cuentas que guardan lo visto y Mi lista fuera de la tele. Se usa una a la vez. */
enum class Seguimiento(val nombre: String) { TRAKT("Trakt"), SIMKL("SIMKL") }

/** La cuenta de seguimiento vinculada; [usuario] "" si el servicio no dio el nombre. */
data class CuentaSeguimiento(val servicio: Seguimiento, val usuario: String)

/** Por dónde va la vinculación de [servicio] (el código a la vista). */
data class VinculacionSeguimiento(val servicio: Seguimiento, val paso: PasoCuenta)

/** El primer arranque: el paso en el que está, los dos idiomas, la vinculación del servicio y la de Trakt o SIMKL, y marcarlo como hecho. */
@HiltViewModel
class PrimerArranqueViewModel @Inject constructor(
    private val vinculo: VinculoTorbox,
    private val claveServicio: ClaveServicio,
    private val almacen: AlmacenPrimerArranque,
    trakt: TraktAuthDataStore,
    private val sesionTrakt: TraktAuthService,
    private val progresoTrakt: TraktProgressService,
    private val simkl: CuentaSimkl,
    private val sincronizacionSimkl: SincronizacionSimkl,
    private val idioma: AlmacenIdioma,
    private val cambioDeContenido: CambioDeContenido,
    private val gestorFuentes: GestorFuentes,
    private val guardado: SavedStateHandle,
) : ViewModel() {

    /**
     * Aquí y no en la pantalla: con el dispositivo en otro idioma, elegir el de la aplicación crea la pantalla de nuevo, y lo que
     * se estuviera haciendo con el paso de la anterior se perdería.
     */
    val paso: StateFlow<PasoPrimerArranque> = guardado.getStateFlow(PASO, PasoPrimerArranque.entries.first())

    /** Los idiomas que se señalan; null hasta leer lo guardado. */
    val senalados: StateFlow<IdiomasSenalados?> = combine(idioma.guardados, almacen.pendiente) { guardados, nueva -> IdiomasSenalados.de(guardados, nueva) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private var eligiendo: Job? = null

    fun avanzar() {
        AlmacenPrimerArranque.siguiente(paso.value)?.let { guardado[PASO] = it }
    }

    fun atras() {
        eligiendo?.cancel()
        cancelarVinculo()
        AlmacenPrimerArranque.anterior(paso.value)?.let { guardado[PASO] = it }
    }

    fun elegir(i: IdiomaAplicacion) = elegir(PasoPrimerArranque.IDIOMA_APLICACION, { idioma.guardar(aplicacion = i.name) }) {
        IdiomaEnUso.elegido.first { it == i }
        senalados.first { it?.aplicacion == i }
    }

    fun elegir(c: IdiomaContenido) = elegir(PasoPrimerArranque.CONTENIDO, { idioma.guardar(contenido = c.name, conFuentes = gestorFuentes.hayDeEnlaces()) }) {
        cambioDeContenido.aplicado.first { it?.contenido == c }
        senalados.first { it?.contenido == c }
    }

    /** Guarda y sigue cuando ya está [puesto], para que el paso siguiente salga entero en el nuevo. Si tarda, se sigue igual. */
    private fun elegir(desde: PasoPrimerArranque, guardar: suspend () -> Unit, puesto: suspend () -> Unit) {
        if (paso.value != desde || eligiendo?.isActive == true) return
        eligiendo = viewModelScope.launch {
            guardar()
            withTimeoutOrNull(ESPERA_IDIOMA_MS) { puesto() }
            avanzar()
        }
    }

    private val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()

    private val vinculador = Vinculador(viewModelScope, vinculo, http, claveServicio::soloEste)
    val vinculacion: StateFlow<Vinculacion?> = vinculador.estado

    private val _estado = MutableStateFlow<EstadoServicio?>(null)
    /** Cómo está la cuenta que hay (null: sin cuenta o comprobando). */
    val estado: StateFlow<EstadoServicio?> = _estado.asStateFlow()

    /** El servicio vinculado y su clave. */
    val cuenta: StateFlow<ClaveEnUso?> = claveServicio.servicios.map { it.principal }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** La cuenta de Trakt o de SIMKL que hay; null sin ninguna. */
    val seguimiento: StateFlow<CuentaSeguimiento?> = combine(trakt.state, simkl.usuario) { t, deSimkl ->
        when {
            t.isAuthenticated -> CuentaSeguimiento(Seguimiento.TRAKT, t.username.orEmpty())
            deSimkl != null -> CuentaSeguimiento(Seguimiento.SIMKL, deSimkl)
            else -> null
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Las que se pueden vincular: SIMKL, solo si esta compilación trae su identificador. */
    val seguimientos: List<Seguimiento> = Seguimiento.entries.filter { it != Seguimiento.SIMKL || simkl.disponible }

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
        dejarSeguimiento()
    }

    private val _vinculacionSeguimiento = MutableStateFlow<VinculacionSeguimiento?>(null)
    /** La vinculación de Trakt o de SIMKL dentro de la guía; null si no se está vinculando. */
    val vinculacionSeguimiento: StateFlow<VinculacionSeguimiento?> = _vinculacionSeguimiento.asStateFlow()

    /**
     * Aparte del de la pantalla: con la cuenta ya aprobada queda cerrar la otra y traer lo de SIMKL, y para entonces la guía
     * ha pasado de paso o se ha cerrado. Lo que aún espera un código lo corta [dejarSeguimiento].
     */
    private val ambitoSeguimiento = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var vinculando: Job? = null
    /** Cuál es la vinculación que se ve: una que se dejó y aún está acabando no vuelve a salir en la pantalla. */
    private var turno = 0

    /** Pide un código a [servicio] y lo enseña; si había otro a la vista, lo deja. */
    fun vincular(servicio: Seguimiento) {
        dejarSeguimiento()
        val mio = turno
        _vinculacionSeguimiento.value = VinculacionSeguimiento(servicio, PasoCuenta.Pidiendo)
        vinculando = ambitoSeguimiento.launch {
            val pasos = when (servicio) {
                Seguimiento.TRAKT -> VinculoTrakt(sesionTrakt::startDeviceAuth, sesionTrakt::pollDeviceToken).vincular()
                Seguimiento.SIMKL -> simkl.vincular()
            }
            pasos.collect { p ->
                if (p is PasoCuenta.Hecho) cerrarLaOtra(servicio)
                if (mio == turno) _vinculacionSeguimiento.value = VinculacionSeguimiento(servicio, p)
                if (p is PasoCuenta.Hecho) traer(servicio)
            }
        }
    }

    /** Una a la vez: la otra se desconecta solo cuando esta ya está aprobada. */
    private suspend fun cerrarLaOtra(servicio: Seguimiento) = when (servicio) {
        Seguimiento.TRAKT -> if (simkl.vinculada.value) simkl.desvincular() else Unit
        Seguimiento.SIMKL -> if (sesionTrakt.getCurrentAuthState().isAuthenticated) sesionTrakt.revokeAndLogout() else Unit
    }

    /** Trae lo de la cuenta recién vinculada sin esperar a salir y volver. La de SIMKL puede ser otra que la de antes: se empieza de cero. */
    private suspend fun traer(servicio: Seguimiento) {
        when (servicio) {
            Seguimiento.TRAKT -> progresoTrakt.refreshNow()
            Seguimiento.SIMKL -> {
                sincronizacionSimkl.olvidar()
                runCatching { sincronizacionSimkl.sincronizar(TrackingRefreshIntent.INVALIDATED) }
            }
        }
    }

    /** Quita la vinculación de la pantalla. Si aún espera el código, la corta; con la cuenta ya guardada, acaba lo suyo. */
    private fun dejarSeguimiento() {
        turno++
        val v = _vinculacionSeguimiento.value ?: return
        val aprobada = v.paso is PasoCuenta.Hecho || when (v.servicio) {
            Seguimiento.TRAKT -> seguimiento.value?.servicio == Seguimiento.TRAKT
            Seguimiento.SIMKL -> simkl.vinculada.value
        }
        if (!aprobada) vinculando?.cancel()
        _vinculacionSeguimiento.value = null
    }

    override fun onCleared() = dejarSeguimiento()

    fun terminar(hecho: () -> Unit) {
        cancelarVinculo()
        viewModelScope.launch {
            almacen.terminar()
            hecho()
        }
    }

    internal companion object {
        const val PASO = "paso"
        const val ESPERA_IDIOMA_MS = 1_500L
    }
}
