package com.nuvio.tv.balootv.cuenta

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.model.WatchProgress
import com.nuvio.tv.domain.model.WatchedItem
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/** Lo visto y el progreso de la tele sin cuenta, apartados mientras Trakt está conectado. */
data class Apartado(
    val vistos: List<WatchedItem> = emptyList(),
    val progreso: List<WatchProgress> = emptyList(),
) {
    val vacio: Boolean get() = vistos.isEmpty() && progreso.isEmpty()

    /** El progreso apartado que no está ya en la tele o es más reciente que el que hay (lo de la época de Trakt manda si es más nuevo). */
    fun progresoQueFalta(actual: Collection<WatchProgress>): List<WatchProgress> {
        val ultimo = actual.associate { Triple(it.contentId, it.season, it.episode) to it.lastWatched }
        return progreso.filter { p -> ultimo[Triple(p.contentId, p.season, p.episode)]?.let { p.lastWatched > it } ?: true }
    }

    companion object {
        /**
         * Junta lo apartado antes con lo de ahora: por título (y episodio), gana lo más reciente. Así, conectar Trakt dos
         * veces seguidas no pierde lo apartado la primera.
         */
        fun juntar(antes: Apartado, ahora: Apartado): Apartado = Apartado(
            vistos = (antes.vistos + ahora.vistos)
                .groupBy { Triple(it.contentId, it.season, it.episode) }
                .map { (_, iguales) -> iguales.maxBy { it.watchedAt } },
            progreso = (antes.progreso + ahora.progreso)
                .groupBy { Triple(it.contentId, it.season, it.episode) }
                .map { (_, iguales) -> iguales.maxBy { it.lastWatched } },
        )
    }
}

/**
 * Al conectar Trakt, la app de Nuvio borra lo visto y el progreso que había en la tele para que mande Trakt. Se decidió que lo de la tele no se suba ni se mezcle,
 * pero tampoco se pierda: se aparta aquí al conectar y
 * vuelve al desconectar. Con Trakt conectado nadie lo lee, así que ese camino no cambia.
 */
@Singleton
class ApartadoSinCuenta @Inject constructor(private val factory: ProfileDataStoreFactory) {
    private val gson = Gson()
    private val clave = stringPreferencesKey("apartado")
    private val tipo = object : TypeToken<Apartado>() {}.type

    private fun store(perfil: Int) = factory.get(perfil, "balootv_apartado_sin_cuenta")

    suspend fun apartar(perfil: Int, ahora: Apartado) {
        if (ahora.vacio) return
        store(perfil).edit { p ->
            val antes = p[clave]?.let { leer(it) } ?: Apartado()
            p[clave] = gson.toJson(Apartado.juntar(antes, ahora))
        }
    }

    /** Lo apartado, que deja de estarlo. Vacío si no había nada. */
    suspend fun devolver(perfil: Int): Apartado {
        val texto = store(perfil).data.first()[clave] ?: return Apartado()
        store(perfil).edit { it.remove(clave) }
        return leer(texto) ?: Apartado()
    }

    private fun leer(texto: String): Apartado? = runCatching<Apartado?> { gson.fromJson(texto, tipo) }.getOrNull()
        ?.let { Apartado(it.vistos.orEmpty(), it.progreso.orEmpty()) }
}
