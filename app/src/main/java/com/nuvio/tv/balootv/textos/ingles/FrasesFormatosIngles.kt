package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesFormatos
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Como en Estados Unidos: el mes delante del día y los decimales con punto. */
open class FrasesFormatosIngles : FrasesFormatos() {
    override val local: Locale = Locale.US

    override val meses: List<String> = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

    override val dias: List<String> = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    /** «December 7». */
    override val diaYMesLargo: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("MMMM d", local) }

    /** «11:18 PM». */
    override val hora: DateTimeFormatter by lazy { DateTimeFormatter.ofPattern("h:mm a", local) }

    override val hoy: String get() = "Today"
    override val manana: String get() = "Tomorrow"

    override val mesesLargos: List<String> = listOf(
        "January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December",
    )

    override fun mesYAnio(mes: Int, anio: Int): String = "${mesesLargos[mes - 1]} $anio"

    override fun diaMes(dia: Int, mes: Int): String = "${meses[mes - 1]} $dia"

    override fun diaMesAnio(dia: Int, mes: Int, anio: Int): String = "${diaMes(dia, mes)}, $anio"

    override fun duracion(minutos: Int): String = when {
        minutos < 60 -> "$minutos min"
        minutos % 60 == 0 -> "${minutos / 60} hr"
        else -> "${minutos / 60} hr ${minutos % 60} min"
    }

    override val menosDeUnMinuto: String get() = "less than 1 min"

    override fun queda(minutos: Int): String = if (minutos <= 0) "Less than a minute left" else "${duracion(minutos)} left"

    override fun medidaYFin(medida: String, hora: String): String = "$medida · ends at $hora"

    override fun codigoEpisodio(temporada: Int, episodio: Int): String = if (temporada == 0) "Special $episodio" else "S$temporada E$episodio"

    override fun decimal(n: Float): String = String.format(local, "%.1f", n)

    override fun gigas(n: Double): String = String.format(local, "%.1f GB", n)
}
