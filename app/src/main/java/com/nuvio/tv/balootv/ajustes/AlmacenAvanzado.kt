package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.catalogo.AjustesCatalogo
import com.nuvio.tv.balootv.catalogo.Genero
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

/** Cambios del modo avanzado sobre lo guardado: puros, para probarlos sin almacén. */
object ModoAvanzado {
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

/** El modo avanzado tal como está guardado; en las pruebas, uno fijo. */
interface AjustesAvanzados {
    /** Lo guardado, ya leído del disco (la primera vez espera a leerlo) y solo cuando cambia. */
    val leidos: Flow<AjustesCatalogo>
}

/** Guarda el modo avanzado de Ajustes (apagado por defecto: la app de siempre). */
@Singleton
class AlmacenAvanzado @Inject constructor(@ApplicationContext context: Context) : AjustesAvanzados {

    private val encendido = booleanPreferencesKey("avanzado")
    private val sinEstreno = booleanPreferencesKey("sin_estreno_digital")
    private val generos = stringPreferencesKey("generos")
    private val almacen = PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_avanzado") })
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val leidos: Flow<AjustesCatalogo> = almacen.data
        .map { p -> AjustesCatalogo(p[encendido] ?: false, p[sinEstreno] ?: false, ModoAvanzado.leerGeneros(p[generos])) }
        .distinctUntilChanged()

    val ajustes: StateFlow<AjustesCatalogo> = leidos.stateIn(ambito, SharingStarted.Eagerly, AjustesCatalogo())

    fun actuales(): AjustesCatalogo = ajustes.value

    /** Cambia lo guardado con [cambio], leyendo dentro de la misma escritura: dos pulsaciones seguidas no se pisan. */
    suspend fun cambiar(cambio: (AjustesCatalogo) -> AjustesCatalogo) {
        almacen.edit { p ->
            val a = cambio(AjustesCatalogo(p[encendido] ?: false, p[sinEstreno] ?: false, ModoAvanzado.leerGeneros(p[generos])))
            p[encendido] = a.avanzado
            p[sinEstreno] = a.sinEstrenoDigital
            a.generos?.let { p[generos] = ModoAvanzado.escribirGeneros(it) } ?: p.remove(generos)
        }
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object ModuloAvanzado {
    @dagger.Provides
    fun avanzados(almacen: AlmacenAvanzado): AjustesAvanzados = almacen
}
