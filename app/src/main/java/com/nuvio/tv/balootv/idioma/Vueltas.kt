package com.nuvio.tv.balootv.idioma

import android.util.Log
import com.nuvio.tv.core.tmdb.containsCjkOrHangul
import kotlinx.coroutines.CancellationException

/**
 * Lo mismo en varios idiomas, del preferido a la última vuelta. [completo] es false si alguna que hacía falta no ha contestado.
 * [enEspana]: lo que ha dado la vuelta de España, si se ha pedido.
 */
internal class Vueltas<T>(val porOrden: List<T>, val completo: Boolean, val enEspana: T? = null)

/**
 * [primero], ya pedido en el idioma de [region], y lo mismo en los de vuelta mientras a lo juntado le [falta] algo. En
 * castellano no hay vueltas y no se pide nada más.
 */
internal suspend fun <T : Any> conVueltas(
    region: RegionContenido,
    primero: T,
    falta: (List<T>) -> Boolean,
    pedir: suspend (idioma: String) -> T?,
): Vueltas<T> {
    val porOrden = mutableListOf(primero)
    var completo = true
    var enEspana: T? = null
    for (idioma in region.vueltas) {
        if (!falta(porOrden)) break
        val vuelta = try {
            pedir(idioma)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("BalooTV/Idioma", "Sin la vuelta de TMDB en $idioma: ${e.javaClass.simpleName}")
            null
        }
        if (vuelta == null) completo = false else porOrden += vuelta
        if (idioma == RegionContenido.ESPANA) enEspana = vuelta
    }
    return Vueltas(porOrden, completo, enEspana)
}

/** Un título en japonés, chino o coreano no se lee: cuenta como que falta y se sigue con el siguiente idioma. */
internal fun legible(titulo: String?): String? = titulo?.takeUnless(::containsCjkOrHangul)

/** Los de la primera lista, por id, con lo que les falte sacado de las demás. */
internal fun <T> juntarPorId(listas: List<List<T>>, id: (T) -> Int, campos: (T) -> CamposTmdb): Map<Int, CamposTmdb> {
    val porId = listas.map { lista -> lista.associateBy(id) }
    return porId.first().keys.mapNotNull { i -> ReglaFalta.juntar(porId.mapNotNull { it[i] }.map(campos))?.let { i to it } }.toMap()
}
