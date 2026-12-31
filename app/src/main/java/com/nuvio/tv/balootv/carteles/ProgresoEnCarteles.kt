package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.ReglaVisto
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.WatchProgress
import kotlinx.coroutines.flow.MutableStateFlow

/** Por dónde va cada título a medias, con los mismos ids que lo visto (`ReglaVisto`): un mapa ya hecho, una vez por cambio. */
object ProgresoEnCarteles {
    var actual: Map<String, Avance> by mutableStateOf(emptyMap())

    /** Lo que «Seguir viendo» tiene a medias: con Trakt trae también lo empezado en otro aparato. Lo escribe el Inicio. */
    val deSeguir = MutableStateFlow<List<WatchProgress>>(emptyList())

    /** Los títulos de [progreso] cuyo último punto sigue a medias, con su id y el de su pareja en [pares]. */
    fun de(progreso: List<WatchProgress>, pares: Map<String, String>): Map<String, Avance> {
        val mapa = HashMap<String, Avance>()
        progreso.sortedBy { it.lastWatched }.forEach { p ->
            val pelicula = p.contentType.equals("movie", ignoreCase = true)
            val k = ReglaVisto.clave(pelicula, p.contentId)
            val otra = ReglaVisto.pareja(pares[k])?.let { ReglaVisto.clave(pelicula, it) }
            // Terminado después: ya no va por ningún sitio, aunque «Seguir viendo» aún no se haya enterado.
            if (!p.isInProgress()) { mapa -= k; otra?.let { mapa -= it }; return@forEach }
            // De cinco en cinco por ciento: mientras se ve algo, el mapa no cambia (ni se rehace ningún cartel) a cada rato.
            val pasos = (p.progressPercentage * PASOS).toInt().coerceIn(1, PASOS)
            val a = Avance(pasos / PASOS.toFloat(), if (!pelicula && p.season != null && p.episode != null) Escrito { Frases.formatos.codigoEpisodio(p.season, p.episode) } else null)
            mapa[k] = a
            otra?.let { mapa[it] = a }
        }
        return mapa
    }

    fun de(mapa: Map<String, Avance>, item: MetaPreview): Avance? {
        if (mapa.isEmpty()) return null
        val pelicula = item.apiType.equals("movie", ignoreCase = true)
        return mapa[ReglaVisto.clave(pelicula, item.id)] ?: item.imdbId?.let { mapa[ReglaVisto.clave(pelicula, it)] }
    }

    private const val PASOS = 20
}
