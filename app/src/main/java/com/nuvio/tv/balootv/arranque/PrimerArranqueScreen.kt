package com.nuvio.tv.balootv.arranque

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.nuvio.tv.R
import com.nuvio.tv.balootv.ajustes.FONDO
import com.nuvio.tv.balootv.ajustes.Fila
import com.nuvio.tv.balootv.ajustes.PanelCuenta
import com.nuvio.tv.balootv.ajustes.PanelVinculo
import com.nuvio.tv.balootv.ajustes.Vinculacion
import com.nuvio.tv.balootv.ajustes.ResumenAjustes
import com.nuvio.tv.balootv.ajustes.motivoCuenta
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.PasoCuenta
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.fuentes.ContenidoFuentes
import com.nuvio.tv.balootv.ui.fuentes.FuentesViewModel
import com.nuvio.tv.balootv.ui.fuentes.GUIA_FUENTES
import com.nuvio.tv.balootv.ui.fuentes.LineaGuiaFuentes

private fun PasoPrimerArranque.titulo() = when (this) {
    PasoPrimerArranque.BIENVENIDA -> "Te damos la bienvenida a BalooTV"
    PasoPrimerArranque.SERVICIO -> "Tu servicio"
    PasoPrimerArranque.TRAKT -> "Trakt (opcional)"
    PasoPrimerArranque.FUENTES -> "Tus fuentes"
}

internal fun PasoPrimerArranque.explicacion() = when (this) {
    PasoPrimerArranque.BIENVENIDA -> "Películas y series en castellano de España, sin configurar nada a mano. Te ayudo a dejarla lista en tres pasos: tu servicio, Trakt si quieres y tus fuentes."
    PasoPrimerArranque.SERVICIO -> "Conecta tu servicio con tu cuenta. TorBox se vincula con un código; con Real-Debrid, Premiumize o AllDebrid pegas tu clave desde el móvil, sin escribirla con el mando."
    PasoPrimerArranque.TRAKT -> "Es opcional: sirve para tener Seguir viendo y Mi lista también en tu móvil y en otros aparatos. Si lo saltas, la app funciona entera y lo guarda todo en esta tele. Puedes conectarlo cuando quieras desde Ajustes."
    PasoPrimerArranque.FUENTES -> GUIA_FUENTES
}

/**
 * Primer arranque de la edición pública: bienvenida → servicio → Trakt (se puede saltar) → fuentes → Inicio.
 * Cada paso se puede retomar después desde Ajustes. Atrás vuelve al paso anterior.
 */
@Composable
fun PrimerArranqueScreen(
    onTerminar: () -> Unit,
    viewModel: PrimerArranqueViewModel = hiltViewModel(),
) {
    var paso by rememberSaveable { mutableStateOfPaso() }
    val vinculacion by viewModel.vinculacion.collectAsState()
    val estado by viewModel.estado.collectAsState()
    val cuenta by viewModel.cuenta.collectAsState()
    val trakt by viewModel.usuarioTrakt.collectAsState()
    val vinculacionTrakt by viewModel.vinculacionTrakt.collectAsState()
    val servicioListo = estado == EstadoServicio.Funciona || vinculacion is Vinculacion.Hecha
    val foco = remember { FocusRequester() }
    val terminar = { viewModel.terminar(onTerminar) }
    val avanzar = { AlmacenPrimerArranque.siguiente(paso)?.let { paso = it } ?: terminar() }

    BackHandler(enabled = paso != PasoPrimerArranque.BIENVENIDA) {
        viewModel.cancelarVinculo()
        AlmacenPrimerArranque.anterior(paso)?.let { paso = it }
    }
    val focusManager = LocalFocusManager.current
    // Al vincular el servicio sale «Siguiente» arriba: el foco tiene que caer ahí (si no, OK no hace nada hasta pulsar
    // una flecha). Igual al conectar Trakt.
    LaunchedEffect(paso, servicioListo, trakt != null) {
        // Si la fila nueva es la única enfocable, Compose le da el foco al quitar la anterior, antes de que su Surface
        // escuche: lo tiene pero no se pinta, y volver a pedirlo no hace nada. Se suelta y se pide de nuevo.
        focusManager.clearFocus(force = true)
        runCatching { foco.requestFocus() }
    }

    // Trakt aprobado desde el móvil: se ve «Listo» un momento y se sigue solo al paso de las fuentes.
    LaunchedEffect(vinculacionTrakt) {
        if (paso == PasoPrimerArranque.TRAKT && vinculacionTrakt is PasoCuenta.Hecho) {
            kotlinx.coroutines.delay(1_500)
            // Si en ese rato ya pulsó «Siguiente», no se avanza otra vez (cerraría la guía sin ver las fuentes).
            if (paso != PasoPrimerArranque.TRAKT) return@LaunchedEffect
            viewModel.cancelarVinculo()
            avanzar()
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black).background(FONDO)) {
        Row(Modifier.fillMaxSize().padding(start = 60.dp, end = 60.dp, top = 70.dp)) {
            Column(
                Modifier.width(400.dp).padding(top = 25.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                Image(
                    painterResource(R.drawable.balootv_banner_vector),
                    contentDescription = "BalooTV",
                    modifier = Modifier.size(280.dp, 158.dp).clip(RoundedCornerShape(15.dp)),
                )
                Puntos(paso)
                Text(paso.titulo(), color = Color.White, fontSize = EscalaTv.TITULO_3, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                Text(paso.explicacion(), color = Color.White.copy(alpha = 0.65f), fontSize = EscalaTv.CUERPO, textAlign = TextAlign.Center)
                if (paso == PasoPrimerArranque.FUENTES) LineaGuiaFuentes()
            }
            Spacer(Modifier.width(60.dp))
            // Arriba a la altura del cartel: con los cuatro servicios y el QR, a 40 dp no cabía.
            Column(Modifier.fillMaxWidth().padding(top = 25.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                when (paso) {
                    PasoPrimerArranque.BIENVENIDA -> {
                        Fila("Empezar", "", Modifier.focusRequester(foco)) { avanzar() }
                    }
                    PasoPrimerArranque.SERVICIO -> {
                        val enUso = cuenta?.servicio?.takeIf { cuenta?.vinculada == true }
                        if (servicioListo) {
                            val nombre = (vinculacion as? Vinculacion.Hecha)?.servicio?.nombre ?: enUso?.nombre.orEmpty()
                            Fila("Siguiente", "$nombre vinculado", Modifier.focusRequester(foco)) { avanzar() }
                        }
                        Servicio.entries.forEachIndexed { i, s ->
                            val pide = if (i == 0 && !servicioListo) Modifier.focusRequester(foco) else Modifier
                            Fila(s.nombre, ResumenAjustes.comoSeVincula(s, enUso.takeIf { servicioListo }), pide) { viewModel.vincular(s) }
                        }
                        if (!servicioListo) Fila("Ahora no", "Sin un servicio no se puede reproducir") { viewModel.cancelarVinculo(); avanzar() }
                        vinculacion?.let { PanelVinculo(it, qr = 145.dp) }
                        if (vinculacion == null && enUso != null) motivoCuenta(estado ?: EstadoServicio.Funciona)?.let {
                            Text("${enUso.nombre}: $it", color = Color.White, fontSize = EscalaTv.CUERPO)
                        }
                    }
                    PasoPrimerArranque.TRAKT -> {
                        val t = trakt
                        if (t != null) {
                            Fila("Siguiente", "Conectado · $t", Modifier.focusRequester(foco)) { avanzar() }
                        } else {
                            val enCurso = vinculacionTrakt
                            Fila(
                                when (enCurso) { null -> "Conectar Trakt"; is PasoCuenta.Fallo -> "Volver a intentarlo"; else -> "Pedir otro código" },
                                "", Modifier.focusRequester(foco),
                            ) { viewModel.vincularTrakt() }
                            Fila("Saltar", "") { viewModel.cancelarVinculo(); avanzar() }
                            enCurso?.let { PanelCuenta("Trakt", it) }
                        }
                    }
                    PasoPrimerArranque.FUENTES -> {
                        val fuentes: FuentesViewModel = hiltViewModel()
                        val n by fuentes.numeroFuentes.collectAsState()
                        Fila("Terminar e ir al Inicio", if ((n ?: 0) == 0) "Sin fuentes aún" else "", Modifier.focusRequester(foco)) { terminar() }
                        ContenidoFuentes(fuentes, Modifier.fillMaxWidth().padding(top = 12.dp), enfocarAlEntrar = false)
                    }
                }
            }
        }
    }
}

private fun mutableStateOfPaso() = androidx.compose.runtime.mutableStateOf(PasoPrimerArranque.BIENVENIDA)

@Composable
private fun Puntos(paso: PasoPrimerArranque) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PasoPrimerArranque.entries.forEach { p ->
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = if (p == paso) 0.95f else 0.25f)))
        }
    }
}
