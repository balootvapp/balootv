package com.nuvio.tv.balootv.simkl

import com.nuvio.tv.balootv.cuenta.PasoCuenta
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Vincula SIMKL con un código (device code V2, api.simkl.org/api-reference/oauth2-device), igual que Trakt: lo pide,
 * lo enseña con su QR y pregunta cada pocos segundos hasta que se aprueba en el móvil.
 *
 * SIMKL no avisa si se rechaza: sigue diciendo «pendiente» hasta que el código caduca, así que el límite lo pone
 * `expires_in` (15 minutos). [guardar] recibe la respuesta con los tokens, guarda la sesión y devuelve el nombre de
 * la cuenta (o null si no se pudo leer); la red va por funciones para poder probarlo sin SIMKL.
 */
class VinculoSimkl(
    private val pedir: suspend () -> RespuestaSimkl,
    private val preguntar: suspend (deviceCode: String) -> RespuestaSimkl,
    private val guardar: suspend (cuerpoTokens: String) -> String?,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {

    fun vincular(): Flow<PasoCuenta> = flow {
        emit(PasoCuenta.Pidiendo)
        val inicio = runCatching { pedir() }.getOrElse {
            if (it is CancellationException) throw it
            emit(PasoCuenta.Fallo(TextosSimkl.SIN_CODIGO)); return@flow
        }
        val j = ClienteSimkl.objeto(inicio.cuerpo)
        val deviceCode = j?.texto("device_code")
        val codigo = j?.texto("user_code")
        if (inicio.codigo !in 200..299 || deviceCode == null || codigo == null) {
            emit(PasoCuenta.Fallo(if (inicio.codigo == 401) TextosSimkl.NO_DISPONIBLE else TextosSimkl.SIN_CODIGO))
            return@flow
        }
        val direccion = (j.texto("verification_uri") ?: "https://simkl.com/pin").removePrefix("https://").removeSuffix("/")
        emit(PasoCuenta.Codigo(codigo, direccion, j.texto("verification_uri_complete")))
        var intervalo = (j.get("interval")?.asLong ?: 5L).coerceAtLeast(1L) * 1_000L
        var restante = (j.get("expires_in")?.asLong ?: 900L) * 1_000L
        var fallosSeguidos = 0
        while (restante > 0) {
            esperar(intervalo)
            restante -= intervalo
            val r = try {
                preguntar(deviceCode)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Un corte de red no tira la vinculación; varios seguidos, sí.
                if (++fallosSeguidos >= MAXIMO_FALLOS) { emit(PasoCuenta.Fallo(TextosSimkl.SIN_RED)); return@flow }
                continue
            }
            val error = ClienteSimkl.errorDe(r.cuerpo)
            when {
                r.codigo in 200..299 -> {
                    val alcance = ClienteSimkl.objeto(r.cuerpo)?.texto("scope").orEmpty()
                    // Un alcance mal escrito se rebaja a solo lectura sin avisar: sin escritura, no sirve para apuntar lo visto.
                    if ("media:write" !in alcance) { emit(PasoCuenta.Fallo(TextosSimkl.SOLO_LECTURA)); return@flow }
                    val usuario = runCatching { guardar(r.cuerpo) }.getOrElse {
                        if (it is CancellationException) throw it
                        emit(PasoCuenta.Fallo(TextosSimkl.SIN_RED)); return@flow
                    }
                    emit(PasoCuenta.Hecho(usuario)); return@flow
                }
                error == "authorization_pending" -> fallosSeguidos = 0
                // Hay que esperar de verdad: cada intento rearma el plazo de SIMKL.
                error == "slow_down" -> { fallosSeguidos = 0; intervalo += 5_000L }
                error == "expired_token" -> { emit(PasoCuenta.Fallo(TextosSimkl.CADUCADO)); return@flow }
                r.codigo == 401 -> { emit(PasoCuenta.Fallo(TextosSimkl.NO_DISPONIBLE)); return@flow }
                else -> if (++fallosSeguidos >= MAXIMO_FALLOS) { emit(PasoCuenta.Fallo(TextosSimkl.SIN_RED)); return@flow }
            }
        }
        emit(PasoCuenta.Fallo(TextosSimkl.CADUCADO))
    }

    companion object {
        const val MAXIMO_FALLOS = 3
    }
}

/** Los textos de SIMKL en Ajustes. */
object TextosSimkl {
    const val NO_ABIERTO = "Puedes vincularlo más adelante en Ajustes."
    const val PISTA = "Vuelve a intentarlo o continúa sin SIMKL. $NO_ABIERTO"
    const val CADUCADO = "El código ha caducado. Pide otro o continúa sin SIMKL. $NO_ABIERTO"
    const val SIN_CODIGO = "No se ha podido obtener el código de SIMKL. Vuelve a intentarlo."
    const val SIN_RED = "SIMKL no responde. Comprueba la conexión a internet y vuelve a intentarlo."
    const val SOLO_LECTURA = "SIMKL solo ha dado permiso de lectura y BalooTV necesita también guardar lo que ves. Pide otro código."
    const val NO_DISPONIBLE = "SIMKL no está disponible en esta versión de BalooTV."
    const val SESION_CADUCADA = "La sesión de SIMKL ha caducado. Vuelve a vincular la cuenta. Los datos de este dispositivo se conservan."
}
