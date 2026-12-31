package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.ajustes.ResumenAddons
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
 * con el mando). Cada dirección se comprueba antes de instalarla (que responde y que da enlaces o subtítulos).
 *
 * De subtítulos tiene que quedar siempre al menos una: la última no se quita hasta que haya otra y, si no hay
 * ninguna (se quitó con una versión anterior, que lo dejaba), se repone la de serie.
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

    /** Si hay alguna fuente de enlaces puesta. Si las instaladas tardan en leerse, cuentan las que ha pegado el usuario. */
    suspend fun hayDeEnlaces(): Boolean {
        val pegadas = fuentesEnUso.first()
        return withTimeoutOrNull(ESPERA_INSTALADAS_MS) { ResumenAddons.fuentesEnUso(instaladas.first(), pegadas) > 0 } ?: pegadas.isNotEmpty()
    }

    /** Los nombres propios guardados ([NombresPropios.clave] → nombre). */
    val nombres: Flow<Map<String, String>> = almacen.nombres

    private val instalador = InstaladorFuentes(repo)

    /**
     * Comprueba e instala cada dirección de [texto] (una por línea; las partidas se recomponen). Se pregunta a la fuente con un solo servicio (el
     * que pide, si está activo; si no, el primero al que se adapta) y, si vale, se instala para todos los activos.
     * Con [soloSubtitulos] (la pantalla de las fuentes de subtítulos), lo que no da subtítulos no entra.
     */
    suspend fun anadir(texto: String, soloSubtitulos: Boolean = false): List<ResultadoFuente> = cerrojo.withLock {
        val servicios = claveServicio.actuales()
        val vistas = repo.getInstalledAddons().first().map { InstaladorFuentes.base(it.baseUrl) }.toMutableSet()
        PlantillaFuente.leerPegado(texto).map { linea ->
            val plantilla = ComprobacionFuente.normalizar(linea)
            val sitio = plantilla?.let(ComprobacionFuente::sitio) ?: linea.take(40)
            // Una dirección con la clave de un servicio es de enlaces: en la de subtítulos ni se guarda ni se pregunta.
            if (soloSubtitulos && plantilla != null && PlantillaFuente.lleva(plantilla)) {
                return@map ResultadoFuente(sitio, Comprobacion.DeEnlaces(sitio))
            }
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
            val c = ComprobacionFuente.juzgar(respuesta).let { juicio ->
                val addon = (respuesta as? NetworkResult.Success)?.data
                val c = if (soloSubtitulos) ComprobacionFuente.enSubtitulos(juicio, addon) else juicio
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
            // Una fuente de subtítulos va tal cual: no pasa por ningún servicio ni tiene variantes.
            if (c is Comprobacion.Subtitulos) {
                repo.addAddon(plantilla)
                vistas += InstaladorFuentes.base(plantilla)
            }
            ResultadoFuente(sitio, c)
        }
    }

    /** Sin ninguna fuente de subtítulos instalada, vuelve a poner la de serie. */
    suspend fun reponerSubtitulos() = cerrojo.withLock {
        if (faltanSubtitulos(repo.getInstalledAddons().first())) repo.addAddon(SUBTITULOS_DE_SERIE)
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
    suspend fun quitar(baseUrl: String): Comprobacion? = cerrojo.withLock {
        unicaDeSubtitulos(repo.getInstalledAddons().first(), baseUrl)?.let { return@withLock Comprobacion.UnicaDeSubtitulos(it) }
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
        // Y el nombre que le hubiera puesto: si vuelve a añadirla, entra con el suyo.
        almacen.olvidarNombres(duenas + base)
        null
    }

    /**
     * Le pone a la fuente instalada en [baseUrl] el nombre [escrito], para enseñarlo en lugar de [original]. Vacío, o
     * igual que el de origen, vuelve al suyo.
     */
    suspend fun nombrar(baseUrl: String, escrito: String, original: String) = cerrojo.withLock {
        val nombre = NombresPropios.propio(escrito, original)
        almacen.nombrar(NombresPropios.clave(baseUrl, fuentesEnUso.first()), nombre)
    }

    /**
     * Sube ([paso] −1) o baja (+1) la fuente de subtítulos de [baseUrl] entre las de subtítulos: cambia su sitio con la
     * de al lado en la lista de addons, que es la que se guarda y la que se recorre al pedir subtítulos. Lo demás no se
     * mueve.
     */
    suspend fun moverSubtitulos(baseUrl: String, paso: Int) = cerrojo.withLock {
        val instaladas = repo.getInstalledAddons().first()
        val nuevo = moverEntre(instaladas.map { it.baseUrl }, instaladas.filter(::deSubtitulos).map { it.baseUrl }, baseUrl, paso)
        if (nuevo != null) repo.setAddonOrder(nuevo)
    }

    companion object {
        private const val ESPERA_INSTALADAS_MS = 1_500L

        /**
         * [orden] con [url] cambiada de sitio con la de al lado ([paso] −1 arriba, +1 abajo) entre las de [grupo]; null si
         * no está o ya es la primera (o la última).
         */
        fun moverEntre(orden: List<String>, grupo: List<String>, url: String, paso: Int): List<String>? {
            val enGrupo = orden.filter { it in grupo }
            val i = enGrupo.indexOf(url)
            val j = i + paso
            if (i < 0 || j !in enGrupo.indices) return null
            val a = orden.indexOf(url)
            val b = orden.indexOf(enGrupo[j])
            return orden.toMutableList().also { it[a] = enGrupo[j]; it[b] = url }
        }

        /** Corto: se pregunta fuente a fuente y la página del móvil espera como mucho un minuto a todo el envío. */
        private const val SONDEO_MS = 4_000L

        /** La fuente de subtítulos que trae la app. */
        const val SUBTITULOS_DE_SERIE = "https://opensubtitles-v3.strem.io"

        /** Una fuente que solo se usa para subtítulos (las de enlaces pueden traerlos, pero no cuentan como tal). */
        fun esDeSubtitulos(a: Addon): Boolean = a.resources.any { it.name == "subtitles" } && a.resources.none { it.name == "stream" }

        /**
         * Lo que cuenta como fuente de subtítulos en la pantalla y en el resumen: las que solo dan subtítulos y la de
         * serie mientras aún no ha contestado (sin recursos).
         */
        fun deSubtitulos(a: Addon): Boolean =
            esDeSubtitulos(a) || (a.resources.isEmpty() && InstaladorFuentes.base(a.baseUrl) == InstaladorFuentes.base(SUBTITULOS_DE_SERIE))

        /**
         * El nombre de la fuente de [baseUrl] si es de subtítulos y no queda otra; null si se puede quitar. La que
         * aún no ha contestado (sin recursos) cuenta si es la de serie.
         */
        fun unicaDeSubtitulos(instaladas: List<Addon>, baseUrl: String): String? {
            val esta = instaladas.firstOrNull { it.baseUrl == baseUrl }?.takeIf(::deSubtitulos) ?: return null
            if (instaladas.any { it.baseUrl != baseUrl && deSubtitulos(it) }) return null
            return esta.displayName.ifBlank { esta.name }.ifBlank { esta.id }
        }

        /** No hay ninguna fuente de subtítulos, ni la de serie esperando a contestar. */
        fun faltanSubtitulos(instaladas: List<Addon>): Boolean = instaladas.none { a ->
            esDeSubtitulos(a) || InstaladorFuentes.base(a.baseUrl) == InstaladorFuentes.base(SUBTITULOS_DE_SERIE)
        }

        /** Si [a] da enlaces, o aún no ha contestado (sin manifiesto todavía) y puede darlos. */
        fun daEnlaces(a: Addon): Boolean = a.enabled && (a.resources.isEmpty() || a.resources.any { it.name == "stream" })

        /** Sin ninguna fuente que pueda dar enlaces: la ficha lo dice y lleva a «Añadir fuentes». */
        fun sinFuentes(instaladas: List<Addon>): Boolean = instaladas.none(::daEnlaces)
    }
}
