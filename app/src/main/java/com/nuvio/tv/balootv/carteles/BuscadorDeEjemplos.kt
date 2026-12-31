package com.nuvio.tv.balootv.carteles

import android.content.Context
import androidx.compose.runtime.Immutable
import com.nuvio.tv.balootv.ficha.LogosDePlataforma
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.ClienteTmdbInicio
import com.nuvio.tv.balootv.inicio.FilasInicio
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.domain.model.MetaPreview
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Lo que hay para la vista previa de los carteles. [ejemplos]: los del cartel grande; null, ninguno sirve. [titulos]: los que han
 * llegado para el Inicio de ejemplo. [completa]: ya no llegan más (los demás se piden al entrar en Carteles).
 */
@Immutable
data class MuestraCarteles(val ejemplos: EjemplosCarteles?, val titulos: List<TituloDeEjemplo>, val completa: Boolean)

/**
 * Los títulos de ejemplo de la pantalla Carteles: los de la muestra fija ([TitulosDeMuestra]), reales y siempre los mismos. Lo que
 * falta de cada uno se pide como para cualquier cartel y queda guardado igual, así que sin conexión se pintan con lo guardado.
 */
class BuscadorDeEjemplos @Inject constructor(
    @ApplicationContext private val contexto: Context,
    private val logos: LogosDePlataforma,
) {
    private val muestras = ConcurrentHashMap<String, MuestraDeTitulos>()

    /** La del idioma en que se ve ahora el contenido. */
    private suspend fun muestra(): MuestraDeTitulos {
        PreferenciasAparato.esperarContenido()
        val region = PreferenciasAparato.region
        return muestras.computeIfAbsent(region.enClave) {
            MuestraDeTitulos(ClienteTmdbInicio.deLaApp(contexto).en(region), File(contexto.filesDir, region.fichero(MuestraDeTitulos.FICHERO)))
        }
    }

    private val premios by lazy { TitulosDeMuestra.TODOS.associate { it.id to it.premio } }

    /**
     * Los del cartel grande, que es lo único que se pide al abrir Catálogo: no esperan a los demás títulos de la muestra. Sin
     * ninguno, una muestra sin ejemplos.
     */
    suspend fun delCartel(): MuestraCarteles = withContext(Dispatchers.Default) {
        val primeros = muestra().titulos(TitulosDeMuestra.DEL_CARTEL).mapNotNull { FilasInicio.meta(it) }
        // Cada uno con su plazo: si uno tarda, se elige entre los que han llegado.
        val cinco = coroutineScope { primeros.map { async { withTimeoutOrNull(ESPERA_MS) { completar(it, premios) } } }.awaitAll().filterNotNull() }
        MuestraCarteles(EjemplosCarteles.elegir(cinco), cinco.filter { it.sirve }, completa = false)
    }

    /**
     * Los demás, para el Inicio de ejemplo: se piden al entrar en Carteles, de pocos en pocos, y se añaden a [antes] (lo que dio
     * [delCartel]). Si de aquellos no llegó ninguno no hay conexión ni nada guardado, y no se espera a pedir el resto.
     */
    suspend fun conElResto(antes: MuestraCarteles): MuestraCarteles = withContext(Dispatchers.Default) {
        if (antes.titulos.isEmpty()) return@withContext antes.copy(completa = true)
        val ya = antes.titulos.map { it.item.id }.toSet()
        val delCartel = TitulosDeMuestra.PARA_TI.take(TitulosDeMuestra.DEL_CARTEL).map { it.id }.toSet()
        val resto = muestra().titulos().mapNotNull { FilasInicio.meta(it) }.filter { it.id !in ya && it.id !in delCartel }
        val turnos = Semaphore(A_LA_VEZ)
        val demas = coroutineScope { resto.map { async { turnos.withPermit { withTimeoutOrNull(ESPERA_MS) { completar(it, premios) } } } }.awaitAll().filterNotNull() }
        antes.copy(titulos = antes.titulos + demas.filter { it.sirve }, completa = true)
    }

    private suspend fun completar(item: MetaPreview, premios: Map<String, com.nuvio.tv.balootv.nota.Premio?>): TituloDeEjemplo? = coroutineScope {
        val plataforma = async {
            item.plataforma ?: PreferenciasAparato.region.let { c ->
                logos.preguntar(item.id, item.apiType == "series" || item.apiType == "tv", logos.activas(c), c)?.insignia
            }
        }
        val ya = LoSabido.ahora(item, TODO)
        // Si lo que falta tarda y sin ello ya vale, sale con lo que se sabe.
        val sabido = (if (ya.falta) withTimeoutOrNull(ESPERA_DATOS_MS) { LoSabido.pedir(item, TODO) } else null)
            ?: ya.takeUnless { it.falta } ?: return@coroutineScope null.also { plataforma.cancel() }
        // El premio, el declarado en la lista: es verdad y no depende de que nadie conteste.
        TituloDeEjemplo(item, sabido.ficha, sabido.nota ?: sabido.webs[WebNota.IMDB]?.div(10), plataforma.await(), sabido.webs, premios[item.id])
    }

    private companion object {
        const val ESPERA_MS = 5_000L
        const val ESPERA_DATOS_MS = 4_500L
        const val A_LA_VEZ = 3
        /** Lo más que puede llevar un cartel: con esto se sabe todo lo que cualquier opción vaya a necesitar. */
        val TODO = OpcionesCarteles(EstiloCartel.ESENCIAL, AspectoCartel(ano = true, nota = NotaEnCartel.CADA), webs = WebNota.entries.toSet())
    }
}
