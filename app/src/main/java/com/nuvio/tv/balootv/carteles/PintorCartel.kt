package com.nuvio.tv.balootv.carteles

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.res.ResourcesCompat
import com.nuvio.tv.R
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.balootv.ui.cabecera.TratoLogo
import com.nuvio.tv.balootv.ui.cabecera.tratoDe
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pinta un cartel entero (imagen, degradado, logotipo y letras) en una sola imagen, fuera del hilo de la interfaz: al
 * desplazar una fila, un cartel de cualquier estilo cuesta lo mismo que el de siempre, copiar una imagen. Todo en el
 * lienzo de [PlanoCartel]; aquí no se decide nada.
 */
class PintorCartel(context: Context) {
    private val inter: Typeface = ResourcesCompat.getFont(context, R.font.inter_variable) ?: Typeface.DEFAULT
    // La letra estrecha de Android (Roboto Condensed).
    private val estrecha: Typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    // La marcada, ya con su peso (600): solo se lee si se usa.
    private val oswald: Typeface by lazy {
        runCatching { ResourcesCompat.getFont(context, R.font.oswald_semibold) }.getOrNull() ?: estrecha
    }
    private val tipos = HashMap<String, Typeface>()

    /** El tipo de letra de Inter con su peso y su corte según el tamaño al que se ve en la tele (0,4 px por unidad). */
    private fun pon(p: Paint, tamano: Float, peso: Int, letra: LetraPlano, espaciado: Float) {
        p.textSize = tamano
        p.letterSpacing = espaciado
        if (letra != LetraPlano.INTER) { p.typeface = if (letra == LetraPlano.OSWALD) oswald else estrecha; return }
        val corte = (tamano * PX_POR_UNIDAD).coerceIn(14f, 32f).toInt()
        p.typeface = synchronized(tipos) {
            tipos.getOrPut("$peso|$corte") {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) Typeface.create(inter, Typeface.BOLD)
                else Paint().apply { typeface = inter; fontVariationSettings = "'wght' $peso, 'opsz' $corte" }.typeface
            }
        }
    }

    val medidor = Medidor { texto, tamano, peso, letra, espaciado ->
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
            .apply { pon(this, tamano, peso, letra, espaciado) }.measureText(texto)
    }

    /** La muestra de la que sale la luz de la imagen, ya recortada a 2:3. */
    fun luzDe(imagen: Bitmap): LuzCartel {
        val m = Bitmap.createBitmap(ColorCartel.ANCHO_MUESTRA, ColorCartel.ALTO_MUESTRA, Bitmap.Config.ARGB_8888)
        val c = Canvas(m)
        // De una reducida a la mitad varias veces, que si no se salta píxeles y el color baila.
        var chica = imagen
        while (chica.width > 2 * m.width && chica.height > 2 * m.height) {
            val otra = Bitmap.createScaledBitmap(chica, chica.width / 2, chica.height / 2, true)
            if (chica !== imagen) chica.recycle()
            chica = otra
        }
        cubrir(c, chica, RectF(0f, 0f, m.width.toFloat(), m.height.toFloat()), .5f, Paint(Paint.FILTER_BITMAP_FLAG))
        if (chica !== imagen) chica.recycle()
        val p = IntArray(m.width * m.height)
        m.getPixels(p, 0, m.width, 0, 0, m.width, m.height)
        m.recycle()
        return ColorCartel.luzDe(p)
    }

    /** Lo que se mira de un logotipo, con [ColorCartel.ANCHO_LOGO] píxeles por fila. */
    private fun muestra(logo: Bitmap): IntArray {
        val w = ColorCartel.ANCHO_LOGO
        val h = (w * logo.height / logo.width.toFloat()).toInt().coerceIn(1, 160)
        val chico = Bitmap.createScaledBitmap(logo, w, h, true)
        val p = IntArray(w * h)
        chico.getPixels(p, 0, w, 0, 0, w, h)
        if (chico !== logo) chico.recycle()
        return p
    }

    /** Dentro del cartel, lo mismo que en la cabecera y, además, en blanco los de color apagado: ahí el logotipo es pequeño y va sobre la imagen. */
    private fun tratoEnCartel(logo: Bitmap): TratoLogo = tratoDe(logo).let {
        if (it == TratoLogo.TAL_CUAL && ColorCartel.esApagado(muestra(logo))) TratoLogo.EN_BLANCO else it
    }

    /** El cartel de [c] a [ancho] × [alto] píxeles. [imagen] y [bajado], el logotipo, ya leídos (en memoria normal, no de la GPU). */
    fun pintar(c: ContenidoCartel, imagen: Bitmap?, bajado: Bitmap?, luz: LuzCartel, ancho: Int, alto: Int): Bitmap {
        // En la Entrada el logotipo va en la tinta de su resguardo; en las demás, sobre la imagen oscurecida.
        val trato = if (bajado == null || c.estilo == EstiloCartel.ENTRADA) TratoLogo.TAL_CUAL else tratoEnCartel(bajado)
        val logo = bajado.takeIf { trato != TratoLogo.NOMBRE }
        val plano = PlanoCartel.de(c, logo?.let { it.width / it.height.toFloat() }, luz, medidor)
        val hecho = Bitmap.createBitmap(ancho, alto, Bitmap.Config.ARGB_8888)
        val l = Canvas(hecho)
        l.scale(ancho / PlanoCartel.ANCHO, alto / PlanoCartel.ALTO)
        val r = plano.resguardo
        val hueco = RectF(0f, 0f, PlanoCartel.ANCHO, r?.corte ?: PlanoCartel.ALTO)
        if (imagen == null) l.drawColor(SIN_IMAGEN)
        else cubrir(l, imagen, hueco, if (r != null) .28f else .5f, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
            if (c.gris) colorFilter = grises(if (r != null) .85f else .8f)
        })
        if (r == null) {
            plano.franja?.let {
                if (imagen != null) {
                    if (it.suavizada) suavizar(hecho, l, it)
                    franja(l, it, if (c.gris) GRIS_TINTE else luz.tono)
                }
            }
            if (plano.velo) degradado(l, PlanoCartel.ALTO * .74f, PlanoCartel.ALTO, floatArrayOf(0f, .65f, 1f), intArrayOf(0, negro(.45f), negro(.72f)))
            if (plano.sombraArriba) degradado(l, 0f, PlanoCartel.ALTO * .25f, floatArrayOf(0f, 1f), intArrayOf(negro(.375f), 0))
        } else resguardo(l, r)
        logo?.let { plano.logo?.let { caja -> logo(l, it, caja, luz, r, trato == TratoLogo.EN_BLANCO) } }
        plano.nombre.forEach { texto(l, it, if (r == null) SombraPlano.FUERTE else SombraPlano.NINGUNA) }
        plano.placas.forEach { placa(l, it) }
        plano.anillos.forEach { anillo(l, it) }
        plano.piezas.forEach { pieza(l, it, plano.sombra) }
        // Opaca salvo la Entrada (las muescas): la GPU no tiene que mezclarla con lo de debajo.
        hecho.setHasAlpha(r != null)
        return hecho
    }

    private fun grises(brillo: Float) = ColorMatrixColorFilter(
        ColorMatrix().apply { setSaturation(0f); postConcat(ColorMatrix().apply { setScale(brillo, brillo, brillo, 1f) }) },
    )

    /** La imagen llenando [hueco], recortada; [vertical]: por dónde se corta (0 arriba, 1 abajo). */
    private fun cubrir(l: Canvas, b: Bitmap, hueco: RectF, vertical: Float, p: Paint) {
        val e = maxOf(hueco.width() / b.width, hueco.height() / b.height)
        val w = b.width * e
        val h = b.height * e
        val x = hueco.left - (w - hueco.width()) / 2
        val y = hueco.top - (h - hueco.height()) * vertical
        l.save()
        l.clipRect(hueco)
        l.drawBitmap(b, null, RectF(x, y, x + w, y + h), p)
        l.restore()
    }

    private fun degradado(l: Canvas, arriba: Float, abajo: Float, paradas: FloatArray, colores: IntArray) {
        l.drawRect(0f, arriba, PlanoCartel.ANCHO, abajo, Paint(Paint.DITHER_FLAG).apply {
            shader = LinearGradient(0f, arriba, 0f, abajo, colores, paradas, Shader.TileMode.CLAMP)
        })
    }

    private fun franja(l: Canvas, f: FranjaPlano, tono: Int) {
        val t = FranjaPlano.PARADAS
        val arriba = PlanoCartel.ALTO - f.alto
        degradado(l, arriba, PlanoCartel.ALTO, t, IntArray(t.size) { negro(f.oscuro * f.curva(t[it])) })
        if (f.tinte > 0) {
            val tinte = ColorCartel.mezcla(tono, f.hacia)
            degradado(l, arriba, PlanoCartel.ALTO, t, IntArray(t.size) { ColorCartel.alfa(tinte, f.tinte * f.curva(t[it])) })
        }
    }

    /**
     * La parte de abajo de [hecho] sin detalle, entrando poco a poco: una copia diminuta ampliada en dos pasos, que se hace
     * una vez por cartel, al componerlo.
     */
    private fun suavizar(hecho: Bitmap, l: Canvas, f: FranjaPlano) {
        val filtro = Paint(Paint.FILTER_BITMAP_FLAG)
        var chica = hecho
        while (chica.width > 24) {
            val otra = Bitmap.createScaledBitmap(chica, (chica.width / 2).coerceAtLeast(1), (chica.height / 2).coerceAtLeast(1), true)
            if (chica !== hecho) chica.recycle()
            chica = otra
        }
        // Un paso intermedio quita los rombos que deja ampliar de golpe.
        val media = Bitmap.createScaledBitmap(chica, chica.width * 4, chica.height * 4, true)
        if (chica !== hecho) chica.recycle()
        val arriba = PlanoCartel.ALTO - f.alto
        val capa = l.saveLayer(0f, arriba, PlanoCartel.ANCHO, PlanoCartel.ALTO, null)
        l.drawBitmap(media, null, RectF(0f, 0f, PlanoCartel.ANCHO, PlanoCartel.ALTO), filtro)
        val t = FranjaPlano.PARADAS
        l.drawRect(0f, arriba, PlanoCartel.ANCHO, PlanoCartel.ALTO, Paint().apply {
            shader = LinearGradient(0f, arriba, 0f, PlanoCartel.ALTO, IntArray(t.size) { negro((f.curva(t[it]) * 1.6f).coerceAtMost(1f)) }, t, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        })
        l.restoreToCount(capa)
        media.recycle()
    }

    private fun resguardo(l: Canvas, r: ResguardoPlano) {
        val y = r.corte
        degradado(l, y - 70, y, floatArrayOf(0f, 1f), intArrayOf(0, negro(.42f)))
        degradado(l, y, PlanoCartel.ALTO, floatArrayOf(0f, 1f), intArrayOf(r.arriba, r.abajo))
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val claro = ColorCartel.luz(r.arriba) > .5f
        for (i in 0 until ContenidoCartel.PUNTOS) {
            val lleno = i < r.llenos
            // En un resguardo claro, el blanco necesita un cerco.
            if (lleno && claro) l.drawCircle(ResguardoPlano.PRIMERO + i * ResguardoPlano.PASO, y, 9f, p.apply { color = negro(.62f) })
            p.color = if (lleno) Color.WHITE else negro(.62f)
            l.drawCircle(ResguardoPlano.PRIMERO + i * ResguardoPlano.PASO, y, if (lleno) 7f else 5.5f, p)
        }
        r.separador?.let { s ->
            p.color = ColorCartel.alfa(r.tinta, .38f)
            var a = s.y
            while (a < s.abajo) { l.drawRect(s.x, a, s.derecha, minOf(a + 7, s.abajo), p); a += 15 }
        }
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        l.drawCircle(0f, y, ResguardoPlano.MUESCA, p)
        l.drawCircle(PlanoCartel.ANCHO, y, ResguardoPlano.MUESCA, p)
    }

    private fun logo(l: Canvas, b: Bitmap, caja: Caja, luz: LuzCartel, r: ResguardoPlano?, enBlanco: Boolean) {
        val sitio = RectF(caja.x, caja.y, caja.derecha, caja.abajo)
        val p = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
        if (r != null) {
            if (!ColorCartel.esMacizo(muestra(b))) p.colorFilter = PorterDuffColorFilter(r.tinta, PorterDuff.Mode.SRC_IN)
        } else {
            if (enBlanco) p.colorFilter = PorterDuffColorFilter(Color.WHITE, PorterDuff.Mode.SRC_IN)
            sombraLogo(l, b, sitio, if (luz.tituloClaro) .8f else .5f)
        }
        l.drawBitmap(reducido(b, caja, l), null, sitio, p)
    }

    /** El logotipo acercado al tamaño al que se va a pintar: de golpe a menos de la mitad se comería los trazos finos. */
    private fun reducido(b: Bitmap, caja: Caja, l: Canvas): Bitmap {
        val destino = (caja.ancho * l.width / PlanoCartel.ANCHO).toInt().coerceAtLeast(1)
        var x = b
        while (x.width > 2 * destino && x.height > 3) x = Bitmap.createScaledBitmap(x, x.width / 2, x.height / 2, true)
        return x
    }

    /** Sombra suave del logotipo: una copia diminuta en negro, ampliada (sin difuminar, que en la tele está prohibido). */
    private fun sombraLogo(l: Canvas, b: Bitmap, sitio: RectF, fuerza: Float) {
        val aire = 24f
        val e = .07f
        val w = ((sitio.width() + 2 * aire) * e).toInt().coerceAtLeast(3)
        val h = ((sitio.height() + 2 * aire) * e).toInt().coerceAtLeast(3)
        val chica = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(chica).drawBitmap(b, null, RectF(aire * e, aire * e, w - aire * e, h - aire * e), Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = PorterDuffColorFilter(Color.BLACK, PorterDuff.Mode.SRC_IN)
        })
        val donde = RectF(sitio.left - aire, sitio.top - aire + 4, sitio.right + aire, sitio.bottom + aire + 4)
        l.drawBitmap(chica, null, donde, Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = (255 * fuerza).toInt() })
        chica.recycle()
    }

    private fun placa(l: Canvas, p: PlacaPlano) {
        val c = RectF(p.caja.x, p.caja.y, p.caja.derecha, p.caja.abajo)
        val forma = Path()
        when (val s = p.silueta) {
            is SiluetaPlano.Redonda -> forma.addRoundRect(c, s.radio, s.radio, Path.Direction.CW)
            is SiluetaPlano.Barra -> forma.addRoundRect(c, floatArrayOf(s.radio, s.radio, s.radio, s.radio, 0f, 0f, 0f, 0f), Path.Direction.CW)
            is SiluetaPlano.Colgada -> forma.addRoundRect(c, floatArrayOf(0f, 0f, 0f, 0f, s.radio, s.radio, s.radio, s.radio), Path.Direction.CW)
            is SiluetaPlano.Pestana -> pestana(forma, p.caja, s)
        }
        val piel = p.piel
        val pincel = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
        if (piel.colores.size == 1) pincel.color = piel.colores[0]
        else pincel.shader = LinearGradient(0f, c.top, 0f, c.bottom, piel.colores.toIntArray(), piel.paradas?.toFloatArray(), Shader.TileMode.CLAMP)
        if (piel.conSombra) pincel.setShadowLayer(6f, 0f, 2f, negro(.4f))
        l.drawPath(forma, pincel)
        piel.encima?.let { l.drawPath(forma, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = it }) }
        if (piel.borde.isNotEmpty()) l.drawPath(forma, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = piel.grosor
            if (piel.borde.size == 1) color = piel.borde[0]
            else shader = LinearGradient(c.left, c.top, c.right, c.bottom, piel.borde.toIntArray(), null, Shader.TileMode.CLAMP)
        })
    }

    /** Se dibuja como si colgara del borde de arriba y se lleva a su borde. */
    private fun pestana(p: Path, c: Caja, s: SiluetaPlano.Pestana) {
        val aLaDerecha = s.borde == BordePlano.DERECHA
        val inicio = if (aLaDerecha) c.y else c.x
        val largo = if (aLaDerecha) c.alto else c.ancho
        val d = if (aLaDerecha) c.ancho else c.alto
        val fin = inicio + largo
        val q = minOf(s.vuelo, d - s.radio)
        val r = s.radio
        p.moveTo(inicio - s.vuelo, 0f)
        p.quadTo(inicio, 0f, inicio, q)
        p.lineTo(inicio, d - r)
        p.arcTo(RectF(inicio, d - 2 * r, inicio + 2 * r, d), 180f, -90f)
        p.lineTo(fin - r, d)
        p.arcTo(RectF(fin - 2 * r, d - 2 * r, fin, d), 90f, -90f)
        p.lineTo(fin, q)
        p.quadTo(fin, 0f, fin + s.vuelo, 0f)
        p.close()
        p.transform(Matrix().apply {
            setValues(
                when (s.borde) {
                    BordePlano.DERECHA -> floatArrayOf(0f, -1f, c.derecha, 1f, 0f, 0f, 0f, 0f, 1f)
                    BordePlano.ABAJO -> floatArrayOf(1f, 0f, 0f, 0f, -1f, c.abajo, 0f, 0f, 1f)
                    BordePlano.ARRIBA -> floatArrayOf(1f, 0f, 0f, 0f, 1f, c.y, 0f, 0f, 1f)
                },
            )
        })
    }

    private fun anillo(l: Canvas, a: AnilloPlano) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = FONDO_ANILLO
        p.setShadowLayer(6f, 0f, 2f, negro(.4f))
        l.drawCircle(a.x, a.y, a.fuera, p)
        p.clearShadowLayer()
        p.style = Paint.Style.STROKE
        p.strokeWidth = 1f
        p.color = ColorCartel.alfa(Color.WHITE, .3f)
        l.drawCircle(a.x, a.y, a.fuera, p)
        p.strokeWidth = a.trazo
        p.color = ColorCartel.alfa(Color.WHITE, .18f)
        l.drawCircle(a.x, a.y, a.radio, p)
        p.strokeCap = Paint.Cap.ROUND
        p.color = a.web?.color ?: DORADO
        if (a.parte > 0f) l.drawArc(RectF(a.x - a.radio, a.y - a.radio, a.x + a.radio, a.y + a.radio), -90f, 360 * a.parte, false, p)
        texto(l, a.texto, SombraPlano.NINGUNA)
        // De quién es la nota: su logotipo, o la estrella si es una sola, como en los demás estilos (puede ser la de TMDB).
        val lado = a.fuera * .8f
        val x = a.x + .76f * a.radio
        val y = a.y + .76f * a.radio
        l.drawCircle(x, y, lado / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = FONDO_CHAPA })
        if (a.web == null) estrella(l, EstrellaPlano(x - lado * .36f, y, lado * .72f, null), SombraPlano.NINGUNA)
        else logoWeb(l, LogoWebPlano(a.web, x - lado * .36f, y, lado * .72f))
    }

    /**
     * El logotipo de una web: dibujos propios y sencillos, lo justo para reconocerla, en un cuadro de 24 × 24. De un solo
     * color, los detalles van calados en oscuro.
     */
    private fun logoWeb(l: Canvas, w: LogoWebPlano) {
        val relleno = Paint(Paint.ANTI_ALIAS_FLAG)
        val trazo = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        val solo = w.color
        fun fondo(color: Int) = relleno.apply { shader = null; this.color = solo ?: color }
        fun detalle(color: Int, grosor: Float) = trazo.apply { this.color = if (solo != null) CALADO else color; strokeWidth = grosor }
        l.save()
        l.translate(w.x, w.centroY - w.lado / 2)
        l.scale(w.lado / 24, w.lado / 24)
        // Sin placa debajo, un cerco oscuro para que se vea sobre cualquier cartel.
        if (w.sombra != SombraPlano.NINGUNA) relleno.setShadowLayer(3f, 0f, .6f, negro(.8f))
        when (w.web) {
            WebNota.IMDB -> {
                l.drawRoundRect(1f, 5f, 23f, 19f, 3f, 3f, fondo(0xFFF5C518.toInt()))
                val p = Path().apply {
                    moveTo(4.6f, 9f); lineTo(4.6f, 15f)
                    moveTo(7.4f, 15f); lineTo(7.4f, 9f); lineTo(9.4f, 12.6f); lineTo(11.4f, 9f); lineTo(11.4f, 15f)
                    moveTo(14.2f, 9f); lineTo(14.2f, 15f); lineTo(15f, 15f); quadTo(16.8f, 15f, 16.8f, 13f); lineTo(16.8f, 11f); quadTo(16.8f, 9f, 15f, 9f); close()
                    moveTo(19.4f, 8.6f); lineTo(19.4f, 15f)
                    addCircle(20.1f, 13.4f, 1.3f, Path.Direction.CW)
                }
                l.drawPath(p, detalle(0xFF101010.toInt(), 1.4f))
            }
            WebNota.TMDB -> {
                fondo(0xFF01B4E4.toInt())
                if (solo == null) relleno.shader = LinearGradient(1f, 0f, 23f, 0f, 0xFF90CEA1.toInt(), 0xFF01B4E4.toInt(), Shader.TileMode.CLAMP)
                l.drawRoundRect(1f, 5.5f, 23f, 18.5f, 6.5f, 6.5f, relleno)
                val p = Path().apply {
                    moveTo(5.6f, 9.4f); lineTo(10f, 9.4f); moveTo(7.8f, 9.4f); lineTo(7.8f, 14.8f)
                    moveTo(12.6f, 14.8f); lineTo(12.6f, 9.4f); lineTo(15.2f, 12.6f); lineTo(17.8f, 9.4f); lineTo(17.8f, 14.8f)
                }
                l.drawPath(p, detalle(0xFF0D253F.toInt(), 1.7f))
            }
            WebNota.TOMATOES -> {
                l.drawCircle(12f, 13.8f, 8.6f, fondo(0xFFFA320A.toInt()))
                relleno.clearShadowLayer()
                val hojas = Path().apply { moveTo(6.4f, 5f); quadTo(12f, 6.4f, 17.6f, 5f); quadTo(15.6f, 9.6f, 12f, 9.6f); quadTo(8.4f, 9.6f, 6.4f, 5f); close(); addRect(11.3f, 1.8f, 12.9f, 6f, Path.Direction.CW) }
                l.drawPath(hojas, relleno.apply { color = if (solo != null) CALADO else 0xFF2C9C34.toInt() })
            }
            WebNota.METACRITIC -> {
                l.drawCircle(12f, 12f, 11f, fondo(0xFFFFCC34.toInt()))
                relleno.clearShadowLayer()
                l.drawCircle(12f, 12f, 8.8f, relleno.apply { color = CALADO })
                val m = Path().apply { moveTo(7.6f, 15.4f); lineTo(7.6f, 9f); lineTo(12f, 13.4f); lineTo(16.4f, 9f); lineTo(16.4f, 15.4f) }
                l.drawPath(m, trazo.apply { color = solo ?: Color.WHITE; strokeWidth = 2f })
            }
            WebNota.TRAKT -> {
                l.drawCircle(12f, 12f, 10.6f, fondo(0xFFED1C24.toInt()))
                val v = Path().apply { moveTo(7f, 12.4f); lineTo(10.6f, 16f); lineTo(17.2f, 8.6f) }
                l.drawPath(v, detalle(Color.WHITE, 2.4f))
            }
            WebNota.LETTERBOXD -> {
                l.drawCircle(4.8f, 12f, 4.3f, fondo(0xFFFF8000.toInt()))
                l.drawCircle(19.2f, 12f, 4.3f, fondo(0xFF40BCF4.toInt()))
                l.drawCircle(12f, 12f, 4.3f, fondo(0xFF00E054.toInt()))
            }
        }
        l.restore()
    }

    private fun pieza(l: Canvas, p: PiezaPlano, sombra: SombraPlano) = when (p) {
        is TextoPlano -> texto(l, p, p.sombra ?: sombra)
        is EstrellaPlano -> estrella(l, p, p.sombra ?: sombra)
        is LogoWebPlano -> logoWeb(l, p)
        is RayaPlano -> l.drawRect(p.caja.x, p.caja.y, p.caja.derecha, p.caja.abajo, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = p.color })
    }

    /** Pinta con las sombras de [sombra] debajo (cada una es otra pasada). */
    private inline fun conSombra(p: Paint, sombra: SombraPlano, pasada: () -> Unit) {
        when (sombra) {
            SombraPlano.NINGUNA -> Unit
            SombraPlano.FINA -> p.setShadowLayer(3f, 0f, 1.5f, negro(.7f))
            SombraPlano.MEDIA -> {
                p.setShadowLayer(9f, 0f, 5f, negro(.55f))
                pasada()
                p.setShadowLayer(3f, 0f, 2f, negro(.8f))
            }
            SombraPlano.FUERTE -> {
                p.setShadowLayer(10f, 0f, 0f, negro(.8f))
                pasada()
                p.setShadowLayer(3.5f, 0f, 1.5f, negro(.95f))
            }
        }
        pasada()
        p.clearShadowLayer()
    }

    private fun texto(l: Canvas, t: TextoPlano, sombra: SombraPlano) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
        pon(p, t.tamano, t.peso, t.letra, t.espaciado)
        p.color = t.color
        conSombra(p, sombra) { l.drawText(t.texto, t.x, t.y, p) }
    }

    private fun estrella(l: Canvas, e: EstrellaPlano, sombra: SombraPlano) {
        val r = e.lado / 2
        val cx = e.x + r
        val cy = e.centroY + .08f * r
        val forma = Path()
        for (i in 0 until 10) {
            val radio = if (i % 2 == 0) r else r * .382f * 1.12f
            val a = Math.toRadians(-90.0 + i * 36)
            val x = cx + radio * cos(a).toFloat()
            val y = cy + radio * sin(a).toFloat()
            if (i == 0) forma.moveTo(x, y) else forma.lineTo(x, y)
        }
        forma.close()
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val color = e.color
        if (color != null) p.color = color
        else p.shader = LinearGradient(0f, cy - r, 0f, cy + r, 0xFFFCD34D.toInt(), 0xFFF59E0B.toInt(), Shader.TileMode.CLAMP)
        conSombra(p, sombra) { l.drawPath(forma, p) }
    }

    companion object {
        /** Lo que mide en la tele una unidad del lienzo: 500 unidades son 100 dp, 200 px. */
        private const val PX_POR_UNIDAD = .4f
        private const val SIN_IMAGEN = 0xFF2A2A2E.toInt()
        private const val GRIS_TINTE = 0xFF303030.toInt()
        /** El amarillo de la nota de IMDb. */
        private const val DORADO = 0xFFF5C518.toInt()
        private const val FONDO_ANILLO = 0xC7080A10.toInt()
        /** Los detalles de un logotipo de un solo color. */
        private const val CALADO = 0xFF141414.toInt()
        private const val FONDO_CHAPA = 0xE6080A10.toInt()
        private fun negro(a: Float) = ColorCartel.alfa(0, a)
    }
}
