package com.nuvio.tv.balootv.fuentes

import android.content.Context
import android.media.MediaCodecList
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioCapabilitiesReceiver

/**
 * Lo que el aparato decodifica, mirado una vez al arrancar. Se pregunta a los decodificadores y no a la
 * pantalla: hay teles que dicen que su pantalla es 1920 × 1080 aunque decodifican 4K y Dolby Vision.
 * Con 4K y Dolby Vision las preferencias son las de siempre; en un aparato de 1080p (el Fire TV Stick HD) cambian.
 */
object CapacidadesAparato {

    private const val TAG = "BalooAparato"
    private val VIDEO = setOf("video/hevc", "video/avc", "video/av01", "video/x-vnd.on2.vp9")

    fun detectar() {
        runCatching {
            val decodificadores = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.filterNot { it.isEncoder }
            val cuatroK = decodificadores.any { info ->
                info.supportedTypes.any { tipo ->
                    tipo.lowercase() in VIDEO && runCatching {
                        info.getCapabilitiesForType(tipo).videoCapabilities?.isSizeSupported(3840, 2160) == true
                    }.getOrDefault(false)
                }
            }
            val dolbyVision = decodificadores.any { info -> info.supportedTypes.any { it.equals("video/dolby-vision", ignoreCase = true) } }
            val alto = if (cuatroK) 2160 else 1080
            PreferenciasAparato.fijar(PreferenciasAparato.para(alto, dolbyVision))
            Log.i(TAG, "Decodifica hasta ${alto}p; Dolby Vision: $dolbyVision")
        }.onFailure { Log.w(TAG, "No se han podido leer las capacidades; quedan las preferencias por defecto", it) }
    }

    @OptIn(UnstableApi::class)
    private var sonido: AudioCapabilitiesReceiver? = null

    /**
     * Qué sonido sin pérdida sale sin convertir, ahora y cada vez que cambie (la barra puede encenderse después). Solo lo usa
     * «Calidad automática» en Máxima, así que no se mira hasta que se elige. Repetirlo no hace nada.
     */
    @OptIn(UnstableApi::class)
    @Synchronized
    fun vigilarSonido(context: Context) {
        if (sonido != null) return
        runCatching {
            val receptor = AudioCapabilitiesReceiver(context.applicationContext, { apuntarSonido(it) }, AudioAttributes.DEFAULT, null)
            apuntarSonido(receptor.register())
            sonido = receptor
        }.onFailure { Log.w(TAG, "No se ha podido leer el sonido que admite; se cuenta como que no admite TrueHD ni DTS-HD", it) }
    }

    @OptIn(UnstableApi::class)
    private fun apuntarSonido(c: AudioCapabilities) {
        val admite = buildSet {
            if (c.supportsEncoding(C.ENCODING_DOLBY_TRUEHD)) add(Audio.TRUEHD)
            if (c.supportsEncoding(C.ENCODING_DTS_HD)) add(Audio.DTSHD)
        }
        PreferenciasAparato.fijarAudioSinPerdida(admite)
        Log.i(TAG, "Sonido sin pérdida que admite: ${admite.ifEmpty { "ninguno" }}")
    }
}
