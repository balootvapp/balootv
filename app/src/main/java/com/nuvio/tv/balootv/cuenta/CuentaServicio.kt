package com.nuvio.tv.balootv.cuenta

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneOffset

/**
 * Estado del servicio vinculado para Ajustes y el primer arranque. No se avisa antes de que caduque (TorBox se
 * renueva solo; Real-Debrid y Premiumize se pagan por días): solo se dice «caducada» si de verdad ha pasado la fecha.
 */
sealed interface EstadoServicio {
    data object Funciona : EstadoServicio
    data object Caducada : EstadoServicio
    /** El servicio no reconoce la clave (mal copiada, o la cuenta la cambió). */
    data object ClaveMala : EstadoServicio
    data object SinConexion : EstadoServicio
}

object Caducidad {

    /** `expiraIso`: la fecha de caducidad en ISO 8601 (`premium_expires_at` de TorBox, `expiration` de Real-Debrid). */
    fun estado(expiraIso: String?, hoy: LocalDate): EstadoServicio {
        val caduca = expiraIso?.takeIf { it.isNotBlank() }
            ?.let { runCatching { OffsetDateTime.parse(it).withOffsetSameInstant(ZoneOffset.UTC).toLocalDate() }.getOrNull() }
            ?: return EstadoServicio.SinConexion
        return segun(caduca, hoy)
    }

    /** `segundos`: `premium_until` de Premiumize (Unix); null es una cuenta gratis, sin nada que reproducir. */
    fun estado(segundos: Long?, hoy: LocalDate): EstadoServicio {
        if (segundos == null || segundos <= 0) return EstadoServicio.Caducada
        return segun(Instant.ofEpochSecond(segundos).atOffset(ZoneOffset.UTC).toLocalDate(), hoy)
    }

    private fun segun(caduca: LocalDate, hoy: LocalDate) = if (caduca.isBefore(hoy)) EstadoServicio.Caducada else EstadoServicio.Funciona
}

/**
 * Lee la cuenta del servicio en uso: TorBox `/v1/api/user/me`, Real-Debrid `/rest/1.0/user`, Premiumize
 * `/api/account/info` (este responde 200 también con la clave mala: el error va en `status`). Va con agente de
 * usuario propio (TorBox rechaza las peticiones sin él). Un fallo de red es «Sin conexión»: Ajustes nunca se rompe
 * por el servicio. [base] solo cambia en las pruebas.
 */
class CuentaServicio(
    private val http: OkHttpClient,
    private val enUso: ClaveEnUso,
    private val version: String,
    private val base: String? = null,
) {
    suspend fun estado(hoy: LocalDate = LocalDate.now()): EstadoServicio = withContext(Dispatchers.IO) {
        if (!enUso.vinculada) return@withContext EstadoServicio.SinConexion
        runCatching {
            val (camino, raiz) = when (enUso.servicio) {
                Servicio.TORBOX -> "/v1/api/user/me" to "https://api.torbox.app"
                Servicio.REAL_DEBRID -> "/rest/1.0/user" to "https://api.real-debrid.com"
                Servicio.PREMIUMIZE -> "/api/account/info" to "https://www.premiumize.me"
            }
            val url = (base ?: raiz).toHttpUrl().newBuilder().addPathSegments(camino.trimStart('/')).apply {
                // Premiumize: la clave API va como `apikey` (comprobado con curl).
                if (enUso.servicio == Servicio.PREMIUMIZE) addQueryParameter("apikey", enUso.clave.trim())
            }.build()
            val peticion = Request.Builder()
                .url(url)
                .apply { if (enUso.servicio != Servicio.PREMIUMIZE) header("Authorization", "Bearer ${enUso.clave.trim()}") }
                .header("User-Agent", "BalooTV/$version")
                .build()
            http.newCall(peticion).execute().use { r ->
                if (r.code == 401) return@use EstadoServicio.ClaveMala
                // Real-Debrid: 403 es una cuenta bloqueada; TorBox lo da sin agente de usuario.
                if (r.code == 403 && enUso.servicio == Servicio.REAL_DEBRID) return@use EstadoServicio.Caducada
                val cuerpo = r.body?.string()
                if (!r.isSuccessful || cuerpo == null) return@use EstadoServicio.SinConexion
                leer(JsonParser.parseString(cuerpo).asJsonObject, hoy)
            }
        }.getOrDefault(EstadoServicio.SinConexion)
    }

    private fun leer(json: JsonObject, hoy: LocalDate): EstadoServicio = when (enUso.servicio) {
        Servicio.TORBOX -> Caducidad.estado(json.getAsJsonObject("data")?.texto("premium_expires_at"), hoy)
        Servicio.REAL_DEBRID ->
            if (json.texto("type") != "premium") EstadoServicio.Caducada else Caducidad.estado(json.texto("expiration"), hoy)
        Servicio.PREMIUMIZE ->
            if (json.texto("status") != "success") EstadoServicio.ClaveMala
            // Una cuenta gratis da null (o algo que no es un número): sin suscripción.
            else Caducidad.estado(json.get("premium_until")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong, hoy)
    }

    private fun JsonObject.texto(campo: String): String? = get(campo)?.takeIf { it.isJsonPrimitive }?.asString
}
