package com.nuvio.tv.balootv.ui

import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ajustes.PlataformasActivas
import com.nuvio.tv.balootv.catalogo.CatalogoBalooTV
import com.nuvio.tv.balootv.catalogo.FilaPestana
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.nota.FuenteNota
import com.nuvio.tv.domain.model.CatalogRow
import com.nuvio.tv.domain.model.MetaPreview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import com.nuvio.tv.balootv.ui.cabecera.BuscadorLogo
import com.nuvio.tv.balootv.ui.cabecera.HuecoTitulo
import com.nuvio.tv.balootv.ui.cabecera.ImagenesDeLogo
import com.nuvio.tv.balootv.ui.cabecera.PrecargaLogos
import com.nuvio.tv.balootv.ui.cabecera.SeguimientoTitulo
import com.nuvio.tv.balootv.ui.cabecera.claveTitulo
import com.nuvio.tv.balootv.ui.acciones.DondeVisto
import com.nuvio.tv.balootv.ui.acciones.FilaDeIds
import com.nuvio.tv.balootv.ui.acciones.FocoTrasQuitar
import com.nuvio.tv.balootv.ui.acciones.QuitarVisto
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.balootv.ui.movimiento.AmortiguadorFoco

/** Lo que pinta una portada. */
data class EstadoPortada(
    val portada: Portada,
    val filas: List<CatalogRow> = emptyList(),
    /** Sube cada vez que se cargan las filas de nuevo (otra plataforma, otro orden), no al alargar una. */
    val tanda: Int = 0,
    val cargando: Boolean = true,
    val plataformas: List<Plataforma> = emptyList(),
    val plataforma: Plataforma? = null,
    val enfocado: MetaPreview? = null,
    val nota: Float? = null,
    /** El sitio del título en la cabecera: su logotipo, el nombre si no lo tiene o no llega, o vacío mientras se mira. */
    val hueco: HuecoTitulo = HuecoTitulo.Vacio,
    /** Fondo de la cabecera: cambia con la nota, no a cada paso, para no decodificar una imagen grande por cartel. */
    val fondo: String? = null,
) {
    /** El anime se pide sin plataformas: no tiene sentido filtrarlo por ellas. */
    val ofreceFiltro: Boolean get() = portada != Portada.ANIME
}

/**
 * Portada de Películas, Series o Anime: sus filas del catálogo de BalooTV (todas a la vez, sin vacías ni repetidos arriba),
 * el filtro por plataforma y la nota IMDb del título enfocado (tras 400 ms sin moverse, para no pedir
 * notas de cada cartel por el que se pasa). Al cambiar el idioma del contenido empieza de nuevo, con las filas y las
 * plataformas de ese.
 */
@HiltViewModel
class PortadaViewModel @Inject constructor(
    estadoGuardado: SavedStateHandle,
    private val catalogo: CatalogoBalooTV,
    private val notas: FuenteNota,
    private val plataformas: PlataformasActivas,
    private val avanzado: com.nuvio.tv.balootv.ajustes.AjustesAvanzados,
    logos: com.nuvio.tv.balootv.ficha.LogosDeTitulo,
    imagenes: ImagenesDeLogo,
    cambioDeContenido: CambioDeContenido,
) : ViewModel() {

    private val portada = runCatching { Portada.valueOf(estadoGuardado.get<String>("portada").orEmpty()) }.getOrDefault(Portada.PELICULAS)
    private val _estado = MutableStateFlow(EstadoPortada(portada, plataformas = plataformas.activas(PreferenciasAparato.region)))
    val estado: StateFlow<EstadoPortada> = _estado.asStateFlow()

    /** El cartel abierto, para devolverle el foco al volver de la ficha. */
    val vuelta = VueltaFoco()

    private var carga: Job? = null
    private var notaPedida: Job? = null

    /** Ajustes › Catálogo; las filas se piden cuando se ha leído y otra vez si cambia. */
    private var ajustes: com.nuvio.tv.balootv.catalogo.AjustesCatalogo? = null

    /** El idioma del contenido de todo lo que hay en la pestaña; null hasta que se lee el guardado. */
    private var contenido: RegionContenido? = null

    fun elegirPlataforma(p: Plataforma?) {
        if (p == _estado.value.plataforma) return
        enFilas = false
        _estado.update { it.copy(plataforma = p) }
        if (ajustes != null) cargar()
    }

    internal var amortiguador = AmortiguadorFoco()
    private val buscador = BuscadorLogo(logos, imagenes)
    private val precarga = PrecargaLogos(viewModelScope, buscador)
    private val seguimiento = SeguimientoTitulo(viewModelScope, buscador) { clave, hueco ->
        _estado.update { if (it.enfocado?.claveTitulo == clave) it.copy(hueco = hueco) else it }
    }

    /** La imagen del logotipo ya no está en memoria: se trae otra vez. Falso si no llega, y entonces sale el nombre. */
    suspend fun recuperarLogo(url: String): Boolean = seguimiento.recuperar(url)

    /** El foco está en el cartel [indice] de [items], la fila [catalogId]: se traen los logotipos de los cercanos. */
    fun cerca(catalogId: String, items: List<MetaPreview>, indice: Int) {
        val filas = _estado.value.filas
        val abajo = filas.indexOfFirst { it.catalogId == catalogId }.takeIf { it >= 0 }?.let { filas.getOrNull(it + 1) }
        precarga.parada(catalogId, items, indice, abajo?.items.orEmpty())
    }

    /** Si la pestaña está en pantalla. Una carga puede acabar con ella ya fuera: entonces no se trae nada por adelantado. */
    private var aLaVista = false

    /** Se sale de la pestaña (a una ficha, a otra). */
    fun alSalir() {
        aLaVista = false
        precarga.vaciar()
    }

    /** Con el foco aún arriba, los logotipos cercanos al primer título. Con el foco ya en un cartel manda el suyo. */
    private fun precargarPrimeros() {
        if (aLaVista && !enFilas) _estado.value.filas.firstOrNull()?.let { cerca(it.catalogId, it.items, 0) }
    }

    private var objetivo: String? = null

    /** Si el foco ha bajado ya a las filas desde la última vez que se eligió una plataforma. */
    private var enFilas = false

    /** El foco está en un cartel. */
    fun enfocar(item: MetaPreview) {
        enFilas = true
        ensenar(item)
    }

    /** La cabecera pasa a [item], con su logotipo si ya está: nunca con el del anterior. */
    private fun mostrar(item: MetaPreview, esperaLogo: Long) {
        seguimiento.mostrar(item, esperaLogo)
        _estado.update { it.copy(enfocado = item, hueco = seguimiento.hueco) }
    }

    private fun ensenar(item: MetaPreview) {
        if (item.claveTitulo == objetivo) {
            // El mismo título en otra plataforma: cambia su logo.
            _estado.update { if (it.enfocado?.claveTitulo == item.claveTitulo) it.copy(enfocado = item) else it }
            return
        }
        objetivo = item.claveTitulo
        // En ráfaga la cabecera espera a que se pare (AmortiguadorFoco); la primera vez cambia al momento.
        val espera = amortiguador.espera().takeIf { _estado.value.enfocado != null } ?: 0L
        notaPedida?.cancel()
        _estado.update { it.copy(nota = null) }
        if (espera == 0L) mostrar(item, SeguimientoTitulo.ESPERA_PEDIR_MS)
        notaPedida = viewModelScope.launch {
            if (espera > 0) {
                delay(espera)
                mostrar(item, 0)
            }
            delay(ESPERA_NOTA_MS - espera)
            val nota = notas.de(item.id, item.apiType)
            _estado.update { if (it.enfocado?.claveTitulo == item.claveTitulo) it.copy(nota = nota, fondo = item.background) else it }
        }
    }

    /** Las filas con lo que hace falta para seguirlas; [EstadoPortada.filas] es lo que pintan. */
    private var filas: List<FilaPestana> = emptyList()
    /**
     * La carga de más en curso: una sola a la vez en toda la pestaña, para que dos filas no añadan el mismo título. Se
     * cancela al volver a cargar la pestaña.
     */
    private var alargando: Job? = null
    private var completar: Job? = null
    /** La espera de lo visto en curso, y si ya se ha recargado por ella: una sola vez, en el arranque. */
    private var esperandoVistos: Job? = null
    private var repasada = false
    /** Cuándo falló la última vez cada fila al pedir más: no se reintenta antes de [ESPERA_REINTENTO_MS]. */
    private val fallos = HashMap<String, Long>()

    /** Lo marcado como visto con la pestaña en pantalla y que aquí ya no se enseña: por id y por id de IMDb. */
    private var recienVistas: Set<String> = emptySet()

    /** Las filas que se pintan: las cargadas sin lo recién visto. Una fila que se queda sin nada no sale. */
    private fun pintadas(sin: Set<String> = recienVistas): List<CatalogRow> =
        if (sin.isEmpty()) filas.map { it.fila }
        else filas.mapNotNull { f -> QuitarVisto.sin(f.fila.items, sin).let { if (it === f.fila.items) f.fila else if (it.isEmpty()) null else f.fila.copy(items = it) } }

    private fun idsDe(id: String) = QuitarVisto.ids(filas.flatMap { it.fila.items }, id)

    /**
     * Se ha marcado [id] como visto desde el menú, con el foco en la fila [fila]. Dice a dónde tiene que ir el foco antes de quitar
     * su cartel con [quitarVisto]; si aquí no se quita (el ajuste apagado, o una serie a la que le quedan episodios), se queda.
     */
    fun alMarcarVisto(id: String, esSerie: Boolean, terminada: Boolean, fila: String?): FocoTrasQuitar {
        if (!QuitarVisto.seQuita(DondeVisto.PESTANA, esSerie, terminada, ajustes?.ocultarVistos == true)) return FocoTrasQuitar.SeQueda
        porQuitar = porQuitar + idsDe(id)
        fun ids(l: List<CatalogRow>) = l.map { f -> FilaDeIds(f.catalogId, f.items.map { it.id }) }
        return QuitarVisto.destino(ids(_estado.value.filas), ids(pintadas(recienVistas + porQuitar)), fila, id)
    }

    /** Lo que [alMarcarVisto] ha dicho que se quita, a la espera de que el foco esté en otro cartel. */
    private var porQuitar: Set<String> = emptySet()

    /** Si queda algo por quitar: no, si la marca se ha deshecho antes de que el foco pasara. */
    val quedaPorQuitar: Boolean get() = porQuitar.isNotEmpty()

    /** Quita de las filas lo marcado. No se recarga nada ni cambia la tanda: los carteles de la derecha ocupan el sitio. */
    fun quitarVisto() {
        if (porQuitar.isEmpty()) return
        recienVistas = recienVistas + porQuitar
        porQuitar = emptySet()
        _estado.update { it.copy(filas = pintadas()) }
    }

    /** El servicio no ha aceptado la marca, o se ha marcado como no visto: su cartel vuelve a su sitio. */
    fun devolverVisto(id: String) {
        val suyos = idsDe(id)
        porQuitar = porQuitar - suyos
        if (recienVistas.none { it in suyos }) return
        recienVistas = recienVistas - suyos
        _estado.update { it.copy(filas = pintadas()) }
    }

    /** Las filas que tocaban el día de la última carga. */
    private var pedidas: List<String> = emptyList()

    /** Al volver a la pestaña: si ha empezado o acabado una temporada desde que se cargó, se carga otra vez. */
    fun alVolver() {
        aLaVista = true
        val a = ajustes ?: return
        if (catalogo.deHoy(portada, a, contenido) != pedidas) cargar() else precargarPrimeros()
    }

    /**
     * [completando]: se vuelve a cargar porque ya ha llegado algo que faltaba («Lo más visto» de la plataforma entero, o lo
     * visto por el usuario); si el foco ha bajado a las filas, no cambia nada.
     */
    private fun cargar(completando: Boolean = false) {
        val a = ajustes ?: return
        val c = contenido ?: return
        carga?.cancel()
        alargando?.cancel()
        completar?.takeIf { !completando }?.cancel()
        esperandoVistos?.cancel()
        fallos.clear()
        _estado.update { it.copy(cargando = true) }
        pedidas = catalogo.deHoy(portada, a, c)
        val plataforma = _estado.value.plataforma?.id
        val desde = SystemClock.elapsedRealtime()
        carga = viewModelScope.launch {
            val preparando = if (plataforma != null && !completando) catalogo.prepararMasVisto(portada, a, c) else null
            // Una carga cancelada (otra plataforma elegida) no escribe nada: si no, salía «sin títulos» hasta la nueva.
            val nuevas = try {
                catalogo.pestana(portada, plataforma, a, c)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emptyList()
            }
            // Llega tarde y ya se ha pedido otra cosa (otro idioma, otra plataforma): no vale.
            ensureActive()
            // Ha bajado a las filas mientras se completaban: no se le mueve nada bajo el foco.
            if (completando && enFilas) {
                _estado.update { it.copy(cargando = false) }
                return@launch
            }
            filas = nuevas
            // La carga nueva ya viene sin lo visto, o con ello si el ajuste se ha apagado: lo quitado a mano no se arrastra.
            recienVistas = emptySet()
            _estado.update { it.copy(filas = pintadas(), tanda = it.tanda + 1, cargando = false) }
            // Con el foco arriba (pestañas o plataformas) la cabecera enseña el primer título: sin esto quedaba
            // un hueco negro de media pantalla. Al cambiar de plataforma, el anterior puede no estar ya.
            _estado.value.filas.firstOrNull()?.items?.firstOrNull()?.let(::ensenar)
            precargarPrimeros()
            if (a.ocultarVistos) repasarVistos(nuevas.map { f -> f.fila })
            Log.i("BalooTV/Medida", "filas $portada ms=${SystemClock.elapsedRealtime() - desde}")
            // Lo más visto por plataforma, por detrás y con las filas ya puestas.
            if (plataforma == null) { if (!completando) catalogo.prepararMasVisto(portada, a, c) }
            else if (preparando?.isActive == true) seguir(preparando)
        }
    }

    /** Si las filas se cargaron antes de que llegara lo visto, se cargan otra vez, una sola y con el foco aún arriba. */
    private fun repasarVistos(puestas: List<CatalogRow>) {
        if (repasada || enFilas) return
        esperandoVistos = viewModelScope.launch {
            val llegaron = catalogo.esperarVistosEn(puestas)
            repasada = true
            if (llegaron && !enFilas) cargar(completando = true)
        }
    }

    /** La primera vez, «Lo más visto» de la plataforma sale a medias o no sale: al acabarse, se completa si nadie ha bajado a las filas. */
    private fun seguir(trabajo: Job) {
        completar = viewModelScope.launch {
            trabajo.join()
            if (!enFilas) cargar(completando = true)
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
            ensureActive()
            if (alargada == null) {
                fallos[catalogId] = System.currentTimeMillis()
                return@launch
            }
            filas = filas.map { if (it.fila.catalogId == catalogId) alargada else it }
            _estado.update { it.copy(filas = pintadas()) }
        }
    }

    /** Con otro idioma del contenido no vale nada de lo que hay: se queda como recién abierta, a la espera de cargar. */
    private fun vaciar(nuevo: RegionContenido) {
        listOf(carga, notaPedida, alargando, completar, esperandoVistos).forEach { it?.cancel() }
        precarga.vaciar()
        seguimiento.soltar()
        vuelta.cumplida()
        ajustes = null
        filas = emptyList()
        pedidas = emptyList()
        recienVistas = emptySet()
        porQuitar = emptySet()
        fallos.clear()
        objetivo = null
        enFilas = false
        _estado.update { EstadoPortada(portada, tanda = it.tanda, plataformas = plataformas.activas(nuevo)) }
    }

    /** Las plataformas que se ofrecen, tras leerlas o cambiarlas en Ajustes. Si la elegida ya no está, se quita. */
    private fun ponerPlataformas(activas: List<Plataforma>) {
        _estado.update { it.copy(plataformas = activas) }
        if (_estado.value.plataforma.let { it != null && it !in activas }) elegirPlataforma(null)
    }

    // Al final a propósito: si los ajustes ya están leídos, [cargar] corre aquí mismo y necesita todo lo de arriba creado.
    init {
        viewModelScope.launch {
            cambioDeContenido.region.collectLatest { c ->
                if (contenido != null && contenido != c) vaciar(c)
                contenido = c
                coroutineScope {
                    launch { plataformas.leidas(c).collect(::ponerPlataformas) }
                    // Solo lo de esta pestaña; y con una pausa corta tras la primera vez: al ordenar las filas en Ajustes llega un
                    // cambio por pulsación, y basta con cargar cuando se para.
                    avanzado.leidosDe(c).distinctUntilChangedBy { Triple(it.sinEstrenoDigital, it.ocultarVistos, it.de(portada)) }.collectLatest { a ->
                        if (ajustes != null) delay(ESPERA_AJUSTES_MS)
                        ajustes = a
                        cargar()
                    }
                }
            }
        }
    }

    private companion object {
        const val ESPERA_NOTA_MS = 400L
        const val ESPERA_REINTENTO_MS = 10_000L
        const val ESPERA_AJUSTES_MS = 300L
    }
}
