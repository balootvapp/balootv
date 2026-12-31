package com.nuvio.tv.balootv.textos

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.textos.ingles.CatalogoIngles
import com.nuvio.tv.balootv.textos.latino.CatalogoLatino

/**
 * La puerta a los textos propios: `Frases.zona.frase`. El [Catalogo] en uso es estado de Compose, así que lo que se pinta
 * cambia al momento; el motor, los `enum` y los avisos lo leen igual, sin contexto.
 *
 * Cómo se escribe una zona:
 * - La clase es `open` y sus miembros también: otro idioma hereda y cambia solo lo suyo.
 * - Un texto fijo es `open val … : String get() = "…"`. Así no se carga nada al arrancar.
 * - Con datos, plurales o fechas es una función que devuelve la frase entera. Fuera del catálogo no se unen trozos que
 *   otro idioma ordenaría de otra forma.
 * - El texto de un `enum` es una función con un `when` que lo cubre entero, y el `enum` lo pide cada vez
 *   (`val nombre: String get() = Frases.…`), sin guardárselo.
 * - Aquí no se usa `Context`, `Log` ni recursos.
 */
object Frases {
    private val castellano = Catalogo()

    /** Solo se crea si se usa. */
    private val latinoSiSeUsa: Lazy<Catalogo> = lazy { CatalogoLatino() }
    private val latino: Catalogo by latinoSiSeUsa
    private val inglesSiSeUsa: Lazy<Catalogo> = lazy { CatalogoIngles() }
    private val ingles: Catalogo by inglesSiSeUsa
    private var enUso: Catalogo by mutableStateOf(castellano)
    private var contenidoEnUso: IdiomaContenido by mutableStateOf(IdiomaContenido.CASTELLANO)
    private var regionEnUso: RegionContenido by mutableStateOf(RegionContenido.CASTELLANO)

    val tamanos: FrasesTamanos get() = enUso.tamanos
    val formatos: FrasesFormatos get() = enUso.formatos
    val ficha: FrasesFicha get() = enUso.ficha
    val generos: FrasesGeneros get() = enUso.generos
    val inicio: FrasesInicio get() = enUso.inicio
    val catalogo: FrasesCatalogo get() = enUso.catalogo
    val navegacion: FrasesNavegacion get() = enUso.navegacion
    val buscar: FrasesBuscar get() = enUso.buscar
    val miLista: FrasesMiLista get() = enUso.miLista
    val historial: FrasesHistorial get() = enUso.historial
    val acciones: FrasesAcciones get() = enUso.acciones
    val fuentes: FrasesFuentes get() = enUso.fuentes
    val pistas: FrasesPistas get() = enUso.pistas
    val errores: FrasesErrores get() = enUso.errores
    val reproductor: FrasesReproductor get() = enUso.reproductor
    val carteles: FrasesCarteles get() = enUso.carteles
    val ajustes: FrasesAjustes get() = enUso.ajustes
    val cuentas: FrasesCuentas get() = enUso.cuentas
    val legales: FrasesLegales get() = enUso.legales
    val bienvenida: FrasesBienvenida get() = enUso.bienvenida
    val paginasMovil: FrasesPaginasMovil get() = enUso.paginasMovil
    val actualizador: FrasesActualizador get() = enUso.actualizador
    val novedades: FrasesNovedades get() = enUso.novedades
    val heredadas: FrasesHeredadas get() = enUso.heredadas

    /** El idioma de la aplicación en uso. Como el catálogo, es estado de Compose: lo que se arma con frases se rehace con él. */
    val idioma: IdiomaAplicacion get() = enUso.idioma()

    /** El del contenido, el mismo que `PreferenciasAparato.contenido`, para lo que se pinta: también es estado de Compose. */
    val idiomaContenido: IdiomaContenido get() = contenidoEnUso

    /** De dónde salen los datos, la misma que `PreferenciasAparato.region`, para lo que se pinta. */
    val region: RegionContenido get() = regionEnUso

    /** Lo que depende además de cómo se quiere ver el contenido. */
    val contenido: FrasesContenido get() = enUso.contenido(contenidoEnUso)

    /** Las de otro [contenido] que el del ajuste, para lo que lo recibe como dato. */
    fun contenido(contenido: IdiomaContenido): FrasesContenido = enUso.contenido(contenido)

    /** El de ahora y los que ya se han usado: para reconocer una frase puesta antes de cambiar de idioma. */
    internal val usados: List<Catalogo>
        get() = (listOf(enUso, castellano) + listOf(latinoSiSeUsa, inglesSiSeUsa).filter { it.isInitialized() }.map { it.value }).distinct()

    /**
     * Crea este objeto. Se llama desde el hilo principal antes que nada, porque su estado es de Compose y no se puede leer desde una
     * foto (`snapshotFlow`, una composición) hecha antes de crearlo. Si lo creara el primero que lo lee, otro hilo que mirara a la
     * vez cerraría la app al abrirla. Escribe algo para que la compilación de la release no lo quite por vacío.
     */
    fun preparar() {
        contenidoEnUso = IdiomaContenido.CASTELLANO
    }

    fun fijar(idioma: IdiomaAplicacion) {
        enUso = when (idioma) {
            IdiomaAplicacion.CASTELLANO -> castellano
            IdiomaAplicacion.LATINO -> latino
            IdiomaAplicacion.INGLES -> ingles
        }
    }

    /** Solo lo llama `PreferenciasAparato.fijarContenido`, por donde entra el ajuste. */
    internal fun fijarContenido(contenido: IdiomaContenido, region: RegionContenido) {
        contenidoEnUso = contenido
        regionEnUso = region
    }

    /** Solo para las pruebas: pone [otro] catálogo y devuelve el que había, para dejarlo como estaba. */
    internal fun poner(otro: Catalogo): Catalogo = enUso.also { enUso = otro }
}
