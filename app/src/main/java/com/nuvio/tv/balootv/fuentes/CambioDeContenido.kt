package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.errores.RegistroFallos
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/** Lo que ya está puesto: cómo se ve el contenido y de dónde salen sus datos ([RegionContenido]). */
data class ContenidoAplicado(val contenido: IdiomaContenido, val region: RegionContenido)

/**
 * Por donde entra el idioma del contenido guardado, al abrir la app y cada vez que cambia. Al cambiar se olvida lo que se
 * calculó con el de antes: la precarga de las fichas, el idioma apuntado de cada enlace y la memoria del selector. Lo guardado
 * en disco no se toca, porque ya va separado por idioma.
 *
 * El de la aplicación entra con él, porque en versión original decide el idioma de los datos y el de los subtítulos. En castellano y
 * en latino no cambia nada: ahí cambiar el de la aplicación no recarga nada.
 */
@Singleton
class CambioDeContenido @Inject constructor(private val precarga: dagger.Lazy<PrecargaFuentes>) {

    private var puesto = false

    private val _aplicado = MutableStateFlow<ContenidoAplicado?>(null)

    /**
     * El idioma del contenido con el que ya se puede cargar: null hasta leer lo guardado y, después, cada uno cuando todo lo de
     * [poner] está hecho. Es lo único que mira quien recarga al cambiar. El flujo de `AlmacenIdioma` avisa antes, y quien
     * recargara con él aún leería el de antes en [PreferenciasAparato.contenido].
     */
    val aplicado: StateFlow<ContenidoAplicado?> = _aplicado.asStateFlow()

    /** De dónde salen los datos de [aplicado], para quien solo carga datos: no avisa si cambia el audio y los datos son los mismos. */
    val region: Flow<RegionContenido> = aplicado.filterNotNull().map { it.region }.distinctUntilChanged()

    /**
     * Pone lo guardado al abrir la app. Si no se puede leer, o el disco tarda más de lo que nadie va a esperar, castellano: si
     * luego se llega a leer otro, entra como un cambio.
     */
    suspend fun alAbrir(leer: suspend () -> Pair<IdiomaContenido, IdiomaAplicacion>) {
        val guardado = try {
            withTimeoutOrNull(PreferenciasAparato.ESPERA_CONTENIDO_MS) { leer() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RegistroFallos.anotar("IDIOMA", "El idioma del contenido no se ha podido leer", e)
            null
        }
        poner(guardado?.first ?: IdiomaContenido.CASTELLANO, guardado?.second ?: IdiomaAplicacion.CASTELLANO)
    }

    /** El primero no vacía nada: hasta tenerlo no se elige ningún enlace ([PreferenciasAparato.esperarContenido]). */
    @Synchronized
    fun poner(contenido: IdiomaContenido, aplicacion: IdiomaAplicacion) {
        val nuevo = ContenidoAplicado(contenido, RegionContenido.de(contenido, aplicacion))
        val cambia = puesto && nuevo != ContenidoAplicado(PreferenciasAparato.contenido, PreferenciasAparato.region)
        puesto = true
        PreferenciasAparato.fijarContenido(contenido, nuevo.region)
        // En versión original lo elegido depende de él (los subtítulos), y se vacía ahora: tiene que estar antes.
        PreferenciasAparato.fijarIdiomaSubtitulos(aplicacion)
        PreferenciasAparato.contenidoLeido()
        try {
            if (cambia) {
                RegistroIdioma.vaciar()
                SelectorBalooTV.limpiarMemoria()
                // Lo último, porque la ficha abierta vuelve a pedir lo suyo en cuanto se vacía.
                precarga.get().vaciar()
            }
        } finally {
            // Lo último de todo, y también si algo falla al vaciar, para que nadie se quede esperando.
            _aplicado.value = nuevo
        }
    }
}
