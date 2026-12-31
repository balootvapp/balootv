package com.nuvio.tv.balootv.ui.ficha

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.nuvio.tv.balootv.ficha.ClienteReparto
import com.nuvio.tv.balootv.ficha.Persona
import com.nuvio.tv.balootv.ficha.Reparto
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.ALFA_REPOSO
import com.nuvio.tv.balootv.ui.componentes.AtrasAlPrincipio
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.GRIS_CARTEL
import com.nuvio.tv.balootv.ui.componentes.TITULO_SIN_FOCO
import com.nuvio.tv.balootv.ui.componentes.TarjetaFoco
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.devolverFoco
import com.nuvio.tv.balootv.ui.movimiento.LocalRitmo

/** Diámetro del círculo de cada persona; el ancho de cada una es el de un cartel, para que la fila case con las de encima. */
private val CIRCULO = 76.dp
private val ANCHO = 100.dp

/**
 * La última fila de la ficha (regla común de las tres apps): «Dirección y reparto», con un círculo con la
 * foto y el nombre debajo. La segunda línea dice «Dirección», «Creación» o el personaje de cada intérprete, y si no se sabe
 * no está. Quien dirige sin foto lleva sus iniciales.
 * Como las demás filas: el título se atenúa sin foco, al volver se cae en la última persona enfocada y Atrás lleva al
 * principio. Las fotos se piden pequeñas y solo cuando la fila se compone, que es al acercarse a ella.
 */
@Composable
fun FilaReparto(
    personas: List<Persona>,
    onClick: (Persona) -> Unit,
    modifier: Modifier = Modifier,
    idAlVolver: Int? = null,
    onVuelto: () -> Unit = {},
) {
    var conFoco by remember { mutableStateOf(false) }
    val ritmo = LocalRitmo.current
    val alfaTitulo by animateFloatAsState(
        when {
            ritmo.inactivo -> ALFA_REPOSO
            conFoco -> 1f
            else -> TITULO_SIN_FOCO
        },
        tween(if (ritmo.inactivo) 900 else 200), label = "tituloReparto",
    )
    Column(modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }) {
        Text(
            Frases.ficha.direccionYReparto, Modifier.padding(start = 50.dp, bottom = 8.dp).height(18.dp.conLetra()).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        var ultimo by rememberSaveable { mutableStateOf<Int?>(null) }
        val focos = remember { HashMap<Int, FocusRequester>() }
        val estado = rememberLazyListState()
        AtrasAlPrincipio(
            conFoco = conFoco,
            indice = ultimo?.let { id -> personas.indexOfFirst { it.id == id } } ?: -1,
            estado = estado,
            primero = { personas.firstOrNull()?.let { focos[it.id] } },
        )
        LazyRow(
            state = estado,
            modifier = Modifier
                .focusProperties {
                    onEnter = {
                        // Lo que toca al volver va primero, como en las filas de carteles.
                        val destino = idAlVolver?.let(focos::get) ?: ultimo?.let(focos::get) ?: personas.firstOrNull()?.let { focos[it.id] }
                        if (destino != null) runCatching { destino.requestFocus() }
                    }
                }
                .focusGroup(),
            contentPadding = PaddingValues(horizontal = 50.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(15.dp),
        ) {
            itemsIndexed(personas, key = { _, p -> "${p.papel}|${p.id}" }) { _, p ->
                val foco = remember { FocusRequester() }
                DisposableEffect(p.id) {
                    focos[p.id] = foco
                    onDispose { if (focos[p.id] === foco) focos.remove(p.id) }
                }
                PersonaCirculo(
                    p,
                    onFoco = { ultimo = p.id },
                    onClick = { onClick(p) },
                    modifier = Modifier.focusRequester(foco).devolverFoco(p.id == idAlVolver, onVuelto),
                )
            }
        }
    }
}

@Composable
private fun PersonaCirculo(persona: Persona, onFoco: () -> Unit, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ritmo = LocalRitmo.current
    var enfocado by remember { mutableStateOf(false) }
    val apagado = ritmo.inactivo && !enfocado
    val alfa by animateFloatAsState(if (apagado) ALFA_REPOSO else 1f, tween(if (apagado) 900 else 150), label = "reposoPersona")
    // Con la letra más grande, más ancho: un apellido largo se partiría.
    Column(Modifier.width(ANCHO.conLetra()).graphicsLayer { alpha = alfa }, horizontalAlignment = Alignment.CenterHorizontally) {
        TarjetaFoco(
            onClick = onClick,
            modifier = modifier.size(CIRCULO).onFocusChanged {
                enfocado = it.isFocused
                if (it.isFocused) onFoco()
            },
            forma = CircleShape,
            fondo = GRIS_CARTEL,
            anchoBorde = 1.5.dp,
            colorBorde = Color.White.copy(alpha = 0.9f),
            escalaFoco = 1.1f,
            escalaPulsado = 1.03f,
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (persona.foto != null) {
                    AsyncImage(
                        model = ClienteReparto.FOTOS + persona.foto, contentDescription = persona.nombre,
                        contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(Reparto.iniciales(persona.nombre), fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.Bold,
                        color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
        // Con hueco arriba: el círculo crece con el foco y no debe tapar el nombre.
        Text(
            persona.nombre, Modifier.padding(top = 12.dp).fillMaxWidth(), fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        )
        Reparto.segundaLinea(persona)?.let {
            Text(it, Modifier.fillMaxWidth(), fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f),
                maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}
