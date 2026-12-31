package com.nuvio.tv.balootv.cuenta

import com.nuvio.tv.balootv.inicio.FichaTmdb
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Lo que Mi lista usa de la ficha de TMDB de un título. [cuando]: cuándo se pidió, o 0 si vino a medias (algo que faltaba en el
 * idioma del contenido no se pudo pedir en otro), que vale para enseñarla y no para guardarla.
 */
@Serializable
data class FichaDeLista(val nombre: String? = null, val cartel: String? = null, val anime: Boolean = false, val cuando: Long = 0) {
    companion object {
        fun de(f: FichaTmdb, ahora: Long) = FichaDeLista(
            f.titulo.titulo.takeIf { it.isNotBlank() }, f.titulo.cartel?.takeIf { it.isNotBlank() }, f.anime, if (f.entera) ahora else 0,
        )
    }
}

/**
 * Los nombres y los carteles de Mi lista en el idioma del contenido, guardados en [fichero] (uno por idioma) para enseñarlos nada
 * más abrir: Trakt y SIMKL dan los nombres en inglés. Lo guardado se vuelve a pedir pasados [dias] días, y mientras sigue
 * valiendo; lo que lleva [diasGuardado] sin renovarse ya no está en la lista, y se quita. También los del Historial, con más días.
 */
class NombresDeLista(
    private val fichero: File, private val dias: Long = DIAS, private val diasGuardado: Long = DIAS_GUARDADO, private val ahora: () -> Long = System::currentTimeMillis,
) {

    suspend fun leer(): Map<String, FichaDeLista> = withContext(Dispatchers.IO) {
        runCatching { json.decodeFromString(Guardado.serializer(), fichero.readText()) }.getOrNull()
            ?.takeIf { it.version == VERSION }?.fichas.orEmpty()
    }

    suspend fun guardar(fichas: Map<String, FichaDeLista>) = withContext(Dispatchers.IO) {
        runCatching {
            val valen = fichas.filterValues { it.cuando != 0L && ahora() - it.cuando < TimeUnit.DAYS.toMillis(diasGuardado) }
            val parte = File(fichero.path + ".parte")
            parte.writeText(json.encodeToString(Guardado.serializer(), Guardado(VERSION, valen)))
            if (!parte.renameTo(fichero)) { fichero.delete(); parte.renameTo(fichero) }
        }
        Unit
    }

    /** Si hay que pedir [f]: no está, vino a medias o es vieja. */
    fun toca(f: FichaDeLista?): Boolean = f == null || ahora() - f.cuando !in 0 until TimeUnit.DAYS.toMillis(dias)

    /** [fichas] con las [nuevas]: una a medias no quita la entera que ya había. */
    fun juntar(fichas: Map<String, FichaDeLista>, nuevas: Map<String, FichaDeLista>): Map<String, FichaDeLista> =
        fichas + nuevas.filter { (clave, f) -> f.cuando != 0L || (fichas[clave]?.cuando ?: 0L) == 0L }

    @Serializable
    private data class Guardado(val version: Int, val fichas: Map<String, FichaDeLista>)

    companion object {
        const val FICHERO = "nombres_lista.json"
        const val DIAS = 7L
        const val DIAS_GUARDADO = 30L
        private const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }
    }
}
