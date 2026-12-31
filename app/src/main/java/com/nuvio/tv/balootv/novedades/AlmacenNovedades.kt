package com.nuvio.tv.balootv.novedades

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** La última versión cuyas novedades se vieron. */
@Singleton
class AlmacenNovedades internal constructor(private val almacen: DataStore<Preferences>) {

    @Inject constructor(@ApplicationContext context: Context) :
        this(crear(CoroutineScope(Dispatchers.IO + SupervisorJob())) { context.preferencesDataStoreFile("balootv_novedades") })

    private val version = stringPreferencesKey("version_vista")

    suspend fun vista(): String? = almacen.data.first()[version]

    suspend fun guardar(vista: String) {
        almacen.edit { it[version] = vista }
    }

    companion object {
        /** Con el fichero roto se empieza de cero (como mucho, se ven otra vez) en vez de cerrarse la app. */
        internal fun crear(ambito: CoroutineScope, fichero: () -> File): DataStore<Preferences> =
            PreferenceDataStoreFactory.create(ReplaceFileCorruptionHandler { emptyPreferences() }, scope = ambito, produceFile = fichero)
    }
}
