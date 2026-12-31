package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.carteles.BuscadorDeEjemplos
import com.nuvio.tv.balootv.carteles.CartelesEnUso
import com.nuvio.tv.balootv.carteles.MuestraCarteles
import com.nuvio.tv.balootv.carteles.CartelesGuardados
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.Fila
import com.nuvio.tv.balootv.catalogo.FilasElegidas
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.cuenta.ClaveServicio
import com.nuvio.tv.balootv.cuenta.CuentaServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.cuenta.VinculoTrakt
import com.nuvio.tv.balootv.cuenta.VinculoTorbox
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.AlmacenIdioma
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.SerieSinSeguir
import com.nuvio.tv.balootv.inicio.SeriesSinSeguir
import com.nuvio.tv.balootv.nota.ClaveMdblist
import com.nuvio.tv.balootv.nota.ClienteMdblist
import com.nuvio.tv.balootv.nota.PasoClave
import com.nuvio.tv.balootv.nota.PedirClaveMdblist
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Lo elegido en Ajustes › Catálogo y en Plataformas con los datos de ahora: siempre las tres cosas de la misma [region]. */
data class CatalogoElegido(val contenido: IdiomaContenido, val region: RegionContenido, val plataformas: List<Plataforma>, val ajustes: AjustesCatalogo)

/** Lo que Ajustes lee del almacén de BalooTV, junto. */
private data class Guardados(
    val elegido: CatalogoElegido,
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
    private val gestorFuentes: GestorFuentes,
    private val listaNegra: com.nuvio.tv.balootv.fuentes.AlmacenListaNegra,
    private val buscadorDeEjemplos: BuscadorDeEjemplos,
    private val claveMdblist: ClaveMdblist,
    private val idioma: AlmacenIdioma,
    cambioDeContenido: com.nuvio.tv.balootv.fuentes.CambioDeContenido,
    private val sinSeguir: SeriesSinSeguir,
) : ViewModel() {

    /** Las series que se han dejado de seguir (Catálogo › «Series que no sigues»), la última primero. */
    val seriesSinSeguir: StateFlow<List<SerieSinSeguir>> = sinSeguir.series.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** [hecho] recibe si se ha podido guardar. */
    fun volverASeguir(serie: SerieSinSeguir, hecho: (Boolean) -> Unit) = viewModelScope.launch { hecho(sinSeguir.poner(serie, seguir = true)) }

    /** Cómo está la cuenta de cada servicio activo; null mientras se comprueba. */
    private val estados = MutableStateFlow<Map<Servicio, EstadoServicio?>>(emptyMap())
    private val http = OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
    private val vinculador = Vinculador(viewModelScope, vinculo, http, claveServicio::poner)

    /** La vinculación de otra cuenta o servicio en curso; null si no se está vinculando. */
    val vinculacion: StateFlow<Vinculacion?> = vinculador.estado

    /** Los addons instalados y de qué fuente pegada sale cada uno, para contar las fuentes (una por fuente, no por servicio). */
    private val instalados = combine(addons.getInstalledAddons(), gestorFuentes.fuentesEnUso, ::Pair)
        .stateIn(viewModelScope, SharingStarted.Eagerly, Pair(emptyList(), emptyList()))

    /** Las filas elegidas (Catálogo), qué se oculta (avanzada) y las plataformas, y otra vez al cambiar el idioma del contenido. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val catalogo: StateFlow<CatalogoElegido> = cambioDeContenido.aplicado.filterNotNull().flatMapLatest { c ->
        combine(plataformas.leidas(c.region), almacenAvanzado.leidosDe(c.region)) { p, a -> CatalogoElegido(c.contenido, c.region, p, a) }
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        PreferenciasAparato.region.let { CatalogoElegido(PreferenciasAparato.contenido, it, plataformas.activas(it), almacenAvanzado.actuales()) },
    )

    val entrada: StateFlow<EntradaAjustes?> = combine(combine(reproductor.playerSettings, almacenAvanzado.difuminarSinVer, ::Pair), combine(trakt.state, simkl.usuario, simkl.caducada, ::Triple), combine(claveServicio.servicios, estados, ::Pair), combine(catalogo, almacenAvanzado.tecladoAndroid, almacenAvanzado.calidadAutomatica, almacenAvanzado.audioAnime, ::Guardados), combine(instalados, idioma.aplicacion, ::Pair)) { (p, difuminar), (t, usuarioSimkl, simklCaducada), (servicios, estado), (elegido, teclado, calidad, audioAnime), (deFuera, idiomaAplicacion) ->
        val (ad, fuentes) = deFuera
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
            plataformasActivas = elegido.plataformas.size,
            fuentesEnUso = ResumenAddons.fuentesEnUso(ad, fuentes),
            servicioIncluido = com.nuvio.tv.balootv.fuentes.ServicioIncluido.hay(fuentes, ad),
            fuentesSubtitulos = ad.count(GestorFuentes::deSubtitulos),
            sinEstrenoDigital = elegido.ajustes.sinEstrenoDigital,
            ocultarVistos = elegido.ajustes.ocultarVistos,
            difuminarSinVer = difuminar,
            siguienteAutomatico = p.streamAutoPlayNextEpisodeEnabled,
            version = BuildConfig.VERSION_NAME,
            filasPeliculas = ConfigCatalogo.filas(Portada.PELICULAS, LocalDate.now(), elegido.ajustes, elegido.region).size,
            filasSeries = ConfigCatalogo.filas(Portada.SERIES, LocalDate.now(), elegido.ajustes, elegido.region).size,
            tecladoAndroid = teclado,
            calidad = calidad,
            audioAnime = audioAnime,
            idiomaAplicacion = idiomaAplicacion,
            idiomaContenido = elegido.contenido,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Plataformas con su estado (activa o no), en el orden elegido; las inactivas al final. */
    val plataformasConEstado: StateFlow<List<Pair<Plataforma, Boolean>>> = catalogo.map { c ->
        c.plataformas.map { it to true } + ConfigCatalogo.plataformas(c.region).filterNot { it in c.plataformas }.map { it to false }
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

    private val pedirClave = PedirClaveMdblist(viewModelScope, ClienteMdblist(http)::comprobar, claveMdblist::poner)

    /** La página para enviar la clave de MDBList desde el móvil; null si no está abierta. */
    val pasoClave: StateFlow<PasoClave?> = pedirClave.paso

    fun pedirClaveMdblist() = pedirClave.abrir()

    /** La clave escrita con el mando: [hecho] recibe por qué no vale, o null si ha quedado guardada. */
    fun escribirClaveMdblist(escrita: String, hecho: (com.nuvio.tv.balootv.textos.Escrito?) -> Unit) {
        claveEscrita = viewModelScope.launch { hecho(pedirClave.probar(escrita)) }
    }

    /** Al salir de la pantalla se deja: no se guarda una clave sin decirlo. */
    private var claveEscrita: Job? = null

    fun quitarClaveMdblist(hecho: () -> Unit) = viewModelScope.launch {
        claveMdblist.quitar()
        hecho()
    }

    fun cancelarVinculo() {
        vinculador.cancelar()
        pedirClave.cerrar()
        claveEscrita?.cancel()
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

    /** Los textos cambian solos al guardarse (`IdiomaEnUso`). Elegir por primera vez el que ya se leía también se guarda. */
    fun elegirIdiomaAplicacion(i: IdiomaAplicacion) = viewModelScope.launch {
        if (idioma.guardados.first().aplicacion != i.name) idioma.guardar(aplicacion = i.name)
    }

    /** Lo aplica `CambioDeContenido`. [puedeFaltar] se llama si las fuentes pueden no tener ese audio. Nada de esto va a Trakt ni a SIMKL. */
    fun elegirIdiomaContenido(c: IdiomaContenido, puedeFaltar: () -> Unit) = viewModelScope.launch {
        if (idioma.cambiarContenido(c, gestorFuentes.hayDeEnlaces())) puedeFaltar()
    }

    fun elegirTamano(t: TamanoSubtitulos) = viewModelScope.launch { reproductor.setSubtitleSize(t.valor) }

    fun elegirAltura(a: AlturaSubtitulos) = viewModelScope.launch { reproductor.setSubtitleVerticalOffset(a.valor) }

    /** Activa o desactiva una plataforma; nunca deja el catálogo sin ninguna. */
    fun alternarPlataforma(p: Plataforma) = viewModelScope.launch {
        plataformas.cambiar(catalogo.value.region) { actuales -> if (p.id in actuales) actuales - p.id else actuales + p.id }
    }

    /** Sube una plataforma activa un puesto (su logo gana a las de debajo). */
    fun subirPlataforma(p: Plataforma) = viewModelScope.launch {
        plataformas.cambiar(catalogo.value.region) { actuales ->
            val i = actuales.indexOf(p.id)
            if (i > 0) actuales.toMutableList().apply { set(i, actuales[i - 1]); set(i - 1, p.id) } else actuales
        }
    }

    fun alternarTecladoAndroid() = viewModelScope.launch { almacenAvanzado.alternarTecladoAndroid() }

    private val _muestra = MutableStateFlow<MuestraCarteles?>(null)
    /** Los títulos de muestra con que se ven los carteles en la vista previa; null mientras se buscan. */
    val muestraCarteles: StateFlow<MuestraCarteles?> = _muestra.asStateFlow()
    private var buscandoEjemplos: Job? = null

    init {
        // En otro idioma del contenido, los títulos de muestra son otros. Solo si ya se habían buscado.
        viewModelScope.launch { cambioDeContenido.region.drop(1).collect { if (buscandoEjemplos != null) prepararEjemplos() } }
    }

    private var enCarteles = false
    /** Si los títulos del Inicio de ejemplo ya se han pedido tras la última [prepararEjemplos]. */
    private var restoPedido = false

    /** Al abrir Catálogo, antes de entrar en Carteles: solo los del cartel grande, que cuando se llega ya suelen estar. */
    fun prepararEjemplos() {
        buscandoEjemplos?.cancel()
        restoPedido = false
        buscandoEjemplos = viewModelScope.launch {
            _muestra.value = buscadorDeEjemplos.delCartel()
            if (enCarteles) pedirResto()
        }
    }

    /** Se entra en Carteles o se sale: dentro se piden los demás títulos, los del Inicio de ejemplo, una vez. */
    fun enCarteles(si: Boolean) {
        enCarteles = si
        // Si aún se buscan los del cartel grande, los demás van detrás en ese mismo trabajo.
        if (si && !restoPedido && buscandoEjemplos?.isActive != true) buscandoEjemplos = viewModelScope.launch { pedirResto() }
    }

    private suspend fun pedirResto() {
        val antes = _muestra.value ?: return
        restoPedido = true
        _muestra.value = buscadorDeEjemplos.conElResto(antes)
    }

    /** Cambia algo de Ajustes › Catálogo › Carteles: se ve al momento y se guarda por detrás. */
    fun cambiarCarteles(cambio: (OpcionesCarteles) -> OpcionesCarteles) = cambiarDisenos { it.copy(actual = cambio(it.actual)) }

    /** Lo mismo cuando toca también a «Tus diseños». */
    fun cambiarDisenos(cambio: (CartelesGuardados) -> CartelesGuardados) {
        CartelesEnUso.guardados = cambio(CartelesEnUso.guardados)
        viewModelScope.launch { almacenAvanzado.cambiarCarteles(cambio) }
    }

    /** Se ve al momento y se guarda por detrás. */
    fun elegirTamanoDescripcion(t: com.nuvio.tv.balootv.ui.componentes.TamanoDescripcion) {
        com.nuvio.tv.balootv.ui.componentes.DescripcionEnUso.elegido = t
        viewModelScope.launch { almacenAvanzado.elegirTamanoDescripcion(t) }
    }

    /** Se ve al momento y se guarda por detrás. */
    fun elegirTamanoLetra(t: com.nuvio.tv.balootv.ui.componentes.TamanoLetra) {
        com.nuvio.tv.balootv.ui.componentes.LetraEnUso.tamano = t
        viewModelScope.launch { almacenAvanzado.elegirTamanoLetra(t) }
    }

    fun alternarDifuminarSinVer() = viewModelScope.launch { almacenAvanzado.alternarDifuminarSinVer() }

    fun ponerSiguienteAutomatico(si: Boolean) = viewModelScope.launch { reproductor.setStreamAutoPlayNextEpisodeEnabled(si) }

    fun alternarSinEstreno() = cambiarCatalogo { it.copy(sinEstrenoDigital = !it.sinEstrenoDigital) }

    fun alternarOcultarVistos() = cambiarCatalogo { it.copy(ocultarVistos = !it.ocultarVistos) }

    /** Cambia lo del contenido que se está viendo en la pantalla. */
    private fun cambiarCatalogo(cambio: (AjustesCatalogo) -> AjustesCatalogo) = catalogo.value.region.let { c ->
        viewModelScope.launch { almacenAvanzado.cambiar(c, cambio) }
    }

    /** Muestra u oculta una fila de [portada]; la última que queda no se oculta. */
    fun alternarFila(portada: Portada, id: String) = cambiarFilas(portada) { e, todas -> e.alternar(todas, id) }

    /** Sube (-1) o baja (+1) una fila de [portada] un puesto entre las que se ven en la lista ([aLaVista]). */
    fun moverFila(portada: Portada, id: String, paso: Int, aLaVista: List<String>) =
        cambiarFilas(portada) { e, todas -> e.mover(todas, id, paso, aLaVista) }

    fun restablecerFilas(portada: Portada) = cambiarFilas(portada) { _, _ -> FilasElegidas() }

    private fun cambiarFilas(portada: Portada, cambio: (FilasElegidas, todas: List<Fila>) -> FilasElegidas): Job {
        val todas = ConfigCatalogo.todas(portada, catalogo.value.region)
        return cambiarCatalogo { it.con(portada, cambio(it.de(portada), todas)) }
    }

    /** Revoca el token en Trakt y borra la sesión. */
    fun desconectarTrakt(hecho: () -> Unit) = viewModelScope.launch {
        sesionTrakt.revokeAndLogout()
        hecho()
    }

    /** Cuántos enlaces se han apartado a mano en el reproductor. */
    val enlacesApartados: StateFlow<Int> = listaNegra.cambios.map { com.nuvio.tv.balootv.fuentes.ListaNegraFuentes.cuantosApartados() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun olvidarApartados(hecho: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { listaNegra.olvidarApartadas() }
        hecho()
    }

    /** Vacía la caché (TMDB, imágenes): la próxima vez todo se pide de nuevo. */
    fun borrarCache(hecho: () -> Unit) = viewModelScope.launch {
        withContext(Dispatchers.IO) { context.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
        hecho()
    }
}
