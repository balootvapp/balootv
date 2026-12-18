package com.nuvio.tv.ui.screens.player

import android.media.MediaCodecList
import android.os.Build
import android.util.Log
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer

private val HARDWARE_FIRST_VIDEO_TYPES = setOf(
    MimeTypes.VIDEO_H264,
    MimeTypes.VIDEO_H265,
    MimeTypes.VIDEO_VP9,
    MimeTypes.VIDEO_AV1,
    MimeTypes.VIDEO_DOLBY_VISION,
)

private val SOFTWARE_DECODER_PREFIXES = listOf("omx.google.", "c2.android.", "c2.google.", "omx.ffmpeg.")

/**
 * Android's software decoders are left out only when a hardware decoder supports this exact format
 * (profile, level, size), so a stream beyond the hardware still plays in software.
 */
internal fun <T> hardwareFirstVideoDecoders(
    mimeType: String?,
    decoders: List<T>,
    isSoftware: (T) -> Boolean,
    supportsFormat: (T) -> Boolean,
): List<T> {
    if (mimeType !in HARDWARE_FIRST_VIDEO_TYPES) return decoders
    val hardware = decoders.filterNot(isSoftware)
    return if (hardware.any(supportsFormat)) hardware else decoders
}

internal fun hardwareFirstVideoDecoders(format: Format, decoders: List<MediaCodecInfo>): List<MediaCodecInfo> =
    hardwareFirstVideoDecoders(format.sampleMimeType, decoders, ::isSoftwareDecoder) {
        runCatching { it.isFormatSupported(format) }.getOrDefault(false)
    }

/** Perfil de Dolby Vision de la cadena de códec («dvhe.08.06» da 8); null si no es Dolby Vision. */
internal fun perfilDolbyVision(codecs: String?): Int? = com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.perfil(codecs)

/**
 * Dolby Vision perfil 8 lleva debajo un HEVC normal (HDR10 o SDR). Si ningún decodificador de Dolby Vision admite
 * este flujo según sus capacidades (perfil, nivel, tamaño y fotogramas) y uno HEVC sí, el HEVC va primero: el de
 * Dolby Vision acepta el flujo, no saca ninguna imagen y no da error, y la reproducción se queda parada en 0.
 * Los de Dolby Vision quedan detrás como reserva. Otros perfiles (el 5 no tiene capa HEVC) no se tocan.
 * [alternativos] trae los HEVC si la lista no los incluye. Con [forzar] el HEVC va primero aunque el de Dolby Vision
 * diga admitirlo: esta combinación ya se quedó sin imagen con él en esta tele (MemoriaDolbyVision).
 */
internal fun <T> dolbyVisionPorHevcSiNoCabe(
    perfilDv: Int?,
    decoders: List<T>,
    esDolbyVision: (T) -> Boolean,
    admite: (T) -> Boolean,
    alternativos: () -> List<T> = { emptyList() },
    forzar: Boolean = false,
): List<T> {
    if (perfilDv != 8) return decoders
    val dv = decoders.filter(esDolbyVision)
    if (dv.isEmpty() || (!forzar && dv.any(admite))) return decoders
    val hevc = decoders.filterNot(esDolbyVision).filter(admite)
        .ifEmpty { alternativos().filter { !esDolbyVision(it) && admite(it) } }
    if (hevc.isEmpty()) return decoders
    return hevc + decoders.filterNot { it in hevc }
}

internal const val TAG_DOLBY_VISION = "BalooTV/DV"

/** The platform video renderer with [hardwareFirstVideoDecoders] applied to its decoder list. */
internal class HardwareFirstVideoRenderer(
    builder: MediaCodecVideoRenderer.Builder,
    private val memoriaDv: com.nuvio.tv.balootv.reproductor.MemoriaDolbyVision? = null,
) : MediaCodecVideoRenderer(builder) {
    override fun getDecoderInfos(
        mediaCodecSelector: MediaCodecSelector,
        format: Format,
        requiresSecureDecoder: Boolean,
    ): List<MediaCodecInfo> {
        val base = super.getDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder)
        val ordenados = if (format.sampleMimeType == MimeTypes.VIDEO_DOLBY_VISION) {
            val admite: (MediaCodecInfo) -> Boolean = { runCatching { it.isFormatSupported(format) }.getOrDefault(false) }
            val perfil = perfilDolbyVision(format.codecs)
            val clave = com.nuvio.tv.balootv.reproductor.DolbyVisionSinImagen.clave(format.codecs, format.width, format.height)
            val forzar = memoriaDv?.porHevc(clave) == true
            dolbyVisionPorHevcSiNoCabe(
                perfil,
                base,
                esDolbyVision = { it.codecMimeType == MimeTypes.VIDEO_DOLBY_VISION },
                admite = admite,
                alternativos = {
                    runCatching {
                        MediaCodecUtil.getAlternativeDecoderInfos(mediaCodecSelector, format, requiresSecureDecoder, false)
                    }.getOrDefault(emptyList())
                },
                forzar = forzar,
            ).also { lista ->
                if (perfil != null) {
                    val desvio = lista.firstOrNull()?.codecMimeType != base.firstOrNull()?.codecMimeType
                    val motivo = when {
                        !desvio -> "decodificador "
                        forzar -> "en esta tele no dio imagen con el decodificador de Dolby Vision ($clave), va por HEVC "
                        else -> "el decodificador de Dolby Vision no lo admite, va por HEVC "
                    }
                    Log.i(
                        TAG_DOLBY_VISION,
                        "Dolby Vision ${format.codecs} ${format.width}x${format.height}@${format.frameRate}: " + motivo +
                            "${lista.firstOrNull()?.name} (admitidos: ${base.filter(admite).map { it.name }})"
                    )
                }
            }
        } else {
            base
        }
        return hardwareFirstVideoDecoders(format, ordenados)
    }
}

private val decodificadoresDv = java.util.concurrent.ConcurrentHashMap<String, Boolean>()

/** ¿El decodificador [nombre] es de Dolby Vision? Lo dice la lista de códecs de la tele (se mira una vez por nombre). */
internal fun esDecodificadorDolbyVision(nombre: String): Boolean = decodificadoresDv.getOrPut(nombre) {
    runCatching {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos.firstOrNull { !it.isEncoder && it.name == nombre }
            ?.supportedTypes?.any { it.equals(MimeTypes.VIDEO_DOLBY_VISION, ignoreCase = true) }
    }.getOrNull() ?: nombre.contains("dolby", ignoreCase = true)
}

internal fun isSoftwareDecoder(info: MediaCodecInfo): Boolean =
    info.softwareOnly || hasSoftwareDecoderName(info.name)

internal fun hasSoftwareDecoderName(name: String): Boolean {
    val lower = name.lowercase()
    return SOFTWARE_DECODER_PREFIXES.any { lower.startsWith(it) }
}

/** Extension decoders (libdav1d, libgav1, ffmpeg) are always software. */
internal fun isSoftwareVideoDecoderName(name: String, softwareOnlyNames: Set<String>): Boolean {
    val lower = name.lowercase()
    return lower in softwareOnlyNames ||
        hasSoftwareDecoderName(lower) ||
        lower.startsWith("lib") ||
        lower.startsWith("ffmpeg")
}

internal val softwareOnlyDecoderNames: Set<String> by lazy {
    if (Build.VERSION.SDK_INT < 29) return@lazy emptySet()
    runCatching {
        MediaCodecList(MediaCodecList.ALL_CODECS).codecInfos
            .filter { !it.isEncoder && it.isSoftwareOnly }
            .map { it.name.lowercase() }
            .toSet()
    }.getOrDefault(emptySet())
}
