plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.androidx.baselineprofile)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
}

import com.android.build.gradle.internal.tasks.L8DexDesugarLibTask
import java.io.File
import java.util.Properties

fun parseBooleanProperty(value: String?): Boolean {
    val normalized = value?.trim()?.lowercase() ?: return false
    return normalized == "1" || normalized == "true" || normalized == "yes" || normalized == "on"
}

fun resolveProperty(dev: Properties, local: Properties, key: String, fallback: String = ""): String {
    return dev.getProperty(key)?.trim()?.takeIf { it.isNotBlank() }
        ?: local.getProperty(key)?.trim()?.takeIf { it.isNotBlank() }
        ?: fallback
}

fun buildConfigString(value: String): String {
    return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
}

fun cmakePath(path: String): String {
    if (path.isBlank()) return ""
    val file = File(path)
    val resolved = if (file.isAbsolute) file else rootProject.file(path)
    return resolved.absolutePath.replace("\\", "/")
}

val localProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        load(localPropertiesFile.inputStream())
    }
}

val devProperties = Properties().apply {
    val devPropertiesFile = rootProject.file("local.dev.properties")
    if (devPropertiesFile.exists()) {
        load(devPropertiesFile.inputStream())
    }
}

val enableDoviNative = parseBooleanProperty(
    resolveProperty(devProperties, localProperties, "DOVI_NATIVE_ENABLED")
)
val doviExtractorHookReady = parseBooleanProperty(
    resolveProperty(devProperties, localProperties, "DOVI_EXTRACTOR_HOOK_READY")
)
val doviEnableRealLink = parseBooleanProperty(
    resolveProperty(devProperties, localProperties, "DOVI_ENABLE_REAL_LINK")
)
val doviStaticLibPath = resolveProperty(devProperties, localProperties, "DOVI_LIBDOVI_STATIC_LIB")
val doviIncludeDirPath = resolveProperty(devProperties, localProperties, "DOVI_LIBDOVI_INCLUDE_DIR")
val doviPrebuiltRootPath = resolveProperty(devProperties, localProperties, "DOVI_LIBDOVI_PREBUILT_ROOT")

fun env(name: String): String? = providers.environmentVariable(name).orNull

// Lista de orígenes configurable al compilar (origenes.local.txt en la raíz, opcional; secciones «[nombre]» y un
// nombre por línea). Sin ella, el clasificador se fía solo de las marcas de idioma del nombre («castellano», «esp»…).
val origenesLocales: Map<String, List<String>> = run {
    val texto = providers.fileContents(rootProject.layout.projectDirectory.file("origenes.local.txt")).asText.orNull
    val secciones = mutableMapOf<String, MutableList<String>>()
    var actual: String? = null
    texto.orEmpty().lines().map { it.substringBefore('#').trim().lowercase() }.filter { it.isNotEmpty() }.forEach { l ->
        if (l.startsWith("[") && l.endsWith("]")) actual = l.removeSurrounding("[", "]").trim()
        else actual?.let { secciones.getOrPut(it) { mutableListOf() }.add(l) }
    }
    secciones
}

fun buildConfigLista(nombres: List<String>): String = nombres.joinToString(", ", "{", "}") { buildConfigString(it) }

fun buildConfigLista(seccion: String): String = buildConfigLista(origenesLocales[seccion].orEmpty())

// Las firmas de grupos latinos, solo para medir con la compilación de desarrollo (ver buildTypes). Sin el fichero, lista vacía.
rootProject.file("gradle/en-pruebas.gradle").takeIf { it.exists() }?.let { apply(from = it) }
val firmasLatinas: List<String> = if (extra.has("firmasLatinas")) (extra["firmasLatinas"] as List<*>).map { it.toString() } else emptyList()

fun truthy(value: String?): Boolean {
    return value.equals("true", ignoreCase = true) ||
        value.equals("1", ignoreCase = true) ||
        value.equals("yes", ignoreCase = true)
}

// BalooTV: el applicationId de la app (una sola edicion, la publica).
val paquetePublica = "app.balootv.tv"

// BalooTV: de dónde baja la edición pública sus actualizaciones (GitHub Releases del repositorio público,
// "organizacion/repositorio" en gradle.properties). Vacío: sin actualizador. BALOOTV_ACTUALIZACIONES_URL en
// local.properties lo cambia por otra dirección (pruebas con una publicación de mentira).
// TMDB: TMDB_API_KEY_PUBLICA. Sin ella, la release no se compila.
val tmdbPublica: String = localProperties.getProperty("TMDB_API_KEY_PUBLICA", "").trim()
// Trakt: TRAKT_CLIENT_ID_PUBLICA (el id de la app de Trakt del proyecto, cuando Trakt la abra a
// todos). Sin ella, la de siempre: cambiar de id es solo poner este valor en local.properties.
val traktPublica: String = localProperties.getProperty("TRAKT_CLIENT_ID_PUBLICA", "").trim()
    .ifEmpty { localProperties.getProperty("TRAKT_CLIENT_ID", "").trim() }
gradle.taskGraph.whenReady {
    if (tmdbPublica.isEmpty() && allTasks.any { it.path.startsWith(":app:") && it.name.contains("PublicaRelease") }) {
        throw GradleException(
            "Falta TMDB_API_KEY_PUBLICA en local.properties. " +
                "Copia local.example.properties a local.properties y pon tu propia clave de TMDB."
        )
    }
}
val repoPublico: String = providers.gradleProperty("balootvRepoPublico").orNull?.trim().orEmpty()
// Para probar el actualizador contra una publicacion servida en local: -PbalootvActualizacionesUrl=http://10.0.2.2:8000/latest.json
val urlActualizaciones: String = (providers.gradleProperty("balootvActualizacionesUrl").orNull ?: localProperties.getProperty("BALOOTV_ACTUALIZACIONES_URL"))?.trim()?.takeIf { it.isNotEmpty() }
    ?: if (repoPublico.isNotEmpty()) "https://api.github.com/repos/$repoPublico/releases/latest" else ""

val abisCompiladas: List<String> = providers.gradleProperty("abis").orNull
    ?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }
    ?: listOf("armeabi-v7a", "arm64-v8a")

val carpetaCapturas: String? = providers.gradleProperty("capturas").orNull?.takeIf { it.isNotBlank() }

val buildingAppBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
val useDebugReleaseSigning = env("CI_USE_DEBUG_SIGNING").equals("true", ignoreCase = true)
val useLocalFfmpegDecoder = truthy(
    providers.gradleProperty("useLocalFfmpegDecoder").orNull
        ?: env("USE_LOCAL_FFMPEG_DECODER")
        ?: localProperties.getProperty("USE_LOCAL_FFMPEG_DECODER")
)
// BalooTV: firma propia. La clave vive en local.properties.
val releaseStoreFilePath = env("BALOOTV_RELEASE_STORE_FILE")
    ?: localProperties.getProperty("BALOOTV_RELEASE_STORE_FILE")
val releaseKeyAliasValue = env("BALOOTV_RELEASE_KEY_ALIAS")
    ?: localProperties.getProperty("BALOOTV_RELEASE_KEY_ALIAS", "balootv")
val releaseKeyPasswordValue = env("BALOOTV_RELEASE_KEY_PASSWORD")
    ?: localProperties.getProperty("BALOOTV_RELEASE_KEY_PASSWORD")
val releaseStorePasswordValue = env("BALOOTV_RELEASE_STORE_PASSWORD")
    ?: localProperties.getProperty("BALOOTV_RELEASE_STORE_PASSWORD")

android {
    namespace = "com.nuvio.tv"
    compileSdk = 36
    ndkVersion = "29.0.14206865"

    defaultConfig {
        // Paquete propio: se instala al lado de Nuvio sin tocarlo.
        applicationId = paquetePublica
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 24
        targetSdk = 36
        versionCode = 62
        versionName = "1.4.0"
        // Solo castellano (y el inglés por defecto como reserva de textos).
        androidResources.localeFilters += listOf("es")

        buildConfigField("String", "TRAKT_API_URL", "\"${localProperties.getProperty("TRAKT_API_URL", "https://api.trakt.tv/")}\"")
        buildConfigField("String", "TRAKT_REDIRECT_URI", "\"${localProperties.getProperty("TRAKT_REDIRECT_URI", "urn:ietf:wg:oauth:2.0:oob")}\"")
        buildConfigField("boolean", "DOVI_NATIVE_ENABLED", enableDoviNative.toString())
        buildConfigField("boolean", "DOVI_EXTRACTOR_HOOK_READY", doviExtractorHookReady.toString())
        if (enableDoviNative) {
            externalNativeBuild {
                cmake {
                    arguments(
                        "-DDOVI_ENABLE_LIBDOVI=${if (doviEnableRealLink) "ON" else "OFF"}",
                        "-DDOVI_LIBDOVI_STATIC_LIB=${cmakePath(doviStaticLibPath)}",
                        "-DDOVI_LIBDOVI_INCLUDE_DIR=${cmakePath(doviIncludeDirPath)}",
                        "-DDOVI_LIBDOVI_PREBUILT_ROOT=${cmakePath(doviPrebuiltRootPath)}"
                    )
                }
            }
        }

        // BalooTV: sin plugins, sin servidores multimedia propios ni reproductores externos.
        buildConfigField("boolean", "FEATURE_EXTERNAL_PLAYBACK_KEEP_ALIVE_ENABLED", "false")
        // Ver origenesLocales: listas vacías sin origenes.local.txt.
        buildConfigField("String[]", "ORIGENES_ES", buildConfigLista("origen-es"))
        buildConfigField("String[]", "ETIQUETAS_PROVEEDOR", buildConfigLista("etiqueta-proveedor"))
        buildConfigField("String[]", "ORIGENES_CONFIANZA", buildConfigLista("confianza"))
        buildConfigField("String[]", "GRUPOS_CHINOS", buildConfigLista("grupos-chinos"))
        // Vacía en todas menos en debug: la app pública va sin ella.
        buildConfigField("String[]", "FIRMAS_LATINAS", buildConfigLista(emptyList()))
    }

    // BalooTV: una sola edicion, la publica. La dimension se queda para no cambiar el nombre de las tareas
    // (assemblePublicaRelease, testPublicaDebugUnitTest) que usan los scripts y la CI.
    flavorDimensions += "edicion"
    productFlavors {
        create("publica") {
            dimension = "edicion"
            // La clave de TMDB del proyecto (o la tuya si compilas por tu cuenta).
            buildConfigField("String", "TMDB_API_KEY", buildConfigString(tmdbPublica))
            buildConfigField("String", "TRAKT_CLIENT_ID", buildConfigString(traktPublica))
            // SIMKL: el identificador de la app de SIMKL (AUTH V2, tipo «TV, devices & command line», sin secreto).
            // Vacío: compila igual y Ajustes dice que SIMKL no está disponible en esta compilación.
            buildConfigField("String", "SIMKL_CLIENT_ID", buildConfigString(localProperties.getProperty("SIMKL_CLIENT_ID", "").trim()))
            buildConfigField("String", "ACTUALIZACIONES_URL", buildConfigString(urlActualizaciones))
        }
    }

    if (enableDoviNative) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
    }

    signingConfigs {
        create("release") {
            keyAlias = releaseKeyAliasValue
            keyPassword = releaseKeyPasswordValue
            storeFile = releaseStoreFilePath?.let(::file)
            storePassword = releaseStorePasswordValue
        }
    }

    buildTypes {
        debug {
            // app.balootv.tv.debug.
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("release")
            isDebuggable = parseBooleanProperty(providers.gradleProperty("debuggable").orNull)
            isMinifyEnabled = false

            buildConfigField("boolean", "IS_DEBUG_BUILD", "true")
            buildConfigField("String[]", "FIRMAS_LATINAS", buildConfigLista(firmasLatinas))

        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (useDebugReleaseSigning) {
                signingConfigs.getByName("debug")
            } else {
                signingConfigs.getByName("release")
            }

            buildConfigField("boolean", "IS_DEBUG_BUILD", "false")

        }
        create("benchmark") {
            initWith(buildTypes.getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("boolean", "IS_DEBUG_BUILD", "true")
            applicationIdSuffix = ".debug"
            matchingFallbacks += "release"
        }
    }

    splits {
        abi {
            isEnable = !buildingAppBundle
            reset()
            // Una APK por arquitectura: la de 32 bits (muchas teles) y la de 64 bits (Google TV,
            // Fire TV recientes, Shield). Para el emulador: -Pabis=x86_64.
            include(*abisCompiladas.toTypedArray())
            // Además, una con todas dentro: es el `BalooTV.apk` del enlace fijo y del código de Downloader, que tiene
            // que instalarse en cualquier aparato sin elegir. El actualizador sigue bajando la de cada arquitectura.
            isUniversalApk = true
        }
    }

    bundle {
        language {
            // Keep all string resources in the
            // base install so Play Store installs can switch languages at runtime.
            // https://developer.android.com/guide/app-bundle/configure-base
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    sourceSets {
        getByName("main") {
            jniLibs.srcDirs("src/main/jniLibs")
        }
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            // La APK universal solo lleva las arquitecturas que se compilan (sin x86 pesa 50 MB en vez de 92).
            excludes += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64").filter { it !in abisCompiladas }.map { "lib/$it/**" }
            // Keep one consistent native set across dependencies.
            // Por arquitectura compilada y no con «lib/*/»: un pickFirst gana a un exclude y volvería a meter las de x86.
            pickFirsts += abisCompiladas.flatMap { abi ->
                listOf(
                    "libc++_shared.so",
                    "libavcodec.so",
                    "libavdevice.so",
                    "libavfilter.so",
                    "libavformat.so",
                    "libavutil.so",
                    "libswscale.so",
                    "libswresample.so"
                ).map { "lib/$abi/$it" }
            }
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Las capturas del PC (app/src/testDebug) solo corren con -Pcapturas=<carpeta>.
        unitTests.isIncludeAndroidResources = carpetaCapturas != null
        unitTests.all {
            val capturas = "com/nuvio/tv/balootv/capturas/**"
            if (carpetaCapturas == null) {
                it.exclude(capturas)
                // Con los 512 MB de fábrica, la pasada entera se queda sin memoria a mitad.
                it.maxHeapSize = "1g"
            } else {
                it.include(capturas)
                it.systemProperty("capturas.salida", rootProject.file(carpetaCapturas).absolutePath)
                it.systemProperty("capturas.banco", providers.gradleProperty("banco").orNull ?: "${System.getProperty("user.home")}/.balootv/banco")
                it.maxHeapSize = "3g"
                it.outputs.upToDateWhen { false }
            }
        }
    }
}

afterEvaluate {
    tasks.withType<L8DexDesugarLibTask>().configureEach {
        if (name.endsWith("AndroidTest")) {
            keepRulesConfigurations.add("-keep class j\$.** { *; }")
        }
    }
}

composeCompiler {
    // Enable Compose compiler metrics for performance analysis
    metricsDestination = layout.buildDirectory.dir("compose_metrics")
    reportsDestination = layout.buildDirectory.dir("compose_reports")
    stabilityConfigurationFiles.add(rootProject.layout.projectDirectory.file("compose_stability_config.conf"))
}

// Globally exclude stock media3 modules — replaced by local :nuvio-exoplayer-engine module
configurations.all {
    exclude(group = "androidx.media3", module = "media3-exoplayer")
    exclude(group = "androidx.media3", module = "media3-common")
    exclude(group = "androidx.media3", module = "media3-datasource")
    exclude(group = "androidx.media3", module = "media3-datasource-okhttp")
    exclude(group = "androidx.media3", module = "media3-exoplayer-hls")
    exclude(group = "androidx.media3", module = "media3-extractor")
}

baselineProfile {
    automaticGenerationDuringBuild = false
    saveInSrc = true
    mergeIntoMain = true
    baselineProfileOutputDir = "generated/baselineProfiles"
    // Sin filtro: el perfil lleva también Compose, tv-material y lo demás que recorre el generador.
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
    val composeBom = platform("androidx.compose:compose-bom:2026.05.01")

    // Source-retention nullness annotations (MonotonicNonNull / RequiresNonNull /
    // EnsuresNonNull) used by the vendored Matroska extractor in
    // com.nuvio.tv.core.player.dvmkv. Media3 keeps these compileOnly in its own
    // build, so they aren't on our classpath via the prebuilt AARs.
    compileOnly("org.checkerframework:checker-qual:3.43.0")

    baselineProfile(project(":baselineprofile"))
    implementation(libs.androidx.core.ktx)
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.profileinstaller)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation("androidx.activity:activity-compose:1.11.0")

    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.moshi)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.moshi)
    ksp(libs.moshi.codegen)

    // Coroutines
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.android)

    // Image Loading
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.coil.svg)
    implementation(libs.coil.network.okhttp)
    implementation(libs.coil.network.cache.control)

    // Navigation
    implementation(libs.navigation.compose)

    // DataStore
    implementation(libs.datastore.preferences)

    // ViewModel
    implementation(libs.lifecycle.viewmodel.compose)

    // Media3 — remaining stock modules from Maven (not forked)
    implementation(libs.media3.exoplayer.hls)
    implementation(libs.media3.exoplayer.dash)
    implementation(libs.media3.exoplayer.smoothstreaming)
    implementation(libs.media3.decoder)
    implementation(libs.media3.session)
    implementation(libs.media3.container)

    // Transitive dependencies required by forked local AARs (not bundled in AARs):
    // - Guava: needed by lib-common (ImmutableList/ImmutableSet in Tracks, Player API)
    // - media3-database: needed by lib-datasource (cache/storage layer)
    // - annotation-experimental: needed by lib-common (OptIn annotations)
    implementation("com.google.guava:guava:33.3.1-android")
    implementation("androidx.media3:media3-database:1.8.0")
    implementation("androidx.annotation:annotation-experimental:1.3.1")

    // Nuvio Engine local AARs (replaces lib-exoplayer, lib-common, lib-datasource, lib-datasource-okhttp, lib-exoplayer-hls, lib-extractor)
    implementation(files(
        "libs/lib-common-release.aar",
        "libs/lib-datasource-release.aar",
        "libs/lib-datasource-okhttp-release.aar",
        "libs/lib-exoplayer-release.aar",
        "libs/lib-exoplayer-hls-release.aar",
        "libs/lib-extractor-release.aar"
    ))
    implementation(libs.media3.ui)

    // Local decoder AARs (AV1, MPEG-H)
    implementation(files(
        "libs/lib-decoder-av1-release.aar",
        "libs/lib-decoder-mpegh-release.aar"
    ))
    if (useLocalFfmpegDecoder) {
        implementation(project(":ffmpeg-decoder-downmix"))
    } else {
        implementation(files("libs/lib-decoder-ffmpeg-release.aar"))
    }

    // libass-android for ASS/SSA subtitle support (from Maven Central)
    implementation("io.github.peerless2012:ass-media:0.4.0")
    // Local nextlib-mediainfo fork (static FFmpeg; no libav*.so in final AAR)
    implementation(files("libs/nextlib-mediainfo-local.aar"))
    implementation("io.github.abdallahmehiz:mpv-android-lib:0.1.12")

    implementation(libs.gson)

    // QR code + local server for addon management
    implementation(libs.zxing.core)


    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // Performance profiling
    implementation("androidx.metrics:metrics-performance:1.0.0-rc01")  // JankStats
    // BalooTV: nombres de composables en las trazas también en release (perfilado en la tele). Coste nulo sin traza activa.
    implementation("androidx.compose.runtime:runtime-tracing")

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("io.mockk:mockk:1.13.12")
    // La que ya trae mockk, a la vista: el catálogo de prueba de CambioDeIdiomaTest se genera con ella.
    testImplementation("net.bytebuddy:byte-buddy:1.14.17")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.3.2")
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // Capturas en el PC (app/src/testDebug).
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
}
