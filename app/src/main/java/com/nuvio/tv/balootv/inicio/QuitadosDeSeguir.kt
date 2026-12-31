package com.nuvio.tv.balootv.inicio

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/**
 * Las series quitadas a mano de «Seguir viendo», con su momento, por perfil. Ni sin cuenta ni con SIMKL se puede ocultar una serie, y el
 * «siguiente episodio» volvía a salir. Lo de antes de quitarla no la trae; lo que se vea después, sí. No toca lo visto. Con Trakt no
 * hace falta, porque la oculta él.
 */
@Singleton
class QuitadosDeSeguir @Inject constructor(private val factory: ProfileDataStoreFactory, private val perfiles: ProfileManager) {
    private val clave = stringPreferencesKey("quitadas")

    private fun store(perfil: Int) = factory.get(perfil, "balootv_seguir_quitados")

    @OptIn(ExperimentalCoroutinesApi::class)
    val porId: Flow<Map<String, Long>> = perfiles.activeProfileId.flatMapLatest { p -> store(p).data.map { leer(it[clave]) } }

    suspend fun quitar(contentId: String, ahora: Long = System.currentTimeMillis()) {
        store(perfiles.activeProfileId.value).edit { it[clave] = escribir(leer(it[clave]) + (contentId to ahora)) }
    }

    companion object {
        /** Tope de lo guardado; pasado, se pierde lo más viejo. */
        const val MAXIMO = 300

        /** Una línea por serie, el momento y el id. Lo que no se entiende se salta. */
        fun leer(texto: String?): Map<String, Long> = texto.orEmpty().lineSequence().mapNotNull { l ->
            val cuando = l.substringBefore(' ').toLongOrNull() ?: return@mapNotNull null
            l.substringAfter(' ', "").takeIf { it.isNotBlank() }?.let { it to cuando }
        }.toMap()

        fun escribir(quitadas: Map<String, Long>): String =
            quitadas.entries.sortedByDescending { it.value }.take(MAXIMO).joinToString("\n") { "${it.value} ${it.key}" }

        /** Las que no salen, por aparcadas en SIMKL o por quitadas: de cada una, el momento más reciente. */
        fun con(aparcadas: Map<String, Long>, quitadas: Map<String, Long>): Map<String, Long> =
            if (quitadas.isEmpty()) aparcadas else aparcadas + quitadas.mapValues { (id, cuando) -> maxOf(cuando, aparcadas[id] ?: cuando) }
    }
}
