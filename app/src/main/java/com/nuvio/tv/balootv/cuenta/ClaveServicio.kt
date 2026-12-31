package com.nuvio.tv.balootv.cuenta

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.fuentes.AlmacenFuentes
import com.nuvio.tv.balootv.fuentes.InstaladorFuentes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Los servicios vinculados (TorBox, Real-Debrid, Premiumize, AllDebrid), cada uno con su clave, y su orden de prioridad.
 * Van en el almacén de siempre (`balootv_torbox`): `clave_torbox`, `clave_realdebrid`,
 * `clave_premiumize`, `clave_alldebrid` y `orden`. Lo de antes (`clave` y `servicio`, un solo servicio; sin servicio = TorBox) se lee
 * igual y pasa a lo nuevo en la primera escritura, en la misma transacción: no hay un momento sin ninguna de las dos.
 * No va en los ajustes de debrid de Nuvio: guardarla allí encendería funciones heredadas (nube, debrid directo).
 */
@Singleton
class ClaveServicio internal constructor(
    private val almacen: DataStore<Preferences>,
    private val fuentes: InstaladorFuentes,
    private val propias: AlmacenFuentes,
) {
    @Inject constructor(@ApplicationContext context: Context, fuentes: InstaladorFuentes, propias: AlmacenFuentes) : this(
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_torbox") }), fuentes, propias,
    )

    private val cerrojo = Mutex()

    val servicios: Flow<Servicios> = almacen.data.map(::leer).distinctUntilChanged()

    suspend fun actuales(): Servicios = servicios.first()

    /** Pasa lo guardado antes de los varios servicios al formato nuevo, si no se ha hecho ya. Se llama al arrancar. */
    suspend fun migrar() = cerrojo.withLock {
        val prefs = almacen.data.first()
        if (prefs[ORDEN] == null && prefs[VIEJA_CLAVE] != null) almacen.edit { escribir(it, leer(it)) }
    }

    /**
     * Pone o cambia la clave de [nueva] (un servicio nuevo va el último de la lista; sin ninguno, el primero) y
     * pone al día sus fuentes: las del servicio se instalan o se cambian por las de la clave nueva.
     */
    suspend fun poner(nueva: ClaveEnUso) = cambiar { it.con(nueva) }

    /** Deja [nueva] como único servicio: el primer arranque elige uno, y elegir otro allí cambia de servicio. */
    suspend fun soloEste(nueva: ClaveEnUso) = cambiar { Servicios.NINGUNO.con(nueva) }

    /** Quita [s] y desinstala sus fuentes (las plantillas se quedan, por si vuelve). Sin ninguno, la app queda sin servicio. */
    suspend fun quitar(s: Servicio) = cambiar { it.sin(s) }

    /** Sube (-1) o baja (+1) [s] un puesto. No reinstala nada: el orden solo cuenta al elegir. */
    suspend fun mover(s: Servicio, paso: Int) = cambiar { it.mover(s, paso) }

    private suspend fun cambiar(cambio: (Servicios) -> Servicios) = cerrojo.withLock {
        var antes = Servicios.NINGUNO
        var despues = Servicios.NINGUNO
        almacen.edit {
            antes = leer(it)
            despues = cambio(antes)
            escribir(it, despues)
        }
        // Solo el orden no cambia ninguna dirección: no se toca nada instalado.
        if (antes.activos.toSet() != despues.activos.toSet()) fuentes.sustituir(InstaladorFuentes.cambios(propias.actuales(), antes, despues))
    }

    companion object {
        private val VIEJA_CLAVE = stringPreferencesKey("clave")
        private val VIEJO_SERVICIO = stringPreferencesKey("servicio")
        private val ORDEN = stringPreferencesKey("orden")
        private fun claveDe(s: Servicio) = stringPreferencesKey("clave_${s.id}")

        internal fun leer(p: Preferences): Servicios {
            if (p[ORDEN] == null) {
                val vieja = p[VIEJA_CLAVE].orEmpty().trim()
                return if (vieja.isEmpty()) Servicios.NINGUNO
                else Servicios(listOf(ClaveEnUso(Servicio.deId(p[VIEJO_SERVICIO]), vieja)))
            }
            return Servicios.leer(Servicio.entries.associateWith { p[claveDe(it)] }, p[ORDEN])
        }

        private fun escribir(p: androidx.datastore.preferences.core.MutablePreferences, s: Servicios) {
            Servicio.entries.forEach { servicio ->
                val clave = s.clave(servicio)?.clave
                if (clave.isNullOrBlank()) p.remove(claveDe(servicio)) else p[claveDe(servicio)] = clave
            }
            p[ORDEN] = s.orden.joinToString(",") { it.id }
            p.remove(VIEJA_CLAVE)
            p.remove(VIEJO_SERVICIO)
        }
    }
}
