package com.nuvio.tv.balootv.ui.ficha

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.ficha.ClienteReparto
import com.nuvio.tv.balootv.ficha.DisponibleEn
import com.nuvio.tv.balootv.ficha.Persona
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.fuentes.PrecargaFuentes
import com.nuvio.tv.balootv.inicio.SerieSinSeguir
import com.nuvio.tv.balootv.inicio.SeriesSinSeguir
import com.nuvio.tv.balootv.nota.FuenteNota
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.VueltaFoco
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.local.StreamLinkCacheDataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ExtrasFicha(
    val nota: Float? = null,
    val plataformas: List<Plataforma> = emptyList(),
    /** La fila «Dirección y reparto»; vacía mientras llega o si no hay nadie. */
    val reparto: List<Persona> = emptyList(),
)

/**
 * Lo que la ficha nueva añade a MetaDetailsViewModel: nota IMDb, "Disponible en", la fuente ya elegida y la dirección y
 * el reparto.
 */
@HiltViewModel
class FichaExtrasViewModel @Inject constructor(
    private val notas: FuenteNota,
    private val disponible: DisponibleEn,
    precarga: PrecargaFuentes,
    addons: com.nuvio.tv.domain.repository.AddonRepository,
    private val reparto: ClienteReparto,
    private val tmdb: TmdbService,
    private val cambioDeContenido: CambioDeContenido,
    guardado: androidx.lifecycle.SavedStateHandle,
    private val sinSeguir: SeriesSinSeguir,
    private val enlaces: StreamLinkCacheDataStore,
) : ViewModel() {

    private val _noSigue = MutableStateFlow<Int?>(null)
    /** El número de TMDB de la serie de la ficha si se ha dejado de seguir; null si no. */
    val noSigue: StateFlow<Int?> = _noSigue.asStateFlow()
    private var porSiSeSigue: Job? = null

    /** Lo que ha pasado al volver a seguirla. */
    val avisos = MutableSharedFlow<String>(extraBufferCapacity = 2)

    fun volverASeguir(nombre: String) {
        val numero = _noSigue.value ?: return
        viewModelScope.launch {
            val bien = sinSeguir.poner(SerieSinSeguir(numero, nombre), seguir = true)
            avisos.tryEmit(if (bien) Frases.acciones.laSiguesOtraVez(nombre) else Frases.acciones.noSeHaPodidoGuardar)
        }
    }

    /** Sin ninguna fuente que pueda dar enlaces (edición pública recién instalada, o todas quitadas). */
    val sinFuentes: StateFlow<Boolean> = addons.getInstalledAddons()
        .map { com.nuvio.tv.balootv.fuentes.GestorFuentes.sinFuentes(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _estado = MutableStateFlow(ExtrasFicha())
    val estado: StateFlow<ExtrasFicha> = _estado.asStateFlow()

    /** Clave `tipo|videoId|temporada|episodio` → línea de la fuente que arrancaría Reproducir. */
    val lineaElegida: StateFlow<Map<String, com.nuvio.tv.balootv.fuentes.Formato>> = precarga.lineaElegida

    /** Misma clave → por qué Reproducir no arrancaría solo. */
    val motivos: StateFlow<Map<String, com.nuvio.tv.balootv.fuentes.Motivo>> = precarga.motivos

    /** Si lo que pondría el botón grande tiene un enlace elegido a mano la vez anterior, que es con el que sigue. */
    fun conElegido(tipo: String, videoId: String): Flow<Boolean> =
        cambioDeContenido.aplicado.filterNotNull().flatMapLatest { enlaces.elegido("${tipo.lowercase()}|$videoId", it.contenido) }.map { it != null }

    /** Lo que se pulsó para salir de la ficha, para devolverle el foco al volver. */
    val vuelta = VueltaFoco(guardado)

    private var cargado: String? = null
    /** Lo que depende del idioma del contenido: sigue pendiente de él mientras la ficha enseñe este título. */
    private var porContenido: Job? = null

    fun cargar(id: String, tipo: String, imdbId: String? = null) {
        if (cargado == "$tipo|$id") return
        cargado = "$tipo|$id"
        _estado.value = ExtrasFicha()
        val esSerie = tipo == "series" || tipo == "tv"
        porSiSeSigue?.cancel()
        _noSigue.value = null
        if (esSerie) porSiSeSigue = viewModelScope.launch {
            sinSeguir.numeros.collectLatest { suyas -> _noSigue.value = if (suyas.isEmpty()) null else sinSeguir.numeroDe(id, imdbId)?.takeIf { it in suyas } }
        }
        porContenido?.cancel()
        porContenido = viewModelScope.launch {
            cambioDeContenido.region.collectLatest { contenido ->
                // Con el alcance de esta vuelta, para que al cambiar se corten.
                coroutineScope {
                    // Aparte de la cabecera, que no espera a esto: llega mientras se lee la sinopsis y la fila está abajo del todo.
                    launch {
                        val tmdbId = runCatching { tmdb.ensureTmdbId(id, tipo, fallbackImdbId = imdbId) }.getOrNull()?.toIntOrNull()
                            ?: return@launch
                        // Si al cambiar de idioma no contesta, se quedan los que había: son las mismas personas.
                        val personas = reparto.deTitulo(tmdbId, esSerie) ?: return@launch
                        ensureActive()
                        _estado.update { it.copy(reparto = personas) }
                    }
                    launch {
                        val plataformas = disponible.en(contenido).de(id, esSerie)
                        // Lo que llega tarde es del idioma de antes, o de otro título.
                        ensureActive()
                        _estado.update { it.copy(plataformas = plataformas) }
                    }
                }
            }
        }
        viewModelScope.launch {
            val nota = notas.de(id, tipo)
            _estado.update { it.copy(nota = nota) }
        }
    }
}
