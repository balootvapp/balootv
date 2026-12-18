package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.domain.model.Addon

/**
 * De qué servicio trae sus enlaces cada addon instalado, y el orden de prioridad de los servicios. Un
 * enlace solo sabe el nombre del addon que lo dio (`Stream.addonName`, que es su `displayName`, único entre los
 * instalados); el servicio sale de la variante de la fuente que se instaló en ese addon.
 */
data class MapaServicios(val porAddon: Map<String, Servicio> = emptyMap(), val orden: List<Servicio> = emptyList()) {

    fun de(addon: String): Servicio? = porAddon[addon]

    /**
     * El puesto de [s] en la prioridad: 0 el primero. Un enlace sin servicio (una fuente que no pide ninguno) compite
     * con el primero, como antes de los varios servicios; uno de un servicio que ya no está, el último.
     */
    fun puesto(s: Servicio?): Int = if (s == null) 0 else orden.indexOf(s).let { if (it < 0) orden.size else it }

    /**
     * Sin los enlaces de servicios que el usuario no ha puesto en la app: una fuente pegada con varios servicios trae
     * también los de otros (con la clave guardada en la propia fuente) y no deben competir con los suyos. Si una fuente
     * solo da servicios que no están puestos, sus enlaces se quedan: la clave la guarda ella. Sin orden (ningún
     * servicio puesto) no se quita nada.
     */
    fun soloPuestos(candidatos: List<Candidato>): List<Candidato> {
        if (orden.isEmpty()) return candidatos
        val puesto = { c: Candidato -> c.servicio == null || c.servicio in orden }
        val conAlgunoPuesto = candidatos.filter(puesto).map { it.addon }.toSet()
        return candidatos.filter { puesto(it) || it.addon !in conAlgunoPuesto }
    }

    /** Hay más de un servicio: la lista de «Cambiar fuente» dice de cuál es cada enlace. */
    val varios: Boolean get() = orden.size > 1

    companion object {
        fun de(instalados: List<Addon>, fuentes: List<FuenteEnUso>, orden: List<Servicio>): MapaServicios {
            val porBase = fuentes.filter { it.servicio != null }.associate { InstaladorFuentes.base(it.url) to it.servicio!! }
            val porAddon = instalados.mapNotNull { a -> porBase[InstaladorFuentes.base(a.baseUrl)]?.let { a.displayName to it } }.toMap()
            return MapaServicios(porAddon, orden)
        }
    }
}

/**
 * El mapa en uso, al día con los addons instalados y los servicios (lo pone al día `NuvioApplication`). Global
 * como [PreferenciasAparato]: el motor se llama desde muchos sitios heredados que no tienen inyección.
 */
object ServiciosDeEnlaces {
    @Volatile var actual: MapaServicios = MapaServicios()
}
