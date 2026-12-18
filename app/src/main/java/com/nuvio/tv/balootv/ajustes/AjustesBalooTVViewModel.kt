package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.cuenta.ClaveServicio
import com.nuvio.tv.balootv.cuenta.CuentaServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.cuenta.VinculoTrakt
import com.nuvio.tv.balootv.cuenta.VinculoTorbox
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.simkl.CuentaSimkl
import com.nuvio.tv.balootv.simkl.SincronizacionSimkl
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.StreamAutoPlayMode
import com.nuvio.tv.data.local.TraktAuthDataStore
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.data.repository.TraktProgressService
import com.nuvio.tv.domain.repository.AddonRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Lo que Ajustes lee del almacén de BalooTV, junto. */
private data class Guardados(
    val plataformas: List<Int>?,
    val catalogo: com.nuvio.tv.balootv.catalogo.AjustesCatalogo,
    val tecladoAndroid: Boolean,
    val calidad: CalidadAutomatica,
    val audioAnime: AudioDelAnime,
)

/** Estado y acciones de la pantalla de Ajustes de BalooTV. */
@HiltViewModel
class AjustesBalooTVViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reproductor: PlayerSettingsDataStore,
    trakt: TraktAuthDataStore,
    private val sesionTrakt: TraktAuthService,
    private val claveServicio: ClaveServicio,
    private val vinculo: VinculoTorbox,
    private val plataformas: AlmacenPlataformas,
    addons: AddonRepository,
    private val progresoTrakt: TraktProgressService,
    private val almacenAvanzado: AlmacenAvanzado,
    private val simkl: CuentaSimkl,
    private val sincronizacionSimkl: SincronizacionSimkl,
) : ViewModel() {

    /** Cómo está la cuenta de cada servicio activo; null mientras se comprueba. */
    private val estados = MutableStateFlow<Map<Servicio, EstadoServicio?>>(emptyMap())
    private val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
    private val vinculador = Vinculador(viewModelScope, vinculo, http, claveServicio::poner)

    /** La vinculación de otra cuenta o servicio en curso; null si no se está vinculando. */
    val vinculacion: StateFlow<Vinculacion?> = vinculador.estado

    /** Los addons instalados, para contar las fuentes. */
    private val instalados = addons.getInstalledAddons().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val entrada: StateFlow<EntradaAjustes?> = combine(reproductor.playerSettings, combine(trakt.state, simkl.usuario, simkl.caducada, ::Triple), combine(claveServicio.servicios, estados, ::Pair), combine(plataformas.ids, almacenAvanzado.ajustes, almacenAvanzado.tecladoAndroid, almacenAvanzado.calidadAutomatica, almacenAvanzado.audioAnime, ::Guardados), instalados) { p, (t, usuarioSimkl, simklCaducada), (servicios, estado), (ids, catalogo, teclado, calidad, audioAnime), ad ->
        EntradaAjustes(
            // Conectada aunque no haya llegado el nombre (si falla esa petición al aprobar): "" y no null.
            usuarioTrakt = if (t.isAuthenticated) t.username.orEmpty() else null,
            usuarioSimkl = usuarioSimkl,
            simklDisponible = simkl.disponible,
            simklCaducada = simklCaducada,
            modo = p.streamAutoPlayMode,
            tamanoSubtitulos = p.subtitleStyle.size,
            alturaSubtitulos = p.subtitleStyle.verticalOffset,
            servicios = servicios,
            estados = estado,
            plataformasActivas = PlataformasPreferidas.activas(ids, ConfigCatalogo.plataformas).size,
            fuentesEnUso = ResumenAddons.fuentesEnUso(ad),
            version = BuildConfig.VERSION_NAME,
            generos = catalogo.generosElegidos.size,
            tecladoAndroid = teclado,
            calidad = calidad,
            audioAnime = audioAnime,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Plataformas con su estado (activa o no), en el orden elegido; las inactivas al final. */
    val plataformasConEstado: StateFlow<List<Pair<Plataforma, Boolean>>> = plataformas.ids.map { ids ->
        val activas = PlataformasPreferidas.activas(ids, ConfigCatalogo.plataformas)
        activas.map { it to true } + ConfigCatalogo.plataformas.filterNot { it in activas }.map { it to false }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    init {
        comprobarServicio()
    }

    private var comprobando: Job? = null

    /** Comprueba a la vez la cuenta de cada servicio activo. */
    fun comprobarServicio() {
        comprobando?.cancel()
        comprobando = viewModelScope.launch {
            val activos = claveServicio.actuales().activos
            estados.value = activos.associate { it.servicio to null }
            activos.forEach { c ->
                launch {
                    val e = CuentaServicio(http, c, BuildConfig.VERSION_NAME).estado()
                    estados.value = estados.value + (c.servicio to e)
                }
            }
        }
    }

    /** Vincula [servicio] (o le cambia la clave) y, cuando la cuenta vale, lo añade a la lista con sus fuentes. */
    fun vincular(servicio: Servicio) = vinculador.vincular(servicio) { comprobarServicio() }

    /** Sube (-1) o baja (+1) [servicio] un puesto en la prioridad. */
    fun mover(servicio: Servicio, paso: Int) = viewModelScope.launch { claveServicio.mover(servicio, paso) }

    /** Quita [servicio] y sus fuentes. */
    fun quitar(servicio: Servicio) = viewModelScope.launch {
        vinculador.cancelar()
        claveServicio.quitar(servicio)
        estados.value = estados.value - servicio
    }

    fun cancelarVinculo() {
        vinculador.cancelar()
        vinculandoTrakt?.cancel()
        vinculacionTrakt.value = null
        vinculandoSimkl?.cancel()
        vinculacionSimkl.value = null
    }

    /** La vinculación de Trakt en curso (código a la vista); null si no se está vinculando. */
    val vinculacionTrakt = MutableStateFlow<PasoCuenta?>(null)
    private var vinculandoTrakt: Job? = null

    /** Pide un código a Trakt y lo enseña aquí mismo, sin pasar por la pantalla heredada «Seguimiento». */
    fun vincularTrakt() {
        vinculandoTrakt?.cancel()
        vinculandoTrakt = viewModelScope.launch {
            VinculoTrakt(sesionTrakt::startDeviceAuth, sesionTrakt::pollDeviceToken).vincular().collect { p ->
                // Un servicio a la vez: SIMKL se desconecta solo cuando Trakt ya está aprobado.
                if (p is PasoCuenta.Hecho && simkl.vinculada.value) simkl.desvincular()
                vinculacionTrakt.value = p
                if (p is PasoCuenta.Hecho) progresoTrakt.refreshNow()
            }
        }
    }

    /** La vinculación de SIMKL en curso (código a la vista); null si no se está vinculando. */
    val vinculacionSimkl = MutableStateFlow<PasoCuenta?>(null)
    private var vinculandoSimkl: Job? = null

    /** Pide un código a SIMKL y lo enseña, como el de Trakt. Trakt se desconecta solo cuando SIMKL ya está aprobado. */
    fun vincularSimkl() {
        vinculandoSimkl?.cancel()
        vinculandoSimkl = viewModelScope.launch {
            simkl.vincular().collect { p ->
                if (p is PasoCuenta.Hecho && sesionTrakt.getCurrentAuthState().isAuthenticated) sesionTrakt.revokeAndLogout()
                vinculacionSimkl.value = p
                // Cuenta nueva (quizá otra): se empieza de cero y se trae ya lo de SIMKL, sin esperar a salir y volver.
                if (p is PasoCuenta.Hecho) {
                    sincronizacionSimkl.olvidar()
                    runCatching { sincronizacionSimkl.sincronizar(com.nuvio.tv.core.tracking.TrackingRefreshIntent.INVALIDATED) }
                }
            }
        }
    }

    /** Cierra el vínculo en SIMKL y lo borra de la tele; lo visto y el progreso guardados aquí se quedan. */
    fun desconectarSimkl(hecho: () -> Unit) = viewModelScope.launch {
        simkl.desvincular()
        hecho()
    }

    fun elegirModo(manual: Boolean) = viewModelScope.launch {
        reproductor.setStreamAutoPlayMode(if (manual) StreamAutoPlayMode.MANUAL else StreamAutoPlayMode.BALOOTV)
    }

    fun elegirCalidad(c: CalidadAutomatica) = viewModelScope.launch { almacenAvanzado.elegirCalidad(c) }

    fun elegirAudioAnime(a: AudioDelAnime) = viewModelScope.launch { almacenAvanzado.elegirAudioAnime(a) }

    fun elegirTamano(t: TamanoSubtitulos) = viewModelScope.launch { reproductor.setSubtitleSize(t.valor) }

    fun elegirAltura(a: AlturaSubtitulos) = viewModelScope.launch { reproductor.setSubtitleVerticalOffset(a.valor) }

    /** Activa o desactiva una plataforma; nunca deja el catálogo sin ninguna. */
    fun alternarPlataforma(p: Plataforma) = viewModelScope.launch {
        val actuales = PlataformasPreferidas.activas(plataformas.ids.value, ConfigCatalogo.plataformas).map { it.id }
        val nuevas = if (p.id in actuales) actuales - p.id else actuales + p.id
        if (nuevas.isNotEmpty()) plataformas.guardar(nuevas)
    }

    /** Sube una plataforma activa un puesto (su logo gana a las de debajo). */
    fun subirPlataforma(p: Plataforma) = viewModelScope.launch {
        val actuales = PlataformasPreferidas.activas(plataformas.ids.value, ConfigCatalogo.plataformas).map { it.id }.toMutableList()
        val i = actuales.indexOf(p.id)
        if (i > 0) {
            actuales[i] = actuales[i - 1]
            actuales[i - 1] = p.id
            plataformas.guardar(actuales)
        }
    }

    /** Ajustes › Catálogo: si se ocultan las películas sin estreno digital y los géneros elegidos. */
    val catalogo: StateFlow<com.nuvio.tv.balootv.catalogo.AjustesCatalogo> = almacenAvanzado.ajustes

    fun alternarTecladoAndroid() = viewModelScope.launch { almacenAvanzado.alternarTecladoAndroid() }

    /** Ajustes › Catálogo › «Nota de IMDb en los carteles». */
    val notaEnCarteles: StateFlow<Boolean> = almacenAvanzado.notaEnCarteles

    fun alternarNotaEnCarteles() = viewModelScope.launch { almacenAvanzado.alternarNotaEnCarteles() }

    fun alternarSinEstreno() = viewModelScope.launch { almacenAvanzado.cambiar { it.copy(sinEstrenoDigital = !it.sinEstrenoDigital) } }

    fun alternarGenero(g: com.nuvio.tv.balootv.catalogo.Genero) = viewModelScope.launch {
        almacenAvanzado.cambiar { OpcionesCatalogo.alternar(it, g) }
    }

    /** Revoca el token en Trakt y borra la sesión. */
    fun desconectarTrakt(hecho: () -> Unit) = viewModelScope.launch {
        sesionTrakt.revokeAndLogout()
        hecho()
    }

    /** Vacía la caché (TMDB, imágenes): la próxima vez todo se pide de nuevo. */
    fun borrarCache(hecho: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        hecho()
    }
}
