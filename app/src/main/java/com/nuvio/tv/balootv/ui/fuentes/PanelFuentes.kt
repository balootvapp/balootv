package com.nuvio.tv.balootv.ui.fuentes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.Surface
import com.nuvio.tv.balootv.errores.MensajeError
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.Aviso
import com.nuvio.tv.balootv.fuentes.ElementoPanel
import com.nuvio.tv.balootv.fuentes.FilaFuente
import com.nuvio.tv.balootv.fuentes.FilasFuente
import com.nuvio.tv.balootv.fuentes.LineaFuente
import com.nuvio.tv.balootv.fuentes.ListaPanel
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.fuentes.TextoSinEleccion
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.BotonCristal
import com.nuvio.tv.balootv.ui.componentes.EscalaTv
import com.nuvio.tv.balootv.ui.componentes.FondoEsmerilado
import com.nuvio.tv.balootv.ui.componentes.ConLetraElegida
import com.nuvio.tv.balootv.ui.componentes.Text
import com.nuvio.tv.balootv.ui.componentes.conLetra
import com.nuvio.tv.balootv.ui.componentes.cristal

/**
 * "Cambiar enlace": panel de cristal a la derecha con las fuentes del motor por grupos (regla común, secciones 2 y 4):
 * con castellano seguro, solo eso, arriba la recomendada, después bloques «4K», «1080p» y «Menos de 1080p» y al final
 * «Sin preparar»; sin él, el aviso «No se ha encontrado en castellano» y debajo «En duda» y «Versión original» (buscando
 * latino, el castellano de reserva va entre las dos). Cada fila en dos líneas con el tamaño a la derecha. Con castellano seguro y algo en duda, al final la fila plegada «Ver N
 * en duda», que con OK despliega debajo el bloque «En duda» y pasa a «Ocultar en duda»; cada vez que se abre el panel
 * vuelve plegada, y plegada no compone esas filas. Las cabeceras no cogen foco; el foco entra en la que suena o en la
 * recomendada, y mientras llegan más enlaces no se mueve hasta que se pulsa una flecha (después sigue en su enlace,
 * [ListaPanel]). "No está en castellano" solo desde el reproductor.
 */
@Composable
fun PanelFuentes(
    lineas: List<LineaFuente>,
    buscando: Boolean,
    onElegir: (LineaFuente) -> Unit,
    onNoEsCastellano: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** «No es este título», solo en el reproductor. */
    onNoEs: (() -> Unit)? = null,
    anime: Boolean = false,
    porQueNoEmpieza: String? = null,
    vacio: MensajeError? = null,
    notaCaidas: String? = null,
    /** La imagen que hay detrás (la ficha): el panel la muestra esmerilada. Null en el reproductor (es vídeo). */
    fondo: String? = null,
    /** El idioma del contenido con el que se buscó: en el reproductor, el de cuando se abrió. */
    contenido: IdiomaContenido = PreferenciasAparato.contenido,
    /** Su idioma original es el español: buscando latino vale cualquiera, y así se dice. */
    rodadaEnEspanol: Boolean = false,
    titulo: String = Frases.fuentes.cambiarEnlace,
) = ConLetraElegida {
    val grupos = remember(lineas, anime, contenido, Frases.idioma) { FilasFuente.agrupar(lineas, anime, contenido) }
    val sinSeguro = remember(lineas, anime, contenido) { FilasFuente.sinCastellanoSeguro(lineas, anime, contenido) }
    val plegado = remember(lineas, anime, contenido, Frases.idioma) { FilasFuente.plegado(lineas, anime, contenido) }
    // Plegada cada vez que se abre (el panel sale de la composición al cerrarse), salvo si lo que suena está en duda:
    // entonces se abre desplegada y el foco entra en ella, como con cualquier otra que suene.
    val suenaEnDuda = plegado?.filas?.any { it.suena } == true
    var desplegado by remember(suenaEnDuda) { mutableStateOf(suenaEnDuda) }
    val entrada = remember(grupos, plegado) { FilasFuente.foco(grupos + listOfNotNull(plegado)) }
    val memoria = remember { MemoriaPanel() }
    // Lo dudoso, a la vista hasta que llega el primer castellano, pasa entonces a la fila plegada: si el foco estaba en
    // uno de esos enlaces, se deja desplegada para no quitárselo.
    remember(plegado) {
        if (memoria.movido && plegado?.filas?.any { ListaPanel.clave(it.linea) == memoria.conFoco } == true) desplegado = true
    }
    val elementos = remember(grupos, plegado, desplegado) { ListaPanel.elementos(grupos, plegado, desplegado, contenido) }
    // Quién debe tener el foco con esta lista: hasta que se pulsa una flecha, la fila de entrada; después, la que estaba.
    val destino = remember(elementos) {
        ListaPanel.destino(memoria.elementos, elementos, entrada, memoria.conFoco, memoria.movido, anime)
    }
    val estado = rememberLazyListState()
    val foco = remember { FocusRequester() }
    val hayLineas = lineas.isNotEmpty()
    // Antes de colocar cada tanda se dice dónde queda la lista. Si no, se ancla a la primera fila que se veía y, al
    // entrar bloques por encima (4K sobre 1080p), se iba con ella hasta abajo.
    SideEffect {
        if (memoria.elementos !== elementos) {
            memoria.elementos = elementos
            if (hayLineas) colocar(estado, elementos, destino, memoria) else memoria.olvidar()
        }
    }
    LaunchedEffect(elementos) {
        if (!hayLineas || destino == null) return@LaunchedEffect
        // Un fotograma para que la fila de destino esté puesta. Al coger el foco a media lista, la app la centra.
        repeat(INTENTOS_FOCO) {
            withFrameNanos { }
            // Una flecha pulsada mientras tanto manda: el foco ya lo lleva la persona.
            if (memoria.conFoco == destino || (memoria.movido && elementos.any { it.clave == memoria.conFoco })) return@LaunchedEffect
            runCatching { foco.requestFocus() }
        }
    }
    Box(
        modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)).onPreviewKeyEvent {
            if (hayLineas && it.type == KeyEventType.KeyDown && it.key in FLECHAS) memoria.movido = true
            false
        },
    ) {
        val forma = RoundedCornerShape(18.dp)
        val caja = Modifier.align(Alignment.CenterEnd).padding(20.dp).width(450.dp).fillMaxHeight()
        if (fondo != null) FondoEsmerilado(fondo, forma, caja)
        Column(
            caja
                .then(if (fondo != null) Modifier else Modifier.cristal(forma))
                .padding(horizontal = 22.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Text(titulo, fontSize = EscalaTv.TITULAR, fontWeight = FontWeight.Bold, color = Color.White)
            if (sinSeguro) {
                Text(Frases.contenido(contenido).run { if (rodadaEnEspanol) noEncontradoRodadaEnEspanol else noEncontrado }, fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White)
            }
            Text(
                when {
                    sinSeguro -> Frases.fuentes.otrasOpciones
                    !anime -> Frases.contenido(contenido).run { if (rodadaEnEspanol) cabeceraPanelRodadaEnEspanol else cabeceraPanel }
                    // En versión original no se elige: siempre el japonés.
                    PreferenciasAparato.actual.audioAnime == AudioDelAnime.CASTELLANO || contenido == IdiomaContenido.VERSION_ORIGINAL -> Frases.contenido(contenido).animePrimeroAudio
                    else -> Frases.contenido(contenido).animePrimeroSubtitulos
                },
                fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.6f),
            )
            porQueNoEmpieza?.let { Text(it, fontSize = EscalaTv.PIE_1, color = Color.White) }
            // Arriba, a un paso de la primera fila: con listas largas, abajo quedaba a decenas de pulsaciones.
            if (onNoEsCastellano != null || onNoEs != null) {
                val relleno = PaddingValues(horizontal = 14.dp, vertical = 7.dp)
                Row(
                    Modifier.onFocusChanged { if (it.hasFocus) memoria.conFoco = null },
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    onNoEsCastellano?.let {
                        BotonCristal(Frases.contenido(contenido).run { if (rodadaEnEspanol) noEstaEnElIdiomaRodadaEnEspanol else noEstaEnElIdioma }, it, relleno = relleno)
                    }
                    onNoEs?.let { BotonCristal(Frases.fuentes.noEsEsteTitulo, it, relleno = relleno) }
                }
            }
            when {
                hayLineas -> LazyColumn(
                    Modifier.weight(1f).fillMaxWidth(),
                    state = estado,
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(elementos, key = { it.clave }, contentType = { it::class }) { e ->
                        // Siempre los mismos modificadores: si cambiaran al cambiar el destino, la fila podría soltar el foco.
                        val propio = remember { FocusRequester() }
                        val conFoco = Modifier.focusRequester(if (e.clave == destino) foco else propio)
                            .onFocusChanged { if (it.isFocused) memoria.conFoco = e.clave }
                        when (e) {
                            is ElementoPanel.Cabecera -> Text(
                                e.texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold,
                                color = Color.White.copy(alpha = 0.55f),
                                modifier = Modifier.padding(start = 9.dp, top = if (e.primera) 0.dp else 10.dp, bottom = 2.dp),
                            )
                            is ElementoPanel.Fila -> FilaFuentePanel(
                                e.fila,
                                recomendada = e.fila.linea.recomendada,
                                onClick = { onElegir(e.fila.linea) },
                                modifier = conFoco,
                            )
                            is ElementoPanel.Plegado -> FilaPlegada(e.texto, onClick = { desplegado = !desplegado }, modifier = conFoco)
                        }
                    }
                }
                buscando -> Text(Frases.fuentes.buscandoEnlaces, fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.weight(1f))
                else -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        vacio?.titulo ?: Frases.contenido(contenido).run { if (rodadaEnEspanol) sinEnlacesTituloRodadaEnEspanol else sinEnlacesTitulo },
                        fontSize = EscalaTv.CUERPO, fontWeight = FontWeight.Bold, color = Color.White,
                    )
                    vacio?.let { Text(it.texto, fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.7f)) }
                }
            }
            notaCaidas?.takeIf { hayLineas }?.let { Text(it, fontSize = EscalaTv.PIE_2, color = Color.White.copy(alpha = 0.55f)) }
        }
    }
}

/** Lo que el panel recuerda entre tandas. No es estado de Compose a propósito: cambiarlo no repinta nada. */
private class MemoriaPanel {
    var elementos: List<ElementoPanel> = emptyList()
    /** La fila que tiene el foco; null si está en los botones de arriba. */
    var conFoco: String? = null
    /** Ya se ha pulsado alguna flecha con la lista puesta. */
    var movido = false

    /** Lista vacía (otra búsqueda): lo que llegue entra como la primera vez. */
    fun olvidar() {
        conFoco = null
        movido = false
    }
}

private val FLECHAS = setOf(Key.DirectionUp, Key.DirectionDown, Key.DirectionLeft, Key.DirectionRight)
private const val INTENTOS_FOCO = 5

/** Deja la lista donde toca para la tanda que va a entrar ([ListaPanel.ancla]). */
private fun colocar(estado: LazyListState, elementos: List<ElementoPanel>, destino: String?, memoria: MemoriaPanel) {
    val indice = elementos.indexOfFirst { it.clave == destino }
    val info = estado.layoutInfo
    if (indice < 0) {
        // El foco está en los botones de arriba: la lista se queda a la misma altura.
        return estado.requestScrollToItem(
            estado.firstVisibleItemIndex.coerceAtMost((elementos.size - 1).coerceAtLeast(0)), estado.firstVisibleItemScrollOffset,
        )
    }
    val conFoco = info.visibleItemsInfo.firstOrNull { it.key == memoria.conFoco }
    // Sin haber movido el foco, la fila que ya lo tenía solo guarda su altura si sigue siendo la de entrada (en el
    // reproductor, la que suena a media lista); si la entrada es otra, se va a ella.
    val altura = conFoco?.offset?.takeIf { memoria.movido || destino == memoria.conFoco }
    val ultima = info.viewportEndOffset - info.afterContentPadding - (conFoco?.size ?: 0)
    val (elemento, desplazamiento) = ListaPanel.ancla(indice, altura, ultima, memoria.movido)
    estado.requestScrollToItem(elemento, desplazamiento)
}

/**
 * Una fuente: arriba lo que se ve y se oye, abajo el tipo de copia, la fuente y el servicio (lo que pida «Cómo mostrar
 * los enlaces») con los avisos y, si se pide, el nombre del fichero en una tercera línea; el tamaño a la derecha. Lo
 * largo se corta con puntos suspensivos sin quitar sitio al tamaño ni a los avisos. La que suena, en cristal claro
 * (`ELEGIDO`); la recomendada, con un borde fino. También la vista previa de Ajustes › Fuentes.
 */
@Composable
internal fun FilaFuentePanel(f: FilaFuente, recomendada: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enfocable: Boolean = true) {
    val forma = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        enabled = enfocable,
        // Desactivada, una Surface de la tele sigue cogiendo foco: la vista previa se lo quita a mano.
        modifier = modifier.fillMaxWidth()
            .then(if (enfocable) Modifier else Modifier.focusProperties { canFocus = false })
            .then(if (recomendada && !f.suena) Modifier.border(BorderStroke(0.75.dp, Color.White.copy(alpha = 0.3f)), forma) else Modifier),
        shape = ClickableSurfaceDefaults.shape(forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (f.suena) Color.White.copy(alpha = 0.14f) else Color.Transparent,
            contentColor = Color.White.copy(alpha = 0.88f),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
            // La vista previa de Ajustes no coge foco, pero se ve como una fila de verdad.
            disabledContainerColor = Color.White.copy(alpha = 0.06f),
            disabledContentColor = Color.White.copy(alpha = 0.88f),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    f.linea1, fontSize = EscalaTv.PIE_1, fontWeight = if (f.suena || recomendada) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                val gris = LocalContentColor.current.copy(alpha = 0.65f)
                if (f.linea2 != null || f.avisos.isNotEmpty()) {
                    Row(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        f.linea2?.let {
                            Text(it, fontSize = EscalaTv.PIE_2, color = gris, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        }
                        f.avisos.forEach { a ->
                            Text(
                                a.texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.Bold,
                                modifier = Modifier.border(BorderStroke(0.75.dp, LocalContentColor.current.copy(alpha = 0.6f)), RoundedCornerShape(7.dp))
                                    .padding(horizontal = 5.dp, vertical = 1.dp),
                            )
                        }
                    }
                }
                f.linea3?.let {
                    Text(it, fontSize = EscalaTv.PIE_2, color = gris, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 1.dp))
                }
            }
            f.tamano?.let {
                Text(it, fontSize = EscalaTv.PIE_1, color = LocalContentColor.current.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.padding(start = 12.dp))
            }
        }
    }
}

/**
 * «Ver N en duda» / «Ocultar en duda»: una sola línea, más discreta que una fila de fuente (sin tamaño ni segunda línea,
 * letra pequeña y gris como una cabecera), con el foco en blanco como las demás.
 */
@Composable
internal fun FilaPlegada(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val forma = RoundedCornerShape(8.dp)
    Surface(
        onClick = onClick,
        modifier = modifier.padding(top = 10.dp).fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(forma),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White.copy(alpha = 0.55f),
            focusedContainerColor = Color.White,
            focusedContentColor = Color.Black,
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.03f),
    ) {
        Text(
            texto, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
    }
}

/** «No se ha encontrado en castellano»: versión original si la hay, o dejarlo para luego. */
@Composable
fun AvisoSinCastellano(aviso: Aviso, conVersionOriginal: Boolean, onVersionOriginal: () -> Unit, onAhoraNo: () -> Unit, modifier: Modifier = Modifier) = ConLetraElegida {
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { foco.requestFocus() } }
    Box(modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.width(500.dp).cristal(RoundedCornerShape(20.dp)).padding(26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(aviso.cabecera, fontSize = EscalaTv.PIE_2, fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.6f))
            Text(aviso.titulo, fontSize = EscalaTv.TITULO_3, fontWeight = FontWeight.Bold, color = Color.White)
            Text(aviso.texto, fontSize = EscalaTv.PIE_1, color = Color.White.copy(alpha = 0.78f))
            Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp.conLetra())) {
                if (conVersionOriginal) {
                    BotonCristal(aviso.botonVO, onVersionOriginal, Modifier.focusRequester(foco), detalle = aviso.detalleVO, principal = true)
                    BotonCristal(Frases.fuentes.ahoraNo, onAhoraNo)
                } else {
                    BotonCristal(Frases.fuentes.ahoraNo, onAhoraNo, Modifier.focusRequester(foco), principal = true)
                }
            }
        }
    }
}
