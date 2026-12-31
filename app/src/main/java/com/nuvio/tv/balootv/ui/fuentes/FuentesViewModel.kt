package com.nuvio.tv.balootv.ui.fuentes

import android.graphics.Bitmap
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import com.nuvio.tv.balootv.textos.Frases
import androidx.lifecycle.viewModelScope
import com.nuvio.tv.balootv.ajustes.FilaAddon
import com.nuvio.tv.balootv.ajustes.ResumenAddons
import com.nuvio.tv.balootv.fuentes.Comprobacion
import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.fuentes.ResultadoFuente
import com.nuvio.tv.balootv.fuentes.ServidorFuentes
import com.nuvio.tv.core.qr.QrCodeGenerator
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** La dirección que se abre en el móvil y su QR. */
data class EnlaceMovil(val direccion: String, val qr: Bitmap)

/**
 * La pantalla de fuentes, en uno de sus dos modos ([ModoFuentes]): la página para el móvil mientras está abierta,
 * añadir con el mando y quitar.
 */
@HiltViewModel
class FuentesViewModel @Inject constructor(
    private val gestor: GestorFuentes,
    private val avanzado: com.nuvio.tv.balootv.ajustes.AlmacenAvanzado,
) : ViewModel() {

    /** Ajustes › Fuentes › «Cómo mostrar los enlaces». */
    val vistaEnlaces: StateFlow<com.nuvio.tv.balootv.fuentes.VistaEnlaces> = avanzado.vistaEnlaces

    fun alternarEnlacesFuente() = viewModelScope.launch { avanzado.alternarEnlacesFuente() }
    fun alternarEnlacesFichero() = viewModelScope.launch { avanzado.alternarEnlacesFichero() }
    fun elegirEnlacesServicio(m: com.nuvio.tv.balootv.fuentes.MostrarServicio) = viewModelScope.launch { avanzado.elegirEnlacesServicio(m) }


    /** null hasta que la pantalla lo fija: así no se pinta un instante la lista del otro modo. */
    private val modo = MutableStateFlow<ModoFuentes?>(null)

    /** Lo fija la pantalla al entrar, antes de abrir la página del móvil. */
    fun ponerModo(m: ModoFuentes) { modo.value = m }

    /** Los addons de este modo, explicados; null mientras carga. */
    val filas: StateFlow<List<FilaAddon>?> = combine(gestor.instaladas, gestor.fuentesEnUso, modo.filterNotNull(), gestor.nombres, snapshotFlow { Frases.idioma to Frases.idiomaContenido }) { a, fuentes, m, nombres, _ ->
        // Las de subtítulos, en su orden de verdad (el que se puede cambiar): aunque una no haya contestado. Las de
        // enlaces, una fila por fuente pegada aunque esté instalada una vez por servicio.
        ResumenAddons.filas(a.filter(m::incluye), porRango = m != ModoFuentes.SUBTITULOS, fuentes = fuentes, nombres = nombres)
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Las de enlaces que responden, o las de subtítulos. */
    val numeroFuentes: StateFlow<Int?> = combine(gestor.instaladas, gestor.fuentesEnUso, modo.filterNotNull()) { a, fuentes, m ->
        if (m == ModoFuentes.SUBTITULOS) a.count(GestorFuentes::deSubtitulos) else ResumenAddons.fuentesEnUso(a, fuentes)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _enlace = MutableStateFlow<EnlaceMovil?>(null)
    /** null sin red local (entonces solo se puede escribir con el mando). */
    val enlace: StateFlow<EnlaceMovil?> = _enlace.asStateFlow()

    private val _sinRed = MutableStateFlow(false)
    val sinRed: StateFlow<Boolean> = _sinRed.asStateFlow()

    private val _resultados = MutableStateFlow<List<ResultadoFuente>>(emptyList())
    val resultados: StateFlow<List<ResultadoFuente>> = _resultados.asStateFlow()

    private val _comprobando = MutableStateFlow(false)
    val comprobando: StateFlow<Boolean> = _comprobando.asStateFlow()

    init {
        // Quien se quedó sin fuente de subtítulos con una versión anterior la recupera al entrar aquí.
        viewModelScope.launch { runCatching { gestor.reponerSubtitulos() } }
    }

    private var servidor: ServidorFuentes? = null
    private var direccion: String? = null

    /** Abre la página para el móvil. Se llama al entrar en la pantalla y se cierra con [cerrarPagina] al salir. */
    fun abrirPagina() {
        if (servidor != null) return
        viewModelScope.launch(Dispatchers.IO) {
            val ip = ServidorFuentes.direccionLocal()
            if (ip == null) { _sinRed.value = true; return@launch }
            val s = ServidorFuentes(
                ambito = viewModelScope,
                alRecibir = { texto -> anadirAhora(texto) },
                alCambiarCodigo = { codigo -> viewModelScope.launch { pintarEnlace(codigo) } },
                subtitulos = modo.value == ModoFuentes.SUBTITULOS,
            )
            runCatching { s.abrir(ip) }.onFailure { _sinRed.value = true; return@launch }
            servidor = s
            direccion = "http://${ip.hostAddress}:${s.puerto}"
            _sinRed.value = false
            pintarEnlace(s.codigo)
        }
    }

    fun cerrarPagina() {
        servidor?.cerrar()
        servidor = null
        _enlace.value = null
    }

    private suspend fun pintarEnlace(codigo: String) {
        val base = direccion ?: return
        val url = "$base/$codigo"
        _enlace.value = EnlaceMovil(url, withContext(Dispatchers.Default) { QrCodeGenerator.generate(url, 360) })
    }

    /** Lo escrito con el mando. */
    fun anadir(texto: String) {
        viewModelScope.launch { anadirAhora(texto) }
    }

    private suspend fun anadirAhora(texto: String): List<ResultadoFuente> {
        _comprobando.value = true
        return try {
            gestor.anadir(texto, soloSubtitulos = modo.value == ModoFuentes.SUBTITULOS).also { _resultados.value = it }
        } finally {
            _comprobando.value = false
        }
    }

    fun quitar(fila: FilaAddon) {
        if (fila.baseUrl.isBlank()) return
        viewModelScope.launch {
            // Si no se puede quitar (la única de subtítulos), se dice por qué donde salen los demás avisos.
            gestor.quitar(fila.baseUrl)?.let {
                // Con el nombre que se ve en la lista.
                val aviso = if (it is Comprobacion.UnicaDeSubtitulos) it.copy(nombre = fila.nombre) else it
                _resultados.value = listOf(ResultadoFuente(fila.nombre, aviso))
            }
        }
    }

    /** «Cambiar nombre»; vacío, vuelve el de origen. */
    fun nombrar(fila: FilaAddon, escrito: String) {
        if (fila.baseUrl.isBlank()) return
        viewModelScope.launch { gestor.nombrar(fila.baseUrl, escrito, fila.nombreOriginal) }
    }

    /** Sube ([paso] −1) o baja (+1) una fuente de subtítulos. */
    fun mover(fila: FilaAddon, paso: Int) {
        if (fila.baseUrl.isBlank()) return
        viewModelScope.launch { gestor.moverSubtitulos(fila.baseUrl, paso) }
    }

    override fun onCleared() {
        cerrarPagina()
    }
}
