package com.nuvio.tv.balootv.ajustes

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.catalogo.ConfigCatalogo
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.idioma.RegionContenido
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** Qué plataformas salen en el catálogo y en qué orden (el orden decide el logo de la carátula). */
object PlataformasPreferidas {

    /** `ids` guardados por el usuario; sin preferencia o sin ninguna válida, todas: el catálogo nunca se vacía. */
    fun activas(ids: List<Int>?, todas: List<Plataforma>): List<Plataforma> {
        val porId = todas.associateBy { it.id }
        return ids.orEmpty().mapNotNull(porId::get).distinct().ifEmpty { todas }
    }
}

/** Las plataformas activas de cada contenido, que tiene las suyas; en las pruebas, una lista fija. */
interface PlataformasActivas {
    /** Las de ahora mismo. */
    fun activas(contenido: RegionContenido): List<Plataforma>

    /** Las guardadas, ya leídas del disco, y otra vez cada vez que cambian. */
    fun leidas(contenido: RegionContenido): Flow<List<Plataforma>>
}

/** Los ids elegidos con cada contenido, para la copia de seguridad; null si nunca se han tocado. */
data class PlataformasGuardadas(val castellano: List<Int>? = null, val latino: List<Int>? = null, val ingles: List<Int>? = null) {
    fun de(contenido: RegionContenido): List<Int>? = when (contenido) {
        RegionContenido.LATINO -> latino
        RegionContenido.INGLES -> ingles
        else -> castellano
    }
}

/** Guarda la elección de Ajustes › Plataformas (lista de ids en orden), una por idioma del contenido. */
@Singleton
class AlmacenPlataformas internal constructor(private val almacen: DataStore<Preferences>) : PlataformasActivas {

    @Inject constructor(@ApplicationContext context: Context) :
        this(PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_plataformas") }))

    /** La de siempre en castellano. */
    private fun clave(contenido: RegionContenido) = stringPreferencesKey("ids${contenido.enFichero}")

    private fun leer(p: Preferences, contenido: RegionContenido): List<Int>? =
        p[clave(contenido)]?.split(',')?.mapNotNull { it.trim().toIntOrNull() }

    private fun activas(ids: List<Int>?, contenido: RegionContenido) =
        PlataformasPreferidas.activas(ids, ConfigCatalogo.plataformas(contenido))

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val guardadas: Flow<PlataformasGuardadas> = almacen.data
        .map { p -> PlataformasGuardadas(leer(p, RegionContenido.CASTELLANO), leer(p, RegionContenido.LATINO), leer(p, RegionContenido.INGLES)) }
        .distinctUntilChanged()

    private val ahora: StateFlow<PlataformasGuardadas> = guardadas.stateIn(ambito, SharingStarted.Eagerly, PlataformasGuardadas())

    override fun activas(contenido: RegionContenido): List<Plataforma> = activas(ahora.value.de(contenido), contenido)

    override fun leidas(contenido: RegionContenido): Flow<List<Plataforma>> =
        guardadas.map { activas(it.de(contenido), contenido) }.distinctUntilChanged()

    suspend fun guardar(contenido: RegionContenido, ids: List<Int>) {
        almacen.edit { it[clave(contenido)] = ids.joinToString(",") }
    }

    /**
     * Cambia las activas de [contenido] con [cambio], leyendo dentro de la misma escritura: dos pulsaciones seguidas no se pisan. Si se
     * quedara sin ninguna, no se toca.
     */
    suspend fun cambiar(contenido: RegionContenido, cambio: (List<Int>) -> List<Int>) {
        almacen.edit { p ->
            val actuales = activas(leer(p, contenido), contenido).map { it.id }
            val nuevas = cambio(actuales)
            if (nuevas.isNotEmpty() && nuevas != actuales) p[clave(contenido)] = nuevas.joinToString(",")
        }
    }
}

@dagger.Module
@dagger.hilt.InstallIn(dagger.hilt.components.SingletonComponent::class)
object ModuloPlataformas {
    @dagger.Provides
    fun activas(almacen: AlmacenPlataformas): PlataformasActivas = almacen
}
