package com.nuvio.tv

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.StrictMode
import coil3.ImageLoader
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
