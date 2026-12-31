package com.nuvio.tv.balootv.simkl

import com.nuvio.tv.core.tracking.TrackingMediaKind
import com.nuvio.tv.core.tracking.TrackingMediaReference
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/**
 * Las series que se siguen según SIMKL, para «Temporada nueva disponible» y «Episodios de esta semana». Con cuenta lo dice ella: lo que solo
 * consta en la tele (de antes de vincularla, o de otra cuenta) no cuenta, salvo que falte contárselo (`balootv-web`,
 * `docs/reglas-dejar-de-seguir.md`, 1). [en]: hasta cuándo se sabe lo que dice la cuenta. [sinContar]: las
 * que SIMKL no sabe que se han visto, porque el aviso no llegó o porque no las conoce.
 */
data class SeguidasSimkl(val ids: Set<String>, val en: Long, val aparcadas: Map<String, Long>, val sinContar: Set<String> = emptySet()) {

    /** [suyos]: los ids con que la tele la conoce. [vistaEn]: lo último que se vio de ella en la tele. */
    fun sigue(suyos: Collection<String>, vistaEn: Long): Boolean = when {
        suyos.any { SeriesAparcadas.oculta(aparcadas, it, vistaEn) } -> false
        suyos.any(ids::contains) || suyos.any(sinContar::contains) -> true
        // Lo de hace un momento puede no haber llegado a SIMKL, o no haberse vuelto a preguntar.
        else -> vistaEn >= en - SeriesAparcadas.MARGEN_MS
    }

    companion object {
        /** [antes] con lo que dice SIMKL de [series]: entran las que no están aparcadas, y las que no vienen se quedan como estaban. */
        fun actualizar(antes: Set<String>, series: List<Pair<List<String>, String?>>): Set<String> {
            val nuevo = antes.toMutableSet()
            for ((ids, estado) in series) if (estado in SeriesAparcadas.ESTADOS) nuevo.removeAll(ids.toSet()) else nuevo.addAll(ids)
            return nuevo
        }

        /** null si no se sabe: aún no se han traído, o falta subir lo que la tele ya tenía. Entonces cuenta lo visto en la tele. */
        fun de(estado: EstadoSincronizacion): SeguidasSimkl? =
            estado.seguidas?.takeIf { estado.subidaHecha }?.let { s ->
                SeguidasSimkl(s, estado.seguidasEn, estado.aparcadas, estado.sinContar.flatMapTo(HashSet()) { it.ids })
            }
    }
}

/** Una serie vista en la tele de la que SIMKL no se ha enterado, por los ids con que se le dijo. [en]: cuándo. */
data class SerieSinContar(val ids: List<String>, val en: Long) {
    companion object {
        private const val MAXIMO = 500

        /** [antes] con las series de [medios]; las películas no cuentan. */
        fun anadir(antes: List<SerieSinContar>, medios: Collection<TrackingMediaReference>, ahora: Long): List<SerieSinContar> {
            val lista = antes.toMutableList()
            for (m in medios) {
                if (m.kind == TrackingMediaKind.MOVIE || m.episode == null) continue
                val ids = listOfNotNull(m.ids.imdb, m.ids.tmdb?.let { "tmdb:$it" }, m.catalog?.contentId).filter { it.isNotBlank() }.distinct()
                if (ids.isEmpty()) continue
                val misma = lista.filter { s -> s.ids.any(ids::contains) }
                lista.removeAll(misma)
                lista += SerieSinContar((ids + misma.flatMap { it.ids }).distinct(), ahora)
            }
            return lista.takeLast(MAXIMO)
        }

        /** Sin las que SIMKL ya tiene: porque las sigue, o porque allí se han aparcado después. */
        fun pendientes(antes: List<SerieSinContar>, seguidas: Set<String>, aparcadas: Map<String, Long>): List<SerieSinContar> =
            antes.filterNot { s -> s.ids.any { it in seguidas || (aparcadas[it] ?: Long.MIN_VALUE) > s.en } }
    }
}

/** Las de la cuenta de SIMKL del perfil; null sin SIMKL vinculado o si aún no se saben. */
@Singleton
class SeriesSeguidasSimkl(private val leer: suspend () -> SeguidasSimkl?) {
    @Inject constructor(sesion: AlmacenSesionSimklPerfil, almacen: AlmacenSincronizacionSimklPerfil) :
        this({ if (sesion.sesion.first() == null) null else SeguidasSimkl.de(almacen.leer()) })

    suspend fun ahora(): SeguidasSimkl? = leer()
}
