package com.nuvio.tv.balootv.inicio

import android.content.Context
import android.util.Log
import com.nuvio.tv.balootv.catalogo.TituloEspanol
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.simkl.SeguidasSimkl
import com.nuvio.tv.balootv.simkl.SeriesSeguidasSimkl
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.core.util.parseEpisodeReleaseLocalDate
import com.nuvio.tv.core.tmdb.TmdbService
import com.nuvio.tv.data.remote.api.TraktApi
import com.nuvio.tv.data.remote.dto.trakt.TraktMasVistoDto
import com.nuvio.tv.data.repository.TraktAuthService
import com.nuvio.tv.domain.repository.MetaRepository
import com.nuvio.tv.domain.repository.WatchProgressRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import retrofit2.Response
import java.io.File
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Las filas de ideas del Inicio, las mismas peticiones que `RepositorioIdeas` del móvil: lo visto (`sync/watched`), las
 * recomendaciones de Trakt, lo más visto de la semana y del mes, «Porque viste» (`related` de las semillas del día) y las
 * series que siguen en emisión con su progreso y sus estrenos de TMDB. Se rehace una vez al día (el de Madrid en castellano, el del aparato en latino) y se guarda en
 * disco, un fichero por idioma del contenido: al abrir, se dibuja lo guardado y, si es de ayer, se pide de nuevo detrás.
 *
 * Sin cuenta, las mismas filas con lo visto en la tele y TMDB ([SinCuenta]); se rehace también cuando cambia lo
 * visto (su [SinCuenta.huella]), para que lo que se acaba de ver cuente al volver al Inicio.
 *
 * Si al rehacerlo falla la red (la tele recién encendida tarda unos segundos en tenerla), lo que sale queda marcado
 * como incompleto: no vale para todo el día, se vuelve a intentar solo y no pisa uno entero.
 */
@Singleton
class RepositorioInicio @Inject constructor(
    @ApplicationContext context: Context,
    trakt: TraktApi,
    auth: TraktAuthService,
    metas: MetaRepository,
    progreso: WatchProgressRepository,
    tmdb: TmdbService,
    private val cambioDeContenido: CambioDeContenido,
    sinSeguir: SeriesSinSeguir,
    deSimkl: SeriesSeguidasSimkl,
) {
    private val porContenido = RegionContenido.TODAS.associateWith { contenido ->
        lazy {
            InicioDeUnContenido(context, trakt, auth, metas, progreso, tmdb, contenido, { sinSeguir.numeros.first() }, deSimkl::ahora) { cambioDeContenido.aplicado.value?.region == contenido }
        }
    }

    /** El de [contenido], que se queda como está al cambiar a otro: al volver, si es de hoy, no se pide nada. */
    internal fun de(contenido: RegionContenido): InicioDeUnContenido = porContenido.getValue(contenido).value

    fun guardado(contenido: RegionContenido): StateFlow<InicioGuardado?> = de(contenido).guardado

    /** Mientras se lee o se rehace: con [guardado] a null (otra cuenta) no es que no haya nada, es que aún no se sabe. */
    fun ocupado(contenido: RegionContenido): StateFlow<Boolean> = de(contenido).ocupado

    /**
     * Lee lo guardado de [contenido] y, si no hay, es de otro día o de otra cuenta de Trakt (se acaba de vincular o de
     * desconectar), lo rehace. Si Trakt falla, se queda lo que había.
     */
    suspend fun asegurar(contenido: RegionContenido) = de(contenido).asegurar()
}

/**
 * El Inicio en un idioma del contenido, con su fichero, su memoria, su día y su turno. Aparte uno de otro: lo que conteste
 * tarde, ya cambiado el idioma, acaba en el suyo. [enUso]: si es el de ahora; si no, no se reintenta solo.
 */
internal class InicioDeUnContenido(
    context: Context,
    private val trakt: TraktApi,
    private val auth: TraktAuthService,
    private val metas: MetaRepository,
    private val progreso: WatchProgressRepository,
    private val tmdb: TmdbService,
    private val region: RegionContenido,
    /** Los números de TMDB de las series que no se siguen. */
    private val sinSeguir: suspend () -> Set<Int>,
    /** Las que se siguen según SIMKL; null sin él. Con Trakt no se mira. */
    private val deSimkl: suspend () -> SeguidasSimkl?,
    private val enUso: () -> Boolean,
) {
    private val fichas: FuenteFichas = ClienteTmdbInicio.deLaApp(context).en(region)
    private val fichero = File(context.filesDir, region.fichero("balootv_inicio.json"))
    private val json = Json { ignoreUnknownKeys = true }
    private val cerrojo = Mutex()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Alguna petición del Inicio que se está rehaciendo falló (no es que no hubiera nada). Solo se toca con el cerrojo. */
    @Volatile private var falloRed = false
    /** Cuándo quedó a medias el último intento, y cuántos van seguidos. */
    private var ultimoFallo: Instant? = null
    private var fallosSeguidos = 0
    private var reintento: Job? = null

    private val _guardado = MutableStateFlow<InicioGuardado?>(null)
    val guardado: StateFlow<InicioGuardado?> = _guardado.asStateFlow()

    private val _ocupado = MutableStateFlow(false)
    val ocupado: StateFlow<Boolean> = _ocupado.asStateFlow()

    suspend fun asegurar() {
        val aMedias = cerrojo.withLock {
            _ocupado.value = true
            try { asegurarConCerrojo() } finally { _ocupado.value = false }
        }
        if (aMedias) reintentarLuego()
    }

    /** Vuelve a intentarlo solo al rato, unas pocas veces seguidas: después, al volver al Inicio. */
    private fun reintentarLuego() {
        if (reintento?.isActive == true || fallosSeguidos > Ideas.REINTENTOS_SOLOS) return
        reintento = ambito.launch {
            delay(Ideas.ESPERA_REINTENTO_MS)
            if (enUso()) asegurar()
        }
    }

    /** Devuelve si quedó a medias (falló la red y hay que volver a intentarlo). */
    private suspend fun asegurarConCerrojo(): Boolean {
        val cuenta = auth.getCurrentAuthState().takeIf { it.isAuthenticated }?.let { it.userSlug ?: it.username.orEmpty() }
        // Lo de otra cuenta (o de antes de conectar o desconectar Trakt) no se enseña mientras se rehace: se mira
        // antes de publicar lo leído del disco y antes de leer lo visto, que puede tardar unos segundos.
        if (_guardado.value?.cuenta != cuenta) _guardado.value = null
        if (_guardado.value == null) {
            _guardado.value = leer()?.takeIf { it.version == InicioGuardado.VERSION && it.cuenta == cuenta }?.also(::resumir)
        }
        val locales = if (cuenta == null) vistosEnLaTele() else null
        val seguidas = if (cuenta == null) deSimkl() else null
        val huella = locales?.let { SinCuenta.huella(it, seguidas) }
        val vigente = _guardado.value?.takeIf { it.cuenta == cuenta && it.huella == huella }
        val ahora = Instant.now()
        if (!Ideas.hayQueRehacer(ahora, vigente?.refrescadaEn?.let(Instant::ofEpochMilli), vigente?.incompleta == true, ultimoFallo, region.zona)) return false
        falloRed = false
        val nuevo = runCatching { if (locales == null) rehacer(cuenta) else rehacerSinCuenta(locales, seguidas) }
            .onFailure { Log.w(TAG, "No se pudo rehacer el Inicio", it) }.getOrNull()
        if (nuevo == null || nuevo.incompleta) {
            ultimoFallo = ahora
            fallosSeguidos++
            Log.i(TAG, "Inicio a medias (sin red o sin respuesta): se volverá a intentar")
        } else {
            ultimoFallo = null
            fallosSeguidos = 0
        }
        // Uno a medias no pisa uno entero de la misma cuenta, aunque sea de ayer: se sigue viendo el de ayer.
        val actual = _guardado.value
        if (nuevo == null || (nuevo.incompleta && actual != null && actual.cuenta == cuenta && !actual.incompleta)) return true
        _guardado.value = nuevo
        resumir(nuevo)
        escribir(nuevo)
        return nuevo.incompleta
    }

    /** En el registro, de qué salen las filas: para saber, sin abrir la app, por qué falta una. */
    private fun resumir(g: InicioGuardado) {
        val hoy = LocalDate.now(region.zona)
        val e = g.entrada
        val siguientes = g.series.mapNotNull { s ->
            val t = s.ultimaTemporadaVista + 1
            s.estrenos[t]?.let { "${s.titulo.titulo} T$t $it" }
        }
        Log.i(TAG, "Inicio del ${Instant.ofEpochMilli(g.refrescadaEn).atZone(region.zona).toLocalDate()} " +
            "(${if (g.cuenta == null) "sin cuenta" else "con Trakt"}${if (g.incompleta) ", a medias" else ""}): para ti ${e.paraTi.size}, " +
            "porque viste ${e.porqueViste.map { it.titulo.titulo to it.relacionados.size }}, semana ${e.estaSemana.size}, " +
            "mes ${e.esteMes.size}, imprescindibles ${e.imprescindibles.size}, vistos ${e.vistos.size}; ${g.series.size} series en emisión, siguiente temporada con fecha: " +
            "$siguientes; temporada nueva hoy: ${TemporadaNueva.calcular(g.series, hoy).map { it.titulo.titulo }}; " +
            "episodios de esta semana: ${EpisodiosSemana.calcular(g.series, hoy).map { "${it.titulo.titulo} T${it.proximo.temporada} E${it.proximo.episodio} ${it.proximo.fecha}" }}")
    }

    /** Con la cuenta de Trakt [cuenta]. Si lo más visto de Trakt falla o sale vacío, el de TMDB. */
    private suspend fun rehacer(cuenta: String?): InicioGuardado? = coroutineScope {
        val hoy = LocalDate.now(region.zona)
        val peliculasVistas = async {
            if (cuenta == null) emptyList() else paginas { a, p -> trakt.getWatched(a, "movies", page = p, limit = POR_PAGINA) }
        }
        val seriesVistas = async {
            if (cuenta == null) emptyList() else paginas { a, p -> trakt.getWatchedShows(a, "full,noseasons", page = p, limit = POR_PAGINA) }
        }
        // Las abandonadas en Trakt no estrenan nada. Si no contesta, salen como antes y se vuelve a intentar.
        val abandonadas = async {
            if (cuenta == null) emptySet() else paginas { a, p -> trakt.getHiddenItems(a, "dropped", type = "show", page = p, limit = POR_PAGINA) }
                .oFallo().mapNotNullTo(HashSet()) { it.show?.ids?.trakt }
        }
        val recomendadasPeliculas = async {
            if (cuenta == null) emptyList() else conCuenta { trakt.getRecommendedMovies(it) }.oFallo().mapNotNull(DeTrakt::pelicula)
        }
        val recomendadasSeries = async {
            if (cuenta == null) emptyList() else conCuenta { trakt.getRecommendedShows(it) }.oFallo().mapNotNull(DeTrakt::serie)
        }
        val semana = async { SinCuenta.masVisto({ masVisto("weekly") }, ::semanaTmdb) }
        val mes = async { SinCuenta.masVisto({ masVisto("monthly") }, ::mesTmdb) }

        val pv = peliculasVistas.await() ?: return@coroutineScope null
        val sv = seriesVistas.await() ?: return@coroutineScope null
        val vistasP = pv.mapNotNull { v -> DeTrakt.pelicula(v.movie)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val vistasS = sv.mapNotNull { v -> DeTrakt.serie(v.show)?.let { t -> DeTrakt.instante(v.lastWatchedAt)?.let { VistoFechado(t, it) } } }
        val porqueViste = Semillas.elegir(vistasP, vistasS, hoy, zona = region.zona).map { s -> async { Semilla(s, relacionados(s)) } }
        val sinVer = abandonadas.await()
        val estrenos = sv.filter { DeTrakt.puedeEstrenar(it.show) && DeTrakt.seSigue(it, sinVer) }.mapNotNull { DeTrakt.serie(it.show) }
            .map { s -> async { estrenosDe(s) } }

        val minima = EntradaIdeas(
            paraTi = Ideas.ordenDelDia(recomendadasPeliculas.await() + recomendadasSeries.await(), hoy),
            porqueViste = porqueViste.awaitAll(),
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = (vistasP + vistasS).map { Marca(it.titulo.tipo, it.titulo.ids) },
            enLista = emptyList(),
        )
        cerrar(minima, estrenos.awaitAll().filterNotNull(), hoy, cuenta, null)
    }

    /**
     * Sin cuenta: lo visto en la tele ([locales], el último primero) pasado a TMDB, las semillas y «Para ti» con las
     * recomendaciones de TMDB, la temporada nueva con las fichas de TMDB de las series vistas hace poco, lo más visto
     * de Trakt (llamadas públicas; si fallan, de TMDB) e «Imprescindibles» de TMDB. Si TMDB no da ninguna lista, no se guarda (se queda lo que había).
     */
    private suspend fun rehacerSinCuenta(locales: List<VistoLocal>, seguidas: SeguidasSimkl?): InicioGuardado? = coroutineScope {
        val hoy = LocalDate.now(region.zona)
        // Lo más visto, de Trakt también sin cuenta: son llamadas públicas.
        val semana = async { SinCuenta.masVisto({ masVisto("weekly") }, ::semanaTmdb) }
        val mes = async { SinCuenta.masVisto({ masVisto("monthly") }, ::mesTmdb) }
        val imprescindibles = async { imprescindiblesTmdb() }

        val resueltos = locales.take(SinCuenta.A_RESOLVER).map { v -> async { enTmdb(v)?.let { v to it } } }.awaitAll().filterNotNull()
        // Con cosas vistas y ninguna reconocida en TMDB, es que TMDB no contestó.
        if (locales.isNotEmpty() && resueltos.isEmpty()) falloRed = true
        val vistas = resueltos.map { (v, t) -> VistoFechado(t, v.vistoEn) }
        val semillas = Semillas.elegir(
            vistas.filter { it.titulo.tipo == Tipo.PELICULA }, vistas.filter { it.titulo.tipo == Tipo.SERIE }, hoy, Ids::tmdb, region.zona,
        )
        val deSemillas = semillas.map { s -> async { s to recomendaciones(s) } }
        val deFuentes = SinCuenta.fuentesParaTi(vistas, semillas).map { t -> async { recomendaciones(t) } }
        val series = resueltos.filter { (v, t) -> v.tipo == Tipo.SERIE && v.ultimaTemporada > 0 && SinCuenta.seSigue(v, t.ids, seguidas) }
        val estrenos = SinCuenta.aMirar(series, sinSeguir()) { (_, t) -> t.ids.tmdb }
            .map { (v, t) -> async { estrenosDe(t, v.ultimaTemporada) } }

        val porqueViste = deSemillas.awaitAll()
        if (semana.await().isEmpty() && mes.await().isEmpty() && imprescindibles.await().isEmpty()) return@coroutineScope null
        val vistos = resueltos.map { (_, t) -> Marca(t.tipo, Ids(t.ids.tmdb)) } +
            locales.mapNotNull { v -> SinCuenta.tmdbDe(v.id)?.let { Marca(v.tipo, Ids(it)) } }
        val minima = EntradaIdeas(
            paraTi = SinCuenta.paraTi(deFuentes.awaitAll(), porqueViste.map { it.second }, hoy),
            porqueViste = porqueViste.map { (s, r) -> Semilla(s, r) },
            estaSemana = semana.await(),
            esteMes = mes.await(),
            vistos = vistos.distinct(),
            enLista = emptyList(),
            imprescindibles = imprescindibles.await(),
        )
        cerrar(minima, estrenos.awaitAll().filterNotNull(), hoy, null, SinCuenta.huella(locales, seguidas))
    }

    /** Lo común a los dos modos: nombres e imágenes de TMDB, y cuál es en la ficha cada temporada nueva y cada episodio de esta semana. */
    private suspend fun cerrar(
        minima: EntradaIdeas,
        conFicha: List<Pair<SerieEstrenos, Map<Int, Int>>>,
        hoy: LocalDate,
        cuenta: String?,
        huella: String?,
    ): InicioGuardado {
        val series = conFicha.map { it.first }
        val entrada = conFichas(minima)
        // Las fichas, a la vez y de tres en tres: una detrás de otra, diez series con el addon colgado eran cien segundos sin Inicio.
        val turno = Semaphore(FICHAS_A_LA_VEZ)
        // Lo que sale con todas y lo que sale sin las que no se siguen: al quitar una entra otra, y también hay que saber cuál es.
        val apartadas = sinSeguir()
        val listas = listOf(series, series.filterNot { it.titulo.ids.tmdb in apartadas }).distinct()
        val enLaFicha = coroutineScope {
            val temporadas = listas.flatMap { TemporadaNueva.calcular(it, hoy) }.distinctBy { InicioGuardado.claveTemporada(it.titulo, it.temporada) }.map { e ->
                async {
                    val recuento = conFicha.firstOrNull { it.first.titulo.clave == e.titulo.clave }?.second ?: return@async null
                    turno.withPermit { episodioDeLaFicha(e.titulo, recuento, e.temporada to 1, e.fecha) }?.let { InicioGuardado.claveTemporada(e.titulo, e.temporada) to it }
                }
            }
            // También los de ayer: el día de TMDB es el de donde se emite, y aquí puede ser hoy.
            val semana = listas.flatMap { EpisodiosSemana.calcular(it, hoy) + EpisodiosSemana.calcular(it, hoy.minusDays(1)) }.distinctBy(InicioGuardado::claveEpisodio).map { e ->
                async {
                    val recuento = conFicha.firstOrNull { it.first.titulo.clave == e.titulo.clave }?.second ?: return@async null
                    turno.withPermit { episodioDeLaFicha(e.titulo, recuento, e.proximo.temporada to e.proximo.episodio, e.proximo.fecha) }?.let { InicioGuardado.claveEpisodio(e) to it }
                }
            }
            (temporadas + semana).awaitAll().filterNotNull().toMap()
        }
        return InicioGuardado(System.currentTimeMillis(), InicioGuardado.VERSION, entrada, series, enLaFicha, cuenta, huella, incompleta = falloRed)
    }

    /** Lo visto en la tele (sin cuenta, el repositorio da lo guardado en local). Si no se puede leer, nada. */
    private suspend fun vistosEnLaTele(): List<VistoLocal> {
        val marcados = withTimeoutOrNull(5_000) { progreso.watchedItems.first() }.orEmpty()
        val enCurso = withTimeoutOrNull(5_000) { progreso.allProgress.first() }.orEmpty()
        return SinCuenta.vistos(marcados, enCurso)
    }

    /** El título visto con su id de TMDB (un `tt…` se traduce; `TmdbService` guarda la traducción en memoria). */
    private suspend fun enTmdb(v: VistoLocal): Titulo? {
        val imdb = SinCuenta.imdbDe(v.id)
        val id = SinCuenta.tmdbDe(v.id)
            ?: imdb?.let { runCatching { tmdb.ensureTmdbId(it, if (v.tipo == Tipo.PELICULA) "movie" else "tv") }.getOrNull()?.toIntOrNull() }
            ?: return null
        return Titulo.minimo(v.tipo, Ids(id, imdb), v.nombre, null)
    }

    private suspend fun recomendaciones(t: Titulo): List<Titulo> {
        val id = t.ids.tmdb ?: return emptyList()
        return lista("${t.tipo.tmdb}/$id/recommendations", t.tipo, votosMinimos = ListaTmdb.votosRecomendacion(t.tipo)).orEmpty()
    }

    /** Una lista de TMDB; si TMDB falla (null), queda apuntado para no dar el Inicio por bueno. */
    private suspend fun lista(ruta: String, tipo: Tipo, parametros: Map<String, String> = emptyMap(), votosMinimos: Int = 0): List<Titulo>? =
        fichas.lista(ruta, tipo, parametros, votosMinimos).also { if (it == null) falloRed = true }

    private fun <T> List<T>?.oFallo(): List<T> = this ?: emptyList<T>().also { falloRed = true }

    private suspend fun semanaTmdb(): List<Titulo> = coroutineScope {
        val p = async { lista("trending/movie/week", Tipo.PELICULA) }
        val s = async { lista("trending/tv/week", Tipo.SERIE) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /**
     * Solo si Trakt falla: TMDB no tiene lo más visto del mes, así que las películas populares en el país del contenido y las series
     * estrenadas hace poco.
     */
    private suspend fun mesTmdb(): List<Titulo> = coroutineScope {
        val hoy = LocalDate.now(region.zona)
        val p = async { lista("movie/popular", Tipo.PELICULA, mapOf("region" to region.pais)) }
        val s = async {
            lista(
                "discover/tv", Tipo.SERIE,
                mapOf(
                    "sort_by" to "popularity.desc", "first_air_date.gte" to hoy.minusDays(90).toString(),
                    "first_air_date.lte" to hoy.toString(), "vote_count.gte" to "50",
                ),
            )
        }
        SinCuenta.juntar(p.await(), s.await())
    }

    /** Lo mejor valorado con muchos votos (el `top_rated` de TMDB mete estrenos con cuatro votos). */
    private suspend fun imprescindiblesTmdb(): List<Titulo> = coroutineScope {
        val p = async { lista("discover/movie", Tipo.PELICULA, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "5000")) }
        val s = async { lista("discover/tv", Tipo.SERIE, mapOf("sort_by" to "vote_average.desc", "vote_count.gte" to "2000")) }
        SinCuenta.juntar(p.await(), s.await())
    }

    /**
     * Pone el nombre en el idioma del contenido y las imágenes de TMDB solo a lo que puede salir: lo que entra en las filas con
     * [MARGEN] de más por si Mi lista o Seguir viendo quitan algo, y los títulos de «Porque viste».
     */
    private suspend fun conFichas(e: EntradaIdeas): EntradaIdeas = coroutineScope {
        val visibles = Ideas.componer(e, FiltroIdeas.Todo, Ideas.MAXIMO_POR_FILA + MARGEN).flatMap { it.titulos } +
            e.porqueViste.map { it.titulo }
        val resueltos = visibles.distinctBy { it.clave }.map { t -> async { t.clave to conFicha(t) } }.awaitAll().toMap()
        val r: (Titulo) -> Titulo = { resueltos[it.clave] ?: it }
        e.copy(
            paraTi = e.paraTi.map(r),
            porqueViste = e.porqueViste.map { Semilla(r(it.titulo), it.relacionados.map(r)) },
            estaSemana = e.estaSemana.map(r),
            esteMes = e.esteMes.map(r),
            imprescindibles = e.imprescindibles.map(r),
        )
    }

    private suspend fun conFicha(t: Titulo): Titulo {
        val tmdb = t.ids.tmdb ?: return t
        val ficha = pedirFicha(t.tipo, tmdb) ?: return t
        return deFicha(t, ficha)
    }

    /** La ficha de TMDB. Si en latino faltaba algo y no se ha podido pedir en otro idioma, el Inicio no se da por bueno para todo el día. */
    private suspend fun pedirFicha(tipo: Tipo, id: Int): FichaTmdb? = fichas.ficha(tipo, id)?.also { if (!it.entera) falloRed = true }

    /** El título de TMDB con los ids de Trakt (TMDB no los da) y, si TMDB lo deja en japonés, el nombre de Trakt. */
    private fun deFicha(t: Titulo, ficha: FichaTmdb): Titulo {
        val nombre = ficha.titulo.titulo.ifBlank { t.titulo }
        return ficha.titulo.copy(ids = t.ids.copy(tmdb = ficha.titulo.ids.tmdb), titulo = TituloEspanol.elegir(nombre, t.titulo))
    }

    /** Sin cuenta: la serie vista hasta la temporada [ultima] (la de la tele) con sus estrenos de TMDB. */
    private suspend fun estrenosDe(s: Titulo, ultima: Int): Pair<SerieEstrenos, Map<Int, Int>>? {
        val ficha = s.ids.tmdb?.let { pedirFicha(Tipo.SERIE, it) } ?: return null
        return SerieEstrenos(deFicha(s, ficha), ultima, ficha.estrenos, ficha.proximo) to ficha.episodiosPorTemporada
    }

    /** La serie con sus estrenos de TMDB y, aparte, cuántos episodios tiene cada temporada allí. */
    private suspend fun estrenosDe(s: Titulo): Pair<SerieEstrenos, Map<Int, Int>>? {
        val progreso = conCuenta { trakt.getShowProgressWatched(it, s.ids.trakt.toString()) }
        val ficha = s.ids.tmdb?.let { pedirFicha(Tipo.SERIE, it) } ?: return null
        return SerieEstrenos(deFicha(s, ficha), DeTrakt.ultimaTemporadaVista(progreso), ficha.estrenos, ficha.proximo) to ficha.episodiosPorTemporada
    }

    /**
     * Cuál es en la ficha (Cinemeta) el episodio [deTmdb] de la serie [t], que para TMDB sale el [fecha], para nombrarlo como
     * la ficha y abrirla ahí ([EpisodioEnLaFicha]). Si Cinemeta no la tiene aún o no responde, null: se usa la de TMDB.
     */
    private suspend fun episodioDeLaFicha(t: Titulo, recuento: Map<Int, Int>, deTmdb: Pair<Int, Int>, fecha: LocalDate): EpisodioFicha? {
        val imdb = t.ids.imdb ?: return null
        val meta = withTimeoutOrNull(10_000) {
            metas.getMetaFromAllAddons("series", imdb).first { it !is NetworkResult.Loading }
        } as? NetworkResult.Success ?: return null
        val episodios = meta.data.videos.mapNotNull { v -> v.season?.let { s -> v.episode?.let { EpisodioFicha(s, it, parseEpisodeReleaseLocalDate(v.released)) } } }
        return EpisodioEnLaFicha.de(episodios, recuento, deTmdb, fecha)
    }

    private suspend fun relacionados(s: Titulo): List<Titulo> {
        val id = s.ids.trakt?.toString() ?: return emptyList()
        return when (s.tipo) {
            Tipo.PELICULA -> conCuenta { trakt.getMovieRelated(it, id, extended = "min") }.orEmpty().mapNotNull(DeTrakt::pelicula)
            Tipo.SERIE -> conCuenta { trakt.getShowRelated(it, id, extended = "min") }.orEmpty().mapNotNull(DeTrakt::serie)
        }
    }

    /** Lo más visto de [periodo] (`weekly` o `monthly`): películas y luego series, como en el móvil. */
    private suspend fun masVisto(periodo: String): List<Titulo> = coroutineScope {
        val p = async { publica { trakt.getMostWatched("movies", periodo) }.orEmpty().mapNotNull { m: TraktMasVistoDto -> DeTrakt.pelicula(m.movie) } }
        val s = async { publica { trakt.getMostWatched("shows", periodo) }.orEmpty().mapNotNull { m: TraktMasVistoDto -> DeTrakt.serie(m.show) } }
        p.await() + s.await()
    }

    private suspend fun <T> conCuenta(llamada: suspend (String) -> Response<T>): T? =
        auth.executeAuthorizedRequest(llamada)?.takeIf { it.isSuccessful }?.body()

    private suspend fun <T> publica(llamada: suspend () -> Response<T>): T? =
        auth.executePublicRequest(llamada)?.takeIf { it.isSuccessful }?.body()

    /** Todas las páginas de una lista de `sync/watched`; null si alguna falla (sin lo visto, las filas no valen). */
    private suspend fun <T> paginas(llamada: suspend (String, Int) -> Response<List<T>>): List<T>? {
        val todo = mutableListOf<T>()
        for (pagina in 1..MAXIMO_PAGINAS) {
            val r = auth.executeAuthorizedRequest { llamada(it, pagina) }?.takeIf { it.isSuccessful } ?: return null
            val items = r.body().orEmpty()
            todo += items
            val total = r.headers()["X-Pagination-Page-Count"]?.toIntOrNull()
            if (items.isEmpty() || total == null || pagina >= total) return todo
        }
        return todo
    }

    private suspend fun leer(): InicioGuardado? = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(InicioGuardado.serializer(), fichero.readText()) }.getOrNull()
    }

    private suspend fun escribir(g: InicioGuardado) = withContext(Dispatchers.IO) {
        runCatching {
            val temporal = File(fichero.parentFile, "${fichero.name}.tmp")
            temporal.writeText(json.encodeToString(InicioGuardado.serializer(), g))
            temporal.renameTo(fichero)
        }.onFailure { Log.w(TAG, "No se pudo guardar el Inicio", it) }
    }

    private companion object {
        const val TAG = "BalooInicio"
        const val POR_PAGINA = 250
        const val MAXIMO_PAGINAS = 20
        const val MARGEN = 6
        /** Fichas enteras de serie que se piden a la vez al cerrar el Inicio: son grandes para la memoria de la tele. */
        const val FICHAS_A_LA_VEZ = 3
    }
}
