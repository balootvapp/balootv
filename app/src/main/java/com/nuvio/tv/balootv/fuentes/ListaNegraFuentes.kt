package com.nuvio.tv.balootv.fuentes

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enlaces que el selector no vuelve a elegir ni a enseñar, en dos listas: los que la app descubrió sola que no traen
 * castellano (y lo marcado antes de que hubiera dos listas) y los apartados a mano en el reproductor («Este enlace no
 * es» y «No está en castellano»), que se pueden olvidar en Ajustes. La clave es el infohash y el fichero (o la
 * URL si no hay hash), para reconocerlos vengan del addon que vengan.
 */
object ListaNegraFuentes {

    private val claves = LinkedHashSet<String>()

    /** Los apartados a mano. Se guardan y se olvidan aparte. */
    private val apartadas = LinkedHashSet<String>()

    fun clave(c: Candidato): String = Huella.de(c)

    /** La clave de antes del 029 (sin el fichero ni el hash de `clientResolve`), para lo ya apuntado. */
    private fun claveVieja(c: Candidato): String =
        c.infoHash?.lowercase()?.let { "$it#${c.stream?.fileIdx ?: ""}" } ?: c.stream?.url ?: c.texto

    fun marcar(c: Candidato) = marcar(clave(c))

    /** Desde el reproductor, que sabe la huella de lo que suena aunque no tenga el enlace entero. */
    fun marcar(huella: String) = synchronized(claves) { claves.alFinal(huella) }

    /** A mano, desde el reproductor. Se aparta la copia, no solo esa dirección ([Huella.copia]). */
    fun apartar(huella: String, temporada: Int? = null, episodio: Int? = null) =
        synchronized(claves) { apartadas.alFinal(Huella.copia(huella, temporada, episodio)) }

    private fun LinkedHashSet<String>.alFinal(huella: String) {
        remove(huella)
        add(huella)
        while (size > MAXIMO) remove(first())
    }

    /** [temporada] y [episodio]: los que se buscan, si es una serie. */
    fun contiene(c: Candidato, temporada: Int? = null, episodio: Int? = null): Boolean = synchronized(claves) {
        (claves.isNotEmpty() || apartadas.isNotEmpty()) &&
            (contiene(clave(c), temporada, episodio) || claveVieja(c) in claves)
    }

    fun contiene(huella: String, temporada: Int? = null, episodio: Int? = null): Boolean = synchronized(claves) {
        huella in claves || (apartadas.isNotEmpty() && Huella.copia(huella, temporada, episodio) in apartadas)
    }

    fun cargar(guardadas: Collection<String>) = synchronized(claves) { claves += guardadas.filter { it.isNotBlank() } }

    fun claves(): Set<String> = synchronized(claves) { claves.toSet() }

    fun cargarApartadas(guardadas: Collection<String>) = synchronized(claves) { apartadas += guardadas.filter { it.isNotBlank() } }

    fun apartadas(): Set<String> = synchronized(claves) { apartadas.toSet() }

    /** Los apartados a mano vuelven a salir; lo que la app aprendió sola se queda. */
    fun olvidarApartadas() = synchronized(claves) { apartadas.clear() }

    fun limpiar() = synchronized(claves) { claves.clear(); apartadas.clear() }

    const val MAXIMO = 500
}

/** Guarda las dos listas de [ListaNegraFuentes], cada una en su fichero de la app (una clave por línea). */
@Singleton
class AlmacenListaNegra @Inject constructor(@ApplicationContext context: Context) {

    private val fichero = File(context.filesDir, "balootv_lista_negra.txt")

    private val ficheroApartadas = File(context.filesDir, "balootv_apartados.txt")

    /** Sube cada vez que la lista cambia (para la copia de seguridad). */
    val cambios = kotlinx.coroutines.flow.MutableStateFlow(0)

    /** Los enlaces que la tele oyó en castellano, una huella por línea. No van en la copia de seguridad. */
    private val ficheroConfirmadas = File(context.filesDir, "balootv_castellano_confirmado.txt")

    fun cargar() {
        runCatching { if (fichero.exists()) ListaNegraFuentes.cargar(fichero.readLines()) }
        runCatching { if (ficheroApartadas.exists()) ListaNegraFuentes.cargarApartadas(ficheroApartadas.readLines()) }
        runCatching { if (ficheroConfirmadas.exists()) ComprobacionAudio.cargar(ficheroConfirmadas.readLines()) }
        cambios.value++
    }

    /** A mano, desde «Cambiar enlace»: el enlace de esa huella no es, o no está en castellano. */
    fun apartar(huella: String, temporada: Int? = null, episodio: Int? = null) {
        ListaNegraFuentes.apartar(huella, temporada, episodio)
        guardar()
    }

    /** Ajustes › «Restablecer enlaces descartados». */
    fun olvidarApartadas() {
        ListaNegraFuentes.olvidarApartadas()
        guardar()
    }

    /** Al reproducir: la huella de lo que suena no trae castellano de España. */
    fun marcar(huella: String) {
        ListaNegraFuentes.marcar(huella)
        guardar()
    }

    /** Al reproducir: la huella de lo que suena trae pista castellana de España. */
    fun confirmar(huella: String) {
        if (huella in ComprobacionAudio.huellas()) return
        ComprobacionAudio.confirmar(huella)
        runCatching { ficheroConfirmadas.writeText(ComprobacionAudio.huellas().joinToString("\n")) }
    }

    /** Sustituye las dos listas enteras (al restaurar una copia). */
    fun reemplazar(claves: List<String>, apartadas: List<String>) {
        ListaNegraFuentes.limpiar()
        ListaNegraFuentes.cargar(claves.takeLast(ListaNegraFuentes.MAXIMO))
        ListaNegraFuentes.cargarApartadas(apartadas.takeLast(ListaNegraFuentes.MAXIMO))
        guardar()
    }

    private fun guardar() {
        runCatching { fichero.writeText(ListaNegraFuentes.claves().joinToString("\n")) }
        runCatching { ficheroApartadas.writeText(ListaNegraFuentes.apartadas().joinToString("\n")) }
        cambios.value++
    }
}
