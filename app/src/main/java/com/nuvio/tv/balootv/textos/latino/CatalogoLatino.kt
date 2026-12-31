package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.textos.Catalogo
import com.nuvio.tv.balootv.textos.FrasesAcciones
import com.nuvio.tv.balootv.textos.FrasesActualizador
import com.nuvio.tv.balootv.textos.FrasesAjustes
import com.nuvio.tv.balootv.textos.FrasesBienvenida
import com.nuvio.tv.balootv.textos.FrasesBuscar
import com.nuvio.tv.balootv.textos.FrasesCarteles
import com.nuvio.tv.balootv.textos.FrasesCatalogo
import com.nuvio.tv.balootv.textos.FrasesContenido
import com.nuvio.tv.balootv.textos.FrasesContenidoLatino
import com.nuvio.tv.balootv.textos.FrasesContenidoOriginal
import com.nuvio.tv.balootv.textos.FrasesCuentas
import com.nuvio.tv.balootv.textos.FrasesErrores
import com.nuvio.tv.balootv.textos.FrasesFicha
import com.nuvio.tv.balootv.textos.FrasesFormatos
import com.nuvio.tv.balootv.textos.FrasesFuentes
import com.nuvio.tv.balootv.textos.FrasesGeneros
import com.nuvio.tv.balootv.textos.FrasesHeredadas
import com.nuvio.tv.balootv.textos.FrasesHistorial
import com.nuvio.tv.balootv.textos.FrasesInicio
import com.nuvio.tv.balootv.textos.FrasesLegales
import com.nuvio.tv.balootv.textos.FrasesMiLista
import com.nuvio.tv.balootv.textos.FrasesNavegacion
import com.nuvio.tv.balootv.textos.FrasesNovedades
import com.nuvio.tv.balootv.textos.FrasesPaginasMovil
import com.nuvio.tv.balootv.textos.FrasesPistas
import com.nuvio.tv.balootv.textos.FrasesReproductor

/**
 * Los textos en español latino, neutros y de ningún país (`docs/voz.md`, «Español latino»). Cada zona hereda de la
 * castellana y cambia solo lo que allí se dice distinto; la que no tiene nada distinto se queda con la castellana.
 */
open class CatalogoLatino : Catalogo() {
    override fun idioma(): IdiomaAplicacion = IdiomaAplicacion.LATINO

    override val formatos: FrasesFormatos = FrasesFormatosLatino()
    override val ficha: FrasesFicha = FrasesFichaLatino()
    override val generos: FrasesGeneros = FrasesGenerosLatino()
    override val inicio: FrasesInicio = FrasesInicioLatino()
    override val catalogo: FrasesCatalogo = FrasesCatalogoLatino()
    override val navegacion: FrasesNavegacion = FrasesNavegacionLatino()
    override val buscar: FrasesBuscar = FrasesBuscarLatino()
    override val miLista: FrasesMiLista = FrasesMiListaLatino()
    override val historial: FrasesHistorial = FrasesHistorialLatino()
    override val acciones: FrasesAcciones = FrasesAccionesLatino()
    override val carteles: FrasesCarteles = FrasesCartelesLatino()
    override val bienvenida: FrasesBienvenida = FrasesBienvenidaLatino()
    override val novedades: FrasesNovedades = FrasesNovedadesLatino()
    override val fuentes: FrasesFuentes = FrasesFuentesLatino()
    override val pistas: FrasesPistas = FrasesPistasLatino()
    override val errores: FrasesErrores = FrasesErroresLatino()
    override val reproductor: FrasesReproductor = FrasesReproductorLatino()
    override val ajustes: FrasesAjustes = FrasesAjustesLatino()
    override val cuentas: FrasesCuentas = FrasesCuentasLatino()
    override val legales: FrasesLegales = FrasesLegalesLatino()
    override val paginasMovil: FrasesPaginasMovil = FrasesPaginasMovilLatino()
    override val actualizador: FrasesActualizador = FrasesActualizadorLatino()
    override val heredadas: FrasesHeredadas = FrasesHeredadasLatino()
    override val contenidoCastellano: FrasesContenido = FrasesContenidoCastellanoLatino()
    override val contenidoLatino: FrasesContenidoLatino = FrasesContenidoLatinoLatino()
    override val contenidoOriginal: FrasesContenidoOriginal = FrasesContenidoOriginalLatino()
}
