package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.ClaveServicio
import com.nuvio.tv.domain.model.Addon
import com.nuvio.tv.core.network.NetworkResult
import com.nuvio.tv.domain.repository.AddonRepository
import com.nuvio.tv.domain.repository.StreamRepository
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Una dirección de las que se intentaron añadir y cómo fue. [sitio] va sin la clave del servicio. */
data class ResultadoFuente(val sitio: String, val comprobacion: Comprobacion)

/**
 * Añadir y quitar las fuentes que pone el usuario (desde el móvil con el QR o
 * con el mando). Cada dirección se comprueba antes de instalarla (que responde y que da enlaces).
 */
@Singleton
class GestorFuentes @Inject constructor(
    private val repo: AddonRepository,
    private val almacen: AlmacenFuentes,
    private val claveServicio: ClaveServicio,
    private val enlaces: StreamRepository,
) {
    private val cerrojo = Mutex()

    /** Las fuentes que deberían estar instaladas: las del usuario, una por cada servicio activo al que se adaptan. */
    val fuentesEnUso: Flow<List<FuenteEnUso>> = combine(claveServicio.servicios, almacen.plantillas) { servicios, propias ->
        InstaladorFuentes.fuentesPara(servicios, propias)
    }

    /** Sus direcciones. */
    val urlsEnUso: Flow<List<String>> = fuentesEnUso.map { f -> f.map { it.url } }

    /** Los addons instalados, de cualquier tipo. */
    val instaladas: Flow<List<Addon>> = repo.getInstalledAddons()

    private val instalador = InstaladorFuentes(repo)

    /**
     * Comprueba e instala cada dirección de [texto] (una por línea). Se pregunta a la fuente con un solo servicio (el
     * que pide, si está activo; si no, el primero al que se adapta) y, si vale, se instala para todos los activos.
     */
    suspend fun anadir(texto: String): List<ResultadoFuente> = cerrojo.withLock {
        val servicios = claveServicio.actuales()
        val vistas = repo.getInstalledAddons().first().map { InstaladorFuentes.base(it.baseUrl) }.toMutableSet()
        PlantillaFuente.leerLista(texto).map { linea ->
            val plantilla = ComprobacionFuente.normalizar(linea)
            val sitio = plantilla?.let(ComprobacionFuente::sitio) ?: linea.take(40)
            val propias = almacen.actuales()
            val previa = if (plantilla != null && plantilla in propias) Comprobacion.Repetida
                else ComprobacionFuente.antesDeLaRed(plantilla, vistas, servicios)
            if (previa is Comprobacion.Guardada && plantilla != null) almacen.anadir(plantilla)
            if (previa != null || plantilla == null) return@map ResultadoFuente(sitio, previa ?: Comprobacion.NoEsDireccion)
            // La misma fuente ya pegada para otro servicio: no aporta nada nuevo.
            if (InstaladorFuentes.fuentesPara(servicios, propias + plantilla).none { it.plantilla == plantilla }) {
                return@map ResultadoFuente(sitio, Comprobacion.Repetida)
            }
            val fuentes = InstaladorFuentes.fuentesPara(servicios, listOf(plantilla))
            // Primero la variante del servicio para el que se pegó; si esa no vale (su cuenta caída, por ejemplo),
            // las de los demás: basta con que una conteste para que la fuente entre.
            val turno = (fuentes.filter { it.servicio == PlantillaFuente.pide(plantilla) } + fuentes).distinct()
            var prueba = turno.first()
            var respuesta = repo.fetchAddon(prueba.url.removeSuffix("/manifest.json"))
            for (otra in turno.drop(1)) {
                if (ComprobacionFuente.juzgar(respuesta) is Comprobacion.Valida) break
                val r = repo.fetchAddon(otra.url.removeSuffix("/manifest.json"))
                if (ComprobacionFuente.juzgar(r) is Comprobacion.Valida) { prueba = otra; respuesta = r }
            }
            val c = ComprobacionFuente.juzgar(respuesta).let { c ->
                val addon = (respuesta as? NetworkResult.Success)?.data
                if (c is Comprobacion.Valida && addon != null && soloTorrents(plantilla, addon)) {
                    Comprobacion.SinServicio(c.nombre, prueba.servicio ?: servicios.primero?.servicio)
                } else c
            }
            if (c is Comprobacion.Valida) {
                val cambios = InstaladorFuentes.cambios(servicios, propias, servicios, propias + plantilla)
                instalador.sustituir(cambios)
                almacen.anadir(plantilla)
                vistas += cambios.mapNotNull { it.second }.map(InstaladorFuentes::base)
            }
            ResultadoFuente(sitio, c)
        }
    }

    /** Pregunta a la fuente por un título conocido; si no contesta a tiempo, se da por buena. */
    private suspend fun soloTorrents(plantilla: String, addon: Addon): Boolean {
        val (tipo, id) = ComprobacionFuente.sondeo(plantilla, addon) ?: return false
        val r = withTimeoutOrNull(SONDEO_MS) { enlaces.getStreamsFromAddon(addon, tipo, id) }
        return r is NetworkResult.Success && ComprobacionFuente.soloTorrents(r.data)
    }

    /**
     * Quita la fuente instalada en [baseUrl] y, si la puso el usuario, su plantilla con todas sus variantes (la
     * fuente se pegó una vez para todos los servicios: se quita para todos).
     */
    suspend fun quitar(baseUrl: String) = cerrojo.withLock {
        val servicios = claveServicio.actuales()
        val propias = almacen.actuales()
        val base = InstaladorFuentes.base(baseUrl)
        // Cada plantilla por separado: si la misma fuente se pegó dos veces (una por servicio), al juntarlas solo
        // queda una, y la otra seguiría instalando su variante.
        val duenas = propias.filter { p ->
            InstaladorFuentes.fuentesPara(servicios, listOf(p)).any { InstaladorFuentes.base(it.url) == base }
        }.toSet()
        if (duenas.isNotEmpty()) {
            instalador.sustituir(InstaladorFuentes.cambios(servicios, propias, servicios, propias - duenas))
            duenas.forEach { almacen.quitar(it) }
        }
        repo.removeAddon(baseUrl)
    }

    companion object {
        /** Corto: se pregunta fuente a fuente y la página del móvil espera como mucho un minuto a todo el envío. */
        private const val SONDEO_MS = 4_000L

        /** Si [a] da enlaces, o aún no ha contestado (sin manifiesto todavía) y puede darlos. */
        fun daEnlaces(a: Addon): Boolean = a.enabled && (a.resources.isEmpty() || a.resources.any { it.name == "stream" })

        /** Sin ninguna fuente que pueda dar enlaces: la ficha lo dice y lleva a «Añadir fuentes». */
        fun sinFuentes(instaladas: List<Addon>): Boolean = instaladas.none(::daEnlaces)
    }
}
