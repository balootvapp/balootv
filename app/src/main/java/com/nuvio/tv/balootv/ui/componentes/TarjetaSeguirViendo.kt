package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import com.nuvio.tv.balootv.ui.TarjetaSeguir

/**
 * Las medidas de una tarjeta de «Seguir viendo» que no son su ancho y su alto (16:9), que están en [TamanoCartel]: la barra de
 * progreso y el hueco hasta el título. Las usan el Inicio y el Inicio de ejemplo de Ajustes.
 */
object MedidasSeguir {
    /** El relleno de su fila arriba y abajo, donde crece la enfocada. No cambia con el tamaño; el hueco entre tarjetas sí ([TamanoCartel.huecoSeguir]). */
    val RELLENO_FILA: Dp = 10.dp
    /** Con «Tamaño de los carteles» crecen la tarjeta, su barra con su margen y el hueco hasta el título; el radio y el borde, no. */
    internal fun margenBarra(t: TamanoCartel): Dp = 8.dp * t.escala
    internal fun altoBarra(t: TamanoCartel): Dp = 2.5.dp * t.escala
    internal fun huecoTitulo(t: TamanoCartel): Dp = 7.dp * t.escala
    internal val FORMA = RoundedCornerShape(8.dp)
}

/**
 * Una tarjeta de «Seguir viendo»: la imagen con su barra de progreso, que crece y se bordea de blanco con el foco, y debajo el título
 * y por dónde va. [tarjeta]: lo que se le añade a la parte que coge el foco (su `FocusRequester`, lo que pasa al enfocarla).
 */
@Composable
fun TarjetaSeguirViendo(
    t: TarjetaSeguir,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tarjeta: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    /** Lo que se hunde al pulsar OK; en el Inicio de ejemplo, nada. */
    escalaPulsado: Float = 1.05f,
) {
    val tamano = tamanoDeCarteles()
    Column(modifier.width(tamano.anchoSeguir), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // Tarjeta ligera, como los carteles: crece y se bordea de blanco; con solo el zoom no se veía
        // cuál era.
        TarjetaFoco(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier.fillMaxWidth().height(tamano.altoSeguir).then(tarjeta),
            forma = MedidasSeguir.FORMA,
            fondo = Color(0xFF1C1C1E),
            anchoBorde = 2.5.dp,
            colorBorde = Color.White,
            escalaFoco = ESCALA_FOCO_SEGUIR,
            escalaPulsado = escalaPulsado,
        ) {
            Box(Modifier.fillMaxSize()) {
                // Si una imagen no carga se prueba la siguiente; sin ninguna, el título sobre la tarjeta.
                var intento by remember(t) { mutableIntStateOf(0) }
                val url = t.imagenes.getOrNull(intento)
                if (url != null) {
                    AsyncImage(model = url, contentDescription = t.titulo, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                        onError = { intento++ })
                } else {
                    Text(t.titulo, Modifier.align(Alignment.Center).padding(horizontal = 12.dp), fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                // El siguiente episodio no lleva barra vacía: lo dice su icono.
                if (!t.siguiente) {
                    Box(Modifier.align(Alignment.BottomStart).padding(MedidasSeguir.margenBarra(tamano)).fillMaxWidth().height(MedidasSeguir.altoBarra(tamano)).background(Color.White.copy(alpha = 0.3f), CircleShape)) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(t.progreso).background(Color.White, CircleShape))
                    }
                }
            }
        }
        // Con hueco arriba: la imagen crece con el foco y no debe tapar el título.
        Text(t.titulo, Modifier.padding(top = MedidasSeguir.huecoTitulo(tamano)), fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (t.corto.isNotEmpty()) {
            LineaPiezas(t.corto, peso = FontWeight.Medium, color = Color.White.copy(alpha = 0.6f))
        }
    }
}

/** Lo que crece la tarjeta enfocada. */
const val ESCALA_FOCO_SEGUIR = 1.14f
