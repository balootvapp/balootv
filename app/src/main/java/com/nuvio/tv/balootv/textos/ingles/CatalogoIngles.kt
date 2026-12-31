package com.nuvio.tv.balootv.textos.ingles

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
import com.nuvio.tv.balootv.textos.FrasesTamanos

/**
 * Los textos en inglés de Estados Unidos (`docs/voz.md`, «Inglés»). Cada zona hereda de la castellana y la cambia entera: lo que se
 * quedara sin escribir saldría en castellano.
 */
open class CatalogoIngles : Catalogo() {
    override fun idioma(): IdiomaAplicacion = IdiomaAplicacion.INGLES

    override val tamanos: FrasesTamanos = FrasesTamanosIngles()
    override val formatos: FrasesFormatos = FrasesFormatosIngles()
    override val ficha: FrasesFicha = FrasesFichaIngles()
    override val generos: FrasesGeneros = FrasesGenerosIngles()
    override val inicio: FrasesInicio = FrasesInicioIngles()
    override val catalogo: FrasesCatalogo = FrasesCatalogoIngles()
    override val navegacion: FrasesNavegacion = FrasesNavegacionIngles()
    override val buscar: FrasesBuscar = FrasesBuscarIngles()
    override val miLista: FrasesMiLista = FrasesMiListaIngles()
    override val historial: FrasesHistorial = FrasesHistorialIngles()
    override val acciones: FrasesAcciones = FrasesAccionesIngles()
    override val fuentes: FrasesFuentes = FrasesFuentesIngles()
    override val pistas: FrasesPistas = FrasesPistasIngles()
    override val errores: FrasesErrores = FrasesErroresIngles()
    override val reproductor: FrasesReproductor = FrasesReproductorIngles()
    override val carteles: FrasesCarteles = FrasesCartelesIngles()
    override val ajustes: FrasesAjustes = FrasesAjustesIngles()
    override val cuentas: FrasesCuentas = FrasesCuentasIngles()
    override val legales: FrasesLegales = FrasesLegalesIngles()
    override val bienvenida: FrasesBienvenida = FrasesBienvenidaIngles()
    override val paginasMovil: FrasesPaginasMovil = FrasesPaginasMovilIngles()
    override val actualizador: FrasesActualizador = FrasesActualizadorIngles()
    override val novedades: FrasesNovedades = FrasesNovedadesIngles()
    override val heredadas: FrasesHeredadas = FrasesHeredadasIngles()
    override val contenidoCastellano: FrasesContenido = FrasesContenidoCastellanoIngles()
    override val contenidoLatino: FrasesContenidoLatino = FrasesContenidoLatinoIngles()
    override val contenidoOriginal: FrasesContenidoOriginal = FrasesContenidoOriginalIngles()
}
