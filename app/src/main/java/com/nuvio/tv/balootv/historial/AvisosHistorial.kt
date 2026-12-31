package com.nuvio.tv.balootv.historial

import android.content.Context
import com.nuvio.tv.balootv.cuenta.FichaDeLista
import com.nuvio.tv.balootv.cuenta.NombresDeLista
import com.nuvio.tv.balootv.fuentes.CambioDeContenido
import com.nuvio.tv.balootv.textos.Frases
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lo que se dice cuando Trakt no quiere quitar algo que se quitó del Historial. Puede saberse mucho después, al volver la red, así que lo
 * enseña la actividad, se esté donde se esté, y dice de qué título habla.
 */
class AvisosHistorial @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val repositorio: RepositorioHistorial,
    private val cambioDeContenido: CambioDeContenido,
) {
    val textos: Flow<String> = repositorio.porDecir.map { veces ->
        val sola = veces.singleOrNull()
        val suyo = sola?.let { withTimeoutOrNull(ESPERA_MS) { repositorio.enLaTele(it) } }
        texto(veces, suyo ?: sola?.episodio, nombres())
    }

    /** Los nombres en el idioma del contenido que ya tiene guardados la pantalla. */
    private suspend fun nombres(): Map<String, FichaDeLista> = withTimeoutOrNull(ESPERA_MS) {
        runCatching { NombresDeLista(File(contexto.filesDir, cambioDeContenido.region.first().fichero(HistorialViewModel.NOMBRES))).leer() }.getOrNull()
    }.orEmpty()

    companion object {
        private const val ESPERA_MS = 3_000L

        /** [episodio]: el de la única vez, si es una sola. Con varios títulos no se nombra ninguno. */
        internal fun texto(veces: List<EntradaHistorial>, episodio: EpisodioVisto?, nombres: Map<String, FichaDeLista>): String {
            val titulo = veces.map { it.titulo }.distinctBy { it.clave }.singleOrNull()
                ?.let { HistorialViewModel.enSuIdioma(it, nombres[it.clave]).titulo }?.takeIf { it.isNotBlank() }
            val que = listOfNotNull(titulo ?: Frases.historial.historial, episodio?.let { Frases.formatos.codigoEpisodio(it.temporada, it.numero) })
            return (que + Frases.historial.noQuitado(varios = veces.size > 1)).joinToString(" · ")
        }
    }
}
