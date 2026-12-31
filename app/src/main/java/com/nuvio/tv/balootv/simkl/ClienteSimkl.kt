package com.nuvio.tv.balootv.simkl

import android.util.Log
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.nuvio.tv.balootv.textos.Frases
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lo que puede salir mal al hablar con SIMKL. Ninguno lleva tokens en el mensaje. */
sealed class ErrorSimkl(mensaje: String) : Exception(mensaje) {
    /** No hay cuenta vinculada. */
    class SinSesion : ErrorSimkl(Frases.cuentas.simklSinVincular)

    /** La renovación ya no vale (o se revocó): hay que vincular otra vez. Lo de la tele no se toca. */
    class SesionCaducada : ErrorSimkl(Frases.cuentas.simklHaCaducado)

    /** La cuota del día está gastada hasta [hasta]. No es un fallo: se espera, sin reintentar. */
    class Cuota(val hasta: Long) : ErrorSimkl(Frases.cuentas.simklCuotaGastada(hasta))

    /** SIMKL respondió con un error. [error]: el campo `error` de la respuesta, si lo trae. */
    class Http(val codigo: Int, val error: String?) : ErrorSimkl(Frases.cuentas.simklRespondio(codigo, error))

    /**
     * Se pidió apuntar en pendientes algo que SIMKL ya tiene visto, empezado o en pausa. No se mueve: SIMKL guarda un
     * solo estado por título y pasarlo a pendientes le borraría la fecha en que se vio. El mensaje es el aviso.
     */
    class YaVisto : ErrorSimkl(Frases.cuentas.simklYaVisto)
}

/**
 * El cliente de SIMKL de BalooTV, escrito para la API V2 de hoy (api.simkl.org). Hace por cada petición:
 * - pone el token y lo renueva solo cuando le falta menos de un día o SIMKL dice 401 (una vez); si la renovación ya
 *   no vale, borra la sesión ([ErrorSimkl.SesionCaducada]) sin tocar nada de lo guardado en la tele;
 * - deja al menos un segundo entre escrituras (1 POST por segundo, docs «Rate limits»);
 * - con la cuota diaria gastada (`429 user_limit_exceeded`) no vuelve a llamar hasta que se renueva (medianoche de
 *   Nueva York o lo que diga `Retry-After`); un `429 rate_limit` o el `400 RATE_LIMIT` de 20 s se reintentan una vez.
 *
 * Una sola instancia por app: es la única dueña de la sesión, así que no hay dos renovaciones que se pisen.
 */
class ClienteSimkl(
    private val transporte: TransporteSimkl,
    private val almacen: AlmacenSesionSimkl,
    private val clientId: String,
    private val reloj: () -> Long = System::currentTimeMillis,
    private val esperar: suspend (Long) -> Unit = { delay(it) },
) {
    private val renovando = Mutex()
    private val escribiendo = Mutex()
    private var ultimaEscritura = 0L

    /** Peticiones con cuenta hechas desde que arrancó la app y lo último que dijo SIMKL que quedaba hoy. */
    @Volatile var peticiones = 0
        private set
    @Volatile var restantes: Int? = null
        private set

    val disponible: Boolean get() = clientId.isNotBlank()

    suspend fun get(ruta: String, parametros: Map<String, String> = emptyMap()): RespuestaSimkl =
        conToken(PeticionSimkl("GET", ruta, parametros))

    suspend fun post(ruta: String, cuerpo: String, parametros: Map<String, String> = emptyMap()): RespuestaSimkl =
        conToken(PeticionSimkl("POST", ruta, parametros, cuerpoJson = cuerpo))

    suspend fun delete(ruta: String): RespuestaSimkl = conToken(PeticionSimkl("DELETE", ruta))

    /** Lo público y gratis (fichas por id de SIMKL): sin token, como piden los docs, y sin contar en la cuota. */
    suspend fun publico(ruta: String, parametros: Map<String, String> = emptyMap()): RespuestaSimkl {
        val r = transporte.enviar(PeticionSimkl("GET", ruta, parametros))
        if (r.codigo !in 200..299) throw ErrorSimkl.Http(r.codigo, errorDe(r.cuerpo))
        return r
    }

    private suspend fun conToken(peticion: PeticionSimkl): RespuestaSimkl {
        val cuota = almacen.cuotaHasta()
        if (cuota > reloj()) throw ErrorSimkl.Cuota(cuota)
        var sesion = almacen.leer() ?: throw ErrorSimkl.SinSesion()
        if (sesion.caducaEn - reloj() < UN_DIA) sesion = renovar(sesion)
        var r = enviarConRitmo(peticion.copy(token = sesion.acceso))
        if (r.codigo == 401) {
            sesion = renovar(sesion, forzar = true)
            r = enviarConRitmo(peticion.copy(token = sesion.acceso))
            if (r.codigo == 401) {
                cerrarCaducada()
            }
        }
        val error = if (r.codigo == 429 || r.codigo == 400) errorDe(r.cuerpo) else null
        if (r.codigo == 429 && (error == "user_limit_exceeded" || error == "app_limit_exceeded")) {
            val hasta = r.cabecera("Retry-After")?.toLongOrNull()?.let { reloj() + it * 1_000L } ?: proximaMedianocheNuevaYork(reloj())
            almacen.guardarCuotaHasta(hasta)
            Log.w(TAG, "Cuota diaria de SIMKL gastada; se vuelve a intentar a partir de $hasta")
            throw ErrorSimkl.Cuota(hasta)
        }
        if ((r.codigo == 429 && error == "rate_limit") || (r.codigo == 400 && error.equals("rate_limit", ignoreCase = true))) {
            // Ráfaga o el candado de 20 s de una escritura anterior: se espera un poco y se repite una vez, sin bucles.
            esperar(if (r.codigo == 400) ESPERA_CANDADO else ESPERA_RAFAGA)
            r = enviarConRitmo(peticion.copy(token = sesion.acceso))
            // El candado dura lo que tarda la escritura anterior, pero la tabla de SIMKL habla de una ventana de 20 s:
            // si sigue puesto, una última vez pasada esa ventana (un «parar» perdido es un visto que no se apunta).
            if (r.codigo == 400 && errorDe(r.cuerpo).equals("rate_limit", ignoreCase = true)) {
                esperar(VENTANA_CANDADO)
                r = enviarConRitmo(peticion.copy(token = sesion.acceso))
            }
        }
        if (r.codigo !in 200..299) throw ErrorSimkl.Http(r.codigo, errorDe(r.cuerpo))
        return r
    }

    private suspend fun enviarConRitmo(peticion: PeticionSimkl): RespuestaSimkl {
        val r = if (peticion.metodo == "GET") {
            transporte.enviar(peticion)
        } else {
            escribiendo.withLock {
                val falta = ultimaEscritura + ENTRE_ESCRITURAS - reloj()
                if (falta > 0) esperar(falta)
                try { transporte.enviar(peticion) } finally { ultimaEscritura = reloj() }
            }
        }
        peticiones++
        r.cabecera("X-RateLimit-Remaining")?.toIntOrNull()?.let { restantes = it }
        Log.d(TAG, "${peticion.metodo} ${peticion.ruta} → ${r.codigo} · peticiones=$peticiones quedan=${restantes ?: "?"}")
        return r
    }

    /**
     * Renueva el token, una renovación a la vez. Si otra petición ya lo renovó mientras se esperaba, vale el suyo. Sin
     * [forzar] (el aviso de que caduca pronto) no se renueva uno al que aún le queda más de un día.
     */
    private suspend fun renovar(vieja: SesionSimkl, forzar: Boolean = false): SesionSimkl = renovando.withLock {
        val actual = almacen.leer() ?: throw ErrorSimkl.SinSesion()
        if (actual.acceso != vieja.acceso) return actual
        if (!forzar && actual.caducaEn - reloj() >= UN_DIA) return actual
        val r = transporte.enviar(
            PeticionSimkl(
                "POST", "/oauth2/token",
                formulario = mapOf("grant_type" to "refresh_token", "client_id" to clientId, "refresh_token" to actual.renovacion),
            )
        )
        peticiones++
        if (r.codigo in 200..299) {
            val nueva = tokens(r.cuerpo, actual.usuario) ?: throw ErrorSimkl.Http(r.codigo, Frases.cuentas.simklRespuestaSinToken)
            almacen.guardar(nueva)
            return nueva
        }
        // 400 invalid_grant / 401: la renovación ya no vale (180 días sin usar o revocada). Se pide vincular otra vez.
        // Otro 400 (ritmo, petición rara) no cierra la sesión: se vuelve a probar la próxima vez.
        if (r.codigo == 401 || (r.codigo == 400 && errorDe(r.cuerpo) == "invalid_grant")) {
            cerrarCaducada()
        }
        throw ErrorSimkl.Http(r.codigo, errorDe(r.cuerpo))
    }

    /** Borra la sesión (lo guardado en la tele se queda) y deja dicho que hay que vincular otra vez. */
    private suspend fun cerrarCaducada(): Nothing {
        almacen.guardar(null)
        almacen.marcarCaducada(true)
        Log.w(TAG, "La renovación de SIMKL ya no vale: hay que vincular otra vez")
        throw ErrorSimkl.SesionCaducada()
    }

    /** La sesión de una respuesta de `/oauth2/token`; null si no trae los dos tokens. */
    fun tokens(cuerpo: String, usuario: String?): SesionSimkl? {
        val j = objeto(cuerpo) ?: return null
        val acceso = j.texto("access_token") ?: return null
        val renovacion = j.texto("refresh_token") ?: return null
        val dura = j.get("expires_in")?.takeIf { !it.isJsonNull }?.asLong ?: SIETE_DIAS_S
        return SesionSimkl(acceso, renovacion, reloj() + dura * 1_000L, usuario)
    }

    /** Pide el código para vincular la tele (device code V2). Lo que haga falta escribir, también en el móvil. */
    suspend fun pedirCodigo(): RespuestaSimkl = transporte.enviar(
        PeticionSimkl("POST", "/oauth2/device", formulario = mapOf("client_id" to clientId, "scope" to ALCANCE))
    )

    /** Pregunta si ya se aprobó el código. */
    suspend fun preguntarCodigo(deviceCode: String): RespuestaSimkl = transporte.enviar(
        PeticionSimkl(
            "POST", "/oauth2/token",
            formulario = mapOf(
                "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                "client_id" to clientId,
                "device_code" to deviceCode,
            ),
        )
    )

    /** Cierra el vínculo en SIMKL (revocar uno de los dos tokens los revoca ambos) y lo borra de la tele. */
    suspend fun desvincular() {
        val sesion = almacen.leer()
        almacen.guardar(null)
        almacen.guardarCuotaHasta(0L)
        almacen.marcarCaducada(false)
        if (sesion != null) runCatching {
            transporte.enviar(
                PeticionSimkl("POST", "/oauth2/revoke", formulario = mapOf("client_id" to clientId, "token" to sesion.renovacion))
            )
        }
    }

    companion object {
        private const val TAG = "SIMKL"
        const val ALCANCE = "media:read media:write"
        const val UN_DIA = 24L * 60 * 60 * 1_000
        const val SIETE_DIAS_S = 7L * 24 * 60 * 60
        const val ENTRE_ESCRITURAS = 1_100L
        const val ESPERA_RAFAGA = 1_500L
        const val ESPERA_CANDADO = 3_000L
        const val VENTANA_CANDADO = 20_000L

        fun objeto(cuerpo: String): JsonObject? =
            runCatching { JsonParser.parseString(cuerpo) }.getOrNull()?.takeIf { it.isJsonObject }?.asJsonObject

        fun errorDe(cuerpo: String): String? = objeto(cuerpo)?.texto("error")

        /**
         * ¿Es un límite de ritmo y no un rechazo? Un 429 que no es la cuota del día (esa es [ErrorSimkl.Cuota]) o el
         * `400 rate_limit` del candado de las escrituras de scrobble, que siguen ahí tras los reintentos.
         */
        fun esLimiteDeRitmo(e: ErrorSimkl.Http): Boolean =
            e.codigo == 429 || (e.codigo == 400 && e.error.equals("rate_limit", ignoreCase = true))

        /** La cuota de SIMKL se renueva a medianoche de Nueva York, para todos a la vez. */
        fun proximaMedianocheNuevaYork(ahora: Long): Long {
            val ny = ZoneId.of("America/New_York")
            val hoy = java.time.Instant.ofEpochMilli(ahora).atZone(ny).toLocalDate()
            return ZonedDateTime.of(hoy.plusDays(1).atStartOfDay(), ny).toInstant().toEpochMilli()
        }
    }
}

internal fun JsonObject.texto(clave: String): String? =
    get(clave)?.takeIf { it.isJsonPrimitive }?.asString?.takeIf { it.isNotBlank() }
