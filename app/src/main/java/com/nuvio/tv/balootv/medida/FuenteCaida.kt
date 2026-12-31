package com.nuvio.tv.balootv.medida

import android.content.Context
import com.nuvio.tv.balootv.fuentes.AlmacenFuentes
import com.nuvio.tv.balootv.fuentes.GestorFuentes
import java.io.File

/**
 * Solo para medir (solo en la rama experimental de rendimiento): fuentes de prueba que se ponen y se quitan por adb,
 * sin tocar nada del sistema. Por cada marca que exista en `<almacén externo de la app>/medida/` se añade su fuente
 * como fuente del usuario; sin la marca, se quita. Así la app sigue el camino real: está en las fuentes en uso, se
 * instala y se le pregunta como a las demás.
 *
 * - `fuente-caida` (la crea `scripts/balootv/arranque_carga.py --caida` y `medir_arranque.py --fuente caida`): una
 *   dirección inventada que nunca contesta (IP reservada para documentación, 192.0.2.1: la conexión se queda colgada
 *   en vez de fallar al momento, que es el caso difícil; un dominio `.invalid` falla enseguida por DNS).
 * - `fuente-lenta` (la crea `medir_arranque.py --fuente lenta`): un servidor de mentira en el PC, al que la tele llega
 *   por `adb reverse` en su propio 127.0.0.1; contesta al manifiesto al momento y a los enlaces tarde y sin enlaces.
 *
 * Y una marca que no es una fuente: `sin-grupo` hace que Reproducir no use el grupo guardado del último enlace de ese
 * título ([sinGrupo]); si no, un título ya visto empieza en cuanto llega su grupo y no se ve lo que se espera a las
 * fuentes. Y `imagenes`, que enciende el registro de imágenes pedidas ([RegistroImagenes]). Y `enlace-muerto`: el
 * primer enlace que se reproduce en el proceso es [URL_ENLACE_MUERTO], para medir cuánto se tarda en saltar a la
 * siguiente fuente ([tomarEnlaceMuerto]) o, si dentro de la marca hay una dirección, esa (para probar con un servidor
 * del PC lo que contesta de verdad una fuente que falla); `version-vista`: la app se abre como si la última versión
 * cuyas novedades se vieron fuera la que pone dentro ([tomarVersionVista]); `sin-sondeo` apaga el sondeo de enlaces para comparar. Se leen al arrancar.
 */
object FuenteCaida {
    const val URL = "https://192.0.2.1/fuente-caida/manifest.json"
    const val URL_LENTA = "http://127.0.0.1:8765/fuente-lenta/manifest.json"

    private val MARCAS = mapOf("fuente-caida" to URL, "fuente-lenta" to URL_LENTA)

    /** Las de versiones anteriores de esta prueba: se quitan si siguen puestas. */
    private val ANTIGUAS = listOf("https://fuente-caida.invalid/manifest.json")

    fun marca(context: Context, nombre: String = "fuente-caida"): File? =
        context.getExternalFilesDir(null)?.let { File(it, "medida/$nombre") }

    /** La marca `sin-grupo` estaba puesta al arrancar. */
    @Volatile var sinGrupo = false
        private set

    /** La marca `imagenes` estaba puesta al arrancar. */
    @Volatile var imagenes = false
        private set

    /** La marca `sin-sondeo` estaba puesta al arrancar. */
    @Volatile var sinSondeo = false
        private set

    /** Un enlace muerto inventado: IP reservada para documentación, la conexión se queda colgada. */
    const val URL_ENLACE_MUERTO = "http://192.0.2.1/enlace-muerto/pelicula.mkv"

    @Volatile private var enlaceMuerto: String? = null

    /** Las marcas que no son fuentes; lo primero al arrancar, fuera del hilo principal. */
    fun leerMarcas(context: Context) {
        sinGrupo = marca(context, "sin-grupo")?.exists() == true
        imagenes = marca(context, "imagenes")?.exists() == true
        sinSondeo = marca(context, "sin-sondeo")?.exists() == true
        enlaceMuerto = marca(context, "enlace-muerto")?.takeIf { it.exists() }?.let { m ->
            runCatching { m.readText().trim() }.getOrNull()?.takeIf { it.startsWith("http") } ?: URL_ENLACE_MUERTO
        }
    }

    /** Lo escrito en la marca `version-vista`, una sola vez (se borra al leerla); null sin ella. */
    fun tomarVersionVista(context: Context): String? {
        val m = marca(context, "version-vista")?.takeIf { it.exists() } ?: return null
        return runCatching { m.readText().trim() }.getOrNull().also { m.delete() }?.ifEmpty { null }
    }

    /** Con la marca `enlace-muerto`, su dirección o [URL_ENLACE_MUERTO] la primera vez en el proceso; después, null. */
    @Synchronized fun tomarEnlaceMuerto(): String? =
        enlaceMuerto.also { enlaceMuerto = null }

    suspend fun aplicar(context: Context, almacen: AlmacenFuentes, gestor: GestorFuentes) {
        for ((nombre, url) in MARCAS) {
            val pedida = marca(context, nombre)?.exists() == true
            val puesta = url in almacen.actuales()
            when {
                pedida && !puesta -> almacen.anadir(url)
                !pedida && puesta -> gestor.quitar(url.removeSuffix("/manifest.json"))
            }
        }
        val actuales = almacen.actuales()
        ANTIGUAS.filter { it in actuales }.forEach { gestor.quitar(it.removeSuffix("/manifest.json")) }
    }
}
