package com.nuvio.tv.balootv.arranque

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.IdiomasGuardados
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Los pasos del primer arranque, en orden. */
enum class PasoPrimerArranque { IDIOMA_APLICACION, CONTENIDO, BIENVENIDA, SERVICIO, TRAKT, FUENTES }

/**
 * El idioma que lleva el foco al llegar a cada uno de los dos primeros pasos: el guardado. Sin nada guardado, castellano en el de
 * la aplicación, esté como esté el dispositivo. En el del contenido, el que va con el de la aplicación si la app es [nueva] (en inglés, versión original); al
 * repetir la bienvenida es el castellano, que es como se está viendo.
 */
data class IdiomasSenalados(val aplicacion: IdiomaAplicacion, val contenido: IdiomaContenido) {
    companion object {
        fun de(guardados: IdiomasGuardados, nueva: Boolean): IdiomasSenalados {
            val aplicacion = IdiomaAplicacion.de(guardados.aplicacion)
            val contenido = when {
                guardados.contenido != null || !nueva -> IdiomaContenido.de(guardados.contenido)
                else -> when (aplicacion) {
                    IdiomaAplicacion.CASTELLANO -> IdiomaContenido.CASTELLANO
                    IdiomaAplicacion.LATINO -> IdiomaContenido.LATINO
                    IdiomaAplicacion.INGLES -> IdiomaContenido.VERSION_ORIGINAL
                }
            }
            return IdiomasSenalados(aplicacion, contenido)
        }
    }
}

/**
 * Si falta el primer arranque (los dos idiomas, bienvenida, servicio, Trakt o SIMKL y fuentes). Se puede repetir desde Ajustes. Quien lo
 * terminó en una versión sin los pasos del idioma ya lo tiene hecho.
 */
@Singleton
class AlmacenPrimerArranque internal constructor(private val almacen: DataStore<Preferences>) {

    @Inject constructor(@ApplicationContext context: Context) :
        this(PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_primer_arranque") }))

    private val hecho = booleanPreferencesKey("hecho")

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
