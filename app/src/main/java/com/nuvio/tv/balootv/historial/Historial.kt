package com.nuvio.tv.balootv.historial

import com.nuvio.tv.balootv.inicio.FiltroIdeas
import com.nuvio.tv.balootv.inicio.Tipo
import com.nuvio.tv.balootv.inicio.Titulo
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** El episodio que se vio, con la numeración de Trakt. */
data class EpisodioVisto(val temporada: Int, val numero: Int, val nombre: String?)

/** Una vez que se vio algo; [id] es el que Trakt da a esa vez. [episodio] es null en las películas. */
data class EntradaHistorial(val id: Long, val titulo: Titulo, val episodio: EpisodioVisto?, val vistoEn: Instant)

/** Un mes del historial, con sus filas de la más reciente a la más antigua. */
data class MesHistorial(val mes: YearMonth, val filas: List<FilaHistorial>)

sealed interface FilaHistorial {
    val titulo: Titulo
    val entradas: List<EntradaHistorial>

    /** No cambia al quitar una vez ni al llegar otras. */
    val clave: String

    data class Pelicula(val entrada: EntradaHistorial) : FilaHistorial {
        override val titulo: Titulo get() = entrada.titulo
        override val entradas: List<EntradaHistorial> get() = listOf(entrada)
        override val clave: String get() = "p:${entrada.id}"
    }

    /** Los episodios de una serie vistos el mismo [dia], del más reciente al más antiguo; uno solo también. */
    data class Episodios(override val titulo: Titulo, val dia: LocalDate, override val entradas: List<EntradaHistorial>) : FilaHistorial {
        override val clave: String get() = "e:${titulo.clave}:$dia"
    }
}

/** Una línea de la pantalla. [grupo]: la clave de la fila a la que pertenece un episodio desplegado. */
sealed interface Renglon {
    val clave: String

    data class Mes(val mes: YearMonth) : Renglon {
        override val clave: String get() = "m:$mes"
    }

    data class Fila(val fila: FilaHistorial, val abierta: Boolean) : Renglon {
        override val clave: String get() = fila.clave
    }

    data class Episodio(val entrada: EntradaHistorial, val grupo: String) : Renglon {
        override val clave: String get() = "c:${entrada.id}"
    }
}

/** El historial por meses, con las reglas de `Historial.kt` del móvil. Lo prueba `HistorialTest`. */
object Historial {

    fun agrupar(entradas: List<EntradaHistorial>, filtro: FiltroIdeas, busqueda: String, zona: ZoneId): List<MesHistorial> {
        val buscada = normalizar(busqueda)
        val filas = mutableListOf<FilaHistorial>()
        // La fila de cada serie y día va donde su episodio más reciente, aunque entre medias se viera otra cosa.
        val dondeVa = mutableMapOf<Pair<String, LocalDate>, Int>()
        entradas
            .filter {
                when (filtro) {
                    FiltroIdeas.Todo -> true
                    FiltroIdeas.Peliculas -> it.titulo.tipo == Tipo.PELICULA
                    FiltroIdeas.Series -> it.titulo.tipo == Tipo.SERIE
                }
            }
            .filter { buscada.isEmpty() || buscada in normalizar(it.titulo.titulo) }
            .sortedWith(compareByDescending<EntradaHistorial> { it.vistoEn }.thenByDescending { it.id })
            .forEach { entrada ->
                if (entrada.episodio == null) {
                    filas += FilaHistorial.Pelicula(entrada)
                    return@forEach
                }
                val dia = entrada.vistoEn.atZone(zona).toLocalDate()
                val clave = entrada.titulo.clave to dia
                val indice = dondeVa[clave]
                if (indice != null) {
                    val fila = filas[indice] as FilaHistorial.Episodios
                    filas[indice] = fila.copy(entradas = fila.entradas + entrada)
                } else {
                    dondeVa[clave] = filas.size
                    filas += FilaHistorial.Episodios(entrada.titulo, dia, listOf(entrada))
                }
            }
        return filas
            .groupBy { fila -> YearMonth.from(if (fila is FilaHistorial.Episodios) fila.dia else fila.entradas.first().vistoEn.atZone(zona)) }
            .map { (mes, deEseMes) -> MesHistorial(mes, deEseMes) }
    }

    /** [meses] sin esas veces, y sin las filas y los meses que se quedan vacíos. */
    fun sin(meses: List<MesHistorial>, ids: Set<Long>): List<MesHistorial> = meses.mapNotNull { mes ->
        mes.copy(
            filas = mes.filas.mapNotNull { fila ->
                val quedan = fila.entradas.filterNot { it.id in ids }
                when {
                    quedan.isEmpty() -> null
                    fila is FilaHistorial.Episodios -> fila.copy(entradas = quedan)
                    else -> fila
                }
            },
        ).takeIf { it.filas.isNotEmpty() }
    }

    /** Lo que se pinta, línea a línea: el mes, sus filas y, bajo las de [abiertas] que tienen varios, sus episodios. */
    fun renglones(meses: List<MesHistorial>, abiertas: Set<String>): List<Renglon> = buildList {
        for (mes in meses) {
            add(Renglon.Mes(mes.mes))
            for (fila in mes.filas) {
                val abierta = fila.entradas.size > 1 && fila.clave in abiertas
                add(Renglon.Fila(fila, abierta))
                if (abierta) fila.entradas.forEach { add(Renglon.Episodio(it, fila.clave)) }
            }
        }
    }

    /**
     * A qué línea pasa el foco cuando se va la que lo tiene, [enfocada]: en un grupo que sigue, a otro de sus episodios o a su fila;
     * si no, a la de debajo y, si era la última, a la de encima. null si no queda ninguna.
     */
    fun focoTras(antes: List<Renglon>, despues: List<Renglon>, enfocada: String): String? {
        val quedan = despues.filter { it !is Renglon.Mes }.mapTo(HashSet()) { it.clave }
        if (enfocada in quedan) return enfocada
        val puesto = antes.indexOfFirst { it.clave == enfocada }
        if (puesto < 0) return despues.firstOrNull { it !is Renglon.Mes }?.clave
        val porCercania = antes.drop(puesto + 1) + antes.take(puesto).asReversed()
        val grupo = (antes[puesto] as? Renglon.Episodio)?.grupo
        val delGrupo = if (grupo == null) null
        else porCercania.firstOrNull { it is Renglon.Episodio && it.grupo == grupo && it.clave in quedan }?.clave ?: grupo.takeIf { it in quedan }
        return delGrupo ?: porCercania.firstOrNull { it.clave in quedan }?.clave
    }

    /** Sin mayúsculas ni tildes, para buscar «pelicula» y encontrar «Película». */
    private fun normalizar(texto: String): String =
        Normalizer.normalize(texto.trim().lowercase(), Normalizer.Form.NFD).replace(MARCAS, "")

    private val MARCAS = Regex("\\p{M}+")
}
