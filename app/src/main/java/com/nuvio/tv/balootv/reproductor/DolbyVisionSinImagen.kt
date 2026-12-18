package com.nuvio.tv.balootv.reproductor

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Dolby Vision perfil 8 lleva debajo un HEVC normal (HDR10 o SDR). En la tele, el decodificador de Dolby Vision dice
 * admitir algunos de estos vídeos (un 1080p dvhe.08.06), los acepta y no saca ninguna imagen ni da error; el mismo
 * perfil y nivel en 4K sí sale, así que las capacidades no los distinguen. Si con datos ya cargados no llega la
 * primera imagen en [ESPERA_MS] (reloj real), se reintenta la misma fuente desde el mismo punto por el decodificador
 * HEVC, sin contarlo como salto ni como fallo de la fuente. Si así sale, la combinación se recuerda en la tele
 * ([MemoriaDolbyVision]) y la próxima vez va directa por HEVC. Si tampoco sale, sigue el salto de siempre.
 */
object DolbyVisionSinImagen {
    /** Lo cargado por delante a partir de lo cual el decodificador ya tiene con qué sacar imagen. */
    const val CARGADO_MIN_MS = 4_000L
    /** Lo que se espera la primera imagen desde que hay [CARGADO_MIN_MS] cargados. El 4K que funciona tarda 1-2 s. */
    const val ESPERA_MS = 8_000L

    /**
     * [SALTAR]: ya se reintentó por HEVC y tampoco hay imagen con [ESPERA_MS] cargados; se salta de fuente sin esperar
     * al plazo general. Medido en la tele con un 1080p dvhe.08.06: ni el decodificador de Dolby Vision ni el HEVC llegan
     * a leer la cabecera del vídeo (no hay cambio de formato de salida ni ningún fotograma), así que esperar más no sirve.
     */
    enum class Veredicto { ESPERAR, REINTENTAR_HEVC, SALTAR, DEJAR }

    /** Perfil de Dolby Vision de la cadena de códec («dvhe.08.06» da 8); null si no es Dolby Vision. */
    fun perfil(codecs: String?): Int? {
        if (codecs.isNullOrBlank()) return null
        val m = Regex("^(?:dvhe|dvh1|dvav|dva1)\\.(\\d+)").find(codecs.trim().lowercase()) ?: return null
        return m.groupValues[1].toIntOrNull()
    }

    /** Perfil, nivel y tamaño: «dvhe.08.06 a 1080p». null si no es Dolby Vision perfil 8 o no se sabe el tamaño. */
    fun clave(codecs: String?, ancho: Int, alto: Int): String? {
        if (perfil(codecs) != 8 || ancho <= 0 || alto <= 0) return null
        val tamano = when {
            ancho <= 1280 && alto <= 720 -> "720p"
            ancho <= 1920 && alto <= 1080 -> "1080p"
            else -> "2160p"
        }
        return "${codecs!!.trim().lowercase()} a $tamano"
    }

    /**
     * [clave]: la de [clave], null si no es Dolby Vision 8. [decodificadorDv]: lo decodifica el de Dolby Vision.
     * [msConDatos]: desde que hay [CARGADO_MIN_MS] cargados, negativo si aún no. [plazoAgotado]: se cumplió el plazo
     * general sin imagen y, antes de saltar de fuente, se prueba por HEVC si hay datos cargados. Con [yaReintentada], el
     * decodificador ya es el HEVC: si con [ESPERA_MS] cargados sigue sin imagen, [Veredicto.SALTAR].
     */
    fun evaluar(
        clave: String?,
        decodificadorDv: Boolean,
        yaReintentada: Boolean,
        primeraImagen: Boolean,
        hayError: Boolean,
        msConDatos: Long,
        plazoAgotado: Boolean = false,
    ): Veredicto = when {
        clave == null || primeraImagen || hayError -> Veredicto.DEJAR
        yaReintentada -> if (!decodificadorDv && msConDatos >= ESPERA_MS) Veredicto.SALTAR else Veredicto.DEJAR
        !decodificadorDv -> Veredicto.DEJAR
        msConDatos < 0 -> if (plazoAgotado) Veredicto.DEJAR else Veredicto.ESPERAR
        plazoAgotado || msConDatos >= ESPERA_MS -> Veredicto.REINTENTAR_HEVC
        else -> Veredicto.ESPERAR
    }
}

/**
 * Las combinaciones de Dolby Vision 8 (perfil, nivel y tamaño) que en esta tele no dieron imagen con el decodificador
 * de Dolby Vision y sí con el HEVC. [enPrueba]: la del reintento en curso, que solo se guarda si sale la imagen.
 */
class MemoriaDolbyVision(iniciales: Set<String>, private val guardar: (Set<String>) -> Unit) {
    private val recordadas: MutableSet<String> = ConcurrentHashMap.newKeySet<String>().apply { addAll(iniciales) }

    @Volatile
    var enPrueba: String? = null
        private set

    fun porHevc(clave: String?): Boolean = clave != null && (clave in recordadas || clave == enPrueba)

    fun probar(clave: String) { enPrueba = clave }

    /** Por HEVC sí hubo imagen: se recuerda. true si es nueva. */
    fun confirmar(clave: String): Boolean {
        if (enPrueba == clave) enPrueba = null
        if (!recordadas.add(clave)) return false
        guardar(recordadas.toSet())
        return true
    }

    /** Por HEVC tampoco (o se dejó a medias): no se recuerda nada. */
    fun descartar() { enPrueba = null }

    companion object {
        private const val FICHERO = "balootv_dolby_vision"
        private const val CLAVE = "por_hevc"

        @Volatile
        private var unica: MemoriaDolbyVision? = null

        fun deLaApp(context: Context): MemoriaDolbyVision = unica ?: synchronized(this) {
            unica ?: run {
                val prefs = context.applicationContext.getSharedPreferences(FICHERO, Context.MODE_PRIVATE)
                MemoriaDolbyVision(prefs.getStringSet(CLAVE, emptySet()).orEmpty()) { prefs.edit().putStringSet(CLAVE, it).apply() }
            }.also { unica = it }
        }
    }
}
