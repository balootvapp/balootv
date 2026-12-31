package com.nuvio.tv.balootv.textos

import java.time.format.DateTimeFormatter
import java.util.Locale

/** Cómo se escriben las fechas, las duraciones y los números. */
open class FrasesFormatos {
    /** Con él se escriben los decimales y las mayúsculas, sea cual sea el idioma del sistema. */
    open val local: Locale = Locale("es", "ES")

    // A mano y no con DateTimeFormatter: según la versión de Android, los meses cortos llevan punto ("oct.") o no.
    open val meses: List<String> = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sept", "oct", "nov", "dic")

    /** De lunes a domingo. */
    open val dias: List<String> = listOf("Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado", "Domingo")

    /** El día y el mes en letra: «7 de diciembre». */
    open val diaYMesLargo: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("d 'de' MMMM", local) }

    /** La hora del reloj y la de fin: «23:18». */
    open val hora: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("H:mm") }

    open val hoy: String get() = "Hoy"
    open val manana: String get() = "Mañana"

    open val mesesLargos: List<String> = listOf(
        "enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre",
    )

    /** «Octubre de 2026», para encabezar un mes. */
    open fun mesYAnio(mes: Int, anio: Int): String = "${mesesLargos[mes - 1].replaceFirstChar { it.titlecase(local) }} de $anio"

    open fun diaMes(dia: Int, mes: Int): String = "$dia ${meses[mes - 1]}"

    open fun diaMesAnio(dia: Int, mes: Int, anio: Int): String = "${diaMes(dia, mes)} $anio"

    /** "45 min", "1 h 55 min" y, con la hora justa, "2 h". */
    open fun duracion(minutos: Int): String = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0 -> "${minutos / 60} h"
        else -> "${minutos / 60} h ${minutos % 60} min"
    }

    open val menosDeUnMinuto: String get() = "menos de 1 min"

    /** "Quedan 34 min", "Queda 1 min" y, con 0, "Queda menos de un minuto". */
    open fun queda(minutos: Int): String = when {
        minutos <= 0 -> "Queda menos de un minuto"
        minutos == 1 -> "Queda 1 min"
        else -> "Quedan ${duracion(minutos)}"
    }

    /** Lo que dura o queda y la hora a la que termina. */
    open fun medidaYFin(medida: String, hora: String): String = "$medida · termina a las $hora"

    /** Temporada y episodio abreviados; los de la temporada 0 son especiales. */
    open fun codigoEpisodio(temporada: Int, episodio: Int): String = if (temporada == 0) "Especial $episodio" else "T$temporada · E$episodio"

    /** Con un decimal. */
    open fun decimal(n: Float): String = String.format(local, "%.1f", n)

    open fun gigas(n: Double): String = String.format(local, "%.1f GB", n)
}
