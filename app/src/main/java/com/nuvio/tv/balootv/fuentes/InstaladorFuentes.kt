package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.domain.repository.AddonRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

/**
 * Una fuente tal como se instala: su dirección ya rellena, el servicio del que trae los enlaces (null si no pide
 * ninguno) y la plantilla del usuario de la que sale.
 */
data class FuenteEnUso(val url: String, val servicio: Servicio?, val plantilla: String)

/**
 * Instala, si faltan, las fuentes que puso el usuario. Las URL llevan la clave del servicio dentro, así que se
 * generan con [fuentesPara] desde los servicios activos: una por cada plantilla y servicio. No toca
 * otros addons.
 */
class InstaladorFuentes @Inject constructor(private val repo: AddonRepository) {

    suspend fun asegurar(urls: List<String>) {
        if (urls.isEmpty()) return
        val instaladas = repo.getInstalledAddons().first().map { base(it.baseUrl) }.toSet()
        urls.filter { base(it) !in instaladas }.forEach { repo.addAddon(it) }
    }

    /**
     * Cambia de cuenta o de servicios. [cambios] dice, para cada plantilla y servicio, su fuente antes y después
     * (null si ahí no vale: servicio sin clave, o una plantilla que no se adapta a él). La que está instalada se
     * cambia por la nueva en su mismo sitio de la lista, o se quita si después no vale; las que falten se añaden al
     * final. El resto de addons no se toca.
     */
    suspend fun sustituir(cambios: List<Pair<String?, String?>>) {
        val antes = repo.getInstalledAddons().first().map { it.baseUrl }
        val porBase = cambios.mapNotNull { (v, n) -> v?.let { base(it) to n } }.toMap()
        val nuevas = cambios.mapNotNull { it.second }
        val seQueda = nuevas.map(::base).toSet()
        // Una fuente sin la clave dentro es la misma con las dos cuentas: se queda donde está. Y una que deja de
        // salir de una plantilla pero sigue saliendo de otra (la misma pegada dos veces), también.
        val quitar = antes.filter { b -> base(b) in porBase && base(b) !in seQueda }
        nuevas.forEach { repo.addAddon(it) }
        quitar.forEach { repo.removeAddon(it) }
        val orden = antes.mapNotNull { b -> if (base(b) in porBase) porBase[base(b)] else b }
        repo.setAddonOrder((orden + nuevas).distinctBy(::base))
    }

    companion object {
        /**
         * Las fuentes de [plantillas] con [servicios]. Una plantilla sin marcador va una vez, sin servicio; una con
         * marcador, una vez por cada servicio activo al que se pueda pasar ([PlantillaFuente.variante]), en el orden
         * de prioridad. Si dos plantillas dan la misma fuente para el mismo servicio (la misma pegada para TorBox y
         * para Premiumize), queda una: la que se pegó para ese servicio, en el sitio de la primera.
         */
        fun fuentesPara(servicios: Servicios, plantillas: List<String>): List<FuenteEnUso> {
            val todas = plantillas.flatMap { p ->
                if (PlantillaFuente.pide(p) == null) listOf(FuenteEnUso(p, null, p))
                else servicios.activos.mapNotNull { c ->
                    PlantillaFuente.variante(p, c.servicio)?.let { v -> FuenteEnUso(PlantillaFuente.rellenar(v, c), c.servicio, p) }
                }
            }
            val grupos = todas.groupBy { it.servicio to PlantillaFuente.huella(it.url) }
            return grupos.values.map { g -> g.firstOrNull { PlantillaFuente.pide(it.plantilla) == it.servicio } ?: g.first() }
                .sortedBy { elegida -> todas.indexOfFirst { it.servicio == elegida.servicio && PlantillaFuente.huella(it.url) == PlantillaFuente.huella(elegida.url) } }
                .distinctBy { base(it.url) }
        }

        /** Las direcciones de [fuentesPara]. */
        fun urlsPara(servicios: Servicios, plantillas: List<String>): List<String> = fuentesPara(servicios, plantillas).map { it.url }

        /**
         * Lo que cambia en las fuentes instaladas al pasar de [antes] a [despues]: por cada plantilla y servicio, su
         * dirección con unos y con otros (null donde no está).
         */
        fun cambios(plantillas: List<String>, antes: Servicios, despues: Servicios): List<Pair<String?, String?>> =
            cambios(antes, plantillas, despues, plantillas)

        /** Lo mismo al cambiar también las plantillas (al añadir o quitar una fuente). */
        fun cambios(
            antes: Servicios,
            plantillasAntes: List<String>,
            despues: Servicios,
            plantillasDespues: List<String>,
        ): List<Pair<String?, String?>> {
            val viejas = fuentesPara(antes, plantillasAntes).associateBy { it.plantilla to it.servicio }
            val nuevas = fuentesPara(despues, plantillasDespues).associateBy { it.plantilla to it.servicio }
            return (viejas.keys + nuevas.keys).distinct().map { viejas[it]?.url to nuevas[it]?.url }
        }

        fun base(url: String): String =
            url.trim().trimEnd('/').removeSuffix("/manifest.json").trimEnd('/').lowercase()
    }
}
