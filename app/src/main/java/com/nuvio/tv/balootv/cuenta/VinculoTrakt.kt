package com.nuvio.tv.balootv.cuenta

import com.nuvio.tv.data.remote.dto.trakt.TraktDeviceCodeResponseDto
import com.nuvio.tv.data.repository.TraktTokenPollResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Por dónde va la vinculación de una cuenta de seguimiento, Trakt o SIMKL (primer arranque y Ajustes), con el código a
 * la vista como la de TorBox.
 */
sealed interface PasoCuenta {
    data object Pidiendo : PasoCuenta
    /**
     * Hay que escribir [codigo] en [direccion] (sin `https://`). [qr]: la dirección del QR si lleva ya el código
     * (SIMKL); null, la de [direccion].
     */
    data class Codigo(val codigo: String, val direccion: String, val qr: String? = null) : PasoCuenta
    data class Hecho(val usuario: String?) : PasoCuenta
    data class Fallo(val motivo: String) : PasoCuenta
}

/**
 * Vincula Trakt con un código sin salir de BalooTV: lo pide, lo enseña y espera a que se apruebe en el móvil. La red
 * va por las dos funciones que se le pasan (las de `TraktAuthService`), para poder probarlo sin Trakt.
 */
class VinculoTrakt(
    private val pedirCodigo: suspend () -> Result<TraktDeviceCodeResponseDto>,
    private val preguntar: suspend () -> TraktTokenPollResult,
) {

    fun vincular(): Flow<PasoCuenta> = flow {
        emit(PasoCuenta.Pidiendo)
        val inicio = pedirCodigo().getOrElse {
            emit(PasoCuenta.Fallo(TextosTrakt.sinCodigo(it.message)))
            return@flow
        }
        emit(PasoCuenta.Codigo(inicio.userCode, inicio.verificationUrl.removePrefix("https://").removeSuffix("/")))
        var intervalo = inicio.interval.coerceAtLeast(1)
        var restante = inicio.expiresIn.coerceAtLeast(intervalo) * 1_000L
        var fallosSeguidos = 0
        while (restante > 0) {
            delay(intervalo * 1_000L)
            restante -= intervalo * 1_000L
            when (val r = preguntar()) {
                TraktTokenPollResult.Pending -> fallosSeguidos = 0
                is TraktTokenPollResult.SlowDown -> intervalo = r.pollIntervalSeconds.coerceAtLeast(1)
                is TraktTokenPollResult.Approved -> {
                    emit(PasoCuenta.Hecho(r.username))
                    return@flow
                }
                TraktTokenPollResult.Denied -> {
                    emit(PasoCuenta.Fallo(TextosTrakt.DENEGADO))
                    return@flow
                }
                TraktTokenPollResult.AlreadyUsed, TraktTokenPollResult.Expired -> {
                    emit(PasoCuenta.Fallo(TextosTrakt.CADUCADO))
                    return@flow
                }
                // Un corte de red no tira la vinculación; varios seguidos, sí.
                is TraktTokenPollResult.Failed -> if (++fallosSeguidos >= MAXIMO_FALLOS) {
                    emit(PasoCuenta.Fallo(r.reason))
                    return@flow
                }
            }
        }
        emit(PasoCuenta.Fallo(TextosTrakt.CADUCADO))
    }

    companion object {
        const val MAXIMO_FALLOS = 3
    }
}

/** Los textos de la vinculación de Trakt. */
object TextosTrakt {
    /** Trakt es opcional: si no se vincula, la app funciona igual. */
    const val NO_ABIERTO = "La app funciona igual y puedes conectarlo cuando quieras desde Ajustes."

    const val PISTA = "Puedes volver a intentarlo o seguir sin Trakt. $NO_ABIERTO"

    const val DENEGADO = "Trakt no ha dejado vincularla. $PISTA"

    const val CADUCADO = "El código ha caducado sin aprobarse. Pide otro. $PISTA"

    /** No se pudo ni pedir el código: el motivo que da Trakt, o uno genérico. */
    fun sinCodigo(motivo: String?): String =
        motivo?.takeIf { it.isNotBlank() } ?: "No se pudo pedir el código a Trakt. Vuelve a intentarlo."
}
