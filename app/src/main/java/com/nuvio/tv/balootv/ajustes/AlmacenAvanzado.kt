package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.datastore.core.DataMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.balootv.catalogo.Genero
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Cambios de Ajustes › Catálogo sobre lo guardado: puros, para probarlos sin almacén. */
object OpcionesCatalogo {
    /** Marca o desmarca [g] entre los géneros elegidos (partiendo de los de serie si nunca se tocaron). */
    fun alternar(a: AjustesCatalogo, g: Genero): AjustesCatalogo {
        val elegidos = a.generosElegidos
        return a.copy(generos = if (g in elegidos) elegidos - g else elegidos + g)
    }

    /** Guardado como texto: los nombres de los géneros separados por comas; null si nunca se tocaron. */
    fun leerGeneros(texto: String?): Set<Genero>? =
        texto?.split(',')?.mapNotNull { n -> Genero.entries.firstOrNull { it.name == n.trim() } }?.toSet()

    fun escribirGeneros(generos: Set<Genero>): String = Genero.entries.filter { it in generos }.joinToString(",") { it.name }
}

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

/** Ajustes › Catálogo tal como está guardado; en las pruebas, uno fijo. */
interface AjustesAvanzados {
    /** Lo guardado, ya leído del disco (la primera vez espera a leerlo) y solo cuando cambia. */
    val leidos: Flow<AjustesCatalogo>
}

/**
 * Guarda Ajustes › Catálogo (sin estreno digital y géneros) y el teclado del buscador. El nombre y el fichero
 * (`balootv_avanzado`) vienen del antiguo «Modo avanzado»; ver [MigracionModoAvanzado].
 */
@Singleton
class AlmacenAvanzado @Inject constructor(@ApplicationContext context: Context) : AjustesAvanzados {

    companion object {
        /** Las que corren al abrir el almacén (un test vigila que la del modo avanzado siga aquí). */
        val MIGRACIONES = listOf(MigracionModoAvanzado)
    }

    private val sinEstreno = MigracionModoAvanzado.SIN_ESTRENO
    private val generos = MigracionModoAvanzado.GENEROS
    private val almacen = PreferenceDataStoreFactory.create(
        migrations = MIGRACIONES,
        produceFile = { context.preferencesDataStoreFile("balootv_avanzado") },
    )
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private fun leer(p: Preferences) = AjustesCatalogo(p[sinEstreno] ?: false, OpcionesCatalogo.leerGeneros(p[generos]))

    override val leidos: Flow<AjustesCatalogo> = almacen.data.map(::leer).distinctUntilChanged()

    val ajustes: StateFlow<AjustesCatalogo> = leidos.stateIn(ambito, SharingStarted.Eagerly, AjustesCatalogo())

    fun actuales(): AjustesCatalogo = ajustes.value

    private val clavetecladoAndroid = booleanPreferencesKey("teclado_android")

    /** El buscador usa el teclado de Android en vez del propio (apagado por defecto). */
    val tecladoAndroid: StateFlow<Boolean> = almacen.data.map { it[clavetecladoAndroid] ?: false }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, false)

    suspend fun alternarTecladoAndroid() {
        almacen.edit { p -> p[clavetecladoAndroid] = !(p[clavetecladoAndroid] ?: false) }
    }

    private val claveNotaCarteles = booleanPreferencesKey("nota_carteles")

    /** Ajustes › Catálogo › «Nota de IMDb en los carteles», apagado de fábrica. */
    val notaEnCarteles: StateFlow<Boolean> = almacen.data.map { it[claveNotaCarteles] ?: false }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, false)

    suspend fun alternarNotaEnCarteles() {
        almacen.edit { p -> p[claveNotaCarteles] = !(p[claveNotaCarteles] ?: false) }
    }

    private val claveCalidad = stringPreferencesKey("calidad_automatica")

    /** Ajustes › Reproducción › «Calidad automática», Equilibrada de fábrica. */
    val calidadAutomatica: StateFlow<CalidadAutomatica> = almacen.data.map { CalidadAutomatica.de(it[claveCalidad]) }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, CalidadAutomatica.EQUILIBRADA)

    suspend fun elegirCalidad(c: CalidadAutomatica) {
        almacen.edit { p -> p[claveCalidad] = c.name }
    }

    private val claveAudioAnime = stringPreferencesKey("audio_anime")

    /** Ajustes › Reproducción › «Audio del anime», Japonés de fábrica. */
    val audioAnime: StateFlow<AudioDelAnime> = almacen.data.map { AudioDelAnime.de(it[claveAudioAnime]) }
        .distinctUntilChanged().stateIn(ambito, SharingStarted.Eagerly, AudioDelAnime.JAPONES)

    suspend fun elegirAudioAnime(a: AudioDelAnime) {
        almacen.edit { p -> p[claveAudioAnime] = a.name }
    }

    /** Cambia lo guardado con [cambio], leyendo dentro de la misma escritura: dos pulsaciones seguidas no se pisan. */
    suspend fun cambiar(cambio: (AjustesCatalogo) -> AjustesCatalogo) {
        almacen.edit { p ->
            val a = cambio(leer(p))
            p[sinEstreno] = a.sinEstrenoDigital
            a.generos?.let { p[generos] = OpcionesCatalogo.escribirGeneros(it) } ?: p.remove(generos)
        }
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object ModuloAvanzado {
    @dagger.Provides
    fun avanzados(almacen: AlmacenAvanzado): AjustesAvanzados = almacen
}
