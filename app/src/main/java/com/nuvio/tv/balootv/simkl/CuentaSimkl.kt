package com.nuvio.tv.balootv.simkl

import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import okhttp3.OkHttpClient

/**
 * La cuenta de SIMKL de la tele: el único [ClienteSimkl] de la app (dueño único de la sesión, para que dos
 * renovaciones no se pisen) y lo que Ajustes necesita para vincularla y desvincularla.
 */
@Singleton
class CuentaSimkl @Inject constructor(
    http: OkHttpClient,
    private val almacen: AlmacenSesionSimklPerfil,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val cliente = ClienteSimkl(
        TransporteOkHttpSimkl(http, BuildConfig.SIMKL_CLIENT_ID, BuildConfig.VERSION_NAME),
        almacen,
        BuildConfig.SIMKL_CLIENT_ID,
    )

    /** Esta compilación trae el identificador de SIMKL. */
    val disponible: Boolean get() = cliente.disponible

    val vinculada: StateFlow<Boolean> = almacen.sesion.map { it != null }.stateIn(scope, SharingStarted.Eagerly, false)

    /** El nombre de la cuenta vinculada («» si SIMKL no lo dio); null sin vincular. */
    val usuario: Flow<String?> = almacen.sesion.map { s -> s?.let { it.usuario.orEmpty() } }

    /** La sesión se cerró sola: hay que vincular otra vez (lo de la tele sigue). */
    val caducada: Flow<Boolean> = almacen.caducada

    /** Pide un código y espera a que se apruebe; al aprobarse guarda la sesión y lee el nombre de la cuenta. */
    fun vincular(): Flow<PasoCuenta> = VinculoSimkl(
        pedir = { cliente.pedirCodigo() },
        preguntar = { cliente.preguntarCodigo(it) },
        guardar = { cuerpo ->
            val sesion = cliente.tokens(cuerpo, null) ?: error("SIMKL no dio tokens")
            almacen.guardar(sesion)
            almacen.guardarCuotaHasta(0L)
            almacen.marcarCaducada(false)
            val nombre = runCatching {
                ClienteSimkl.objeto(cliente.get("/users/settings").cuerpo)?.getAsJsonObject("user")?.texto("name")
            }.getOrNull()
            nombre?.let { almacen.guardar(sesion.copy(usuario = it)) }
            nombre
        },
    ).vincular()

    suspend fun desvincular() = cliente.desvincular()
}
