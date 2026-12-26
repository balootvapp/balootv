package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.domain.model.Addon

/**
 * Si alguna fuente funciona sin vincular ningún servicio: su dirección no lleva marcador, así que o ya trae dentro el
 * servicio (se configuró en su web) o no lo necesita. Las de solo torrents no llegan a instalarse (`GestorFuentes.anadir`).
 */
object ServicioIncluido {
    /** [fuentes], las que puso el usuario; [instaladas], los addons, para saber si dan enlaces. */
    fun hay(fuentes: List<FuenteEnUso>, instaladas: List<Addon>): Boolean {
        val sinServicio = fuentes.filter { it.servicio == null }.map { InstaladorFuentes.base(it.url) }.toSet()
        return instaladas.any { InstaladorFuentes.base(it.baseUrl) in sinServicio && GestorFuentes.daEnlaces(it) }
    }
}
