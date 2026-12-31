package com.nuvio.tv.balootv.ficha

import com.nuvio.tv.balootv.ajustes.PlataformasActivas
import com.nuvio.tv.balootv.catalogo.Plataforma
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.inicio.IMAGENES
import com.nuvio.tv.domain.model.InsigniaPlataforma
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Qué logo de plataforma lleva un cartel. */
object ReglaLogo {

    /**
     * La primera de las plataformas activas del usuario (en su orden de Ajustes › Plataformas) en la que está el
     * título; ninguna si no está en ninguna de ellas o si no hay activas. Las quitadas en Ajustes no cuentan.
     */
    fun elegir(disponibles: Set<Int>, activas: List<Plataforma>): Plataforma? = activas.firstOrNull { it.id in disponibles }

    fun insignia(p: Plataforma) = InsigniaPlataforma(p.nombre, "$IMAGENES/w92${p.logo}")
}

/**
 * El logo de plataforma de cada cartel, en todas las pestañas: dónde está el título lo sabe [DisponibleEn] (guardado
 * unos días) y cuál se enseña lo decide [ReglaLogo] con las plataformas activas. Todo es de un contenido, que lo dice quien
 * pregunta: el país y las plataformas no son los mismos en los demás.
 */
@Singleton
class LogosDePlataforma @Inject constructor(
    private val disponible: DisponibleEn,
    private val plataformas: PlataformasActivas,
) {
    fun activas(contenido: RegionContenido): List<Plataforma> = plataformas.activas(contenido)

    /** Al momento, solo con lo que ya está en memoria; null si aún no se sabe. */
    fun yaSabido(id: String, esSerie: Boolean, activas: List<Plataforma>, contenido: RegionContenido): Resultado? =
        disponible.en(contenido).sabido(id, esSerie)?.let { Resultado(ReglaLogo.elegir(it, activas)?.let(ReglaLogo::insignia)) }

    /** Con lo guardado en disco, sin preguntar a TMDB; null si aún no se sabe. */
    suspend fun guardado(id: String, esSerie: Boolean, activas: List<Plataforma>, contenido: RegionContenido): Resultado? =
        disponible.en(contenido).guardado(id, esSerie)?.let { Resultado(ReglaLogo.elegir(it, activas)?.let(ReglaLogo::insignia)) }

    /** Preguntando a TMDB si hace falta; null si no contesta. */
    suspend fun preguntar(id: String, esSerie: Boolean, activas: List<Plataforma>, contenido: RegionContenido): Resultado? =
        disponible.en(contenido).proveedores(id, esSerie)?.let { Resultado(ReglaLogo.elegir(it, activas)?.let(ReglaLogo::insignia)) }

    /** Lo sabido de un cartel: [insignia] es null si no está en ninguna plataforma activa. */
    data class Resultado(val insignia: InsigniaPlataforma?)
}

/** Para pedir [LogosDePlataforma] desde los carteles, que no tienen ViewModel propio. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface LogosEntryPoint {
    fun logos(): LogosDePlataforma
}
