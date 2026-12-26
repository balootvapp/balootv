package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.fuentes.FuenteEnUso
import com.nuvio.tv.balootv.fuentes.InstaladorFuentes
import com.nuvio.tv.balootv.fuentes.MapaServicios
import com.nuvio.tv.balootv.fuentes.NombreFuente
import com.nuvio.tv.balootv.fuentes.NombresPropios
import com.nuvio.tv.balootv.fuentes.ServiciosDeEnlaces
import com.nuvio.tv.domain.model.Addon

/**
 * Una fila de la pantalla Fuentes: nombre legible, para qué se usa, la explicación de la columna izquierda y la
 * dirección instalada (para quitarla; nunca se enseña, porque puede llevar la clave de TorBox).
 */
data class FilaAddon(
    val nombre: String,
    val papel: String,
    val explicacion: String,
    val baseUrl: String = "",
    /** El de la fuente, sin el que le haya puesto el usuario. */
    val nombreOriginal: String = nombre,
)

/**
 * Qué addons tiene BalooTV y para qué, en el orden en que el motor los consulta: primero las fuentes (dan enlaces),
 * en el orden en que se añadieron, y después fichas y subtítulos. Sirve igual para cualquier conjunto de fuentes.
 */
object ResumenAddons {

    /**
     * Con varios servicios, la misma fuente pegada está instalada una vez por servicio ([fuentes] dice de qué plantilla
     * sale cada una): sale una sola fila, con el nombre de la fuente sin el «(2)» que pone Nuvio a los repetidos, y el
     * papel dice con qué servicios funciona («Fuente · TorBox y AllDebrid»). Quitar esa fila quita la fuente entera
     * (`GestorFuentes.quitar` quita todas las variantes de su plantilla). Por dentro no cambia nada. Sin [fuentes] (o
     * una que no salga de ninguna plantilla), una fila por addon, y con varios servicios cada una dice el suyo. Con nombre
     * propio ([nombres], los de `GestorFuentes.nombres`), la fila lleva ese.
     */
    fun filas(
        addons: List<Addon>,
        servicios: MapaServicios = ServiciosDeEnlaces.actual,
        porRango: Boolean = true,
        fuentes: List<FuenteEnUso> = emptyList(),
        nombres: Map<String, String> = emptyMap(),
    ): List<FilaAddon> {
        val porBase = fuentes.associateBy { InstaladorFuentes.base(it.url) }
        val clave = { a: Addon -> porBase[InstaladorFuentes.base(a.baseUrl)]?.plantilla ?: "addon|${a.baseUrl}" }
        val grupos = addons.groupBy(clave)
        return addons
            .withIndex()
            .sortedWith(compareBy({ (_, a) -> if (porRango) rango(a) else 0 }, { it.index }))
            .map { it.value }
            .distinctBy(clave)
            .map { primera ->
                val grupo = grupos.getValue(clave(primera))
                // Del grupo, la que responde manda en el papel (una variante caída no hace caer la fila).
                val a = grupo.firstOrNull(::responde) ?: primera
                val papel = if (!responde(a)) "Sin respuesta" else papelGenerico(a)
                // En el orden de prioridad de los servicios (el de [fuentes]), no en el de instalación.
                val bases = grupo.map { InstaladorFuentes.base(it.baseUrl) }.toSet()
                val conServicios = fuentes.filter { InstaladorFuentes.base(it.url) in bases }.mapNotNull { it.servicio }.distinct()
                val servicio = servicios.de(a.displayName)?.takeIf { servicios.varios && grupo.size == 1 && conServicios.isEmpty() }
                val suyo = when {
                    // Sin la sigla del servicio («Fuente TB»): la fila vale para todos los suyos.
                    conServicios.isNotEmpty() || grupo.size > 1 -> NombreFuente.corto(a.name.ifBlank { a.displayName }.ifBlank { a.id })
                    servicio != null -> "${a.name.ifBlank { a.id }} · ${servicio.nombre}"
                    else -> a.displayName.ifBlank { a.name }.ifBlank { a.id }
                }
                FilaAddon(
                    nombre = nombres[NombresPropios.clave(primera.baseUrl, fuentes)] ?: suyo,
                    nombreOriginal = suyo,
                    papel = listOfNotNull(
                        papel,
                        conServicios.takeIf { it.isNotEmpty() && responde(a) }?.let { lista -> enLlano(lista.map { it.nombre }) },
                        "desactivado".takeIf { !a.enabled && responde(a) },
                    ).joinToString(" · "),
                    explicacion = explicacion(a),
                    // La primera instalada, no la que responde: es la clave de la fila en la lista, y si cambiara al
                    // responder otra variante se perdería el foco (quitar se lleva todas las variantes igual).
                    baseUrl = primera.baseUrl,
                )
            }
    }

    /** «TorBox», «TorBox y AllDebrid», «TorBox, Premiumize y AllDebrid». */
    fun enLlano(nombres: List<String>): String = when (nombres.size) {
        0 -> ""
        1 -> nombres[0]
        else -> nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()
    }

    /** Fuentes activas que han respondido y dan enlaces; la misma pegada para varios servicios cuenta una ([filas]). */
    fun fuentesEnUso(addons: List<Addon>, fuentes: List<FuenteEnUso> = emptyList()): Int {
        val porBase = fuentes.associateBy { InstaladorFuentes.base(it.url) }
        return addons.filter { it.enabled && "stream" in recursos(it) }
            .distinctBy { porBase[InstaladorFuentes.base(it.baseUrl)]?.plantilla ?: "addon|${it.baseUrl}" }.size
    }

    private fun responde(a: Addon) = a.resources.isNotEmpty()

    private fun recursos(a: Addon) = a.resources.map { it.name }.toSet()

    /** Fuentes, fichas, subtítulos y, al final, lo que no responde. */
    private fun rango(a: Addon): Int {
        val r = recursos(a)
        return when {
            "stream" in r -> 1
            "meta" in r || "catalog" in r -> 2
            "subtitles" in r -> 3
            r.isEmpty() -> 5
            else -> 4
        }
    }

    private fun papelGenerico(a: Addon): String {
        val r = recursos(a)
        return listOfNotNull(
            "Fuente".takeIf { "stream" in r },
            "Fichas y catálogo".takeIf { "meta" in r || "catalog" in r },
            "Subtítulos".takeIf { "subtitles" in r },
        ).joinToString(" · ").ifEmpty { "Otros" }
    }

    private fun explicacion(a: Addon): String {
        if (!responde(a)) return "No ha respondido al abrir la app y no se usará hasta que responda. Si continúa así, quítala y vuelve a añadirla."
        val r = recursos(a)
        return when {
            "stream" in r -> "Ofrece enlaces. BalooTV los clasifica y solo elige los que están en castellano."
            "subtitles" in r -> "Subtítulos externos para cuando el vídeo no los incluye en castellano."
            else -> "Datos de las fichas que TMDB no tiene."
        }
    }
}
