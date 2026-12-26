package com.nuvio.tv.balootv.ui.componentes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import coil3.request.ImageRequest
import coil3.request.transformations
import com.nuvio.tv.ui.util.BlurTransformation

/**
 * Ajustes › Configuración avanzada › «Difuminar los episodios sin ver», al día con lo guardado (lo pone
 * `NuvioApplication`). Hasta que se lee, encendido: antes una imagen borrosa de más que un destripe.
 */
object Antispoiler {
    var activo by mutableStateOf(true)
}

/**
 * La imagen de un episodio que aún no se ha visto, difuminada para que no destripe nada. Se difumina al decodificarla,
 * fuera del hilo principal y una sola vez (Coil guarda el resultado): en Android 10 `Modifier.blur` no hace nada.
 * Con el ajuste apagado ([Antispoiler.activo]) se ve tal cual.
 */
@Composable
fun imagenSinVer(url: String?, sinVer: Boolean): Any? {
    val contexto = LocalContext.current
    val difuminar = sinVer && Antispoiler.activo
    return remember(url, difuminar) {
        if (url == null || !difuminar) url else ImageRequest.Builder(contexto).data(url).transformations(BlurTransformation()).build()
    }
}
