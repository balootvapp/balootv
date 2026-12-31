package com.nuvio.tv.balootv.carteles

import androidx.compose.runtime.Immutable
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.nota.Premio
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.domain.model.InsigniaPlataforma
import com.nuvio.tv.domain.model.MetaPreview
import java.time.LocalDate

/** Lo que enseña el cartel de ejemplo de Ajustes, según la fila enfocada. */
enum class EjemploCartel { SIN_EMPEZAR, LETRA, GENERO_LARGO, A_MEDIAS, VISTO, EN_MI_LISTA, NOVEDAD, PREMIO, POR_SALIR }

/** Un título de muestra con lo que su cartel puede llevar. [nota]: la de IMDb (sin ella, vale la de TMDB de la [ficha], como en cualquier cartel). [webs]: las de «Tus webs». */
@Immutable
data class TituloDeEjemplo(
    val item: MetaPreview, val ficha: FichaCartel, val nota: Float?, val plataforma: InsigniaPlataforma?, val webs: Map<WebNota, Float> = emptyMap(),
    /** El que ha ganado de verdad; en el ejemplo solo sale con el foco en «Premios». */
    val premio: Premio? = null,
) {
    val serie: Boolean get() = item.apiType == "series" || item.apiType == "tv"

    /** Si en él se nota cualquier opción: cartel original y con logotipo, género, año y nota. La plataforma suma, pero no se exige. */
    val sirve: Boolean
        get() = item.poster != null && ficha.limpio != null && ficha.logo != null && ficha.genero != null && ficha.ano != null && (nota ?: ficha.nota) != null

    /** Si su género es de los cortos: con uno largo la línea llena el cartel y la letra ya no puede crecer. */
    val generoCorto: Boolean get() = ficha.genero != null && GenerosCartel.texto(ficha.genero, GeneroEnCartel.ENTERO)!!.length <= GENERO_CORTO

    /** Si su género cambia al abreviarlo. */
    val generoLargo: Boolean
        get() = ficha.genero != null && GenerosCartel.texto(ficha.genero, GeneroEnCartel.ABREVIADO) != GenerosCartel.texto(ficha.genero, GeneroEnCartel.ENTERO)

    /** Por dónde se enseña que va, si [caso] es un título a medias. */
    fun avance(caso: EjemploCartel): Avance? =
        if (caso == EjemploCartel.A_MEDIAS) Avance(.4f, if (serie) Escrito { Frases.carteles.ejemploEpisodio } else null) else null

    /** Su ficha, como si acabara de salir o estuviera por salir si [caso] es una etiqueta; si no, sin fechas, para que no lleve ninguna. */
    fun fichaDe(caso: EjemploCartel, hoy: LocalDate = LocalDate.now()): FichaCartel {
        val dia = when (caso) { EjemploCartel.NOVEDAD -> hoy.minusDays(3); EjemploCartel.POR_SALIR -> hoy.plusDays(30); else -> null }?.toString()
        return ficha.copy(estreno = dia, enCasa = dia, temporadas = emptyList(), conFechas = true)
    }

    fun premioDe(caso: EjemploCartel): Premio? = premio.takeIf { caso == EjemploCartel.PREMIO }

    private companion object {
        const val GENERO_CORTO = 6
    }
}

/** Qué título enseña cada caso. El mismo en todos los que se pueda, para que al pasar de fila solo cambie lo que se toca. */
@Immutable
class EjemplosCarteles private constructor(
    private val principal: TituloDeEjemplo,
    private val otros: Map<EjemploCartel, TituloDeEjemplo>,
) {
    fun de(caso: EjemploCartel): TituloDeEjemplo = otros[caso] ?: principal

    companion object {
        /**
         * Los mejores de [titulos], que vienen en el orden de la muestra ([TitulosDeMuestra]). Mandan los que tienen plataforma, y
         * entre iguales, el primero. Null si no sirve ninguno: entonces la vista previa deja su hueco, nunca un título inventado.
         */
        fun elegir(titulos: List<TituloDeEjemplo>): EjemplosCarteles? {
            val buenos = titulos.filter { it.sirve }.sortedBy { it.plataforma == null }
            val principal = buenos.firstOrNull() ?: return null
            return EjemplosCarteles(
                principal,
                buildMap {
                    if (!principal.generoCorto) buenos.firstOrNull { it.generoCorto }?.let { put(EjemploCartel.LETRA, it) }
                    // «Abreviado» solo se nota con un género de los largos.
                    if (!principal.generoLargo) buenos.firstOrNull { it.generoLargo }?.let { put(EjemploCartel.GENERO_LARGO, it) }
                    // En una serie a medias, el año deja su sitio al episodio.
                    if (!principal.serie) buenos.firstOrNull { it.serie }?.let { put(EjemploCartel.A_MEDIAS, it) }
                    // Uno que lo haya ganado de verdad. Si no ha llegado ninguno, el caso sale sin etiqueta: no se le pone a quien no lo tiene.
                    if (principal.premio == null) buenos.firstOrNull { it.premio != null }?.let { put(EjemploCartel.PREMIO, it) }
                },
            )
        }
    }
}

/** Lo que se lee a la izquierda en la pantalla Carteles, según la fila enfocada. */
object TextosCarteles {
    val CARTELES: String get() = Frases.carteles.comoSeVen
    val TAMANO: String get() = Frases.carteles.tamano
    val LETRA: String get() = Frases.carteles.letra
    val GENERO: String get() = Frases.carteles.genero
    val ANO: String get() = Frases.carteles.ano
    val NOTAS: String get() = Frases.carteles.notas
    val ESCALA: String get() = Frases.carteles.escala
    val ETIQUETAS: String get() = Frases.carteles.etiquetas
    val NOVEDADES: String get() = Frases.carteles.novedades
    val PREMIOS: String get() = Frases.carteles.premios
    val POR_SALIR: String get() = Frases.carteles.porSalir
    val MAS_WEBS: String get() = Frases.carteles.masWebs
    val CLAVE: String get() = Frases.carteles.clave
    val CAMBIAR_CLAVE: String get() = Frases.carteles.cambiarClave
    val QUITAR_CLAVE: String get() = Frases.carteles.quitarClave

    fun nota(n: NotaEnCartel): String = Frases.carteles.explicaNota(n)

    fun sitioNotas(s: SitioNota): String = Frases.carteles.explicaSitio(s)

    fun formaNotas(o: OpcionesCarteles): String = Frases.carteles.cabenPorCartel(o.maximoNotas, sinCrecer(o))

    /** Con cuatro notas abajo en píldoras o en pestaña la fila ya va llena. */
    private fun sinCrecer(o: OpcionesCarteles) =
        o.aspecto.nota == NotaEnCartel.CADA && o.sitioNota == SitioNota.ABAJO && o.estilo != EstiloCartel.ENTRADA && (o.formaNotas == FormaNotas.PILDORAS || o.formaNotas == FormaNotas.PESTANA)

    fun letra(o: OpcionesCarteles): String = if (sinCrecer(o)) Frases.carteles.letraSinCrecer else LETRA

    /** Con el foco en una de «Tus webs». */
    fun web(o: OpcionesCarteles, w: WebNota, conClave: Boolean): String = when {
        w.conClave && !conClave -> Frases.carteles.webConClave
        o.aspecto.nota == NotaEnCartel.MEDIA -> Frases.carteles.webEnLaMedia
        o.aspecto.nota == NotaEnCartel.CADA -> Frases.carteles.webEnCadaUna(o.maximoNotas)
        else -> Frases.carteles.webSinUsar
    }

    /** Cómo va la clave, si algo falla. */
    fun estadoMdblist(e: EstadoMdblist): String? = Frases.carteles.estadoMdblist(e)
    val MARCAS: String get() = Frases.carteles.marcas
    val PLATAFORMA: String get() = Frases.carteles.plataforma
    val POR_DONDE_VAS: String get() = Frases.carteles.porDondeVas
    val MI_LISTA: String get() = Frases.carteles.miLista
    val VISTO: String get() = Frases.carteles.visto
    val RESTABLECER: String get() = Frases.carteles.restablecer
    val DISENOS: String get() = Frases.carteles.disenos
    val RETOCAR: String get() = Frases.carteles.retocar
    val NOMBRE: String get() = Frases.carteles.nombre
    val SIN_GUARDAR: String get() = Frases.carteles.sinGuardar
    val GUARDAR_CAMBIOS: String get() = Frases.carteles.guardarCambios
    val BORRAR: String get() = Frases.carteles.borrar
    val GUARDAR_NUEVO: String get() = Frases.carteles.guardarNuevo
    val FONDO: String get() = Frases.carteles.fondo
    val TIPO_LETRA: String get() = Frases.carteles.tipoLetra
    val ACABADO: String get() = Frases.carteles.acabado

    fun forma(o: OpcionesCarteles): String =
        if (ReglaCarteles.formas(o).size < FormaCartel.entries.size) Frases.carteles.formaConNotasAbajo
        else Frases.carteles.formaDeLosDatos

    fun color(o: OpcionesCarteles): String =
        if (o.estilo == EstiloCartel.ENTRADA) Frases.carteles.colorDeLaEntrada else Frases.carteles.colorDeLasPestanas

    fun restablecerEstilo(o: OpcionesCarteles): String = Frases.carteles.restablecerEstilo(o.estilo)

    /** Lo que se lee con el foco en un diseño guardado. */
    fun diseno(d: DisenoCartel, g: CartelesGuardados): String = when {
        d.id != g.activo -> Frases.carteles.disenoPorUsar(d.opciones.resumenEstilo)
        g.conCambios -> Frases.carteles.disenoConCambios
        else -> Frases.carteles.disenoEnUso(d.opciones.resumenEstilo)
    }

    fun cartel(o: OpcionesCarteles): String =
        if (o.arte == ArteCartel.ORIGINAL && o.escrito) Frases.carteles.originalTapado
        else Frases.carteles.originalOLogotipo
}
