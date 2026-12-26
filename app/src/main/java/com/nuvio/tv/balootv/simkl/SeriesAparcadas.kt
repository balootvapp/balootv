package com.nuvio.tv.balootv.simkl

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn

/**
 * Qué series deja fuera de «Seguir viendo» la lista en la que están en SIMKL. SIMKL guarda un estado por serie:
 * las que están viéndose (`watching`) salen; las que están en pausa (`hold`), abandonadas (`dropped`) o solo
 * pendientes (`plantowatch`) no, aunque tengan episodios vistos o uno a medias. Las terminadas (`completed`) no se
 * tocan: sin episodios nuevos no tienen siguiente, y si llega una temporada nueva deben poder volver a salir.
 *
 * Lo que se hace en la tele después manda: si se ve o se pausa un episodio de una serie aparcada después del momento
 * en que se supo que lo estaba, vuelve a salir (la siguiente consulta a SIMKL dirá en qué lista quedó).
 */
object SeriesAparcadas {
    val ESTADOS = setOf("hold", "dropped", "plantowatch")

    /** El reloj de SIMKL y el de la tele no van a la par: lo de la tele cuenta como «después» pasado este margen. */
    const val MARGEN_MS = 60_000L

    /**
     * [antes] con lo que dice SIMKL de [series] (los ids de cada una y su estado): las aparcadas entran con [ahora]
     * (las que ya estaban conservan su momento) y las demás salen. Las que no vienen en [series] se quedan como estaban.
     */
    fun actualizar(antes: Map<String, Long>, series: List<Pair<List<String>, String?>>, ahora: Long): Map<String, Long> {
        val nuevo = antes.toMutableMap()
        for ((ids, estado) in series) {
            if (estado in ESTADOS) {
                val desde = ids.mapNotNull { antes[it] }.minOrNull() ?: ahora
                ids.forEach { nuevo[it] = desde }
            } else {
                ids.forEach(nuevo::remove)
            }
        }
        return nuevo
    }

    /** Si [contentId], cuya última actividad en la tele fue en [ultimaEnLaTele], no debe salir en «Seguir viendo». */
    fun oculta(aparcadas: Map<String, Long>, contentId: String, ultimaEnLaTele: Long): Boolean {
        val desde = aparcadas[contentId] ?: return false
        return ultimaEnLaTele <= desde + MARGEN_MS
    }
}

/** Las series aparcadas de la cuenta de SIMKL del perfil, al día; vacío sin SIMKL vinculado. */
@Singleton
class SeriesAparcadasSimkl(val porId: StateFlow<Map<String, Long>>) {
    @Inject constructor(cuenta: CuentaSimkl, almacen: AlmacenSincronizacionSimklPerfil) : this(
        combine(cuenta.vinculada, almacen.estado) { vinculada, estado -> if (vinculada) estado.aparcadas else emptyMap() }
            .distinctUntilChanged()
            .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), SharingStarted.Eagerly, emptyMap()),
    )
}
