package com.nuvio.tv.balootv.ui.cabecera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import coil3.size.Size
import coil3.transform.Transformation
import kotlin.math.roundToInt

/** Qué hacer con [logo], mirando una muestra pequeña de sus píxeles. Tiene que estar en memoria normal, no en la de la GPU. */
internal fun tratoDe(logo: Bitmap): TratoLogo {
    val w = TratoLogo.ANCHO_MUESTRA
    val h = (w * logo.height / logo.width.toFloat()).roundToInt().coerceIn(1, 2 * w)
    val chica = Bitmap.createScaledBitmap(logo, w, h, true)
    val pixeles = IntArray(w * h)
    chica.getPixels(pixeles, 0, w, 0, 0, w, h)
    if (chica !== logo) chica.recycle()
    return TratoLogo.de(pixeles)
}

internal fun enBlanco(logo: Bitmap): Bitmap = Bitmap.createBitmap(logo.width, logo.height, Bitmap.Config.ARGB_8888).also {
    Canvas(it).drawBitmap(logo, 0f, 0f, Paint().apply { colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN) })
}

/** El logotipo no se leería sobre un fondo oscuro ni pintado en blanco: va el nombre escrito. */
internal class LogoIlegible : Exception("El logotipo no se leería sobre un fondo oscuro")

/**
 * Lo de [TratoLogo] para un logotipo que pide Coil (la ficha y la pausa): lo entrega ya legible y, si no hay manera, la petición
 * falla con [LogoIlegible], que quien la pinta trata igual que una imagen que no ha llegado.
 */
internal object LogoLegible : Transformation() {
    override val cacheKey = "logo-legible"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap = when (tratoDe(input)) {
        TratoLogo.TAL_CUAL -> input
        TratoLogo.EN_BLANCO -> enBlanco(input)
        TratoLogo.NOMBRE -> throw LogoIlegible()
    }
}
