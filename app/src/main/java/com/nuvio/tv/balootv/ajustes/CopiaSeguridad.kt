package com.nuvio.tv.balootv.ajustes

import android.content.Context
import com.google.gson.Gson
import com.nuvio.tv.balootv.errores.RegistroFallos
import com.nuvio.tv.balootv.fuentes.AlmacenListaNegra
import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.fuentes.ListaNegraFuentes
import com.nuvio.tv.balootv.fuentes.ListasDeIdioma
import com.nuvio.tv.balootv.idioma.AlmacenIdioma
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.data.local.StreamAutoPlayMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lo que se copia de BalooTV. El progreso y Mi lista viven en Trakt y la sesión de Trakt no se copia
 * (son claves): tras reinstalar se vuelve a vincular en Ajustes. `plataformas`, las del castellano se vea como se vea el
 * contenido; null = nunca se han tocado.
 */
data class CopiaPreferencias(
    val version: Int = 1,
    val modoManual: Boolean = false,
    val tamanoSubtitulos: Int = TamanoSubtitulos.MEDIANO.valor,
    val alturaSubtitulos: Int = AlturaSubtitulos.ABAJO.valor,
    val plataformas: List<Int>? = null,
    /** Esta lista y la de abajo, las del castellano. */
    val listaNegra: List<String> = emptyList(),
    /** Los enlaces apartados a mano en el reproductor (en una copia de antes, por cualquier motivo). */
    val apartados: List<String> = emptyList(),
    /** Los apartados a mano porque no eran el título. */
    val noEs: List<String> = emptyList(),
    /** El idioma de la aplicación y el del contenido, tal como están guardados. Null = nunca se han elegido. */
    val idiomaAplicacion: String? = null,
    val contenido: String? = null,
    /** Los enlaces descartados, apartados y confirmados de los demás idiomas, por su nombre. Null = no hay ninguno. */
    val otrosIdiomas: Map<String, ListasDeIdioma>? = null,
    /** Las plataformas elegidas con el contenido en latino. Null = nunca se han tocado, o la copia es de antes. */
    val plataformasLatino: List<Int>? = null,
    /** Las elegidas en versión original con la app en inglés, que son las de Estados Unidos. */
    val plataformasIngles: List<Int>? = null,
) {
    /** Sin las direcciones: la de un enlace resuelto puede llevar la clave del servicio, y este fichero sale de la tele. */
    fun aJson(): String = GSON.toJson(sinDirecciones())

    /**
     * Las huellas de los enlaces sin hash son su dirección entera (`Huella`). Aquí no van. Lo único que se pierde es recordar esos enlaces
     * al restaurar la copia; en la tele siguen apuntados.
     */
    private fun sinDirecciones() = copy(
        listaNegra = listaNegra.sinDirecciones(),
        apartados = apartados.sinDirecciones(),
        noEs = noEs.sinDirecciones(),
        otrosIdiomas = otrosIdiomas?.mapValues { (_, l) ->
            val descartados = l.descartados?.sinDirecciones()?.ifEmpty { null }
            ListasDeIdioma(
                descartados = descartados,
                apartados = l.apartados?.sinDirecciones()?.ifEmpty { null },
                confirmados = l.confirmados?.sinDirecciones()?.ifEmpty { null },
                criterio = l.criterio.takeIf { descartados != null },
            )
        }?.filterValues { it != ListasDeIdioma() }?.ifEmpty { null },
    )

    /** [otrosIdiomas] sin los que esta versión no conoce. */
    fun listasDeOtros(): Map<IdiomaContenido, ListasDeIdioma> =
        IdiomaContenido.entries.mapNotNull { c -> otrosIdiomas?.get(c.name)?.let { c to it } }.toMap()

    companion object {
        private val GSON = Gson()

        private fun List<String>.sinDirecciones() = filterNot { "://" in it }

        /** Null si el texto no es una copia de BalooTV válida. */
        fun deJson(texto: String): CopiaPreferencias? = runCatching { GSON.fromJson(texto, CopiaPreferencias::class.java) }
            .getOrNull()
            ?.takeIf { it.version == 1 }
            // Gson no respeta los valores por defecto de Kotlin: una lista ausente llega como null.
            ?.let {
                it.copy(
                    listaNegra = (it.listaNegra as List<String>?).orEmpty(),
                    apartados = (it.apartados as List<String>?).orEmpty(),
                    noEs = (it.noEs as List<String>?).orEmpty(),
                )
            }
    }
}

/**
 * Copia de seguridad en `/sdcard/Android/data/<paquete>/files/copia/`: `preferencias.json` se
 * reescribe en cada cambio y `tele.py copia` la baja al PC; si al arrancar hay un `restaurar.json` (lo deja
 * `tele.py restaurar`), se aplica y se renombra para no aplicarlo dos veces.
 */
@Singleton
class CopiaSeguridad @Inject constructor(
    @ApplicationContext context: Context,
    private val reproductor: PlayerSettingsDataStore,
    private val plataformas: AlmacenPlataformas,
    private val listaNegra: AlmacenListaNegra,
    private val idioma: AlmacenIdioma,
    private val gestorFuentes: GestorFuentes,
) {
    private val carpeta = File(context.getExternalFilesDir(null) ?: context.filesDir, "copia")

    /** Aplica `restaurar.json` si existe y después mantiene `preferencias.json` al día. No vuelve. */
    @OptIn(FlowPreview::class)
    suspend fun vigilar() {
        restaurarSiHay()
        combine(reproductor.playerSettings, plataformas.guardadas, listaNegra.cambios, idioma.guardados) { p, elegidas, _, idiomas ->
            CopiaPreferencias(
                modoManual = p.streamAutoPlayMode == StreamAutoPlayMode.MANUAL,
                tamanoSubtitulos = p.subtitleStyle.size,
                alturaSubtitulos = p.subtitleStyle.verticalOffset,
                plataformas = elegidas.castellano,
                listaNegra = ListaNegraFuentes.claves(IdiomaContenido.CASTELLANO).toList(),
                apartados = ListaNegraFuentes.apartadas(IdiomaContenido.CASTELLANO).toList(),
                noEs = ListaNegraFuentes.noEs().toList(),
                idiomaAplicacion = idiomas.aplicacion,
                contenido = idiomas.contenido,
                otrosIdiomas = ListasDeIdioma.deLosOtros(),
                plataformasLatino = elegidas.latino,
                plataformasIngles = elegidas.ingles,
            )
        }.debounce(2_000).collect { copia ->
            runCatching {
                carpeta.mkdirs()
                File(carpeta, "preferencias.json.tmp").apply { writeText(copia.aJson()) }.renameTo(File(carpeta, "preferencias.json"))
            }
        }
    }

    private suspend fun restaurarSiHay() {
        val fichero = File(carpeta, "restaurar.json")
        if (!fichero.exists()) return
        val copia = CopiaPreferencias.deJson(fichero.readText())
        if (copia == null) {
            RegistroFallos.anotar("COPIA", "restaurar.json no es una copia válida; no se ha aplicado")
            fichero.renameTo(File(carpeta, "restaurar-invalida.json"))
            return
        }
        reproductor.setStreamAutoPlayMode(if (copia.modoManual) StreamAutoPlayMode.MANUAL else StreamAutoPlayMode.BALOOTV)
        reproductor.setSubtitleSize(copia.tamanoSubtitulos)
        reproductor.setSubtitleVerticalOffset(copia.alturaSubtitulos)
        copia.plataformas?.let { plataformas.guardar(RegionContenido.CASTELLANO, it) }
        copia.plataformasLatino?.let { plataformas.guardar(RegionContenido.LATINO, it) }
        copia.plataformasIngles?.let { plataformas.guardar(RegionContenido.INGLES, it) }
        idioma.guardar(copia.idiomaAplicacion, copia.contenido, conFuentes = gestorFuentes.hayDeEnlaces())
        listaNegra.reemplazar(copia.listaNegra, copia.apartados, copia.noEs, copia.listasDeOtros())
        reproductor.playerSettings.first()
        val sello = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
        // Una copia de antes puede traer direcciones: la que se queda aquí, sin ellas.
        runCatching { fichero.writeText(copia.aJson()) }
        fichero.renameTo(File(carpeta, "restaurada-$sello.json"))
    }
}
