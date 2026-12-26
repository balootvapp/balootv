package com.nuvio.tv.balootv.simkl

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * La cuenta de SIMKL vinculada en este perfil. El token de acceso dura 7 días y el de renovación 180, que se
 * alargan con cada renovación (api.simkl.org/api-reference/oauth2-tokens). [caducaEn]: cuándo deja de valer el de
 * acceso, en milisegundos.
 */
data class SesionSimkl(
    val acceso: String,
    val renovacion: String,
    val caducaEn: Long,
    val usuario: String? = null,
) {
    override fun toString(): String = "SesionSimkl(usuario=$usuario, caducaEn=$caducaEn)"
}

/** Dónde se guarda la sesión. En las pruebas, en memoria. */
interface AlmacenSesionSimkl {
    val sesion: Flow<SesionSimkl?>
    suspend fun leer(): SesionSimkl?
    suspend fun guardar(sesion: SesionSimkl?)
    /** Hasta cuándo está gastada la cuota del día (0: no lo está). Sobrevive a cerrar la app. */
    suspend fun cuotaHasta(): Long
    suspend fun guardarCuotaHasta(ms: Long)
    /** La sesión se cerró sola (la renovación ya no valía): Ajustes pide vincular otra vez. */
    val caducada: Flow<Boolean>
    suspend fun marcarCaducada(si: Boolean)
}

/** Como la de Trakt: en el almacén del perfil activo, fuera de Git y sin pasar por los registros. */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class AlmacenSesionSimklPerfil @Inject constructor(
    private val factory: ProfileDataStoreFactory,
    private val perfiles: ProfileManager,
) : AlmacenSesionSimkl {
    private val acceso = stringPreferencesKey("acceso")
    private val renovacion = stringPreferencesKey("renovacion")
    private val caduca = longPreferencesKey("caduca_en")
    private val usuario = stringPreferencesKey("usuario")
    private val cuota = longPreferencesKey("cuota_hasta")
    private val claveCaducada = booleanPreferencesKey("caducada")

    private fun store(perfil: Int = perfiles.activeProfileId.value) = factory.get(perfil, "balootv_simkl_sesion")

    override val sesion: Flow<SesionSimkl?> = perfiles.activeProfileId.flatMapLatest { p ->
        store(p).data.map { d ->
            val a = d[acceso]
            val r = d[renovacion]
            if (a.isNullOrBlank() || r.isNullOrBlank()) null else SesionSimkl(a, r, d[caduca] ?: 0L, d[usuario])
        }
    }

    override suspend fun leer(): SesionSimkl? = sesion.first()

    override suspend fun guardar(sesion: SesionSimkl?) {
        store().edit { d ->
            if (sesion == null) {
                d.remove(acceso); d.remove(renovacion); d.remove(caduca); d.remove(usuario)
            } else {
                d[acceso] = sesion.acceso
                d[renovacion] = sesion.renovacion
                d[caduca] = sesion.caducaEn
                sesion.usuario?.let { d[usuario] = it } ?: d.remove(usuario)
            }
        }
    }

    override suspend fun cuotaHasta(): Long = store().data.first()[cuota] ?: 0L

    override suspend fun guardarCuotaHasta(ms: Long) {
        store().edit { it[cuota] = ms }
    }

    override val caducada: Flow<Boolean> = perfiles.activeProfileId.flatMapLatest { p -> store(p).data.map { it[claveCaducada] == true } }

    override suspend fun marcarCaducada(si: Boolean) {
        store().edit { it[claveCaducada] = si }
    }
}
