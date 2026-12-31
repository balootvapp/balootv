package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.core.network.NetworkResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Reproducir sin esperar a todas las fuentes, solo si lo recibido ya no se puede mejorar (regla común, sección «1 bis»):
 * castellano seguro, en caché, del primer servicio, dentro de lo que aguanta el aparato y con los puntos más altos que puede sacar un enlace en este
 * aparato (su resolución máxima, la mejor imagen que decodifica, el mejor sonido y el mejor tipo de copia). Antes
 * bastaba con castellano seguro en 4K, y un HDR10 recibido antes ganaba a un Dolby Vision que llegaba un segundo
 * después. Las fuentes suelen contestar en menos de un segundo, así que esperar a todas
 * cuesta poco.
 */
object InicioAnticipado {
    fun puedeEmpezar(e: Eleccion, servicios: MapaServicios = ServiciosDeEnlaces.actual, pref: Preferencias = PreferenciasAparato.actual): Boolean =
        // En «Máxima» desempata el tamaño: una copia igual de buena y más grande puede llegar después.
        pref.calidad == CalidadAutomatica.EQUILIBRADA &&
            e is Eleccion.Elegido && e.cabe && esBueno(e.mejor, pref) && e.mejor.candidato.enCache && !e.mejor.sinElPrincipal &&
            servicios.puesto(e.mejor.candidato.servicio) == 0 && e.mejor.puntos >= techo(pref)

    /**
     * Empezar sin esperar a las fuentes que faltan, porque todas suelen ir lentas o caerse ([SaludFuentes]): con
     * castellano en caché que cabe ya recibido, en «Equilibrada». No cambia qué se elige entre lo recibido; solo deja
     * de esperar a quien no suele llegar a tiempo.
     */
    fun sinLasLentas(e: Eleccion, soloFaltanLentas: Boolean, pref: Preferencias = PreferenciasAparato.actual): Boolean =
        soloFaltanLentas && pref.calidad == CalidadAutomatica.EQUILIBRADA &&
            e is Eleccion.Elegido && e.cabe && esBueno(e.mejor, pref) && e.mejor.candidato.enCache

    private fun esBueno(x: Puntuado, pref: Preferencias): Boolean = pref.contenido.reglas.veredicto(x.idioma) == Veredicto.BUENO

    /** Lo más que puede puntuar en este aparato un enlace en el idioma que se busca. */
    fun techo(pref: Preferencias): Int {
        val imagen = pref.puntosHdr.filterKeys { it != Hdr.DV || pref.dolbyVision }.values.maxOrNull() ?: 0
        return (pref.puntosAlto[pref.altoMaximo] ?: pref.puntosAlto.values.max()) + imagen +
            pref.puntosAudio.values.max() + pref.puntosTipo.values.max() + pref.puntosCastellanoSeguro +
            (if (pref.origenesQueSuman.isEmpty()) 0 else pref.puntosOrigenConfianza)
    }
}

/**
 * Cuánto se espera a las fuentes (regla común, sección «1 bis»). Se pregunta a todas a la vez; cada una tiene su
 * tope y la elección, un tope total.
 */
object EsperaFuentes {
    /**
     * Tope de cada fuente. En la tele contestan en menos de un segundo; en 480 peticiones desde el PC (noviembre),
     * la más lenta de todas tardó 6,9 s. Pero en el móvil una fuente tardó 7,9–8,6 s la primera vez que se le pidió
     * una película antigua (luego, 0,05 s): con 8 s se perdían sus enlaces, así que es igual que el tope total.
     * Pasado el tope, la fuente cuenta como caída para esta búsqueda.
     */
    const val TOPE_FUENTE_MS = 10_000L

    /**
     * Tope de la elección: pasado, se elige con lo que haya. Es el de siempre de la app (10 s).
     */
    const val TOPE_TOTAL_MS = 10_000L

    /** Un 429 (demasiadas peticiones) no es «sin enlaces»: se repite una vez tras esta pausa, dentro del tope. */
    const val PAUSA_429_MS = 1_000L

    /**
     * Pregunta a una fuente con su tope: un 429 se repite una vez tras [PAUSA_429_MS]; pasado [tope] ([TOPE_FUENTE_MS]
     * salvo que la salud de la fuente diga otra cosa), la fuente cuenta como caída («timeout», que la pantalla ya
     * explica como fuente que no contesta).
     */
    suspend fun <T> preguntar(tope: Long = TOPE_FUENTE_MS, pedir: suspend () -> NetworkResult<T>): NetworkResult<T> =
        withTimeoutOrNull(tope) {
            val primera = pedir()
            if (primera is NetworkResult.Error && primera.code == 429) {
                delay(PAUSA_429_MS)
                pedir()
            } else {
                primera
            }
        } ?: NetworkResult.Error("timeout")
}
