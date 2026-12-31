package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.transformations
import com.nuvio.tv.balootv.ui.cabecera.LogoLegible

/**
 * El título en grande sobre un fondo oscuro (la ficha y la pausa): su logotipo, en blanco si es tan oscuro que no se leería, o el
 * nombre escrito a [letra] si no tiene, no llega o no se leería de ninguna manera. [modifier] es el del logotipo.
 */
@Composable
fun LogoDeTitulo(logo: String?, nombre: String, letra: TextUnit, modifier: Modifier) {
    var escrito by remember(logo) { mutableStateOf(logo.isNullOrBlank()) }
    if (escrito) {
        Text(nombre, fontSize = letra, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
        return
    }
    val contexto = LocalContext.current
    AsyncImage(
        model = remember(logo) { ImageRequest.Builder(contexto).data(logo).transformations(LogoLegible).build() },
        contentDescription = nombre, contentScale = ContentScale.Fit, alignment = Alignment.CenterStart,
        modifier = modifier, onError = { escrito = true },
    )
}
