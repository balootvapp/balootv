package com.nuvio.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.StrictMode
import coil3.ImageLoader
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import coil3.SingletonImageLoader
import com.nuvio.tv.core.image.CustomPosterFallbackInterceptor
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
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
    @Inject lateinit var instaladorFuentes: com.nuvio.tv.balootv.fuentes.InstaladorFuentes
    @Inject lateinit var gestorFuentes: com.nuvio.tv.balootv.fuentes.GestorFuentes
    @Inject lateinit var claveServicio: com.nuvio.tv.balootv.cuenta.ClaveServicio
    @Inject lateinit var almacenListaNegra: com.nuvio.tv.balootv.fuentes.AlmacenListaNegra
    @Inject lateinit var copiaSeguridad: com.nuvio.tv.balootv.ajustes.CopiaSeguridad
    @Inject lateinit var biblioteca: com.nuvio.tv.domain.repository.LibraryRepository
    @Inject lateinit var almacenAvanzado: com.nuvio.tv.balootv.ajustes.AlmacenAvanzado
    @Inject lateinit var notaImdb: com.nuvio.tv.balootv.nota.NotaImdb
    @Inject lateinit var progreso: com.nuvio.tv.domain.repository.WatchProgressRepository
    @Inject lateinit var progresoLocal: com.nuvio.tv.data.local.WatchProgressPreferences
    @Inject lateinit var seriesVistas: com.nuvio.tv.data.local.WatchedSeriesStateHolder
    @Inject lateinit var fuentePares: com.nuvio.tv.balootv.ui.FuenteParesTmdb
    @Inject lateinit var cuentaSimkl: com.nuvio.tv.balootv.simkl.CuentaSimkl
    @Inject lateinit var sincronizacionSimkl: com.nuvio.tv.balootv.simkl.SincronizacionSimkl
    @Inject lateinit var perfiles: com.nuvio.tv.core.profile.ProfileManager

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
    override fun onCreate() {
        super.onCreate()
        com.nuvio.tv.balootv.errores.RegistroFallos.instalar(this, BuildConfig.VERSION_NAME)
        // BalooTV: las fuentes del usuario se instalan solas si faltan.
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO).launch {
            com.nuvio.tv.balootv.fuentes.CapacidadesAparato.detectar()
            almacenListaNegra.cargar()
            launch {
                runCatching { copiaSeguridad.vigilar() }
                    .onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("COPIA", "La copia de seguridad se ha parado", it) }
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
                .map { lista ->
                    val (pelis, series) = lista.filter { it.isInProgress() }.partition { it.contentType.equals("movie", ignoreCase = true) }
                    pelis.mapTo(HashSet()) { it.contentId } to series.mapTo(HashSet()) { it.contentId }
                }
                .distinctUntilChanged()
            launch {
                pares.pares.collect { com.nuvio.tv.balootv.ui.TarjetaSeguir.pares = it }
            }
            launch {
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
            launch {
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
            // La nota de IMDb en los carteles, si está encendida en Ajustes › Catálogo.
            val notasCarteles = com.nuvio.tv.balootv.nota.NotasCarteles(
                fuente = notaImdb::leer,
                fichero = java.io.File(filesDir, "notas_imdb_carteles.json"),
                ambito = this,
            )
            com.nuvio.tv.balootv.nota.NotaEnCarteles.notas = notasCarteles
            // Ajustes › Reproducción › «Calidad automática»: el motor lo mira al elegir.
            launch {
                runCatching {
                    almacenAvanzado.calidadAutomatica.collect { com.nuvio.tv.balootv.fuentes.PreferenciasAparato.fijarCalidad(it) }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("CALIDAD", "La calidad automática se ha parado", it) }
            }
            // Ajustes › Reproducción › «Audio del anime»: la fuente y la pista lo miran.
            launch {
                runCatching {
                    almacenAvanzado.audioAnime.collect { com.nuvio.tv.balootv.fuentes.PreferenciasAparato.fijarAudioAnime(it) }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("ANIME", "El audio del anime se ha parado", it) }
            }
            launch {
                runCatching {
                    almacenAvanzado.notaEnCarteles.collect { activa ->
                        // Las del disco, antes de encender: así los carteles las pintan al momento, sin esperas por
                        // cartel ni una segunda composición (y apagado no se lee nada).
                        if (activa) notasCarteles.cargar()
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { com.nuvio.tv.balootv.nota.NotaEnCarteles.activo = activa }
                    }
                }.onFailure { com.nuvio.tv.balootv.errores.RegistroFallos.anotar("NOTA", "La nota de los carteles se ha parado", it) }
            }
            runCatching {
                instaladorFuentes.asegurar(gestorFuentes.urlsEnUso.first())
            }.onFailure { android.util.Log.w("BalooTV/Fuentes", "No se pudieron instalar las fuentes", it) }
        }
        // Load locale synchronously so it's available before Activity.attachBaseContext.
        // SharedPreferences reads are fast (cached in memory after first access).
        val tag = getSharedPreferences("app_locale", Context.MODE_PRIVATE)
            .getString("locale_tag", null)
        LocaleCache.localeTag = tag ?: ""
    }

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
                add(CustomPosterFallbackInterceptor())
                if (Build.VERSION.SDK_INT >= 28) {
                    add(AnimatedImageDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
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
                MemoryCache.Builder()
                    .maxSizePercent(context, cachePercent)
                    .build()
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
            .build()
    }
}
