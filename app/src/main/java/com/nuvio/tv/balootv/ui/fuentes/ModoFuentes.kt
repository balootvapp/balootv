package com.nuvio.tv.balootv.ui.fuentes

import com.nuvio.tv.balootv.fuentes.GestorFuentes
import com.nuvio.tv.balootv.fuentes.InstaladorFuentes
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.data.local.AddonPreferences
import com.nuvio.tv.domain.model.Addon

/**
 * Qué enseña la pantalla de fuentes: las de enlaces (Ajustes › Fuentes, y desde una ficha sin fuentes) o las de
 * subtítulos (Ajustes › Configuración avanzada). Es la misma pantalla; cambian la lista, la explicación y lo que se
 * acepta al añadir. Las fichas de siempre no salen en ninguna: no son fuentes que ponga el usuario.
 */
enum class ModoFuentes {
    ENLACES,
    SUBTITULOS;

    val titulo: String
        get() = when (this) {
            ENLACES -> Frases.fuentes.tituloEnlaces
            SUBTITULOS -> Frases.fuentes.tituloSubtitulos
        }

    /** Si [a] sale en la lista de este modo. Una de enlaces que también da subtítulos sale en la de enlaces. */
    fun incluye(a: Addon): Boolean = when (this) {
        SUBTITULOS -> GestorFuentes.deSubtitulos(a)
        // Sin recursos: aún no ha contestado y puede ser de enlaces, salvo las que trae la app (fichas y subtítulos de
        // serie), que tampoco salen si arranca sin red.
        ENLACES -> !GestorFuentes.deSubtitulos(a) && (a.resources.any { it.name == "stream" } ||
            (a.resources.isEmpty() && InstaladorFuentes.base(a.baseUrl) !in DE_SERIE))
    }

    /** La línea sobre la lista: cuántas hay instaladas de este modo. */
    fun instaladas(n: Int): String = when (this) {
        ENLACES -> Frases.fuentes.instaladasDeEnlaces(n)
        SUBTITULOS -> Frases.fuentes.instaladasDeSubtitulos(n)
    }

    private companion object {
        val DE_SERIE: Set<String> = AddonPreferences.ADDONS_DE_SERIE.map(InstaladorFuentes::base).toSet()
    }
}
