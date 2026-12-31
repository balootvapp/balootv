package com.nuvio.tv.balootv.ajustes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import com.nuvio.tv.balootv.carteles.CartelesEnUso
import com.nuvio.tv.balootv.carteles.EjemploCartel
import com.nuvio.tv.balootv.carteles.LocalOpcionesCarteles
import com.nuvio.tv.balootv.carteles.MuestraCarteles
import com.nuvio.tv.balootv.carteles.OpcionesCarteles
import com.nuvio.tv.balootv.carteles.TamanoCartel
import com.nuvio.tv.balootv.carteles.TituloDeEjemplo
import com.nuvio.tv.balootv.carteles.TituloDeMuestra
import com.nuvio.tv.balootv.carteles.TitulosDeMuestra
import com.nuvio.tv.balootv.carteles.tamanoDeCarteles
import com.nuvio.tv.balootv.ficha.TerminaALas
import com.nuvio.tv.balootv.iconos.Pieza
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.BarraPestanas
import com.nuvio.tv.balootv.ui.Pestana
import com.nuvio.tv.balootv.ui.TarjetaSeguir
import com.nuvio.tv.balootv.ui.componentes.ALTO_TITULO_FILA
import com.nuvio.tv.balootv.ui.componentes.CartelDeMuestra
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.ESCALA_FOCO_SEGUIR
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.FilaEsqueleto
import com.nuvio.tv.balootv.ui.componentes.FilaNormal
import com.nuvio.tv.balootv.ui.componentes.MedidasSeguir
import com.nuvio.tv.balootv.ui.componentes.SinEscalaDeLetra
import com.nuvio.tv.balootv.ui.componentes.TITULO_SIN_FOCO
import com.nuvio.tv.balootv.ui.componentes.TarjetaSeguirViendo
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.cristal
import com.nuvio.tv.balootv.ui.componentes.huecoFinal
import com.nuvio.tv.balootv.ui.componentes.rememberFilasArriba

/** Un cartel del Inicio de ejemplo, con el estado fijo que le toca ([caso]). */
@Immutable
data class CartelDeFila(val titulo: TituloDeEjemplo, val caso: EjemploCartel)

@Immutable
data class FilaDeMuestra(val clave: String, val titulo: String, val carteles: List<CartelDeFila>)

/**
 * El Inicio de ejemplo de Ajustes › Catálogo › Carteles: «Seguir viendo» y tres filas, siempre con los mismos títulos reales
 * ([TitulosDeMuestra]) y en el mismo estado, para ver cómo quedan los carteles sin salir de Ajustes. No lee Mi lista, lo visto ni
 * el progreso de nadie.
 */
@Immutable
data class InicioDeMuestra(val seguir: List<TarjetaSeguir>, val filas: List<FilaDeMuestra>) {
    val vacio: Boolean get() = seguir.isEmpty() && filas.isEmpty()

    companion object {
        /** Qué lleva cada uno para que cada opción se note: uno en Mi lista, una novedad y uno por salir. Los premiados, su premio. */
        private val CASOS: Map<TituloDeMuestra, EjemploCartel> = mapOf(
            TitulosDeMuestra.PARA_TI[2] to EjemploCartel.EN_MI_LISTA,
            TitulosDeMuestra.MAS_VISTO[1] to EjemploCartel.NOVEDAD,
            TitulosDeMuestra.MAS_VISTO[4] to EjemploCartel.POR_SALIR,
        )

        fun casoDe(t: TituloDeMuestra): EjemploCartel = CASOS[t] ?: if (t.premio != null) EjemploCartel.PREMIO else EjemploCartel.SIN_EMPEZAR

        /** Reparte los [titulos] que han llegado. Una fila sin títulos no sale, y a la que le falta alguno, sale más corta. */
        fun de(titulos: List<TituloDeEjemplo>): InicioDeMuestra {
            val porId = titulos.associateBy { it.item.id }
            fun fila(clave: String, nombre: String, lista: List<TituloDeMuestra>) =
                FilaDeMuestra(clave, nombre, lista.mapNotNull { t -> porId[t.id]?.let { CartelDeFila(it, casoDe(t)) } }).takeIf { it.carteles.isNotEmpty() }
            return InicioDeMuestra(
                TitulosDeMuestra.SEGUIR.mapIndexedNotNull { i, t -> porId[t.id]?.let { tarjeta(i, it) } },
                listOfNotNull(
                    fila("para-ti", TextosVistaPrevia.PARA_TI, TitulosDeMuestra.PARA_TI),
                    fila("mas-visto", TextosVistaPrevia.MAS_VISTO, TitulosDeMuestra.MAS_VISTO),
                    fila("imprescindibles", TextosVistaPrevia.IMPRESCINDIBLES, TitulosDeMuestra.IMPRESCINDIBLES),
                ),
            )
        }

        /** La primera, una película al 40 %; la segunda, una serie por el «T2 · E4»; la tercera, un episodio siguiente. */
        private fun tarjeta(puesto: Int, t: TituloDeEjemplo): TarjetaSeguir {
            val imagenes = listOfNotNull(t.item.background, t.item.poster)
            return when (puesto) {
                0 -> TarjetaSeguir(t.item.name, "", imagenes, 0.4f, corto = listOf(Pieza.Texto(TerminaALas.corto(93))))
                1 -> TarjetaSeguir(t.item.name, "", imagenes, 0.65f, corto = listOf(Pieza.Texto(Frases.carteles.ejemploSerieAMedias(TerminaALas.corto(12)))))
                else -> TarjetaSeguir(t.item.name, "", imagenes, 0f, corto = listOf(Pieza.Icono(Simbolo.SIGUIENTE, Frases.inicio.siguienteEpisodio), Pieza.Texto(Frases.carteles.ejemploSiguiente)), siguiente = true)
            }
        }
    }
}

/** El Inicio de ejemplo a pantalla completa, encima de Ajustes: Atrás lo cierra y Ajustes sigue como estaba. */
@Composable
internal fun VentanaInicioDeMuestra(muestra: MuestraCarteles?, onCerrar: () -> Unit) {
    Dialog(onDismissRequest = onCerrar, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        PantallaInicioDeMuestra(muestra, CartelesEnUso.actual)
    }
}

/**
 * Lo que se ve: la barra de pestañas (sin foco), «Seguir viendo» y las filas, con los carteles como dice [o]. Se recorre con las
 * flechas, con el foco de verdad, pero OK y mantener pulsado no hacen nada. Mientras faltan títulos, su hueco. [pieMs]: lo que se
 * ve el aviso de cómo volver (0 en las capturas del banco que no lo llevan).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PantallaInicioDeMuestra(muestra: MuestraCarteles?, o: OpcionesCarteles, pieMs: Long = PIE_MS) {
    val inicio = remember(muestra?.titulos, Frases.idioma) { InicioDeMuestra.de(muestra?.titulos.orEmpty()) }
    // Buscados y sin ninguno: no hay conexión ni nada guardado. Se dice, en vez de dejar huecos que parecen una carga sin fin.
    if (muestra?.completa == true && inicio.vacio) {
        ConLetraElegida {
            Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
                Text(TextosVistaPrevia.SIN_CONEXION_INICIO, fontSize = EscalaTv.CUERPO, color = Color.White.copy(alpha = 0.7f))
            }
        }
        return
    }
    // El aviso de cómo volver se va solo: si no, tapa las notas de los carteles que se han venido a mirar. Con el reloj real.
    var pieVisible by remember { mutableStateOf(pieMs > 0) }
    LaunchedEffect(Unit) { delay(pieMs); pieVisible = false }
    val alfaPie by animateFloatAsState(if (pieVisible) 1f else 0f, tween(400), label = "pieMuestra")
    val primera = remember { FocusRequester() }
    // En una ventana recién abierta las filas tardan algún fotograma en estar: se pide hasta que lo coge.
    LaunchedEffect(inicio.vacio) {
        if (inicio.vacio) return@LaunchedEffect
        repeat(INTENTOS_DE_FOCO) {
            if (runCatching { primera.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            withFrameNanos { }
        }
    }
    ConLetraElegida {
        CompositionLocalProvider(LocalOpcionesCarteles provides o) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                val normal = LocalBringIntoViewSpec.current
                val arriba = rememberFilasArriba()
                val lista = rememberLazyListState()
                // Con el foco en «Seguir viendo» la lista está arriba del todo, como el Inicio al entrar; en las filas, la enfocada sube.
                val enSeguir = remember { booleanArrayOf(true) }
                var arribaDelTodo by remember { mutableStateOf(0) }
                LaunchedEffect(arribaDelTodo) { if (arribaDelTodo > 0) lista.animateScrollToItem(0) }
                val desplazamiento = remember(arriba) {
                    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                    object : BringIntoViewSpec {
                        override val scrollAnimationSpec get() = arriba.scrollAnimationSpec
                        override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float =
                            if (enSeguir[0]) 0f else arriba.calculateScrollDistance(offset, size, containerSize)
                    }
                }
                CompositionLocalProvider(LocalBringIntoViewSpec provides desplazamiento) {
                    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        item(key = "barra") { BarraPestanas(Pestana.INICIO, {}, remember { FocusRequester() }, deMuestra = true) }
                        if (inicio.seguir.isNotEmpty()) item(key = "seguir") {
                            FilaNormal(normal) { SeguirDeMuestra(inicio.seguir, primera) { enSeguir[0] = true; arribaDelTodo++ } }
                        }
                        itemsIndexed(inicio.filas, key = { _, f -> f.clave }) { i, fila ->
                            FilaNormal(normal) {
                                CartelesDeMuestra(fila, o, primera.takeIf { i == 0 && inicio.seguir.isEmpty() }) { enSeguir[0] = false }
                            }
                        }
                        // El sitio de las filas que aún no han llegado.
                        if (muestra?.completa != true) items(FILAS - inicio.filas.size, key = { "esqueleto-$it" }) { FilaEsqueleto() }
                        huecoFinal()
                    }
                }
                Text(
                    TextosVistaPrevia.PIE,
                    Modifier.align(Alignment.BottomEnd).padding(end = 50.dp, bottom = 24.dp).graphicsLayer { alpha = alfaPie }.cristal(FORMA_PIE).padding(horizontal = 12.dp, vertical = 6.dp),
                    fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
    }
}

/** «Seguir viendo», con la geometría de la del Inicio y sus mismas tarjetas. */
@Composable
private fun SeguirDeMuestra(tarjetas: List<TarjetaSeguir>, primera: FocusRequester, onFoco: () -> Unit) {
    var conFoco by remember { mutableStateOf(false) }
    val alfaTitulo by animateFloatAsState(if (conFoco) 1f else TITULO_SIN_FOCO, tween(200), label = "tituloSeguirMuestra")
    Column(Modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }) {
        Text(
            TextosVistaPrevia.SEGUIR, Modifier.padding(start = TamanoCartel.MARGEN, bottom = 8.dp).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        LazyRow(
            Modifier.focusRestorer(primera),
            contentPadding = PaddingValues(horizontal = TamanoCartel.MARGEN, vertical = MedidasSeguir.RELLENO_FILA), horizontalArrangement = Arrangement.spacedBy(tamanoDeCarteles().huecoSeguir),
        ) {
            itemsIndexed(tarjetas, key = { _, t -> t.titulo }) { i, t ->
                TarjetaSeguirViendo(
                    t, onClick = {}, escalaPulsado = ESCALA_FOCO_SEGUIR,
                    tarjeta = Modifier.onFocusChanged { if (it.isFocused) onFoco() }.then(if (i == 0) Modifier.focusRequester(primera) else Modifier),
                )
            }
        }
    }
}

/** Una fila de carteles, con la geometría de las de verdad ([com.nuvio.tv.balootv.ui.componentes.FilaCarteles]). */
@Composable
private fun CartelesDeMuestra(fila: FilaDeMuestra, o: OpcionesCarteles, primera: FocusRequester?, onFoco: () -> Unit) {
    var conFoco by remember { mutableStateOf(false) }
    val alfaTitulo by animateFloatAsState(if (conFoco) 1f else TITULO_SIN_FOCO, tween(200), label = "tituloFilaMuestra")
    val primero = primera ?: remember { FocusRequester() }
    Column(Modifier.fillMaxWidth().onFocusChanged { conFoco = it.hasFocus }) {
        Text(
            fila.titulo, Modifier.padding(start = TamanoCartel.MARGEN, bottom = 8.dp).height(ALTO_TITULO_FILA.conLetra()).graphicsLayer { alpha = alfaTitulo },
            fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
        )
        // Los carteles no siguen «Tamaño del texto»; el título de la fila, sí.
        SinEscalaDeLetra {
            LazyRow(
                Modifier.focusRestorer(primero),
                contentPadding = PaddingValues(horizontal = TamanoCartel.MARGEN, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TamanoCartel.HUECO_FILA),
            ) {
                itemsIndexed(fila.carteles, key = { _, c -> c.titulo.item.id }) { i, c ->
                    CartelDeMuestra(c.titulo, c.caso, o, Modifier.onFocusChanged { if (it.isFocused) onFoco() }.then(if (i == 0) Modifier.focusRequester(primero) else Modifier))
                }
            }
        }
    }
}

private const val FILAS = 3
private const val INTENTOS_DE_FOCO = 10
/** Lo que se ve el aviso de cómo volver. */
private const val PIE_MS = 4_000L
private val FORMA_PIE = RoundedCornerShape(12.dp)
