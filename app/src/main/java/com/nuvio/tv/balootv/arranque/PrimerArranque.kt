package com.nuvio.tv.balootv.arranque

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Los pasos del primer arranque, en orden. */
enum class PasoPrimerArranque { BIENVENIDA, SERVICIO, TRAKT, FUENTES }

/**
 * Si falta el primer arranque (bienvenida, servicio, Trakt y fuentes). Se puede repetir desde Ajustes.
 */
@Singleton
class AlmacenPrimerArranque @Inject constructor(@ApplicationContext context: Context) {
    private val hecho = booleanPreferencesKey("hecho")
    private val almacen = PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_primer_arranque") })

    val pendiente: Flow<Boolean> = almacen.data.map { it[hecho] != true }

    suspend fun terminar() {
        almacen.edit { it[hecho] = true }
    }

    companion object {
        /** El paso que sigue a [p]; null tras el último (se va al Inicio). */
        fun siguiente(p: PasoPrimerArranque): PasoPrimerArranque? = PasoPrimerArranque.entries.getOrNull(p.ordinal + 1)

        fun anterior(p: PasoPrimerArranque): PasoPrimerArranque? = PasoPrimerArranque.entries.getOrNull(p.ordinal - 1)
    }
}
