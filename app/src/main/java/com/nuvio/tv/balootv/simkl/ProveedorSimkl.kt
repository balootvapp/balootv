package com.nuvio.tv.balootv.simkl

import android.util.Log
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.tracking.TrackingCapability
import com.nuvio.tv.core.tracking.TrackingHistoryItem
import com.nuvio.tv.core.tracking.TrackingHistoryWriter
import com.nuvio.tv.core.tracking.TrackingMediaKind
import com.nuvio.tv.core.tracking.TrackingMediaReference
import com.nuvio.tv.core.tracking.TrackingMutationResult
import com.nuvio.tv.core.tracking.TrackingProvider
import com.nuvio.tv.core.tracking.TrackingProviderDescriptor
import com.nuvio.tv.core.tracking.TrackingProviderId
import com.nuvio.tv.core.tracking.TrackingScrobbleAction
import com.nuvio.tv.core.tracking.TrackingScrobbleEvent
import com.nuvio.tv.core.tracking.TrackingScrobbler
import com.nuvio.tv.core.tracking.TrackingSeekScrobblePolicy
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow

/**
 * Apunta en SIMKL lo que se ve: empieza, pausa y para (docs «Scrobble»). Al parar por encima del 80 % SIMKL lo da por
 * visto; por debajo guarda el punto. Al saltar no se dice nada (SIMKL no lo necesita), y la cuota gastada no es un
 * fallo: se deja de apuntar hasta que se renueva. Si lo que no llega es que se ha visto, [faltaContar].
 */
class ScrobblerSimkl(
    private val faltaContar: suspend (Collection<TrackingMediaReference>) -> Unit = {},
    private val cliente: () -> ClienteSimkl,
) : TrackingScrobbler {
    @Inject constructor(cuenta: CuentaSimkl, sincronizacion: dagger.Lazy<SincronizacionSimkl>) :
        this({ sincronizacion.get().faltaContar(it) }, { cuenta.cliente })

    override val providerId = TrackingProviderId.SIMKL
    override val seekScrobblePolicy = TrackingSeekScrobblePolicy.NONE

    override suspend fun scrobble(action: TrackingScrobbleAction, event: TrackingScrobbleEvent) {
        val cuerpo = MediosSimkl.scrobble(event.media, event.progressPercent) ?: return
        try {
            cliente().post("/scrobble/${action.wireValue}", cuerpo)
        } catch (e: ErrorSimkl.Cuota) {
            Log.i(TAG, "Sin apuntar ${action.wireValue}: cuota del día gastada")
            siEraVisto(action, event)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // 409: ese «parar» ya se apuntó en la última hora; lo visto ya está en SIMKL.
            if ((e as? ErrorSimkl.Http)?.codigo == 409) return
            siEraVisto(action, event)
            throw e
        }
    }

    private suspend fun siEraVisto(action: TrackingScrobbleAction, event: TrackingScrobbleEvent) {
        if (action == TrackingScrobbleAction.STOP && event.progressPercent >= VISTO_DESDE) faltaContar(listOf(event.media))
    }

    private companion object {
        const val TAG = "SIMKL"
        const val VISTO_DESDE = 80.0
    }
}

/** Marca y desmarca lo visto en SIMKL desde la ficha y los menús (la tele lo guarda además en local). */
class HistorialSimkl(
    private val cliente: () -> ClienteSimkl,
    private val perfilActivo: () -> Int,
    private val faltaContar: suspend (Collection<TrackingMediaReference>) -> Unit = {},
) : TrackingHistoryWriter {
    @Inject constructor(cuenta: CuentaSimkl, perfiles: ProfileManager, sincronizacion: dagger.Lazy<SincronizacionSimkl>) :
        this({ cuenta.cliente }, { perfiles.activeProfileId.value }, { sincronizacion.get().faltaContar(it) })

    override val providerId = TrackingProviderId.SIMKL

    override suspend fun addToHistory(profileId: Int, items: Collection<TrackingHistoryItem>): TrackingMutationResult {
        if (profileId != perfilActivo()) return TrackingMutationResult(0)
        val cuerpo = MediosSimkl.marcar(items) ?: return TrackingMutationResult(0)
        val noEncontrados = MediosSimkl.noEncontrados(cliente().post("/sync/history", cuerpo).cuerpo)
        // Lo que SIMKL no conoce se queda marcado solo en la tele.
        if (noEncontrados > 0) faltaContar(items.map { it.media })
        return TrackingMutationResult(items.size, noEncontrados)
    }

    override suspend fun removeFromHistory(profileId: Int, items: Collection<TrackingMediaReference>): TrackingMutationResult {
        if (profileId != perfilActivo()) return TrackingMutationResult(0)
        // En SIMKL un título está en una sola lista y quitar una película la saca de todas: si está en pendientes (la
        // vista era solo de la tele), desmarcarla aquí no debe quitarla de allí.
        val peliculas = items.filter { it.kind == TrackingMediaKind.MOVIE && it.episode == null }
        val enPendientes = if (peliculas.isEmpty()) emptyList() else
            LecturaSimkl.pendientes(cliente().get("/sync/all-items/movies/plantowatch").cuerpo)
        val quitar = items.filterNot { r ->
            r in peliculas && enPendientes.any { p -> p.ids.tmdb == r.ids.tmdb && r.ids.tmdb != null || p.ids.imdb == r.ids.imdb && r.ids.imdb != null }
        }
        val cuerpo = MediosSimkl.desmarcar(quitar) ?: return TrackingMutationResult(0)
        return TrackingMutationResult(items.size, MediosSimkl.noEncontrados(cliente().post("/sync/history/remove", cuerpo).cuerpo))
    }
}

/** SIMKL en la capa de seguimiento: está «conectado» mientras haya sesión en la tele. */
@Singleton
class ProveedorSimkl @Inject constructor(
    cuenta: CuentaSimkl,
    private val scrobblerSimkl: ScrobblerSimkl,
) : TrackingProvider {
    override val descriptor = TrackingProviderDescriptor(
        id = TrackingProviderId.SIMKL,
        displayName = "SIMKL",
        capabilities = setOf(
            TrackingCapability.AUTHENTICATION,
            TrackingCapability.LIBRARY_READ,
            TrackingCapability.LIBRARY_WRITE,
            TrackingCapability.WATCHED_READ,
            TrackingCapability.WATCHED_WRITE,
            TrackingCapability.PROGRESS_READ,
            TrackingCapability.PROGRESS_WRITE,
            TrackingCapability.SCROBBLE,
        ),
    )
    override val isAuthenticated: StateFlow<Boolean> = cuenta.vinculada
    override val scrobbler: TrackingScrobbler get() = scrobblerSimkl
}
