package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.catalogo.Fila
import com.nuvio.tv.balootv.catalogo.TipoFila
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra
import com.nuvio.tv.data.local.StreamAutoPlayMode

/**
 * Las filas de la configuración sencilla, en su orden; la penúltima abre la avanzada. Los nombres y el orden son los
 * comunes con Android y Windows (`..\docs\ajustes-comunes.md` de la raíz de BalooTV): no se cambian aquí sin
 * cambiarlos allí.
 */
enum class SeccionAjustes(val simbolo: Simbolo) {
    CUENTA(Simbolo.CUENTA),
    SERVICIOS(Simbolo.SERVICIOS),
    FUENTES(Simbolo.FUENTES),
    REPRODUCCION(Simbolo.REPRODUCCION),
    IDIOMA(Simbolo.IDIOMA),
    CATALOGO(Simbolo.CATALOGO),
    AVANZADA(Simbolo.AVANZADA),
    ACERCA_DE(Simbolo.INFORMACION);

    val titulo: String get() = Frases.ajustes.seccion(this)
    val explicacion: String get() = Frases.ajustes.explicacionSeccion(this)
}

/** Lo que se abre dentro de una sección: un nivel más, con su título y su explicación. */
enum class Subnivel {
    TRAKT, SIMKL, PLATAFORMAS, FILAS_PELICULAS, FILAS_SERIES, CARTELES, NOTAS, MDBLIST, ETIQUETAS, MARCAS, DISENOS,
    NOMBRE_DISENO, RETOCAR, CREDITOS, SIN_SEGUIR;

    val titulo: String get() = Frases.ajustes.subnivel(this)
    val explicacion: String get() = Frases.ajustes.explicacionSubnivel(this)
}

/** Las explicaciones de cada grupo de opciones dentro de una sección, que cambian a la izquierda según el foco. */
object TextosAjustes {
    /** La de cada sección, sin nombrar lo que en versión original no está. */
    fun seccion(s: SeccionAjustes, contenido: IdiomaContenido?): String =
        if (s == SeccionAjustes.AVANZADA && contenido == IdiomaContenido.VERSION_ORIGINAL) Frases.ajustes.avanzadaEnOriginal else s.explicacion
    val AL_PULSAR: String get() = Frases.contenido.alPulsar
    val SUBTITULOS: String get() = Frases.contenido.tamanoDeSubtitulos
    val POSICION: String get() = Frases.ajustes.posicion
    val FUENTES_SUBTITULOS: String get() = Frases.contenido.fuentesDeSubtitulos
    fun idiomaAplicacion(contenido: IdiomaContenido): String =
        if (contenido == IdiomaContenido.VERSION_ORIGINAL) Frases.ajustes.queCambiaLaAplicacionEnOriginal else Frases.ajustes.queCambiaLaAplicacion
    val IDIOMA_CONTENIDO: String get() = Frases.ajustes.queCambiaElContenido
    val TECLADO: String get() = Frases.ajustes.teclado
    val CACHE: String get() = Frases.ajustes.cache
    val ENLACES_APARTADOS: String get() = Frases.contenido.enlacesApartados
    val PRIMEROS_PASOS: String get() = Frases.ajustes.primerosPasos
    val SIN_ESTRENO: String get() = Frases.ajustes.sinEstreno
    val OCULTAR_VISTOS: String get() = Frases.ajustes.ocultarVistos
    val DESCRIPCION: String get() = Frases.ajustes.descripcion
    val LETRA: String get() = Frases.ajustes.letra

    /** Con el texto [letra], la descripción no puede ir más pequeña: se dice por qué faltan opciones. */
    fun descripcion(letra: TamanoLetra): String = Frases.ajustes.descripcionCon(letra)
    val FILAS: String get() = Frases.ajustes.filas
    val RESTABLECER_FILAS: String get() = Frases.ajustes.restablecerFilas
    val ULTIMA_FILA: String get() = Frases.ajustes.ultimaFila
    val ULTIMA_CON_TEMPORADA: String get() = Frases.ajustes.ultimaConTemporada
    val TEMATICA: String get() = Frases.ajustes.tematica

    /** Lo que se lee a la izquierda con el foco en una fila del grupo «Temáticas». */
    fun tematica(f: Fila): String = f.temporada?.let { t ->
        val dia = Frases.formatos.diaYMesLargo
        Frases.ajustes.deTemporada(dia.format(t.desde), dia.format(t.hasta), f.tipo == TipoFila.PELICULA)
    } ?: TEMATICA
    val DIFUMINAR_SIN_VER: String get() = Frases.ajustes.difuminarSinVer
    val SIGUIENTE_AUTOMATICO: String get() = Frases.ajustes.queHaceElSiguienteAutomatico

    /** Lo que se lee a la izquierda con el foco en una opción de «Calidad automática». */
    fun calidad(c: CalidadAutomatica): String = Frases.ajustes.calidad(c)

    /** Lo que se lee a la izquierda con el foco en una opción de «Audio del anime». */
    fun audioAnime(a: AudioDelAnime): String = Frases.ajustes.audioAnime(a)
}

/**
 * Lo que Ajustes necesita saber para pintar sus filas. [estados]: cómo está la cuenta de cada servicio activo; sin
 * entrada o null = aún comprobando.
 */
data class EntradaAjustes(
    /** El nombre en Trakt; "" conectada sin nombre; null sin conectar. */
    val usuarioTrakt: String?,
    /** El nombre en SIMKL; "" vinculada sin nombre; null sin vincular. */
    val usuarioSimkl: String? = null,
    /** Esta compilación lleva la clave de SIMKL. */
    val simklDisponible: Boolean = true,
    /** SIMKL cerró la sesión sola (la renovación ya no valía): hay que vincular otra vez. */
    val simklCaducada: Boolean = false,
    val modo: StreamAutoPlayMode,
    val tamanoSubtitulos: Int,
    val alturaSubtitulos: Int,
    val servicios: Servicios,
    val estados: Map<Servicio, EstadoServicio?>,
    val plataformasActivas: Int,
    /** Las fuentes de enlaces que responden (las de subtítulos van aparte, en [fuentesSubtitulos]). */
    val fuentesEnUso: Int,
    val version: String,
    /** Alguna fuente funciona sin vincular un servicio (`ServicioIncluido`). */
    val servicioIncluido: Boolean = false,
    /** Las fuentes de subtítulos (Configuración avanzada › Fuentes de subtítulos). */
    val fuentesSubtitulos: Int = 1,
    /** Catálogo › «Ocultar películas sin estreno digital» (de fábrica, no). */
    val sinEstrenoDigital: Boolean = false,
    /** Catálogo › «Ocultar lo ya visto» (de fábrica, no). */
    val ocultarVistos: Boolean = false,
    /** Catálogo › «Difuminar los episodios sin ver» (de fábrica, sí). */
    val difuminarSinVer: Boolean = true,
    /** Reproducción › «Siguiente episodio automático» (de fábrica, sí). */
    val siguienteAutomatico: Boolean = true,
    /** Las filas que salen en Películas y en Series (Ajustes › Catálogo). */
    val filasPeliculas: Int = 8,
    val filasSeries: Int = 6,
    val tecladoAndroid: Boolean = false,
    /** Hay una versión nueva para instalar. */
    val versionNueva: Boolean = false,
    /** Ajustes › Configuración avanzada › «Calidad automática». */
    val calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    /** Ajustes › Configuración avanzada › «Audio del anime». */
    val audioAnime: AudioDelAnime = AudioDelAnime.JAPONES,
    /** Ajustes › Idioma: el de la aplicación y el del contenido. */
    val idiomaAplicacion: IdiomaAplicacion = IdiomaAplicacion.CASTELLANO,
    val idiomaContenido: IdiomaContenido = IdiomaContenido.CASTELLANO,
) {
    /** En versión original el anime suena siempre en japonés: ni se elige ni cuenta como cambio. Lo elegido se queda guardado. */
    val conAudioAnime: Boolean get() = idiomaContenido != IdiomaContenido.VERSION_ORIGINAL
}

data class FilaAjuste(val seccion: SeccionAjustes, val valor: String)

/** Una fila de Ajustes › Cuenta: Trakt o SIMKL con cómo está. */
data class FilaCuenta(val subnivel: Subnivel, val valor: String)

/** Una fila de Ajustes, Servicios. [puesto] null: sin clave. */
data class FilaServicio(val servicio: Servicio, val puesto: Int?, val valor: String)

enum class AccionServicio { VINCULAR, CAMBIAR_CLAVE, SUBIR, BAJAR, QUITAR }

/** Tamaños y alturas de subtítulo que ofrece Ajustes (valores de `PlayerSettingsDataStore`). */
enum class TamanoSubtitulos(val valor: Int) {
    PEQUENO(80), MEDIANO(100), GRANDE(130);

    val nombre: String get() = Frases.ajustes.nombreTamano(this)
    val plural: String get() = Frases.ajustes.pluralTamano(this)
}

enum class AlturaSubtitulos(val valor: Int) {
    ABAJO(5), ARRIBA(15);

    val nombre: String get() = Frases.ajustes.altura(this)
}

object ResumenAjustes {

    /** [enCorto]: con el texto «Muy grande», los dos valores que no caben junto a su título se dicen con menos. */
    fun filas(e: EntradaAjustes, enCorto: Boolean = false): List<FilaAjuste> = SeccionAjustes.entries.map { s ->
        FilaAjuste(s, when (s) {
            SeccionAjustes.CUENTA -> cuenta(e)
            SeccionAjustes.SERVICIOS -> resumenServicios(e.servicios, e.estados, e.servicioIncluido)
            SeccionAjustes.FUENTES -> Frases.ajustes.fuentes(e.fuentesEnUso)
            SeccionAjustes.REPRODUCCION ->
                if (enCorto) Frases.ajustes.resumenReproduccionEnCorto(modo(e.modo))
                else Frases.ajustes.resumenReproduccion(modo(e.modo), tamanoPlural(e.tamanoSubtitulos))
            SeccionAjustes.IDIOMA -> Frases.ajustes.resumenIdioma(e.idiomaAplicacion, e.idiomaContenido)
            SeccionAjustes.CATALOGO -> Frases.ajustes.resumenCatalogo(e.plataformasActivas, e.filasPeliculas + e.filasSeries)
            SeccionAjustes.AVANZADA -> avanzada(e, enCorto)
            SeccionAjustes.ACERCA_DE -> if (e.versionNueva) Frases.ajustes.versionNuevaDisponible else Frases.ajustes.versionInstalada(e.version)
        })
    }

    /**
     * La fila «Configuración avanzada»: siempre cuántas fuentes de subtítulos hay y, si algo no está de fábrica, cuántos
     * cambios (la fila no crece para decir lo de siempre). Solo cuántos y no cuáles: junto al título largo de la fila
     * caben unas 35 letras (medido en BalooTV28) y un solo cambio nombrado ya se cortaba.
     */
    fun avanzada(e: EntradaAjustes, enCorto: Boolean = false): String {
        val cambios = listOf(
            arriba(e.alturaSubtitulos),
            e.calidad == CalidadAutomatica.MAXIMA,
            e.conAudioAnime && e.audioAnime == AudioDelAnime.CASTELLANO,
            e.sinEstrenoDigital,
            e.ocultarVistos,
            !e.difuminarSinVer,
            !e.siguienteAutomatico,
            e.tecladoAndroid,
        ).count { it }
        return if (enCorto) Frases.ajustes.resumenAvanzadaEnCorto(cambios) else Frases.ajustes.resumenAvanzada(e.fuentesSubtitulos, cambios)
    }

    /** «1 fuente», «3 fuentes»: el valor de la fila «Fuentes de subtítulos». */
    fun fuentesSubtitulos(n: Int): String = Frases.ajustes.fuentes(n)

    /** Cuántas filas salen en una pestaña: el valor de «Filas de Películas» y «Filas de Series». */
    fun filasVisibles(n: Int): String = Frases.ajustes.filasVisibles(n)

    /** Cuántos enlaces hay apartados a mano: el valor de «Restablecer enlaces descartados». */
    fun enlacesApartados(n: Int): String = Frases.ajustes.enlacesApartados(n)

    /** La cuenta en uso: «Trakt · usuario», «SIMKL · usuario», «Vuelve a vincular» si SIMKL caducó, o «Sin cuenta». */
    fun cuenta(e: EntradaAjustes): String = when {
        e.usuarioTrakt != null -> if (e.usuarioTrakt.isBlank()) "Trakt" else "Trakt · ${e.usuarioTrakt}"
        e.usuarioSimkl != null -> if (e.usuarioSimkl.isBlank()) "SIMKL" else "SIMKL · ${e.usuarioSimkl}"
        e.simklCaducada -> Frases.ajustes.vuelveAVincular
        else -> Frases.ajustes.sinCuenta
    }

    /** Las dos filas de Cuenta, Trakt y SIMKL, con el nombre de la conectada o por qué no lo está. */
    fun filasCuenta(e: EntradaAjustes): List<FilaCuenta> = listOf(
        FilaCuenta(Subnivel.TRAKT, e.usuarioTrakt?.ifBlank { Frases.ajustes.cuentaVinculada } ?: Frases.ajustes.sinVincular),
        FilaCuenta(Subnivel.SIMKL, when {
            e.usuarioSimkl != null -> e.usuarioSimkl.ifBlank { Frases.ajustes.cuentaVinculada }
            !e.simklDisponible -> Frases.ajustes.noDisponible
            e.simklCaducada -> Frases.ajustes.vuelveAVincular
            else -> Frases.ajustes.sinVincular
        }),
    )

    /**
     * La fila Servicios: con uno, su nombre y su estado («TorBox · Funcionando»); con varios, el orden («TorBox, luego
     * Premiumize») y, si alguno no funciona, el primero que falla. Sin ninguno, si las fuentes ya lo llevan ([incluido]).
     */
    fun resumenServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>, incluido: Boolean = false): String {
        val unico = servicios.activos.singleOrNull()?.servicio
        return when {
            !servicios.hayAlguno -> if (incluido) Frases.ajustes.incluidoEnTusFuentes else Frases.ajustes.sinVincular
            unico != null -> "${unico.nombre} · ${estado(estados[unico])}"
            else -> servicios.resumen() + servicios.orden
                .firstOrNull { estados[it] != null && estados[it] != EstadoServicio.Funciona }
                ?.let { Frases.ajustes.servicioQueFalla(it.nombre, estado(estados[it])) }.orEmpty()
        }
    }

    /** Cómo está la cuenta, en palabras; null = comprobando. */
    fun estado(e: EstadoServicio?): String = Frases.ajustes.estado(e)

    /**
     * Las filas de Ajustes, Servicios: los activos en su orden y después los demás. [FilaServicio.valor]: el puesto y
     * el estado («1.º · Funcionando»), o «Sin vincular».
     */
    fun filasServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>): List<FilaServicio> =
        servicios.orden.mapIndexed { i, s -> FilaServicio(s, i + 1, Frases.ajustes.puestoYEstado(i + 1, estado(estados[s]))) } +
            Servicio.entries.filterNot(servicios::activo).map { FilaServicio(it, null, Frases.ajustes.sinVincular) }

    /** Lo que se puede hacer con [s]: vincularlo si no tiene clave; si la tiene, cambiarla, moverlo y quitarlo. */
    fun acciones(s: Servicio, servicios: Servicios): List<AccionServicio> {
        val i = servicios.orden.indexOf(s)
        if (i < 0) return listOf(AccionServicio.VINCULAR)
        return listOfNotNull(
            AccionServicio.CAMBIAR_CLAVE,
            AccionServicio.SUBIR.takeIf { i > 0 },
            AccionServicio.BAJAR.takeIf { i < servicios.orden.lastIndex },
            AccionServicio.QUITAR,
        )
    }

    /** Lo que se ve junto a cada servicio al elegir: el que está en uso, o cómo se vincula. */
    fun comoSeVincula(s: Servicio, enUso: Servicio?): String = when {
        s == enUso -> Frases.ajustes.enUsoCambiarCuenta
        s == Servicio.TORBOX -> Frases.ajustes.conUnCodigo
        else -> Frases.ajustes.conTuClave
    }

    /** Lo que hace al pulsar Reproducir, en la palabra de su opción. */
    fun modo(m: StreamAutoPlayMode): String = if (m == StreamAutoPlayMode.MANUAL) Frases.ajustes.modoPreguntar else Frases.ajustes.modoAutomatico

    /** La altura guardada es «más arriba» desde cualquier valor por encima de «abajo». */
    fun arriba(altura: Int): Boolean = altura > AlturaSubtitulos.ABAJO.valor

    private fun tamanoPlural(v: Int) = TamanoSubtitulos.entries.firstOrNull { it.valor == v }?.plural ?: Frases.ajustes.tamanoEnPorcentaje(v)
}
