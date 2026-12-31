package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.domain.model.Addon

/**
 * De una fuente (un addon que da enlaces) BalooTV solo usa los enlaces y, si trae, los subtítulos. Algunas traen
 * además catálogos propios («Películas nuevas»…) y fichas; se decidió que los catálogos de fuera no
 * entran, y unas fichas de una fuente podrían sustituir a las de siempre. Se quitan al leer el addon instalado.
 * Lo mismo con una fuente de subtítulos que traiga catálogos. Las fichas de siempre quedan igual.
 */
object SoloEnlaces {

    private val QUE_SE_USA = setOf("stream", "subtitles")

    fun de(addon: Addon): Addon {
        // Una fuente de subtítulos que además trae catálogos: solo sus subtítulos.
        if (GestorFuentes.esDeSubtitulos(addon) && addon.resources.none { it.name == "meta" }) {
            if (addon.catalogs.isEmpty() && addon.resources.all { it.name == "subtitles" }) return addon
            return addon.copy(catalogs = emptyList(), resources = addon.resources.filter { it.name == "subtitles" })
        }
        if (addon.resources.none { it.name == "stream" }) return addon
        if (addon.catalogs.isEmpty() && addon.resources.all { it.name in QUE_SE_USA }) return addon
        return addon.copy(catalogs = emptyList(), resources = addon.resources.filter { it.name in QUE_SE_USA })
    }
}
