package com.nuvio.tv.balootv.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.textos.Frases
import kotlinx.coroutines.delay

/**
 * Lo que dice el buscador mientras se dicta, en lugar de lo escrito. Puro, para poder probarlo.
 *
 * El dictado sigue a NuvioTV (`SearchScreen.kt` de `UPSTREAM_COMMIT`): `SpeechRecognizer` dentro de la app, con el
 * servicio de reconocimiento de la tele (en Google TV y Android TV, el de Google) y sin su ventana. Los avisos, en la
 * barra y no en un `Toast`, que en la tele tapa los resultados.
 */
object Dictado {
    val ESCUCHANDO: String get() = Frases.buscar.hablaAhora
    val SIN_PERMISO: String get() = Frases.buscar.faltaElPermiso
    val NO_ENTENDIDO: String get() = Frases.buscar.noSeHaEntendido
    val FALLO: String get() = Frases.buscar.noSeHaPodidoEscuchar

    /** El aviso para un error de [SpeechRecognizer], o null si no hay que decir nada (lo canceló otro dictado). */
    fun aviso(error: Int): String? = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> NO_ENTENDIDO
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SIN_PERMISO
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> null
        else -> FALLO
    }

    /** Lo reconocido, listo para el buscador: la primera propuesta, sin espacios de sobra; vacío si no hay nada. */
    fun texto(propuestas: List<String>?): String =
        propuestas?.firstOrNull { it.isNotBlank() }.orEmpty().trim().replace(Regex("\\s+"), " ")

    /** Cuánto se queda un aviso en la barra. */
    const val AVISO_MS = 4000L
}

/** El dictado de una pantalla: si se puede, si está escuchando y qué aviso enseñar. */
@Stable
class EstadoDictado internal constructor(val disponible: Boolean) {
    var escuchando by mutableStateOf(false)
        internal set
    var aviso by mutableStateOf<String?>(null)
        internal set
    internal var empezar: () -> Unit = {}

    /** Empieza a escuchar; la primera vez pide antes el permiso del micrófono. */
    fun escuchar() = empezar()
}

/**
 * El dictado para el buscador. [disponible] es falso si la tele no tiene servicio de reconocimiento: entonces el
 * teclado no enseña la tecla. El reconocedor se crea al pulsar la tecla por primera vez, no al abrir Buscar (atarse al
 * servicio cuesta memoria y tiempo, y casi nunca se dicta). Lo reconocido llega a [onTexto].
 */
@Composable
fun rememberDictado(onTexto: (String) -> Unit): EstadoDictado {
    val context = LocalContext.current
    val estado = remember { EstadoDictado(runCatching { SpeechRecognizer.isRecognitionAvailable(context) }.getOrDefault(false)) }
    if (!estado.disponible) return estado
    val alTexto by rememberUpdatedState(onTexto)
    val reconocedor = remember { mutableStateOf<SpeechRecognizer?>(null) }

    fun avisar(texto: String?) {
        estado.escuchando = false
        estado.aviso = texto
    }

    fun arrancar() {
        val r = reconocedor.value ?: runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
            ?.also { r ->
                r.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) = Unit
                    override fun onBeginningOfSpeech() = Unit
                    override fun onRmsChanged(rmsdB: Float) = Unit
                    override fun onBufferReceived(buffer: ByteArray?) = Unit
                    override fun onEndOfSpeech() = Unit
                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                    override fun onPartialResults(partialResults: Bundle?) = Unit
                    override fun onError(error: Int) = avisar(Dictado.aviso(error))
                    override fun onResults(results: Bundle?) {
                        val texto = Dictado.texto(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION))
                        if (texto.isEmpty()) avisar(Dictado.NO_ENTENDIDO) else { avisar(null); alTexto(texto) }
                    }
                })
                reconocedor.value = r
            }
        if (r == null) return avisar(Dictado.FALLO)
        estado.aviso = null
        estado.escuchando = true
        runCatching {
            r.cancel()
            r.startListening(intentDictado(context, PreferenciasAparato.region))
        }.onFailure { avisar(Dictado.FALLO) }
    }

    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) arrancar() else avisar(Dictado.SIN_PERMISO)
    }
    estado.empezar = {
        if (estado.escuchando) {
            // Pulsar otra vez mientras escucha, para.
            reconocedor.value?.cancel()
            avisar(null)
        } else if (tienePermiso(context)) arrancar()
        else permiso.launch(Manifest.permission.RECORD_AUDIO)
    }
    // El aviso se va solo al rato.
    LaunchedEffect(estado.aviso) {
        if (estado.aviso != null) {
            delay(Dictado.AVISO_MS)
            estado.aviso = null
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            reconocedor.value?.let { runCatching { it.setRecognitionListener(null); it.destroy() } }
            reconocedor.value = null
        }
    }
    return estado
}

private fun tienePermiso(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

internal fun intentDictado(context: Context, contenido: RegionContenido) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    // El idioma del contenido, aunque la tele esté en otro: se dicta el nombre de lo que hay en ese catálogo.
    putExtra(RecognizerIntent.EXTRA_LANGUAGE, contenido.idiomaDictado)
    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
    putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
}
