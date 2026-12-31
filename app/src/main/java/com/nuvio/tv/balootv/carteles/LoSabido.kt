package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.Immutable
import com.nuvio.tv.balootv.nota.Premio
import com.nuvio.tv.balootv.nota.ReglaNotasCarteles
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.domain.model.MetaPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Lo que se sabe de un título para su cartel. [nota]: la de IMDb. [webs]: las de «Tus webs», de 0 a 100. [premio]: el que ha
 * ganado, si se sabe. [falta]: hay algo que pedir. [faltaPremio]: hay que pedir su premio; si solo es eso, el cartel sale
 * mientras tanto con lo demás. [fallo]: se ha pedido y no ha llegado (sin red); se queda el cartel de siempre y se vuelve a
 * probar la próxima vez que salga en pantalla. MDBList no cuenta para eso: si no contesta, el cartel sale con las demás notas.
 */
@Immutable
data class LoSabido(
    val ficha: FichaCartel, val nota: Float?, val falta: Boolean, val fallo: Boolean = false, val webs: Map<WebNota, Float> = emptyMap(),
    val premio: Premio? = null, val faltaPremio: Boolean = false,
) {
    /** Qué notas pide [o]. */
    private class Quiere(o: OpcionesCarteles) {
        val webs = if (o.aspecto.nota.conWebs) o.websEnUso(DatosCarteles.conClave) else emptyList()
        val sola = o.aspecto.nota == NotaEnCartel.IMDB
        val imdb = sola || WebNota.IMDB in webs
        /** Viene en la misma respuesta que la nota de IMDb. */
        val premio = o.premios
        val cinemeta = imdb || premio
        val mdblist = webs.any { it.conClave }

        /** IMDb y TMDB, de donde salen siempre; las demás, de MDBList, que también suple la de IMDb si falta. */
        fun juntar(imdb: Float?, ficha: FichaCartel, deMdblist: Map<WebNota, Float>?): Map<WebNota, Float> = buildMap {
            webs.forEach { w ->
                val n = when (w) {
                    WebNota.IMDB -> imdb?.times(10) ?: deMdblist?.get(w)
                    WebNota.TMDB -> ficha.nota?.times(10)
                    else -> deMdblist?.get(w)
                }
                if (n != null) put(w, n)
            }
        }
    }

    companion object {
        /** Lo que ya está en memoria, sin esperar a nada. */
        fun ahora(item: MetaPreview, o: OpcionesCarteles): LoSabido {
            val tipo = item.apiType
            val q = Quiere(o)
            val guardada = DatosCarteles.fichas?.sabida(item.id, item.imdbId, tipo, fechas = o.conFechas)
            val ficha = (item.ficha ?: FichaCartel()).mas(guardada)
            val imdbId = item.imdbId ?: ficha.imdbId
            val nota = if (q.cinemeta) DatosCarteles.notas?.sabida(item.id, imdbId, tipo) else null
            val deMdblist = if (q.mdblist) DatosCarteles.webs?.sabidas(item.id, imdbId, tipo) else null
            return LoSabido(
                ficha, nota?.nota?.takeIf { q.imdb },
                falta = guardada == null && ficha.incompleta(o) ||
                    q.imdb && (nota == null || q.sola && guardada == null && nota.nota == null && ficha.nota == null) ||
                    q.mdblist && DatosCarteles.webs?.falta(item.id, imdbId, tipo) == true,
                webs = q.juntar(nota?.nota, ficha, deMdblist), premio = nota?.premio, faltaPremio = q.premio && nota?.conPremio != true,
            )
        }

        /** Lo mismo, pidiendo lo que falte: primero lo de TMDB, que trae el id de IMDb, y después la nota. */
        suspend fun pedir(item: MetaPreview, o: OpcionesCarteles): LoSabido = coroutineScope {
            // Las mismas hasta el final, aunque el idioma del contenido cambie a mitad.
            val fichas = DatosCarteles.fichas
            val tipo = item.apiType
            val q = Quiere(o)
            val mia = item.ficha ?: FichaCartel()
            val pidiendo = if (mia.incompleta(o)) async { fichas?.ficha(item.id, item.imdbId, tipo, fechas = o.conFechas) } else null
            // MDBList entiende los dos ids: si el título trae alguno, no espera a la ficha.
            val webs = DatosCarteles.webs?.takeIf { q.mdblist }
            val conSuId = webs?.entiende(item.id, item.imdbId ?: mia.imdbId, tipo) == true
            val pronto = if (conSuId) async { webs?.notas(item.id, item.imdbId ?: mia.imdbId, tipo) } else null
            // Con la ficha viene el id de IMDb: pidiendo la nota después se ahorra una petición por título.
            // Sin ficha que pedir vale la guardada: la nota se apunta con el mismo id con el que [ahora] la busca.
            val ficha = pidiendo?.await() ?: fichas?.sabida(item.id, item.imdbId, tipo)
            val sabido = if (q.cinemeta) DatosCarteles.notas?.saber(item.id, item.imdbId ?: ficha?.imdbId, tipo, q.premio) else null
            val nota = sabido?.nota?.takeIf { q.imdb }
            var junta = mia.mas(ficha)
            if (q.sola && nota == null && junta.nota == null && ficha == null && pidiendo == null) {
                junta = junta.mas(fichas?.ficha(item.id, item.imdbId, tipo))
            }
            val deMdblist = if (conSuId) pronto?.await() else webs?.notas(item.id, junta.imdbId, tipo)
            LoSabido(junta, nota, falta = false, fallo = pidiendo != null && ficha == null, webs = q.juntar(nota, junta, deMdblist), premio = sabido?.premio)
        }
    }
}
