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
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.fuentes.ContenidoFuentes
import com.nuvio.tv.balootv.ui.fuentes.FuentesViewModel
import com.nuvio.tv.balootv.ui.fuentes.GUIA_FUENTES
import com.nuvio.tv.balootv.ui.fuentes.LineaGuiaFuentes

internal fun PasoPrimerArranque.titulo() = Frases.bienvenida.titulo(this)

internal fun PasoPrimerArranque.explicacion() = when (this) {
    PasoPrimerArranque.IDIOMA_APLICACION -> Frases.bienvenida.explicacionAplicacion
    PasoPrimerArranque.CONTENIDO -> Frases.bienvenida.explicacionContenido
    PasoPrimerArranque.BIENVENIDA -> Frases.contenido.bienvenida
    PasoPrimerArranque.SERVICIO -> Frases.bienvenida.explicacionServicio
    PasoPrimerArranque.TRAKT -> Frases.bienvenida.explicacionTrakt
    PasoPrimerArranque.FUENTES -> GUIA_FUENTES
}

/**
 * Primer arranque de la edición pública: idioma de la aplicación → idioma del contenido → bienvenida → servicio → Trakt o SIMKL (se puede saltar) → fuentes → Inicio.
 * Cada paso se puede retomar después desde Ajustes. Atrás vuelve al paso anterior.
 */
@Composable
fun PrimerArranqueScreen(
    onTerminar: () -> Unit,
    viewModel: PrimerArranqueViewModel = hiltViewModel(),
) {
    val paso by viewModel.paso.collectAsState()
    val senalados by viewModel.senalados.collectAsState()
    val vinculacion by viewModel.vinculacion.collectAsState()
    val estado by viewModel.estado.collectAsState()
    val cuenta by viewModel.cuenta.collectAsState()
    val seguimiento by viewModel.seguimiento.collectAsState()
    val vinculacionSeguimiento by viewModel.vinculacionSeguimiento.collectAsState()
    val servicioListo = estado == EstadoServicio.Funciona || vinculacion is Vinculacion.Hecha
    val foco = remember { FocusRequester() }
    val terminar = { viewModel.terminar(onTerminar) }
    val avanzar = viewModel::avanzar
    val senalado = when (paso) {
        PasoPrimerArranque.IDIOMA_APLICACION -> senalados?.aplicacion
        PasoPrimerArranque.CONTENIDO -> senalados?.contenido
        else -> null
    }

    BackHandler(enabled = AlmacenPrimerArranque.anterior(paso) != null) { viewModel.atras() }
    val focusManager = LocalFocusManager.current
    // Al vincular el servicio sale «Siguiente» arriba: el foco tiene que caer ahí (si no, OK no hace nada hasta pulsar
    // una flecha). Igual al conectar Trakt o SIMKL. Y si llega una copia con otros idiomas, a la fila que ahora toca.
    LaunchedEffect(paso, servicioListo, seguimiento != null, senalado) {
        // Si la fila nueva es la única enfocable, Compose le da el foco al quitar la anterior, antes de que su Surface
        // escuche: lo tiene pero no se pinta, y volver a pedirlo no hace nada. Se suelta y se pide de nuevo.
        focusManager.clearFocus(force = true)
        runCatching { foco.requestFocus() }
    }

    // Trakt o SIMKL aprobado desde el móvil: se ve la cuenta un momento y se sigue solo al paso de las fuentes.
    LaunchedEffect(vinculacionSeguimiento) {
        if (paso == PasoPrimerArranque.TRAKT && vinculacionSeguimiento?.paso is PasoCuenta.Hecho) {
            kotlinx.coroutines.delay(1_500)
            // Si en ese rato ya pulsó «Siguiente», no se avanza otra vez (cerraría la guía sin ver las fuentes).
            if (viewModel.paso.value != PasoPrimerArranque.TRAKT) return@LaunchedEffect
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
                    PasoPrimerArranque.IDIOMA_APLICACION -> senalados?.let { s ->
                        IdiomaAplicacion.DISPONIBLES.forEach { i ->
                            Fila(Frases.ajustes.nombreIdioma(i), "", if (i == s.aplicacion) Modifier.focusRequester(foco) else Modifier) { viewModel.elegir(i) }
                        }
                    }
                    PasoPrimerArranque.CONTENIDO -> senalados?.let { s ->
                        IdiomaContenido.DISPONIBLES.forEach { c ->
                            Fila(Frases.ajustes.nombreIdioma(c), "", if (c == s.contenido) Modifier.focusRequester(foco) else Modifier) { viewModel.elegir(c) }
                        }
                    }
                    PasoPrimerArranque.BIENVENIDA -> {
                        Fila(Frases.bienvenida.empezar, "", Modifier.focusRequester(foco)) { avanzar() }
                    }
                    PasoPrimerArranque.SERVICIO -> {
                        val enUso = cuenta?.servicio?.takeIf { cuenta?.vinculada == true }
                        if (servicioListo) {
                            val nombre = (vinculacion as? Vinculacion.Hecha)?.servicio?.nombre ?: enUso?.nombre.orEmpty()
                            Fila(Frases.bienvenida.siguiente, Frases.bienvenida.servicioVinculado(nombre), Modifier.focusRequester(foco)) { avanzar() }
                        }
                        Servicio.entries.forEachIndexed { i, s ->
                            val pide = if (i == 0 && !servicioListo) Modifier.focusRequester(foco) else Modifier
                            Fila(s.nombre, ResumenAjustes.comoSeVincula(s, enUso.takeIf { servicioListo }), pide) { viewModel.vincular(s) }
                        }
                        if (!servicioListo) Fila(Frases.bienvenida.ahoraNo, Frases.bienvenida.siYaLoIncluyen) { viewModel.cancelarVinculo(); avanzar() }
                        vinculacion?.let { PanelVinculo(it, qr = 145.dp) }
                        if (vinculacion == null && enUso != null) motivoCuenta(estado ?: EstadoServicio.Funciona)?.let {
                            Text("${enUso.nombre}: $it", color = Color.White, fontSize = EscalaTv.CUERPO)
                        }
                    }
                    PasoPrimerArranque.TRAKT -> {
                        val hay = seguimiento
                        if (hay != null) {
                            val nombre = hay.servicio.nombre
                            val quien = if (hay.usuario.isBlank()) Frases.bienvenida.servicioVinculado(nombre) else "$nombre · ${hay.usuario}"
                            Fila(Frases.bienvenida.siguiente, quien, Modifier.focusRequester(foco)) { avanzar() }
                        } else {
                            val enCurso = vinculacionSeguimiento
                            viewModel.seguimientos.forEachIndexed { i, s ->
                                val p = enCurso?.takeIf { it.servicio == s }?.paso
                                Fila(
                                    when (p) {
                                        null -> Frases.cuentas.vincular(s.nombre)
                                        is PasoCuenta.Fallo -> Frases.cuentas.reintentar
                                        else -> Frases.cuentas.pedirOtroCodigo
                                    },
                                    if (p == null) "" else s.nombre,
                                    if (i == 0) Modifier.focusRequester(foco) else Modifier,
                                ) { viewModel.vincular(s) }
                            }
                            Fila(Frases.bienvenida.ahoraNo, "") { viewModel.cancelarVinculo(); avanzar() }
                            enCurso?.let { PanelCuenta(it.servicio.nombre, it.paso) }
                        }
                    }
                    PasoPrimerArranque.FUENTES -> {
                        val fuentes: FuentesViewModel = hiltViewModel()
                        val n by fuentes.numeroFuentes.collectAsState()
                        Fila(Frases.bienvenida.irAInicio, if ((n ?: 0) == 0) Frases.bienvenida.sinFuentes else "", Modifier.focusRequester(foco)) { terminar() }
                        ContenidoFuentes(fuentes, Modifier.fillMaxWidth().padding(top = 12.dp), enfocarAlEntrar = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun Puntos(paso: PasoPrimerArranque) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PasoPrimerArranque.entries.forEach { p ->
            Box(Modifier.size(8.dp).clip(CircleShape).background(Color.White.copy(alpha = if (p == paso) 0.95f else 0.25f)))
        }
    }
}
