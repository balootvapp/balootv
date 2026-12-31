package com.nuvio.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.StrictMode
import coil3.ImageLoader
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import coil3.SingletonImageLoader
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.maxBitmapSize
import com.nuvio.tv.ui.screens.settings.MemoryBudget
import coil3.gif.GifDecoder
import coil3.gif.AnimatedImageDecoder
import coil3.svg.SvgDecoder
import coil3.request.crossfade
import coil3.request.allowHardware
import coil3.request.allowRgb565
import coil3.bitmapFactoryMaxParallelism

import okio.Path.Companion.toOkioPath
import com.nuvio.tv.core.image.StaleWhileRevalidateCacheStrategy
import com.nuvio.tv.core.network.IPv4FirstDns
import com.nuvio.tv.core.network.NoDelaySocketFactory
import com.nuvio.tv.data.local.ImagePerformancePreferences
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltAndroidApp
class NuvioApplication : Application(), SingletonImageLoader.Factory {

    @Inject lateinit var imagePerformancePreferences: ImagePerformancePreferences
    @Inject lateinit var instaladorFuentesPerezoso: dagger.Lazy<com.nuvio.tv.balootv.fuentes.InstaladorFuentes>
    private val instaladorFuentes: com.nuvio.tv.balootv.fuentes.InstaladorFuentes get() = instaladorFuentesPerezoso.get()
    @Inject lateinit var gestorFuentesPerezoso: dagger.Lazy<com.nuvio.tv.balootv.fuentes.GestorFuentes>
    private val gestorFuentes: com.nuvio.tv.balootv.fuentes.GestorFuentes get() = gestorFuentesPerezoso.get()
    @Inject lateinit var almacenFuentesPerezoso: dagger.Lazy<com.nuvio.tv.balootv.fuentes.AlmacenFuentes>
    private val almacenFuentes: com.nuvio.tv.balootv.fuentes.AlmacenFuentes get() = almacenFuentesPerezoso.get()
    @Inject lateinit var claveServicioPerezoso: dagger.Lazy<com.nuvio.tv.balootv.cuenta.ClaveServicio>
    private val claveServicio: com.nuvio.tv.balootv.cuenta.ClaveServicio get() = claveServicioPerezoso.get()
    @Inject lateinit var almacenListaNegraPerezoso: dagger.Lazy<com.nuvio.tv.balootv.fuentes.AlmacenListaNegra>
    private val almacenListaNegra: com.nuvio.tv.balootv.fuentes.AlmacenListaNegra get() = almacenListaNegraPerezoso.get()
    @Inject lateinit var copiaSeguridadPerezoso: dagger.Lazy<com.nuvio.tv.balootv.ajustes.CopiaSeguridad>
    private val copiaSeguridad: com.nuvio.tv.balootv.ajustes.CopiaSeguridad get() = copiaSeguridadPerezoso.get()
    @Inject lateinit var historialPerezoso: dagger.Lazy<com.nuvio.tv.balootv.historial.RepositorioHistorial>
    @Inject lateinit var bibliotecaPerezoso: dagger.Lazy<com.nuvio.tv.domain.repository.LibraryRepository>
    private val biblioteca: com.nuvio.tv.domain.repository.LibraryRepository get() = bibliotecaPerezoso.get()
    @Inject lateinit var almacenAvanzadoPerezoso: dagger.Lazy<com.nuvio.tv.balootv.ajustes.AlmacenAvanzado>
    private val almacenAvanzado: com.nuvio.tv.balootv.ajustes.AlmacenAvanzado get() = almacenAvanzadoPerezoso.get()
    @Inject lateinit var almacenIdiomaPerezoso: dagger.Lazy<com.nuvio.tv.balootv.idioma.AlmacenIdioma>
    private val almacenIdioma: com.nuvio.tv.balootv.idioma.AlmacenIdioma get() = almacenIdiomaPerezoso.get()
    @Inject lateinit var cambioDeContenidoPerezoso: dagger.Lazy<com.nuvio.tv.balootv.fuentes.CambioDeContenido>
    @Inject lateinit var notaImdbPerezoso: dagger.Lazy<com.nuvio.tv.balootv.nota.NotaImdb>
    private val notaImdb: com.nuvio.tv.balootv.nota.NotaImdb get() = notaImdbPerezoso.get()
    @Inject lateinit var claveMdblistPerezoso: dagger.Lazy<com.nuvio.tv.balootv.nota.ClaveMdblist>
    @Inject lateinit var tmdbPerezoso: dagger.Lazy<com.nuvio.tv.core.tmdb.TmdbService>
    @Inject lateinit var progresoPerezoso: dagger.Lazy<com.nuvio.tv.domain.repository.WatchProgressRepository>
    private val progreso: com.nuvio.tv.domain.repository.WatchProgressRepository get() = progresoPerezoso.get()
    @Inject lateinit var progresoLocalPerezoso: dagger.Lazy<com.nuvio.tv.data.local.WatchProgressPreferences>
    private val progresoLocal: com.nuvio.tv.data.local.WatchProgressPreferences get() = progresoLocalPerezoso.get()
    @Inject lateinit var seriesVistasPerezoso: dagger.Lazy<com.nuvio.tv.data.local.WatchedSeriesStateHolder>
    private val seriesVistas: com.nuvio.tv.data.local.WatchedSeriesStateHolder get() = seriesVistasPerezoso.get()
    @Inject lateinit var fuenteParesPerezoso: dagger.Lazy<com.nuvio.tv.balootv.ui.FuenteParesTmdb>
    private val fuentePares: com.nuvio.tv.balootv.ui.FuenteParesTmdb get() = fuenteParesPerezoso.get()
    @Inject lateinit var cuentaSimklPerezoso: dagger.Lazy<com.nuvio.tv.balootv.simkl.CuentaSimkl>
    private val cuentaSimkl: com.nuvio.tv.balootv.simkl.CuentaSimkl get() = cuentaSimklPerezoso.get()
    @Inject lateinit var sincronizacionSimklPerezoso: dagger.Lazy<com.nuvio.tv.balootv.simkl.SincronizacionSimkl>
    private val sincronizacionSimkl: com.nuvio.tv.balootv.simkl.SincronizacionSimkl get() = sincronizacionSimklPerezoso.get()
    @Inject lateinit var seguimientoExternoPerezoso: dagger.Lazy<com.nuvio.tv.core.player.ExternalPlaybackTracker>
    @Inject lateinit var perfilesPerezoso: dagger.Lazy<com.nuvio.tv.core.profile.ProfileManager>
    private val perfiles: com.nuvio.tv.core.profile.ProfileManager get() = perfilesPerezoso.get()

    // BalooTV: todo lo de arriba salvo imagePerformancePreferences se crea al usarlo, ya en el hilo de IO (dagger.Lazy),
    // y no al inyectar en onCreate del hilo principal: no retrasa el primer fotograma.

    companion object {
        /**
         * Shared cookie jar for CloudStream extension HTTP requests.
         * Accessible so the player's OkHttpClient can share cookies
         * obtained during scraping (e.g., session tokens needed for playback).
         */
        val extensionCookieJar: CookieJar = object : CookieJar {
            private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

            override fun loadForRequest(url: HttpUrl): List<Cookie> {
                val hostCookies = store[url.host] ?: return emptyList()
                synchronized(hostCookies) {
                    return hostCookies.filter { cookie ->
                        cookie.expiresAt > System.currentTimeMillis()
                    }
                }
            }

            override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
                val hostCookies = store.getOrPut(url.host) { mutableListOf() }
                synchronized(hostCookies) {
                    cookies.forEach { newCookie ->
                        hostCookies.removeAll { it.name == newCookie.name }
                        hostCookies.add(newCookie)
                    }
                }
            }
        }
    }

    @OptIn(kotlinx.coroutines.FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun onCreate() {
        // Before super.onCreate(): Hilt creates injected services there, and the budget is read once.
        MemoryBudget.init(this)
        // BalooTV: también antes, que ya los leen otros hilos.
        com.nuvio.tv.balootv.textos.Frases.preparar()
        super.onCreate()
        com.nuvio.tv.balootv.errores.RegistroFallos.instalar(this, BuildConfig.VERSION_NAME)
        // BalooTV: el idioma de la aplicación, si se ha elegido, antes de pintar nada (es una preferencia que se lee sin esperar).
        val idiomaElegido = getSharedPreferences(com.nuvio.tv.balootv.idioma.IdiomaEnUso.PREFERENCIAS, Context.MODE_PRIVATE)
        com.nuvio.tv.balootv.idioma.IdiomaEnUso.alArrancar(idiomaElegido)
        // BalooTV: hasta que se lea el idioma del contenido no se elige ningún enlace.
        com.nuvio.tv.balootv.fuentes.PreferenciasAparato.leyendoContenido()
        // BalooTV: las fuentes del usuario se instalan solas si faltan.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            // El idioma del contenido se lee a la vez que lo demás, para no retrasar nada. Si no se puede, castellano.
            val contenidoLeido = launch { cambioDeContenidoPerezoso.get().alAbrir { almacenIdioma.elegidos.first() } }
            // Medida (rama experimental): las marcas puestas por adb, antes que nada.
            runCatching { com.nuvio.tv.balootv.medida.FuenteCaida.leerMarcas(this@NuvioApplication) }
            // Lo que se sabe de cada fuente (salud), antes de que nadie pregunte a ninguna.
            runCatching { com.nuvio.tv.balootv.fuentes.SaludFuentes.cargar(this@NuvioApplication) }
            // Lo primero que pide la pantalla de carga, creado ya aquí y no en el hilo principal.
            perfilesPerezoso.get()
            gestorFuentesPerezoso.get()
            seguimientoExternoPerezoso.get()
            com.nuvio.tv.balootv.fuentes.CapacidadesAparato.detectar()
            // El idioma del contenido, antes que los enlaces descartados: el motor y las listas dependen de él.
            contenidoLeido.join()
            almacenListaNegra.cargar()
            // Prioridad de fondo (ARVIO): lo que nadie espera no compite con el hilo principal ni con el de dibujo.
            launch(com.nuvio.tv.balootv.rendimiento.PrioridadFondo) {
                runCatching { copiaSeguridad.vigilar() }
                    .onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("COPIA", "La copia de seguridad se ha parado", it) }
            }
            // Lo visto que hay guardado en la tele se borra al desvincular Trakt, se haga desde donde se haga.
            launch(com.nuvio.tv.balootv.rendimiento.PrioridadFondo) {
                runCatching { historialPerezoso.get().vigilarCuenta() }
                    .onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("HISTORIAL", "El borrado del historial al desvincular se ha parado", it) }
            }
            // Lo quitado del historial sin conexión se manda a Trakt al volver.
            launch(com.nuvio.tv.balootv.rendimiento.PrioridadFondo) {
                runCatching { historialPerezoso.get().vigilarRed() }
                    .onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("HISTORIAL", "Lo quitado sin conexión no se está mandando", it) }
            }
            runCatching { claveServicio.migrar() }
                .onFailure { android.util.Log.w("BalooTV/Servicios", "No se pudieron pasar las claves al formato nuevo", it) }
            // De qué servicio es cada addon instalado y en qué orden van: el motor lo mira al elegir.
            launch {
                runCatching {
                    kotlinx.coroutines.flow.combine(gestorFuentes.instaladas, gestorFuentes.fuentesEnUso, claveServicio.servicios) { a, f, s ->
                        com.nuvio.tv.balootv.fuentes.MapaServicios.de(a, f, s.orden)
                    }.collect { com.nuvio.tv.balootv.fuentes.ServiciosDeEnlaces.actual = it }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("SERVICIOS", "El mapa de servicios se ha parado", it) }
            }
            // Los nombres que el usuario puso a sus fuentes: las filas de enlaces y de subtítulos los miran al pintarse.
            launch {
                runCatching {
                    kotlinx.coroutines.flow.combine(gestorFuentes.instaladas, gestorFuentes.fuentesEnUso, gestorFuentes.nombres) { a, f, n ->
                        com.nuvio.tv.balootv.fuentes.NombresPropios.mapa(a, f, n)
                    }.collect { com.nuvio.tv.balootv.fuentes.NombresPropios.actual = it }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("FUENTES", "Los nombres de las fuentes se han parado", it) }
            }
            // Lo que hay en Mi lista, para la marca de los carteles: se calcula aquí una vez por cambio, no por cartel.
            launch {
                runCatching {
                    kotlinx.coroutines.flow.combine(biblioteca.sourceMode, biblioteca.libraryItems, biblioteca.listTabs) { modo, e, p ->
                        com.nuvio.tv.balootv.ui.EnTuLista.claves(modo, e, p)
                    }.distinctUntilChanged().collect { claves ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.ui.EnTuLista.actual = claves }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("MI LISTA", "La marca de Mi lista se ha parado", it) }
            }
            // Lo visto, para la marca de los carteles, también una vez por cambio. La pareja de ids (IMDb ⇄ TMDB)
            // de cada título visto se pregunta una sola vez, despacio y sin prisa, y queda en disco.
            val pares = com.nuvio.tv.balootv.ui.ParesIds(fuentePares::pareja, java.io.File(filesDir, "pares_ids_vistos.json"))
            val vistos = kotlinx.coroutines.flow.combine(progreso.observeWatchedMovieIds(), seriesVistas.fullyWatchedSeriesIds) { p, s -> p to s }
                .distinctUntilChanged()
                .stateIn(this, kotlinx.coroutines.flow.SharingStarted.Eagerly, emptySet<String>() to emptySet())
            launch {
                runCatching {
                    pares.cargar()
                    kotlinx.coroutines.flow.combine(vistos, pares.pares) { (p, s), m -> com.nuvio.tv.balootv.ui.ReglaVisto.claves(p, s, m) }
                        .distinctUntilChanged().collect { claves ->
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.ui.VistoEnCarteles.actual = claves }
                        }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("VISTO", "La marca de visto se ha parado", it) }
            }
            // La pareja de lo que está a medias también: con ella «Seguir viendo» junta un título que llega con el id de
            // IMDb y con el de TMDB (la tele y SIMKL), aunque cada uno traiga el nombre en un idioma.
            val enCurso = perfiles.activeProfileId
                .flatMapLatest { progresoLocal.observeAllProgress(it) }
                // Y lo de «Seguir viendo»: con Trakt, lo empezado en otro aparato no está en la tele.
                .combine(com.nuvio.tv.balootv.carteles.ProgresoEnCarteles.deSeguir) { local, seguir -> local + seguir }
                .map { lista ->
                    val (pelis, series) = lista.filter { it.isInProgress() }.partition { it.contentType.equals("movie", ignoreCase = true) }
                    pelis.mapTo(HashSet()) { it.contentId } to series.mapTo(HashSet()) { it.contentId }
                }
                .distinctUntilChanged()
            launch {
                pares.pares.collect { com.nuvio.tv.balootv.ui.TarjetaSeguir.pares = it }
            }
            launch(com.nuvio.tv.balootv.rendimiento.PrioridadFondo) {
                runCatching {
                    // Tras unos segundos quieto: al arrancar, lo visto llega a trozos (disco, SIMKL o Trakt).
                    kotlinx.coroutines.flow.combine(vistos, enCurso) { (p, s), (pe, se) -> (p + pe) to (s + se) }
                        .distinctUntilChanged().debounce(5_000).collectLatest { (p, s) ->
                        // Sin red al arrancar: se vuelve a probar cada 10 minutos hasta completar o cambiar lo visto.
                        while (!pares.completar(p, s)) kotlinx.coroutines.delay(10 * 60_000L)
                        android.util.Log.i("BalooTV/Visto", "Visto: ${p.size} películas y ${s.size} series; ${pares.pares.value.size} ids con pareja sabida")
                    }
                }.onFailure { if (it !is kotlinx.coroutines.CancellationException) com.nuvio.tv.balootv.errores.RegistroFallos.anotar("VISTO", "La pareja de ids de lo visto se ha parado", it) }
            }
            // Lo que la tele ya tenía (a medias y visto) sube a SIMKL una sola vez por cuenta y perfil: al vincular,
            // o en el primer arranque tras actualizar. Sin prisa, con el Inicio ya pintado; si se corta, sigue otro día.
            // Nunca con un vídeo abierto: si empieza uno, la subida para, espera a que acabe y vuelve a empezar.
            launch(com.nuvio.tv.balootv.rendimiento.PrioridadFondo) {
                runCatching {
                    kotlinx.coroutines.flow.combine(cuentaSimkl.vinculada, perfiles.activeProfileId) { v, p -> v to p }
                        .distinctUntilChanged()
                        .collectLatest { (vinculada, _) ->
                            if (!vinculada) return@collectLatest
                            kotlinx.coroutines.delay(45_000L)
                            pares.cargar()
                            while (true) {
                                com.nuvio.tv.balootv.reproductor.ReproduccionEnCurso.app.esperarLibre()
                                val resumen = sincronizacionSimkl.subirLoDeLaTele { pelicula, id ->
                                    // La pareja de un anime es la serie entera de TMDB, no esa temporada: no se manda.
                                    if (com.nuvio.tv.balootv.ui.ReglaVisto.anime(id)) null
                                    else com.nuvio.tv.balootv.ui.ReglaVisto.pareja(pares.pares.value[com.nuvio.tv.balootv.ui.ReglaVisto.clave(pelicula, id)])
                                }
                                if (resumen?.porReproduccion != true) break
                            }
                        }
                }.onFailure { if (it !is kotlinx.coroutines.CancellationException) com.nuvio.tv.balootv.errores.RegistroFallos.anotar("SIMKL", "La subida a SIMKL se ha parado", it) }
            }
            // Lo que usan los carteles con estilo (Ajustes › Catálogo › Carteles): la nota de IMDb y lo que falte de TMDB.
            val notasCarteles = com.nuvio.tv.balootv.nota.NotasCarteles(
                fuente = notaImdb::leer,
                fichero = java.io.File(filesDir, "notas_imdb_carteles.json"),
                ambito = this,
            )
            val httpFichas = okhttp3.OkHttpClient.Builder().callTimeout(8, TimeUnit.SECONDS).build()
            val fichasCarteles = com.nuvio.tv.balootv.carteles.FichasPorContenido { region ->
                com.nuvio.tv.balootv.carteles.FichasCarteles(
                    fuente = com.nuvio.tv.balootv.carteles.ClienteFichas(
                        httpFichas, BuildConfig.TMDB_API_KEY, tmdbDe = { id, tipo -> tmdbPerezoso.get().ensureTmdbId(id, tipo) }, region = region,
                    )::leer,
                    fichero = java.io.File(filesDir, region.fichero(com.nuvio.tv.balootv.carteles.FichasCarteles.FICHERO)),
                    ambito = this,
                )
            }
            com.nuvio.tv.balootv.carteles.DatosCarteles.notas = notasCarteles
            com.nuvio.tv.balootv.carteles.DatosCarteles.ponerFichas(fichasCarteles)
            // Las notas de otras webs, con la clave de MDBList de la persona; sin ella no se lee ni se pide nada.
            val notasWebs = com.nuvio.tv.balootv.nota.NotasWebs(
                cliente = com.nuvio.tv.balootv.nota.ClienteMdblist(okhttp3.OkHttpClient.Builder().callTimeout(6, TimeUnit.SECONDS).build())::leer,
                fichero = java.io.File(filesDir, "notas_webs_carteles.json"),
                ambito = this,
            )
            com.nuvio.tv.balootv.carteles.DatosCarteles.webs = notasWebs
            val claveLeida = kotlinx.coroutines.CompletableDeferred<Unit>()
            launch {
                runCatching {
                    launch {
                        notasWebs.estado.collect { estado ->
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.carteles.DatosCarteles.mdblist = estado }
                        }
                    }
                    claveMdblistPerezoso.get().clave.collect { clave ->
                        if (clave != null) notasWebs.cargar()
                        notasWebs.ponerClave(clave)
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.carteles.DatosCarteles.mdblist = notasWebs.estado.value }
                        claveLeida.complete(Unit)
                    }
                }.onFailure {
                    // Sin el detalle del error, por si llevara la clave.
                    if (it !is kotlinx.coroutines.CancellationException) com.nuvio.tv.balootv.errores.RegistroFallos.anotar("MDBLIST", "La clave de MDBList no se ha podido leer", null)
                    claveLeida.complete(Unit)
                }
            }
            // Lo que está a medias, para la barra de los carteles, también una vez por cambio.
            launch {
                runCatching {
                    kotlinx.coroutines.flow.combine(
                        perfiles.activeProfileId.flatMapLatest { progresoLocal.observeAllProgress(it) }, pares.pares,
                        com.nuvio.tv.balootv.carteles.ProgresoEnCarteles.deSeguir,
                    ) { l, m, seguir ->
                        com.nuvio.tv.balootv.carteles.ProgresoEnCarteles.de(l + seguir, m)
                    }.distinctUntilChanged().collect { mapa ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.carteles.ProgresoEnCarteles.actual = mapa }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("PROGRESO", "La barra de los carteles se ha parado", it) }
            }
            // Ajustes › Configuración avanzada › «Calidad automática»: el motor lo mira al elegir.
            launch {
                runCatching {
                    almacenAvanzado.calidadAutomatica.collect {
                        com.nuvio.tv.balootv.fuentes.PreferenciasAparato.fijarCalidad(it)
                        if (it == com.nuvio.tv.balootv.fuentes.CalidadAutomatica.MAXIMA) {
                            com.nuvio.tv.balootv.fuentes.CapacidadesAparato.vigilarSonido(this@NuvioApplication)
                        }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("CALIDAD", "La calidad automática se ha parado", it) }
            }
            // Ajustes › Fuentes › «Cómo mostrar los enlaces»: la lista de enlaces lo mira al pintarse.
            launch {
                runCatching {
                    almacenAvanzado.vistaEnlaces.collect { com.nuvio.tv.balootv.fuentes.VistaEnlacesAparato.actual = it }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ENLACES", "La vista de los enlaces se ha parado", it) }
            }
            // Ajustes › Configuración avanzada › «Audio del anime»: la fuente y la pista lo miran.
            launch {
                runCatching {
                    almacenAvanzado.audioAnime.collect { com.nuvio.tv.balootv.fuentes.PreferenciasAparato.fijarAudioAnime(it) }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ANIME", "El audio del anime se ha parado", it) }
            }
            // El idioma de la aplicación guardado manda sobre el del arranque, y si cambia (o llega una copia) se pone al momento.
            launch {
                runCatching {
                    almacenIdioma.guardados.map { it.aplicacion }.distinctUntilChanged().collect { com.nuvio.tv.balootv.idioma.IdiomaEnUso.aplicar(it, idiomaElegido) }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("IDIOMA", "El idioma de la aplicación se ha parado", it) }
            }
            // El idioma del contenido, si cambia con la app abierta. En versión original, también si cambia el de la aplicación.
            launch {
                runCatching {
                    almacenIdioma.elegidos.collect { (contenido, aplicacion) ->
                        val region = com.nuvio.tv.balootv.idioma.RegionContenido.de(contenido, aplicacion)
                        // Las fichas de los carteles en el nuevo, leídas del disco antes de que nadie las busque.
                        if (!com.nuvio.tv.balootv.carteles.CartelesEnUso.actual.talCual) fichasCarteles.de(region).cargar()
                        cambioDeContenidoPerezoso.get().poner(contenido, aplicacion)
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("IDIOMA", "El idioma del contenido se ha parado", it) }
            }
            // Ajustes › Configuración avanzada › «Difuminar los episodios sin ver»: la ficha y el siguiente episodio lo miran.
            launch {
                runCatching {
                    almacenAvanzado.difuminarSinVer.collect { activo ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.ui.componentes.Antispoiler.activo = activo }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ANTISPOILER", "El difuminado de los episodios se ha parado", it) }
            }
            // Ajustes › Catálogo › «Tamaño del texto»: los menús, Ajustes, la ficha y las listas de enlaces lo miran al pintarse.
            launch {
                runCatching {
                    almacenAvanzado.tamanoLetra.collect { t ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.ui.componentes.LetraEnUso.tamano = t }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("LETRA", "El tamaño del texto se ha parado", it) }
            }
            // Ajustes › Catálogo › «Tamaño de la descripción»: la ficha y la cabecera de las filas lo miran al pintarse.
            launch {
                runCatching {
                    almacenAvanzado.tamanoDescripcion.collect { t ->
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.ui.componentes.DescripcionEnUso.elegido = t }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("DESCRIPCION", "El tamaño de la descripción se ha parado", it) }
            }
            launch {
                runCatching {
                    var tamano: com.nuvio.tv.balootv.carteles.TamanoCartel? = null
                    almacenAvanzado.carteles.collect { o ->
                        // Al arrancar, el tamaño lo primero de todo: si el Inicio se pintara antes, sus filas se recolocarían.
                        if (tamano == null && o.actual.tamano != com.nuvio.tv.balootv.carteles.TamanoCartel.NORMAL) {
                            val soloTamano = com.nuvio.tv.balootv.carteles.OpcionesCarteles(tamano = o.actual.tamano)
                            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                                com.nuvio.tv.balootv.carteles.CartelesEnUso.guardados = com.nuvio.tv.balootv.carteles.CartelesGuardados(soloTamano)
                            }
                        }
                        // Lo del disco, antes de cambiar: así los carteles salen compuestos a la primera (y con el de
                        // siempre no se lee nada).
                        if (!o.actual.talCual) {
                            notasCarteles.cargar()
                            com.nuvio.tv.balootv.carteles.DatosCarteles.fichas?.cargar()
                            // Con la clave ya leída, o los carteles se compondrían dos veces.
                            if (o.actual.aspecto.nota.conWebs) kotlinx.coroutines.withTimeoutOrNull(2_000) { claveLeida.await() }
                        }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.carteles.CartelesEnUso.guardados = o }
                        // Con otro tamaño, los carteles que había en memoria ya no valen y solo ocupan.
                        if (tamano != null && tamano != o.actual.tamano) coil3.SingletonImageLoader.get(this@NuvioApplication).memoryCache?.clear()
                        tamano = o.actual.tamano
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("CARTELES", "El estilo de los carteles se ha parado", it) }
            }
            // Medida (rama experimental): la fuente caída de prueba, solo si se ha pedido por adb.
            runCatching { com.nuvio.tv.balootv.medida.FuenteCaida.aplicar(this@NuvioApplication, almacenFuentes, gestorFuentes) }
            runCatching {
                instaladorFuentes.asegurar(gestorFuentes.urlsEnUso.first())
            }.onFailure { android.util.Log.w("BalooTV/Fuentes", "No se pudieron instalar las fuentes", it) }
            runCatching { gestorFuentes.reponerSubtitulos() }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.nuvio.tv.balootv.idioma.IdiomaEnUso.alCambiarElSistema(resources.configuration.locales[0])
    }

    @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
    override fun newImageLoader(context: android.content.Context): ImageLoader {
        val imageOkHttpClient by lazy {
            val imageDispatcher = okhttp3.Dispatcher().apply {
                maxRequests = 32
                maxRequestsPerHost = 16
            }
            OkHttpClient.Builder()
                .dispatcher(imageDispatcher)
                .dns(IPv4FirstDns())
                .socketFactory(NoDelaySocketFactory)
                .connectTimeout(4, TimeUnit.SECONDS)
                .readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS)
                .addInterceptor { chain ->
                    try {
                        chain.proceed(chain.request())
                    } catch (e: java.net.SocketTimeoutException) {
                        chain.withConnectTimeout(3, TimeUnit.SECONDS)
                            .withReadTimeout(4, TimeUnit.SECONDS)
                            .proceed(chain.request())
                    }
                }
                .followRedirects(true)
                .followSslRedirects(true)
                .build()
        }

        val imageLoaderRef: () -> ImageLoader = { SingletonImageLoader.get(this) }

        return ImageLoader.Builder(this)
            .components {
                // Medida (rama experimental): qué imágenes se piden, solo con la marca `imagenes`.
                add(com.nuvio.tv.balootv.medida.RegistroImagenes())
                add(CustomPosterFallbackInterceptor())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
                add(com.nuvio.tv.balootv.carteles.CartelCompuesto.Clave())
                add(com.nuvio.tv.balootv.carteles.CartelCompuesto.Factoria())
                add(
                    coil3.network.okhttp.OkHttpNetworkFetcherFactory(
                        callFactory = { imageOkHttpClient },
                        cacheStrategy = {
                            StaleWhileRevalidateCacheStrategy(
                                revalidationClient = { imageOkHttpClient },
                                imageLoaderProvider = imageLoaderRef,
                            )
                        },
                    )
                )
            }
            .memoryCache {
                val activityManager = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
                val memoryInfo = ActivityManager.MemoryInfo()
                activityManager.getMemoryInfo(memoryInfo)
                val totalRamMb = memoryInfo.totalMem / (1024 * 1024)
                // Low-RAM devices (≤2GB): use 0.15 — larger cache reduces GC pressure
                // from rapid bitmap eviction during scrolling.
                // Mid-range devices (≤3GB): use 0.20 for decent image caching.
                // Normal devices (>3GB): use 0.25 for snappy image loading.
                // - allowHardware(false) keeps bitmaps on heap instead of GPU memory
                val cachePercent = when {
                    totalRamMb <= 2048 -> 0.15
                    totalRamMb <= 3072 -> 0.20
                    else -> 0.25
                }
                // maxSizePercent takes the share of largeMemoryClass under largeHeap (512 MB on
                // 1 GB TVs, ~77 MB of bitmaps), so when MemoryBudget sizes from a smaller heap on
                // such a TV the cache takes its share from that heap too.
                val budgetHeapBytes = MemoryBudget.heapMb * 1024L * 1024L
                val builder = MemoryCache.Builder()
                if (budgetHeapBytes < Runtime.getRuntime().maxMemory()) {
                    builder.maxSizeBytes((budgetHeapBytes * cachePercent).toLong())
                } else {
                    builder.maxSizePercent(context, cachePercent)
                }
                builder.build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(200L * 1024 * 1024)
                    .build()
            }
            .crossfade(false)
            .precision(coil3.size.Precision.INEXACT)
            // BalooTV: mapas de bits en memoria de GPU. En la tele (1,8 GB, low-RAM) tenerlos en el heap
            // provocaba recolecciones de hasta 230 ms al recorrer el Inicio. Las peticiones que leen píxeles
            // (brillos, degradados, desenfoques) ya piden allowHardware(false) por su cuenta.
            .allowHardware(true)
            .allowRgb565(imagePerformancePreferences.rgb565Enabled)
            // Dos decodificaciones a la vez como máximo: con cuatro núcleos A55 competían con el hilo principal.
            .bitmapFactoryMaxParallelism(2)
            // Nada se pinta más grande que la pantalla (1920 × 1080): ninguna imagen se decodifica por encima de eso,
            // venga del tamaño que venga (idea de Nuvio Arc, 126b4b389, PictureDiet).
            .maxBitmapSize(coil3.size.Size(1920, 1920))
            .build()
    }
}
