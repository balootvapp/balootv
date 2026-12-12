package com.nuvio.tv.balootv.reproductor

import androidx.media3.common.PlaybackException
import com.nuvio.tv.data.local.InternalPlayerEngine

/**
 * Cuándo un fallo del decodificador de vídeo de ExoPlayer pasa solo a mpv, que decodifica por programa lo que el
 * hardware de la tele no sabe.
 */
object RescateMpv {
    const val ERROR_INICIO_DECODIFICADOR = PlaybackException.ERROR_CODE_DECODER_INIT_FAILED
    const val ERROR_DECODIFICANDO = PlaybackException.ERROR_CODE_DECODING_FAILED
    const val ERROR_FORMATO_NO_ADMITIDO = PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED
    const val ERROR_FORMATO_EXCEDE = PlaybackException.ERROR_CODE_DECODING_FORMAT_EXCEEDS_CAPABILITIES

    fun debePasar(
        codigoError: Int,
        mimeFallido: String?,
        motorActual: InternalPlayerEngine,
        url: String,
        urlYaRescatada: String?,
    ): Boolean {
        if (motorActual != InternalPlayerEngine.EXOPLAYER) return false
        if (url == urlYaRescatada) return false
        if (codigoError !in ERRORES_DECODIFICADOR) return false
        val mime = mimeFallido?.lowercase() ?: return false
        // Lo que la tele decodifica bien por hardware sigue como hoy (reintentos y, si no, otra fuente).
        return mime.startsWith("video/") && mime !in FIABLES_EN_LA_TELE
    }

    /**
     * Motor con el que arranca un enlace. Los reinicios del mismo enlace sin motor indicado (reintento automático,
     * botón Reintentar, cambio de pista) siguen en mpv si ese enlace ya se rescató; si no, volverían a ExoPlayer, que
     * falla igual, y como el rescate es una vez por enlace acabaría en error. Un motor pedido a propósito manda.
     */
    fun motorAlIniciar(
        motorPedido: InternalPlayerEngine?,
        url: String,
        urlYaRescatada: String?,
    ): InternalPlayerEngine? = motorPedido
        ?: InternalPlayerEngine.MVP_PLAYER.takeIf { urlYaRescatada != null && url == urlYaRescatada }

    private val ERRORES_DECODIFICADOR = setOf(
        ERROR_INICIO_DECODIFICADOR, ERROR_DECODIFICANDO, ERROR_FORMATO_NO_ADMITIDO, ERROR_FORMATO_EXCEDE,
    )

    private val FIABLES_EN_LA_TELE = setOf(
        "video/avc", "video/hevc", "video/dolby-vision", "video/av01", "video/x-vnd.on2.vp9",
    )
}
