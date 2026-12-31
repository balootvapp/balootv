package com.nuvio.tv.balootv.ui.acciones

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.inicio.SerieSinSeguir
import com.nuvio.tv.balootv.inicio.SeriesSinSeguir
import com.nuvio.tv.balootv.inicio.SinCuenta
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.ficha.TemporadaVista
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.core.tracking.LOCAL_LIBRARY_LIST_KEY
import com.nuvio.tv.data.repository.parseContentIds
import com.nuvio.tv.domain.model.LibraryEntryInput
import com.nuvio.tv.domain.model.LibrarySourceMode
import com.nuvio.tv.domain.model.ListMembershipChanges
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.repository.LibraryRepository
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeoutOrNull

/**
 * El menú de pulsación larga abierto: sobre qué título y qué se puede hacer con él. En una serie, [episodio] es el
 * que se marca como visto y [desmarcar], el último visto, el que se marca como no visto.
 */
data class MenuAbierto(
    val objetivo: ObjetivoAccion,
    val opciones: List<AccionTitulo>,
    val episodio: EpisodioObjetivo?,
    val desmarcar: Pair<Int, Int>? = null,
    /** En una serie, [episodio] es el último que le falta: al marcarlo queda vista entera. */
    val ultimo: Boolean = false,
    /** Con qué id se marca, el de la ficha: el del cartel es de TMDB y la ficha guarda lo visto con el de IMDb. */
    val id: String = objetivo.id,
    /** Los ids con los que consta visto lo que se desmarca. */
    val idsVistos: List<String> = listOf(id),
    /** La cuenta no ha dicho lo visto: en vez de marcarlo, que lo contaría dos veces, se vuelve a preguntar. */
    val enDuda: Boolean = false,
) {
    fun texto(accion: AccionTitulo) =
        if (enDuda && accion == AccionTitulo.MARCAR_VISTA) Frases.acciones.volverAMirarLoVisto
        else OpcionesTitulo.texto(accion, objetivo.esSerie, episodio?.let { it.temporada to it.episodio }, desmarcar)
}

/** Lo que el menú cambia en lo visto de un título. */
sealed interface CambioVisto {
    val objetivo: ObjetivoAccion

    /** Marcado como visto. [terminada]: una película, o una serie a la que ya no le queda ningún episodio. */
    data class Marcada(override val objetivo: ObjetivoAccion, val terminada: Boolean) : CambioVisto

    /** Marcado como no visto, o el servicio no ha aceptado la marca: su cartel vuelve a donde estaba. */
    data class Devuelta(override val objetivo: ObjetivoAccion) : CambioVisto
}

@HiltViewModel
class AccionesViewModel @Inject constructor(
    private val watchProgressRepository: WatchProgressRepository,
    private val libraryRepository: LibraryRepository,
    private val metaRepository: MetaRepository,
    private val sinSeguir: SeriesSinSeguir,
    private val tmdb: TmdbService,
) : ViewModel() {

    private val _menu = MutableStateFlow<MenuAbierto?>(null)
    val menu: StateFlow<MenuAbierto?> = _menu.asStateFlow()

    /** Avisos para el usuario (confirmaciones y errores). */
    val avisos = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Lo que se marca desde el menú, para la pantalla que lo tiene abierto: quita el cartel si ahí lo visto no se enseña. */
    val vistas = MutableSharedFlow<CambioVisto>(extraBufferCapacity = 8)

    /** Los títulos que se están marcando: hasta que la cuenta contesta no se vuelven a ofrecer. */
    private val marcando = HashSet<String>()
    private var abriendo: Job? = null

    fun abrir(objetivo: ObjetivoAccion) {
        if (objetivo.id in marcando) {
            avisos.tryEmit(Frases.ficha.mirandoLoVisto)
            return
        }
        abriendo?.cancel()
        abriendo = viewModelScope.launch {
            val aviso = launch {
                delay(AVISAR_TRAS_MS)
                avisos.tryEmit(Frases.ficha.mirandoLoVisto)
            }
            // Todo lo que se pregunta comparte la espera. En Seguir viendo ya se sabe qué episodio es, y quitar o ir a la ficha no esperan a la cuenta.
            val tope = launch { delay(if (objetivo.enSeguirViendo) TOPE_SEGUIR_VIENDO_MS else TOPE_MS) }
            val noSigue = async { tope.oAntes { objetivo.esSerie && sinSeguir.noSigue(objetivo.id, objetivo.imdb) } == true }
            val enMiLista = async {
                tope.oAntes {
                    sinFallo {
                        libraryRepository.isInLibrary(objetivo.id, objetivo.tipo).first() || libraryRepository.isInWatchlist(objetivo.id, objetivo.tipo).first()
                    } ?: false
                }
            }
            var episodio = objetivo.episodio
            var ultimo = false
            val ids = tope.oAntes { idsDe(objetivo) } ?: listOf(objetivo.id)
            val porId = if (objetivo.esSerie) ids.associateWith { id -> tope.oAntes { watchProgressRepository.episodiosVistos(id, esperar = objetivo.episodio == null) } } else emptyMap()
            val vistos = porId.values.flatMapTo(HashSet()) { it.orEmpty() }
            val pelicula = if (objetivo.esSerie) emptyMap() else ids.associateWith { id -> tope.oAntes { watchProgressRepository.peliculaVista(id) } }
            val peliculaVista = pelicula.values.any { it == true }
            // El episodio de una tarjeta de Seguir viendo se sabe cuál es, y no está visto.
            val enDuda = objetivo.episodio == null && !peliculaVista && (porId.values + pelicula.values).any { it == null }
            val vistoEntero = if (!objetivo.esSerie) {
                peliculaVista
            } else if (episodio != null || enDuda) {
                false
            } else {
                val (siguiente, conocido, elUltimo) = tope.oAntes { episodioQueToca(objetivo, ids.first(), vistos) } ?: Triple(null, false, false)
                episodio = siguiente
                ultimo = elUltimo
                // Sin poder saber los episodios no se dice que esté vista: se ofrece marcar y, si falla, se avisa.
                conocido && siguiente == null
            }
            val desmarcar = EpisodioQueToca.ultimoVisto(vistos)
            val algoVisto = if (objetivo.esSerie) desmarcar != null else peliculaVista
            val listaUnica = tope.oAntes { libraryRepository.sourceMode.first() == LibrarySourceMode.SIMKL } == true
            val opciones = OpcionesTitulo.de(SituacionTitulo(objetivo.enSeguirViendo, vistoEntero, algoVisto, enMiLista.await(), listaUnica, objetivo.enEstrenos, noSigue.await()))
            val idsVistos = if (objetivo.esSerie) porId.filterValues { desmarcar != null && it.orEmpty().contains(desmarcar) }.keys else pelicula.filterValues { it == true }.keys
            aviso.cancel()
            tope.cancel()
            _menu.value = MenuAbierto(objetivo, opciones, episodio, desmarcar, ultimo, ids.first(), idsVistos.toList(), enDuda)
        }
    }

    fun cerrar() {
        dejarDeAbrir()
        _menu.value = null
    }

    /** Se ha ido a otra pantalla: el menú que aún se estaba preparando no sale al volver. */
    fun dejarDeAbrir() {
        abriendo?.cancel()
    }

    fun marcarVista(menu: MenuAbierto) {
        cerrar()
        val objetivo = menu.objetivo
        if (menu.enDuda) return abrir(objetivo)
        // Sin saber el episodio no hay nada que marcar: se avisa y el cartel no se mueve.
        if (objetivo.esSerie && menu.episodio == null) {
            avisos.tryEmit(SIN_EPISODIO)
            return
        }
        // Antes de avisar al servicio: el cartel se va al momento y, si falla, vuelve.
        vistas.tryEmit(CambioVisto.Marcada(objetivo, terminada = !objetivo.esSerie || menu.ultimo))
        if (!marcando.add(objetivo.id)) return
        viewModelScope.launch {
            val ids = setOf(objetivo.id, menu.id)
            runCatching {
                if (!objetivo.esSerie) {
                    watchProgressRepository.applyOptimisticWatchedMovie(ids, add = true)
                    try {
                        watchProgressRepository.markAsCompletedBatch(listOf(progresoCompleto(objetivo, menu.id, null)))
                    } catch (e: Exception) {
                        watchProgressRepository.revertOptimisticWatchedMovie(ids, add = true)
                        throw e
                    }
                    avisos.tryEmit(Frases.acciones.marcadaVista(objetivo.nombre))
                } else {
                    val episodio = menu.episodio ?: error(SIN_EPISODIO)
                    watchProgressRepository.markAsCompletedBatch(listOf(progresoCompleto(objetivo, menu.id, episodio)))
                    avisos.tryEmit(Frases.acciones.episodioMarcadoVisto(objetivo.nombre, episodio.temporada, episodio.episodio))
                }
            }.onFailure {
                if (it is CancellationException) throw it
                vistas.tryEmit(CambioVisto.Devuelta(objetivo))
                avisos.tryEmit(Frases.acciones.noSeHaPodidoMarcarVista)
            }
            marcando -= objetivo.id
        }
    }

    fun desmarcarVista(menu: MenuAbierto) {
        cerrar()
        val objetivo = menu.objetivo
        if (!marcando.add(objetivo.id)) return
        vistas.tryEmit(CambioVisto.Devuelta(objetivo))
        viewModelScope.launch {
            val ids = setOf(objetivo.id, menu.id) + menu.idsVistos
            runCatching {
                if (!objetivo.esSerie) {
                    watchProgressRepository.applyOptimisticWatchedMovie(ids, add = false)
                    try {
                        menu.idsVistos.ifEmpty { listOf(menu.id) }.forEach { watchProgressRepository.removeFromHistory(it) }
                    } catch (e: Exception) {
                        watchProgressRepository.revertOptimisticWatchedMovie(ids, add = false)
                        throw e
                    }
                    avisos.tryEmit(Frases.acciones.marcadaNoVista(objetivo.nombre))
                } else {
                    val (temporada, episodio) = menu.desmarcar ?: error(Frases.acciones.noHayEpisodioVisto)
                    menu.idsVistos.ifEmpty { listOf(menu.id) }.forEach { watchProgressRepository.removeFromHistory(it, season = temporada, episode = episodio) }
                    avisos.tryEmit(Frases.acciones.episodioMarcadoNoVisto(objetivo.nombre, temporada, episodio))
                }
            }.onFailure {
                if (it is CancellationException) throw it
                avisos.tryEmit(Frases.acciones.noSeHaPodidoMarcarNoVista)
            }
            marcando -= objetivo.id
        }
    }

    /** Deja de seguir la serie ([seguir] falso) o vuelve a seguirla. Lo visto y Mi lista no cambian. */
    fun seguir(objetivo: ObjetivoAccion, seguir: Boolean) {
        cerrar()
        viewModelScope.launch {
            val numero = sinSeguir.numeroDe(objetivo.id, objetivo.imdb)
            avisos.tryEmit(
                when {
                    numero == null || !sinSeguir.poner(SerieSinSeguir(numero, objetivo.nombre), seguir) -> Frases.acciones.noSeHaPodidoGuardar
                    seguir -> Frases.acciones.laSiguesOtraVez(objetivo.nombre)
                    else -> Frases.acciones.yaNoLaSigues(objetivo.nombre)
                },
            )
        }
    }

    fun anadirALista(objetivo: ObjetivoAccion) {
        cerrar()
        viewModelScope.launch {
            runCatching { libraryRepository.toggleDefault(objetivo.comoEntrada()) }
                .onSuccess { avisos.tryEmit(Frases.acciones.anadida(objetivo.nombre)) }
                .onFailure { avisos.tryEmit(it.message ?: Frases.acciones.noSeHaPodidoAnadir) }
        }
    }

    /**
     * Lo quita de todas las listas en las que esté, que son las que junta Mi lista. Con Trakt conectado, lo guardado
     * en la tele no se toca: no se ve, y vuelve a verse tal cual si se desconecta Trakt.
     */
    fun quitarDeLista(objetivo: ObjetivoAccion) {
        cerrar()
        viewModelScope.launch {
            runCatching {
                val entrada = objetivo.comoEntrada()
                val conCuenta = libraryRepository.sourceMode.first() != LibrarySourceMode.LOCAL
                val listas = libraryRepository.getMembershipSnapshot(entrada).listMembership
                // Sin la clave local, applyMembershipChanges la daría por «fuera»: se deja como está.
                val quedan = listas.mapValues { (clave, esta) -> conCuenta && clave == LOCAL_LIBRARY_LIST_KEY && esta }
                val resultado = libraryRepository.applyMembershipChanges(entrada, ListMembershipChanges(quedan))
                check(!resultado.requiresRemovalConfirmation) { Frases.acciones.quitalaDesdeLaFicha }
            }
                .onSuccess { avisos.tryEmit(Frases.acciones.quitada(objetivo.nombre)) }
                .onFailure { avisos.tryEmit(it.message ?: Frases.acciones.noSeHaPodidoQuitar) }
        }
    }

    /**
     * Los ids con los que puede constar lo visto de un título, primero el de la ficha (IMDb si TMDB lo sabe), que es con el que se marca. Lo de
     * Seguir viendo ya lleva el suyo. Con Trakt basta el de la ficha, que él conoce el título por cualquiera.
     */
    private suspend fun idsDe(objetivo: ObjetivoAccion): List<String> {
        val numero = SinCuenta.tmdbDe(objetivo.id)
        if (objetivo.enSeguirViendo || numero == null) return listOf(objetivo.id)
        val imdb = objetivo.imdb?.takeIf { it.startsWith("tt") }
            ?: withTimeoutOrNull(ESPERA_ID_MS) { sinFallo { tmdb.tmdbToImdb(numero, objetivo.tipo) } }?.takeIf { it.startsWith("tt") }
            ?: return listOf(objetivo.id)
        return if (watchProgressRepository.hasActiveTrackingProgressProvider()) listOf(imdb) else listOf(imdb, objetivo.id)
    }

    /**
     * Lo que da [hacer], o null si falla o si antes se acaba esta espera. Lo preguntado sigue por su cuenta: si se cortara, una cuenta lenta
     * empezaría de cero cada vez que se abre el menú.
     */
    private suspend fun <T> Job.oAntes(hacer: suspend () -> T?): T? {
        val espera = this
        val respuesta = viewModelScope.async {
            try {
                hacer()
            } catch (e: Exception) {
                ensureActive()
                null
            }
        }
        return select {
            respuesta.onAwait { it }
            espera.onJoin { null }
        }
    }

    private suspend fun <T> sinFallo(hacer: suspend () -> T?): T? = try {
        hacer()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    /** El episodio sin ver que toca según el progreso, si se pudieron conocer los episodios y si es el último que falta. */
    private suspend fun episodioQueToca(objetivo: ObjetivoAccion, id: String, vistos: Set<Pair<Int, Int>>): Triple<EpisodioObjetivo?, Boolean, Boolean> {
        // De donde los saca la ficha: el primer addon con fichas puede no tener la serie, o no entender su id.
        val meta = withTimeoutOrNull(ESPERA_FICHA_MS) {
            sinFallo { metaRepository.getMetaFromAllAddons(objetivo.tipo, id).first { it is NetworkResult.Success || it is NetworkResult.Error } }
        } as? NetworkResult.Success ?: return Triple(null, false, false)
        // Solo lo emitido: marcar lo que aún no ha salido no es haberlo visto.
        val hoy = LocalDate.now()
        val videos = meta.data.videos.mapNotNull { it.season }.distinct().flatMap { TemporadaVista.emitidos(meta.data.videos, it, hoy) }
        if (videos.isEmpty()) return Triple(null, false, false)
        val episodios = videos.map { it.season!! to it.episode!! }
        val toca = EpisodioQueToca.de(episodios, vistos) ?: return Triple(null, true, false)
        val video = videos.first { it.season == toca.first && it.episode == toca.second }
        return Triple(EpisodioObjetivo(toca.first, toca.second, video.id, video.title), true, EpisodioQueToca.de(episodios, vistos + toca) == null)
    }

    private fun progresoCompleto(objetivo: ObjetivoAccion, id: String, episodio: EpisodioObjetivo?) = WatchProgress(
        contentId = id, contentType = objetivo.tipo, name = objetivo.nombre,
        poster = objetivo.poster, backdrop = objetivo.fondo, logo = objetivo.logo,
        videoId = episodio?.videoId ?: id, season = episodio?.temporada, episode = episodio?.episodio,
        episodeTitle = episodio?.titulo, position = 1L, duration = 1L,
        lastWatched = System.currentTimeMillis(), progressPercent = 100f, contenido = objetivo.contenido,
    )

    private companion object {
        val SIN_EPISODIO: String get() = Frases.acciones.noSeSabeQueEpisodio
        const val ESPERA_ID_MS = 3_000L
        const val ESPERA_FICHA_MS = 6_000L
        /** Lo que tarda el menú en salir, como mucho, con todo lo que pregunta. */
        const val TOPE_MS = 6_000L
        const val TOPE_SEGUIR_VIENDO_MS = 1_500L
        /** Si el menú tarda más, se dice por qué. */
        const val AVISAR_TRAS_MS = 700L
    }

    private fun ObjetivoAccion.comoEntrada(): LibraryEntryInput {
        val ids = parseContentIds(id)
        return LibraryEntryInput(
            itemId = id, itemType = tipo, title = nombre,
            year = Regex("(\\d{4})").find(releaseInfo.orEmpty())?.groupValues?.getOrNull(1)?.toIntOrNull(),
            traktId = ids.trakt, imdbId = ids.imdb, tmdbId = ids.tmdb,
            poster = poster, posterShape = PosterShape.POSTER, background = fondo, logo = logo,
            releaseInfo = releaseInfo, contenido = contenido,
        )
    }
}
