package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido

/** Todos los textos propios de BalooTV en un idioma, por zonas. Este es el castellano. Se usa por medio de [Frases]. */
open class Catalogo {
    /** De qué idioma es. */
    open fun idioma(): IdiomaAplicacion = IdiomaAplicacion.CASTELLANO

    open val tamanos: FrasesTamanos = FrasesTamanos()
    open val formatos: FrasesFormatos = FrasesFormatos()
    open val ficha: FrasesFicha = FrasesFicha()
    open val generos: FrasesGeneros = FrasesGeneros()
    open val inicio: FrasesInicio = FrasesInicio()
    open val catalogo: FrasesCatalogo = FrasesCatalogo()
    open val navegacion: FrasesNavegacion = FrasesNavegacion()
    open val buscar: FrasesBuscar = FrasesBuscar()
    open val miLista: FrasesMiLista = FrasesMiLista()
    open val historial: FrasesHistorial = FrasesHistorial()
    open val acciones: FrasesAcciones = FrasesAcciones()
    open val fuentes: FrasesFuentes = FrasesFuentes()
    open val pistas: FrasesPistas = FrasesPistas()
    open val errores: FrasesErrores = FrasesErrores()
    open val reproductor: FrasesReproductor = FrasesReproductor()
    open val carteles: FrasesCarteles = FrasesCarteles()
    open val ajustes: FrasesAjustes = FrasesAjustes()
    open val cuentas: FrasesCuentas = FrasesCuentas()
    open val legales: FrasesLegales = FrasesLegales()
    open val bienvenida: FrasesBienvenida = FrasesBienvenida()
    open val paginasMovil: FrasesPaginasMovil = FrasesPaginasMovil()
    open val actualizador: FrasesActualizador = FrasesActualizador()
    open val novedades: FrasesNovedades = FrasesNovedades()
    open val heredadas: FrasesHeredadas = FrasesHeredadas()
    open val contenidoCastellano: FrasesContenido = FrasesContenido()
    open val contenidoLatino: FrasesContenidoLatino = FrasesContenidoLatino()

    open val contenidoOriginal: FrasesContenidoOriginal = FrasesContenidoOriginal()

    /** Las frases de este idioma para ver el contenido como diga [contenido]. */
    open fun contenido(contenido: IdiomaContenido): FrasesContenido = when (contenido) {
        IdiomaContenido.CASTELLANO -> contenidoCastellano
        IdiomaContenido.LATINO -> contenidoLatino
        IdiomaContenido.VERSION_ORIGINAL -> contenidoOriginal
    }
}
