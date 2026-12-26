package com.nuvio.tv.balootv.fuentes

/** Cuándo dice cada enlace de qué servicio es (TorBox, AllDebrid…). */
enum class MostrarServicio(val nombre: String) {
    SI_VARIOS("Solo con varios"),
    SIEMPRE("Siempre"),
    NUNCA("Nunca");

    companion object {
        /** Lo guardado; sin nada (o un valor que ya no existe), el de serie. */
        fun de(guardado: String?): MostrarServicio = entries.firstOrNull { it.name == guardado } ?: SI_VARIOS
    }
}

/**
 * Ajustes › Fuentes › «Cómo mostrar los enlaces»: lo que se puede encender y apagar de cada fila de la lista de enlaces
 * (en el reproductor y antes de reproducir). Lo demás (calidad, tipo, tamaño, idioma, si está preparada) se ve siempre.
 * De serie, la fuente que lo trae sí, el servicio solo con varios y el nombre del fichero no.
 */
data class VistaEnlaces(
    /** Quién lo trae: el nombre de la fuente ([NombreFuente.visible]). */
    val fuente: Boolean = true,
    val servicio: MostrarServicio = MostrarServicio.SI_VARIOS,
    /** El título original del enlace, en una línea cortada. */
    val fichero: Boolean = false,
)

/**
 * La vista en uso, al día con lo guardado (la pone `NuvioApplication`). Global como [PreferenciasAparato]: la lista se
 * pinta desde sitios heredados sin inyección.
 */
object VistaEnlacesAparato {
    @Volatile var actual: VistaEnlaces = VistaEnlaces()
}
