package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.carteles.CartelesGuardados
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.FilasElegidas
import com.nuvio.tv.balootv.catalogo.Genero
import com.nuvio.tv.balootv.catalogo.Portada
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.fuentes.MostrarServicio
import com.nuvio.tv.balootv.fuentes.VistaEnlaces
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.ui.componentes.TamanoDescripcion
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Hasta la 1.1.11, «Ocultar películas sin estreno digital» y los géneros solo valían con el interruptor «Modo avanzado»
 * encendido (clave `avanzado`). Ahora valen siempre. Para que quien lo tenía apagado no note nada, al
 * abrir el almacén por primera vez: apagado, esas dos opciones vuelven a su valor por defecto; encendido, se quedan. En
 * los dos casos la clave `avanzado` se borra y la migración no vuelve a correr.
 */
object MigracionModoAvanzado : DataMigration<Preferences> {
    internal val AVANZADO = booleanPreferencesKey("avanzado")
    internal val SIN_ESTRENO = booleanPreferencesKey("sin_estreno_digital")
    internal val GENEROS = stringPreferencesKey("generos")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = AVANZADO in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val p = currentData.toMutablePreferences()
        if (p[AVANZADO] != true) {
            p.remove(SIN_ESTRENO)
            p.remove(GENEROS)
        }
        p.remove(AVANZADO)
        return p.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}

/**
 * Hasta la 1.2.0 la nota de IMDb en los carteles era un interruptor de la Configuración avanzada (clave `nota_carteles`).
 * Quien lo tenía encendido pasa a Clásico con Notas en IMDb; apagado o sin tocar, al cartel de siempre. La clave vieja
 * se borra y la migración no vuelve a correr.
 */
object MigracionNotaCarteles : DataMigration<Preferences> {
    internal val NOTA = booleanPreferencesKey("nota_carteles")
    internal val CARTELES = stringPreferencesKey("carteles")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = NOTA in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val p = currentData.toMutablePreferences()
        if (p[NOTA] == true && CARTELES !in p) p[CARTELES] = OpcionesCarteles.CON_LA_NOTA_DE_ANTES.aJson()
        p.remove(NOTA)
        return p.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}

/**
 * Hasta la 1.2.0 los géneros se elegían en una lista para las dos pestañas (clave `generos`, los nombres de [Genero]
 * separados por comas). Ahora cada pestaña elige sus filas ([FilasElegidas]): se encienden y se esconden las que tocan
 * para que cada uno siga viendo las mismas, y la clave vieja se borra. Entonces solo había castellano, así que solo toca sus filas.
 */
object MigracionGeneros : DataMigration<Preferences> {
    private val GENEROS = MigracionModoAvanzado.GENEROS

    /** La de siempre en castellano; cada contenido con filas propias, la suya. */
    internal fun clave(portada: Portada, contenido: RegionContenido = RegionContenido.CASTELLANO) =
        stringPreferencesKey("filas_${portada.name.lowercase()}${contenido.enFichero}")

    override suspend fun shouldMigrate(currentData: Preferences): Boolean = GENEROS in currentData

    override suspend fun migrate(currentData: Preferences): Preferences {
        val p = currentData.toMutablePreferences()
        val elegidos = p[GENEROS].orEmpty().split(',').map { it.trim() }.toSet()
        for (portada in listOf(Portada.PELICULAS, Portada.SERIES)) {
            val cambiadas = ConfigCatalogo.todas(portada).filter { it.genero != null && (it.genero.name in elegidos) != it.deFabrica }
            if (cambiadas.isNotEmpty() && clave(portada) !in p) {
                p[clave(portada)] = FilasElegidas(visibles = cambiadas.associate { it.id to !it.deFabrica }).aTexto()
            }
        }
        p.remove(GENEROS)
        return p.toPreferences()
    }

    override suspend fun cleanUp() = Unit
}

/** Ajustes › Catálogo tal como está guardado; en las pruebas, uno fijo. */
interface AjustesAvanzados {
    /** Lo guardado, ya leído del disco (la primera vez espera a leerlo) y solo cuando cambia. Con las filas del contenido de ahora. */
    val leidos: Flow<AjustesCatalogo>

    /** Lo mismo con las filas de [contenido], para quien recarga al cambiar y no puede mezclar las de uno con las de otro. */
    fun leidosDe(contenido: RegionContenido): Flow<AjustesCatalogo>
}

/**
 * Guarda las filas, los carteles y el tamaño de la descripción de Ajustes › Catálogo y, de la Configuración avanzada, el sin estreno digital, lo ya visto, el
 * difuminado de los episodios sin ver, la calidad automática, el audio del anime y el teclado del buscador. El nombre y el fichero
 * (`balootv_avanzado`) vienen del antiguo «Modo avanzado»; ver [MigracionModoAvanzado]. Las filas se eligen por separado en cada
 * idioma del contenido, que no tiene las mismas; lo demás vale para todos.
 */
@Singleton
class AlmacenAvanzado internal constructor(
    private val almacen: DataStore<Preferences>,
    cambioDeContenido: CambioDeContenido,
) : AjustesAvanzados {

    @Inject constructor(@ApplicationContext context: Context, cambioDeContenido: CambioDeContenido) : this(
        PreferenceDataStoreFactory.create(migrations = MIGRACIONES, produceFile = { context.preferencesDataStoreFile("balootv_avanzado") }),
        cambioDeContenido,
    )

    companion object {
        /** Las que corren al abrir el almacén (un test vigila que sigan aquí). */
        val MIGRACIONES = listOf(MigracionModoAvanzado, MigracionNotaCarteles, MigracionGeneros)

        private val DIFUMINAR_SIN_VER = booleanPreferencesKey("difuminar_sin_ver")

        /** Encendido mientras no se apague: de fábrica y para quien actualiza (antes iba siempre). */
        internal fun difuminarSinVer(p: Preferences): Boolean = p[DIFUMINAR_SIN_VER] ?: true

        internal fun alternarDifuminarSinVer(p: MutablePreferences) { p[DIFUMINAR_SIN_VER] = !difuminarSinVer(p) }

        private val OCULTAR_VISTOS = booleanPreferencesKey("ocultar_vistos")

        /** «Ocultar lo ya visto», apagado mientras no se encienda. */
        internal fun ocultarVistos(p: Preferences): Boolean = p[OCULTAR_VISTOS] ?: false

        internal fun ponerOcultarVistos(p: MutablePreferences, si: Boolean) { p[OCULTAR_VISTOS] = si }

        private val TAMANO_DESCRIPCION = stringPreferencesKey("tamano_descripcion")

        internal fun tamanoDescripcion(p: Preferences): TamanoDescripcion = TamanoDescripcion.de(p[TAMANO_DESCRIPCION])

        internal fun elegirTamanoDescripcion(p: MutablePreferences, t: TamanoDescripcion) { p[TAMANO_DESCRIPCION] = t.name }

        private val TAMANO_LETRA = stringPreferencesKey("tamano_letra")

        internal fun tamanoLetra(p: Preferences): TamanoLetra = TamanoLetra.de(p[TAMANO_LETRA])

        internal fun elegirTamanoLetra(p: MutablePreferences, t: TamanoLetra) { p[TAMANO_LETRA] = t.name }
    }

    private val sinEstreno = MigracionModoAvanzado.SIN_ESTRENO
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun leer(p: Preferences, contenido: RegionContenido) = Portada.entries.fold(AjustesCatalogo(p[sinEstreno] ?: false, ocultarVistos = ocultarVistos(p))) { a, portada ->
        a.con(portada, FilasElegidas.deTexto(p[MigracionGeneros.clave(portada, contenido)]))
    }

    override fun leidosDe(contenido: RegionContenido): Flow<AjustesCatalogo> = almacen.data.map { leer(it, contenido) }.distinctUntilChanged()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val leidos: Flow<AjustesCatalogo> =
        cambioDeContenido.region.flatMapLatest(::leidosDe).distinctUntilChanged()

    val ajustes: StateFlow<AjustesCatalogo> = leidos.stateIn(ambito, SharingStarted.Eagerly, AjustesCatalogo())

    fun actuales(): AjustesCatalogo = ajustes.value

    private val clavetecladoAndroid = booleanPreferencesKey("teclado_android")

    /** El buscador usa el teclado de Android en vez del propio (apagado por defecto). */
    val tecladoAndroid: StateFlow<Boolean> = almacen.data.map { it[clavetecladoAndroid] ?: false }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, false)

    suspend fun alternarTecladoAndroid() {
        almacen.edit { p -> p[clavetecladoAndroid] = !(p[clavetecladoAndroid] ?: false) }
    }

    private val claveDisenos = stringPreferencesKey("carteles_disenos")

    private fun leerCarteles(p: Preferences) = CartelesGuardados.de(p[MigracionNotaCarteles.CARTELES], p[claveDisenos])

    /** Ajustes › Catálogo › Carteles, con los diseños guardados. */
    val carteles: Flow<CartelesGuardados> = almacen.data.map(::leerCarteles).distinctUntilChanged()

    /** Cambia lo elegido con [cambio], leyendo dentro de la misma escritura: dos pulsaciones seguidas no se pisan. */
    suspend fun cambiarCarteles(cambio: (CartelesGuardados) -> CartelesGuardados) {
        almacen.edit { p ->
            val nuevo = cambio(leerCarteles(p))
            p[MigracionNotaCarteles.CARTELES] = nuevo.actual.aJson()
            p[claveDisenos] = nuevo.disenosAJson()
        }
    }

    /** Ajustes › Configuración avanzada › «Difuminar los episodios sin ver», encendido de fábrica. */
    val difuminarSinVer: StateFlow<Boolean> = almacen.data.map(::difuminarSinVer)
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, true)

    suspend fun alternarDifuminarSinVer() {
        almacen.edit { alternarDifuminarSinVer(it) }
    }

    /** Ajustes › Catálogo › «Tamaño de la descripción», Normal de fábrica. Lo que se pinta lee DescripcionEnUso. */
    val tamanoDescripcion: Flow<TamanoDescripcion> = almacen.data.map(::tamanoDescripcion).distinctUntilChanged()

    suspend fun elegirTamanoDescripcion(t: TamanoDescripcion) {
        almacen.edit { elegirTamanoDescripcion(it, t) }
    }

    /** Ajustes › Catálogo › «Tamaño del texto», Normal de fábrica. Lo que se pinta lee LetraEnUso. */
    val tamanoLetra: Flow<TamanoLetra> = almacen.data.map(::tamanoLetra).distinctUntilChanged()

    suspend fun elegirTamanoLetra(t: TamanoLetra) {
        almacen.edit { elegirTamanoLetra(it, t) }
    }

    private val claveCalidad = stringPreferencesKey("calidad_automatica")

    /** Ajustes › Configuración avanzada › «Calidad automática», Equilibrada de fábrica. */
    val calidadAutomatica: StateFlow<CalidadAutomatica> = almacen.data.map { CalidadAutomatica.de(it[claveCalidad]) }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, CalidadAutomatica.EQUILIBRADA)

    suspend fun elegirCalidad(c: CalidadAutomatica) {
        almacen.edit { p -> p[claveCalidad] = c.name }
    }

    private val claveAudioAnime = stringPreferencesKey("audio_anime")

    /** Ajustes › Configuración avanzada › «Audio del anime», Japonés de fábrica. */
    val audioAnime: StateFlow<AudioDelAnime> = almacen.data.map { AudioDelAnime.de(it[claveAudioAnime]) }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, AudioDelAnime.JAPONES)

    suspend fun elegirAudioAnime(a: AudioDelAnime) {
        almacen.edit { p -> p[claveAudioAnime] = a.name }
    }

    private val claveEnlacesFuente = booleanPreferencesKey("enlaces_fuente")
    private val claveEnlacesServicio = stringPreferencesKey("enlaces_servicio")
    private val claveEnlacesFichero = booleanPreferencesKey("enlaces_fichero")

    /** Ajustes › Fuentes › «Cómo mostrar los enlaces»; de fábrica, [VistaEnlaces] por defecto. */
    val vistaEnlaces: StateFlow<VistaEnlaces> = almacen.data.map {
        VistaEnlaces(
            fuente = it[claveEnlacesFuente] ?: true,
            servicio = MostrarServicio.de(it[claveEnlacesServicio]),
            fichero = it[claveEnlacesFichero] ?: false,
        )
    }.distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, VistaEnlaces())

    suspend fun alternarEnlacesFuente() {
        almacen.edit { p -> p[claveEnlacesFuente] = !(p[claveEnlacesFuente] ?: true) }
    }

    suspend fun alternarEnlacesFichero() {
        almacen.edit { p -> p[claveEnlacesFichero] = !(p[claveEnlacesFichero] ?: false) }
    }

    suspend fun elegirEnlacesServicio(m: MostrarServicio) {
        almacen.edit { p -> p[claveEnlacesServicio] = m.name }
    }

    /**
     * Cambia lo guardado con [cambio], leyendo dentro de la misma escritura: dos pulsaciones seguidas no se pisan. Las filas, solo las
     * de [contenido].
     */
    suspend fun cambiar(contenido: RegionContenido, cambio: (AjustesCatalogo) -> AjustesCatalogo) {
        almacen.edit { p ->
            val a = cambio(leer(p, contenido))
            p[sinEstreno] = a.sinEstrenoDigital
            ponerOcultarVistos(p, a.ocultarVistos)
            Portada.entries.forEach { portada ->
                val clave = MigracionGeneros.clave(portada, contenido)
                a.filas[portada]?.let { p[clave] = it.aTexto() } ?: p.remove(clave)
            }
        }
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object ModuloAvanzado {
    @dagger.Provides
    fun avanzados(almacen: AlmacenAvanzado): AjustesAvanzados = almacen
}
