package com.nuvio.tv.balootv.simkl

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** Una petición a la API de SIMKL, sin las cabeceras ni los parámetros comunes (los pone [ClienteSimkl]). */
data class PeticionSimkl(
    val metodo: String,
    val ruta: String,
    val parametros: Map<String, String> = emptyMap(),
    val cuerpoJson: String? = null,
    val formulario: Map<String, String>? = null,
    /** El token de acceso; null en lo público y en el vínculo. Nunca se registra. */
    val token: String? = null,
)

data class RespuestaSimkl(val codigo: Int, val cuerpo: String, val cabeceras: Map<String, String> = emptyMap()) {
    fun cabecera(nombre: String): String? = cabeceras.entries.firstOrNull { it.key.equals(nombre, ignoreCase = true) }?.value
}

/** El cable: OkHttp en la app; en las pruebas, respuestas grabadas. */
fun interface TransporteSimkl {
    suspend fun enviar(peticion: PeticionSimkl): RespuestaSimkl
}

/**
 * El transporte de verdad. Pone los tres parámetros que SIMKL pide en cada dirección (`client_id`, `app-name`,
 * `app-version`) y un `User-Agent` descriptivo (api.simkl.org/conventions/headers).
 */
class TransporteOkHttpSimkl(
    private val http: OkHttpClient,
    private val clientId: String,
    private val version: String,
    private val base: String = BASE,
) : TransporteSimkl {

    override suspend fun enviar(peticion: PeticionSimkl): RespuestaSimkl = withContext(Dispatchers.IO) {
        val url = (base + peticion.ruta).toHttpUrl().newBuilder()
            .addQueryParameter("client_id", clientId)
            .addQueryParameter("app-name", NOMBRE_APP)
            .addQueryParameter("app-version", version)
            .apply { peticion.parametros.forEach { (k, v) -> addQueryParameter(k, v) } }
            .build()
        val cuerpo = when {
            peticion.formulario != null -> FormBody.Builder().apply { peticion.formulario.forEach { (k, v) -> add(k, v) } }.build()
            peticion.cuerpoJson != null -> peticion.cuerpoJson.toRequestBody(JSON)
            peticion.metodo == "POST" -> "{}".toRequestBody(JSON)
            else -> null
        }
        val req = Request.Builder().url(url)
            .header("User-Agent", "BalooTV/$version (Android TV)")
            .apply { peticion.token?.let { header("Authorization", "Bearer $it") } }
            .method(peticion.metodo, cuerpo)
            .build()
        http.newCall(req).execute().use { r ->
            RespuestaSimkl(r.code, r.body?.string().orEmpty(), r.headers.toMap())
        }
    }

    companion object {
        const val BASE = "https://api.simkl.com"
        const val NOMBRE_APP = "balootv"
        private val JSON = "application/json".toMediaType()
    }
}
