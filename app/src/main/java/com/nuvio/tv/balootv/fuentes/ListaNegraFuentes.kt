package com.nuvio.tv.balootv.fuentes

import android.content.Context
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Enlaces que el selector no vuelve a elegir ni a enseñar, en tres listas: los que la app descubrió sola que no traen
 * castellano (y lo marcado antes de que hubiera varias listas) y los apartados a mano en el reproductor, unos por el
 * idioma («No está en castellano») y otros porque son otra cosa («No es este título»). Los apartados a mano se pueden
 * olvidar en Ajustes. La clave es el infohash y el fichero (o la URL si no hay hash), para reconocerlos vengan del addon
 * que vengan.
 *
 * Cada idioma del contenido tiene las dos primeras: lo que no vale para verlo en castellano puede ser justo lo que busca
 * quien lo quiere en otro idioma. Lo que no es el título no lo es para nadie, y esa lista es común.
 */
object ListaNegraFuentes {

    private class Listas {
        val claves = LinkedHashSet<String>()

        /**
         * Los apartados a mano por el idioma, que se guardan y se olvidan aparte. En el castellano también está lo de «No
         * es este título» de antes de tener su lista, porque no se guardaba el motivo.
         */
        val apartadas = LinkedHashSet<String>()
    }

    private val porContenido = IdiomaContenido.entries.associateWith { Listas() }

    /** «No es este título», para todos los idiomas. */
    private val noEs = LinkedHashSet<String>()

    private inline fun <T> con(contenido: IdiomaContenido, hacer: Listas.() -> T): T =
        synchronized(porContenido) { porContenido.getValue(contenido).hacer() }

    fun clave(c: Candidato): String = Huella.de(c)

    /** La clave de antes del 029 (sin el fichero ni el hash de `clientResolve`), para lo ya apuntado. */
    private fun claveVieja(c: Candidato): String =
        c.infoHash?.lowercase()?.let { "$it#${c.stream?.fileIdx ?: ""}" } ?: c.stream?.url ?: c.texto

    fun marcar(c: Candidato, contenido: IdiomaContenido = PreferenciasAparato.contenido) = marcar(clave(c), contenido)

    /** Desde el reproductor, que sabe la huella de lo que suena aunque no tenga el enlace entero. */
    fun marcar(huella: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) = con(contenido) { claves.alFinal(huella) }

    /** «No es este título», a mano, desde el reproductor. Se aparta la copia, como en [apartar]. */
    fun apartarNoEs(huella: String, temporada: Int? = null, episodio: Int? = null) =
        synchronized(porContenido) { noEs.alFinal(Huella.copia(huella, temporada, episodio)) }

    /** «No está en castellano», a mano, desde el reproductor. Se aparta la copia, no solo esa dirección ([Huella.copia]). */
    fun apartar(
        huella: String,
        temporada: Int? = null,
        episodio: Int? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ) = con(contenido) { apartadas.alFinal(Huella.copia(huella, temporada, episodio)) }

    private fun LinkedHashSet<String>.alFinal(huella: String) {
        remove(huella)
        add(huella)
        while (size > MAXIMO) remove(first())
    }

    /** [temporada] y [episodio]: los que se buscan, si es una serie. */
    fun contiene(
        c: Candidato,
        temporada: Int? = null,
        episodio: Int? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Boolean = con(contenido) {
        (claves.isNotEmpty() || apartadas.isNotEmpty() || noEs.isNotEmpty()) &&
            (contiene(clave(c), temporada, episodio, contenido) || claveVieja(c) in claves)
    }

    fun contiene(
        huella: String,
        temporada: Int? = null,
        episodio: Int? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ): Boolean = con(contenido) {
        huella in claves || (apartadas.isNotEmpty() || noEs.isNotEmpty()) &&
            Huella.copia(huella, temporada, episodio).let { it in apartadas || it in noEs }
    }

    fun cargar(guardadas: Collection<String>, contenido: IdiomaContenido = PreferenciasAparato.contenido) =
        con(contenido) { claves += guardadas.filter { it.isNotBlank() } }

    fun claves(contenido: IdiomaContenido = PreferenciasAparato.contenido): Set<String> = con(contenido) { claves.toSet() }

    fun cargarApartadas(guardadas: Collection<String>, contenido: IdiomaContenido = PreferenciasAparato.contenido) =
        con(contenido) { apartadas += guardadas.filter { it.isNotBlank() } }

    fun apartadas(contenido: IdiomaContenido = PreferenciasAparato.contenido): Set<String> = con(contenido) { apartadas.toSet() }

    fun cargarNoEs(guardadas: Collection<String>) = synchronized(porContenido) { noEs += guardadas.filter { it.isNotBlank() } }

    fun noEs(): Set<String> = synchronized(porContenido) { noEs.toSet() }

    /** Cuántos enlaces hay apartados a mano, por el idioma o por no ser el título, sin contar dos veces el mismo. */
    fun cuantosApartados(contenido: IdiomaContenido = PreferenciasAparato.contenido): Int = con(contenido) { (apartadas + noEs).size }

    /** Los apartados a mano vuelven a salir, los dos motivos; lo que la app aprendió sola se queda. */
    fun olvidarApartadas(contenido: IdiomaContenido = PreferenciasAparato.contenido) = con(contenido) { apartadas.clear(); noEs.clear() }

    /** Vacía las dos listas de [contenido] y la común o, sin decirlo, las de todos. */
    fun limpiar(contenido: IdiomaContenido? = null) =
        (contenido?.let(::listOf) ?: IdiomaContenido.entries).forEach { con(it) { claves.clear(); apartadas.clear(); noEs.clear() } }

    const val MAXIMO = 500
}

/**
 * Las listas de un idioma del contenido que no es el castellano, para la copia de seguridad. Null la que está vacía, y así no
 * sale en el fichero.
 */
data class ListasDeIdioma(
    val descartados: List<String>? = null,
    val apartados: List<String>? = null,
    val confirmados: List<String>? = null,
    /** Con qué regla se apartaron los [descartados] de la versión original ([CRITERIO_ORIGINAL]). Null en los demás idiomas. */
    val criterio: Int? = null,
) {
    /** Los [descartados], salvo los que la versión original apartó con una regla que ya no vale. */
    fun descartadosQueValen(contenido: IdiomaContenido): List<String> =
        descartados.orEmpty().takeIf { contenido != IdiomaContenido.VERSION_ORIGINAL || criterio == CRITERIO_ORIGINAL }.orEmpty()

    companion object {
        /**
         * La regla con la que la versión original aparta sola un enlace al leer sus pistas. Sube cuando la de antes apartaba enlaces buenos, y lo
         * apartado con ella se olvida. La 2 sabe que una obra de España puede mezclar idiomas ([Rodaje]).
         */
        const val CRITERIO_ORIGINAL = 2

        /** Por el nombre del idioma, las que tienen algo. Null si no hay ninguna. */
        fun deLosOtros(): Map<String, ListasDeIdioma>? = (IdiomaContenido.entries - IdiomaContenido.CASTELLANO)
            .associate { c ->
                val descartados = ListaNegraFuentes.claves(c).toList().ifEmpty { null }
                c.name to ListasDeIdioma(
                    descartados = descartados,
                    apartados = ListaNegraFuentes.apartadas(c).toList().ifEmpty { null },
                    confirmados = ComprobacionAudio.huellas(c).toList().ifEmpty { null },
                    criterio = CRITERIO_ORIGINAL.takeIf { c == IdiomaContenido.VERSION_ORIGINAL && descartados != null },
                )
            }
            .filterValues { it != ListasDeIdioma() }
            .ifEmpty { null }
    }
}

/**
 * Guarda las listas de [ListaNegraFuentes] y lo confirmado de [ComprobacionAudio], cada una en su fichero de la app (una
 * clave por línea) y por idioma del contenido. El castellano sigue en los ficheros de siempre; otro idioma lleva su nombre
 * detrás, y su fichero no existe hasta que hay algo que guardar en él.
 */
@Singleton
class AlmacenListaNegra @Inject constructor(@ApplicationContext context: Context) {

    private val carpeta = context.filesDir

    private fun fichero(nombre: String, contenido: IdiomaContenido): File =
        File(carpeta, if (contenido == IdiomaContenido.CASTELLANO) "$nombre.txt" else "${nombre}_${contenido.name.lowercase()}.txt")

    /** En versión original lleva detrás la regla con la que se apartaron. */
    private fun descartadas(contenido: IdiomaContenido) = fichero("balootv_lista_negra", contenido).let {
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) File(carpeta, "${it.nameWithoutExtension}_${ListasDeIdioma.CRITERIO_ORIGINAL}.txt") else it
    }

    private fun apartadas(contenido: IdiomaContenido) = fichero("balootv_apartados", contenido)

    /** Los enlaces que la tele oyó en su idioma, una huella por línea. Los del castellano no van en la copia de seguridad. */
    private fun confirmadas(contenido: IdiomaContenido) = fichero("balootv_castellano_confirmado", contenido)

    /** «No es este título», común a todos los idiomas. */
    private val ficheroNoEs = File(carpeta, "balootv_no_es.txt")

    /** Sube cada vez que la lista cambia (para la copia de seguridad). */
    val cambios = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun cargar() {
        // El de la primera regla, sin número.
        runCatching { fichero("balootv_lista_negra", IdiomaContenido.VERSION_ORIGINAL).delete() }
        IdiomaContenido.entries.forEach { contenido ->
            leer(descartadas(contenido)) { ListaNegraFuentes.cargar(it, contenido) }
            leer(apartadas(contenido)) { ListaNegraFuentes.cargarApartadas(it, contenido) }
            leer(confirmadas(contenido)) { ComprobacionAudio.cargar(it, contenido) }
        }
        leer(ficheroNoEs, ListaNegraFuentes::cargarNoEs)
        cambios.value++
    }

    private fun leer(fichero: File, poner: (List<String>) -> Unit) {
        runCatching { if (fichero.exists()) poner(fichero.readLines()) }
    }

    /** A mano, desde «Cambiar enlace»: el enlace de esa huella no es el título. */
    fun apartarNoEs(huella: String, temporada: Int? = null, episodio: Int? = null) {
        ListaNegraFuentes.apartarNoEs(huella, temporada, episodio)
        guardarNoEs()
        cambios.value++
    }

    /** A mano, desde «Cambiar enlace»: el enlace de esa huella no está en castellano. */
    fun apartar(
        huella: String,
        temporada: Int? = null,
        episodio: Int? = null,
        contenido: IdiomaContenido = PreferenciasAparato.contenido,
    ) {
        ListaNegraFuentes.apartar(huella, temporada, episodio, contenido)
        guardar(contenido)
    }

    /** Ajustes › «Restablecer enlaces descartados». */
    fun olvidarApartadas(contenido: IdiomaContenido = PreferenciasAparato.contenido) {
        ListaNegraFuentes.olvidarApartadas(contenido)
        guardarNoEs()
        guardar(contenido)
    }

    /** Al reproducir: la huella de lo que suena no trae castellano de España. */
    fun marcar(huella: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) {
        ListaNegraFuentes.marcar(huella, contenido)
        guardar(contenido)
    }

    /** Al reproducir: la huella de lo que suena trae pista castellana de España. */
    fun confirmar(huella: String, contenido: IdiomaContenido = PreferenciasAparato.contenido) {
        if (huella in ComprobacionAudio.huellas(contenido)) return
        ComprobacionAudio.confirmar(huella, contenido)
        guardarConfirmadas(contenido)
        // Lo confirmado en otro idioma sí va en la copia.
        if (contenido != IdiomaContenido.CASTELLANO) cambios.value++
    }

    private fun guardarConfirmadas(contenido: IdiomaContenido) {
        runCatching { confirmadas(contenido).writeText(ComprobacionAudio.huellas(contenido).joinToString("\n")) }
    }

    /**
     * Sustituye las listas enteras (al restaurar una copia, que lleva las del castellano, la común y, si había algo en ellas,
     * las de los [otros] idiomas). Las de un idioma que no viene en la copia se quedan como están.
     */
    fun reemplazar(
        claves: List<String>,
        apartadas: List<String>,
        noEs: List<String> = emptyList(),
        otros: Map<IdiomaContenido, ListasDeIdioma> = emptyMap(),
    ) {
        // Antes que el castellano, porque vaciar un idioma vacía también la lista común.
        (otros - IdiomaContenido.CASTELLANO).forEach { (contenido, listas) ->
            ListaNegraFuentes.limpiar(contenido)
            ListaNegraFuentes.cargar(listas.descartadosQueValen(contenido).takeLast(ListaNegraFuentes.MAXIMO), contenido)
            ListaNegraFuentes.cargarApartadas(listas.apartados.orEmpty().takeLast(ListaNegraFuentes.MAXIMO), contenido)
            ComprobacionAudio.limpiar(contenido)
            ComprobacionAudio.cargar(listas.confirmados.orEmpty(), contenido)
            guardarConfirmadas(contenido)
            guardar(contenido)
        }
        val contenido = IdiomaContenido.CASTELLANO
        ListaNegraFuentes.limpiar(contenido)
        ListaNegraFuentes.cargar(claves.takeLast(ListaNegraFuentes.MAXIMO), contenido)
        ListaNegraFuentes.cargarApartadas(apartadas.takeLast(ListaNegraFuentes.MAXIMO), contenido)
        ListaNegraFuentes.cargarNoEs(noEs.takeLast(ListaNegraFuentes.MAXIMO))
        guardarNoEs()
        guardar(contenido)
    }

    /** El fichero nace con el primer enlace. */
    private fun guardarNoEs() {
        val noEs = ListaNegraFuentes.noEs()
        if (noEs.isNotEmpty() || ficheroNoEs.exists()) runCatching { ficheroNoEs.writeText(noEs.joinToString("\n")) }
    }

    private fun guardar(contenido: IdiomaContenido) {
        runCatching { descartadas(contenido).writeText(ListaNegraFuentes.claves(contenido).joinToString("\n")) }
        runCatching { apartadas(contenido).writeText(ListaNegraFuentes.apartadas(contenido).joinToString("\n")) }
        cambios.value++
    }
}
