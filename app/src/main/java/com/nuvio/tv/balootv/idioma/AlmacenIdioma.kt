package com.nuvio.tv.balootv.idioma

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Lo guardado tal cual, para la copia de seguridad: null si nunca se eligió. */
data class IdiomasGuardados(val aplicacion: String? = null, val contenido: String? = null)

/**
 * El idioma de la aplicación y el del contenido, cada uno en su clave y aparte de los demás ajustes
 * (`balootv_idioma`). Un valor que esta versión no conoce se lee como castellano, pero no se borra.
 */
@Singleton
class AlmacenIdioma internal constructor(private val almacen: DataStore<Preferences>) {

    @Inject constructor(@ApplicationContext context: Context) :
        this(crear(CoroutineScope(Dispatchers.IO + SupervisorJob())) { context.preferencesDataStoreFile("balootv_idioma") })

    private val claveAplicacion = stringPreferencesKey("aplicacion")
    private val claveContenido = stringPreferencesKey("contenido")

    /** Los contenidos con los que ya se han tenido fuentes puestas en este dispositivo. */
    private val claveUsados = stringSetPreferencesKey("contenidos_usados")

    val guardados: Flow<IdiomasGuardados> =
        almacen.data.map { IdiomasGuardados(it[claveAplicacion], it[claveContenido]) }.distinctUntilChanged()

    val aplicacion: Flow<IdiomaAplicacion> = guardados.map { IdiomaAplicacion.de(it.aplicacion) }.distinctUntilChanged()

    val contenido: Flow<IdiomaContenido> = guardados.map { IdiomaContenido.de(it.contenido) }.distinctUntilChanged()

    /** Los dos a la vez: en versión original el de la aplicación decide también de dónde salen los datos. */
    val elegidos: Flow<Pair<IdiomaContenido, IdiomaAplicacion>> =
        guardados.map { IdiomaContenido.de(it.contenido) to IdiomaAplicacion.de(it.aplicacion) }.distinctUntilChanged()

    /** Lo que venga a null se queda como estaba. [conFuentes]: si hay fuentes de enlaces puestas al cambiar el contenido. */
    suspend fun guardar(aplicacion: String? = null, contenido: String? = null, conFuentes: Boolean = false) {
        almacen.edit { p ->
            aplicacion?.let { p[claveAplicacion] = it }
            contenido?.let { p.ponerContenido(it, conFuentes) }
        }
    }

    /**
     * Elige el contenido desde Ajustes y dice si las fuentes puestas pueden no tener ese audio. Es así solo al pasar a un doblaje que
     * no se había usado con fuentes, porque se añadieron para otro. La versión original no depende de ellas, y al volver ya se sabe lo que hay.
     */
    suspend fun cambiarContenido(c: IdiomaContenido, conFuentes: Boolean): Boolean {
        var puedeFaltar = false
        almacen.edit { p ->
            p.ponerContenido(c.name, conFuentes)
            puedeFaltar = conFuentes && c != IdiomaContenido.VERSION_ORIGINAL && c.name !in p[claveUsados].orEmpty()
        }
        return puedeFaltar
    }

    /** El que se deja cuenta como usado solo si había fuentes: sin ellas no se ha visto nada en ese idioma. */
    private fun MutablePreferences.ponerContenido(nuevo: String, conFuentes: Boolean) {
        if (conFuentes) this[claveUsados] = this[claveUsados].orEmpty() + IdiomaContenido.de(this[claveContenido]).name
        this[claveContenido] = nuevo
    }

    companion object {
        /** Con el fichero roto se vuelve al castellano: sin esto fallaría cada lectura y la copia de seguridad se pararía. */
        internal fun crear(ambito: CoroutineScope, fichero: () -> File): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }, scope = ambito, produceFile = fichero)
    }
}
