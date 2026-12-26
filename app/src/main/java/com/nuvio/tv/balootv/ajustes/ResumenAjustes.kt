package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.catalogo.Fila
import com.nuvio.tv.balootv.catalogo.TipoFila
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra
import com.nuvio.tv.data.local.StreamAutoPlayMode
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Las filas de la configuración sencilla, en su orden; la penúltima abre la avanzada. Los nombres y el orden son los
 * comunes con Android y Windows (`..\docs\ajustes-comunes.md` de la raíz de BalooTV): no se cambian aquí sin
 * cambiarlos allí.
 */
enum class SeccionAjustes(val titulo: String, val simbolo: Simbolo, val explicacion: String) {
    CUENTA(
        "Cuenta", Simbolo.CUENTA,
        "Trakt o SIMKL sincronizan Seguir viendo, lo visto y tu lista con otros dispositivos. Es opcional y solo se usa una cuenta a la vez; sin ella, todo se guarda en este dispositivo.",
    ),
    SERVICIOS(
        "Servicios", Simbolo.SERVICIOS,
        "Los servicios que reproducen los enlaces (TorBox, Real-Debrid, Premiumize o AllDebrid); con varios vinculados se usa el primero y, si falla o no tiene el título, el siguiente. No hace falta vincular ninguno si la dirección de tus fuentes ya incluye tu servicio.",
    ),
    FUENTES(
        "Fuentes", Simbolo.FUENTES,
        "De dónde se obtienen los enlaces. Se añaden desde el móvil o con el mando. Las de subtítulos están en Configuración avanzada.",
    ),
    REPRODUCCION(
        "Reproducción", Simbolo.REPRODUCCION,
        "Qué ocurre al pulsar Reproducir y el tamaño de los subtítulos.",
    ),
    CATALOGO(
        "Catálogo", Simbolo.CATALOGO,
        "Las plataformas, los carteles, el tamaño del texto y las filas de Películas y Series.",
    ),
    AVANZADA(
        "Configuración avanzada", Simbolo.AVANZADA,
        "Fuentes de subtítulos, calidad, audio del anime, teclado y mantenimiento. Los valores por defecto sirven para la mayoría.",
    ),
    ACERCA_DE("Acerca de", Simbolo.INFORMACION, "La versión instalada, las actualizaciones y los créditos."),
}

/** Lo que se abre dentro de una sección: un nivel más, con su título y su explicación. */
enum class Subnivel(val titulo: String, val explicacion: String) {
    TRAKT("Trakt", "Se vincula con un código desde el móvil. Los datos guardados en este dispositivo se conservan al vincular o desvincular."),
    SIMKL("SIMKL", "Alternativa a Trakt. Se vincula con un código desde el móvil y los datos guardados en este dispositivo se conservan."),
    PLATAFORMAS("Plataformas", "Las que aparecen como filtro en Películas y Series, y su orden. Siempre queda al menos una."),
    FILAS_PELICULAS("Filas de Películas", TextosAjustes.FILAS),
    FILAS_SERIES("Filas de Series", TextosAjustes.FILAS),
    CARTELES("Carteles", com.nuvio.tv.balootv.carteles.TextosCarteles.CARTELES),
    NOTAS("Notas", com.nuvio.tv.balootv.carteles.TextosCarteles.NOTAS),
    MDBLIST("Clave de MDBList", com.nuvio.tv.balootv.carteles.TextosCarteles.MAS_WEBS),
    ETIQUETAS("Etiquetas", com.nuvio.tv.balootv.carteles.TextosCarteles.ETIQUETAS),
    MARCAS("Marcas", com.nuvio.tv.balootv.carteles.TextosCarteles.MARCAS),
    DISENOS("Tus diseños", com.nuvio.tv.balootv.carteles.TextosCarteles.DISENOS),
    NOMBRE_DISENO("Cambiar el nombre", com.nuvio.tv.balootv.carteles.TextosCarteles.NOMBRE),
    RETOCAR("Retocar el estilo", com.nuvio.tv.balootv.carteles.TextosCarteles.RETOCAR),
    CREDITOS("Créditos y licencias", "BalooTV es software libre. Aquí están su licencia y los avisos de los servicios que aportan datos."),
}

/** Las explicaciones de cada grupo de opciones dentro de una sección, que cambian a la izquierda según el foco. */
object TextosAjustes {
    const val AL_PULSAR = "Automático reproduce el mejor enlace en castellano y, si falla, el siguiente. Preguntar siempre muestra los enlaces para elegir."
    const val SUBTITULOS = "Tamaño de la letra de los subtítulos, que siempre son en castellano."
    const val POSICION = "Altura de los subtítulos en la pantalla. Más arriba evita que queden ocultos si algo tapa la parte inferior."
    const val FUENTES_SUBTITULOS = "De dónde se obtienen los subtítulos cuando el vídeo no los incluye en castellano. BalooTV incluye una fuente y se pueden añadir otras."
    const val TECLADO = "El de BalooTV se usa con el mando, sugiere títulos y permite dictar si hay micrófono. El de Android es el del sistema."
    const val CACHE = "Borra los carteles y las fichas guardados en este dispositivo, que se descargan de nuevo al verlos. Lo visto, tu lista y los ajustes se conservan."
    const val ENLACES_APARTADOS = "Vuelve a mostrar los que descartaste con «No es este título» o «No está en castellano». Los descartados automáticamente o en versiones anteriores siguen ocultos."
    const val PRIMEROS_PASOS = "Repasa desde el principio el servicio, la cuenta y las fuentes."
    const val SIN_ESTRENO = "Oculta en Películas los títulos que solo están en cines."
    const val OCULTAR_VISTOS = "Las películas vistas y las series terminadas no aparecen en Películas, Series y Anime. Buscar y Mi lista no cambian."
    const val DESCRIPCION = "Tamaño de la letra de la descripción en la ficha y en la parte superior de Inicio, Películas y Series."
    const val LETRA = "Tamaño de la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los carteles y la descripción tienen su propio ajuste."

    /** Con el texto [letra], la descripción no puede ir más pequeña: se dice por qué faltan opciones. */
    fun descripcion(letra: TamanoLetra): String = when (letra) {
        TamanoLetra.NORMAL -> DESCRIPCION
        else -> "$DESCRIPCION Con el texto en ${letra.nombre}, no puede ser menor."
    }
    const val FILAS = "Qué filas aparecen y en qué orden. Pulsa una fila para mostrarla u ocultarla, y los botones de su derecha para cambiarla de sitio."
    const val RESTABLECER_FILAS = "Vuelve al orden y a las filas por defecto."
    const val ULTIMA_FILA = "Tiene que quedar al menos una fila"
    const val ULTIMA_CON_TEMPORADA = "Tiene que quedar al menos una fila que no sea de temporada"
    const val TEMATICA = "Pulsa para mostrar u ocultar la fila. Al mostrarla aparece también en la lista superior, donde se cambia de sitio."

    private val DIA = DateTimeFormatter.ofPattern("d 'de' MMMM", Locale.forLanguageTag("es-ES"))

    /** Lo que se lee a la izquierda con el foco en una fila del grupo «Temáticas». */
    fun tematica(f: Fila): String = f.temporada?.let { t ->
        "Aparece del ${DIA.format(t.desde)} al ${DIA.format(t.hasta)}${if (f.tipo == TipoFila.PELICULA) ", también en Inicio" else ""}. Pulsa para mostrarla u ocultarla."
    } ?: TEMATICA
    const val DIFUMINAR_SIN_VER = "Difumina la imagen de los episodios que no has visto para evitar spoilers."

    /** Lo que se lee a la izquierda con el foco en una opción de «Calidad automática». */
    fun calidad(c: CalidadAutomatica): String = "Qué calidad se elige al reproducir. ${c.nombre}: ${c.ayuda.replaceFirstChar { it.lowercase() }}."

    /** Lo que se lee a la izquierda con el foco en una opción de «Audio del anime». */
    fun audioAnime(a: AudioDelAnime): String = "Idioma del anime al pulsar Reproducir. ${a.nombre}: ${a.ayuda.replaceFirstChar { it.lowercase() }}."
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
)

data class FilaAjuste(val seccion: SeccionAjustes, val valor: String)

/** Una fila de Ajustes › Cuenta: Trakt o SIMKL con cómo está. */
data class FilaCuenta(val subnivel: Subnivel, val valor: String)

/** Una fila de Ajustes, Servicios. [puesto] null: sin clave. */
data class FilaServicio(val servicio: Servicio, val puesto: Int?, val valor: String)

enum class AccionServicio { VINCULAR, CAMBIAR_CLAVE, SUBIR, BAJAR, QUITAR }

/** Tamaños y alturas de subtítulo que ofrece Ajustes (valores de `PlayerSettingsDataStore`). */
enum class TamanoSubtitulos(val nombre: String, val plural: String, val valor: Int) {
    PEQUENO("Pequeño", "pequeños", 80), MEDIANO("Mediano", "medianos", 100), GRANDE("Grande", "grandes", 130)
}

enum class AlturaSubtitulos(val nombre: String, val valor: Int) { ABAJO("abajo", 5), ARRIBA("más arriba", 15) }

object ResumenAjustes {

    fun filas(e: EntradaAjustes): List<FilaAjuste> = SeccionAjustes.entries.map { s ->
        FilaAjuste(s, when (s) {
            SeccionAjustes.CUENTA -> cuenta(e)
            SeccionAjustes.SERVICIOS -> resumenServicios(e.servicios, e.estados, e.servicioIncluido)
            SeccionAjustes.FUENTES -> when (e.fuentesEnUso) { 0 -> "Ninguna"; 1 -> "1 fuente"; else -> "${e.fuentesEnUso} fuentes" }
            SeccionAjustes.REPRODUCCION -> "${modo(e.modo)} · subtítulos ${tamanoPlural(e.tamanoSubtitulos)}"
            SeccionAjustes.CATALOGO ->
                "${cuantos(e.plataformasActivas, "plataforma", "plataformas")} · ${cuantos(e.filasPeliculas + e.filasSeries, "fila", "filas")}".replaceFirstChar { it.uppercase() }
            SeccionAjustes.AVANZADA -> avanzada(e)
            SeccionAjustes.ACERCA_DE -> if (e.versionNueva) "Versión nueva disponible" else "BalooTV ${e.version}"
        })
    }

    /**
     * La fila «Configuración avanzada»: siempre cuántas fuentes de subtítulos hay y, si algo no está de fábrica, cuántos
     * cambios (la fila no crece para decir lo de siempre). Solo cuántos y no cuáles: junto al título largo de la fila
     * caben unas 35 letras (medido en BalooTV28) y un solo cambio nombrado ya se cortaba.
     */
    fun avanzada(e: EntradaAjustes): String {
        val cambios = listOf(
            arriba(e.alturaSubtitulos),
            e.calidad == CalidadAutomatica.MAXIMA,
            e.audioAnime == AudioDelAnime.CASTELLANO,
            e.sinEstrenoDigital,
            e.ocultarVistos,
            !e.difuminarSinVer,
            e.tecladoAndroid,
        ).count { it }
        val subtitulos = cuantos(e.fuentesSubtitulos, "fuente de subtítulos", "fuentes de subtítulos").replaceFirstChar { it.uppercase() }
        return when (cambios) {
            0 -> subtitulos
            1 -> "$subtitulos · 1 cambio"
            else -> "$subtitulos · $cambios cambios"
        }
    }

    /** «1 fuente», «3 fuentes»: el valor de la fila «Fuentes de subtítulos». */
    fun fuentesSubtitulos(n: Int): String = when (n) { 0 -> "Ninguna"; 1 -> "1 fuente"; else -> "$n fuentes" }

    /** Cuántas filas salen en una pestaña: el valor de «Filas de Películas» y «Filas de Series». */
    fun filasVisibles(n: Int): String = if (n == 1) "1 fila" else "$n filas"

    /** Cuántos enlaces hay apartados a mano: el valor de «Restablecer enlaces descartados». */
    fun enlacesApartados(n: Int): String = when (n) { 0 -> "Ninguno"; 1 -> "1 enlace"; else -> "$n enlaces" }

    /** La cuenta en uso: «Trakt · usuario», «SIMKL · usuario», «Vuelve a vincular» si SIMKL caducó, o «Sin cuenta». */
    fun cuenta(e: EntradaAjustes): String = when {
        e.usuarioTrakt != null -> if (e.usuarioTrakt.isBlank()) "Trakt" else "Trakt · ${e.usuarioTrakt}"
        e.usuarioSimkl != null -> if (e.usuarioSimkl.isBlank()) "SIMKL" else "SIMKL · ${e.usuarioSimkl}"
        e.simklCaducada -> "Vuelve a vincular"
        else -> "Sin cuenta"
    }

    /** Las dos filas de Cuenta, Trakt y SIMKL, con el nombre de la conectada o por qué no lo está. */
    fun filasCuenta(e: EntradaAjustes): List<FilaCuenta> = listOf(
        FilaCuenta(Subnivel.TRAKT, e.usuarioTrakt?.ifBlank { "Vinculada" } ?: "Sin vincular"),
        FilaCuenta(Subnivel.SIMKL, when {
            e.usuarioSimkl != null -> e.usuarioSimkl.ifBlank { "Vinculada" }
            !e.simklDisponible -> "No disponible"
            e.simklCaducada -> "Vuelve a vincular"
            else -> "Sin vincular"
        }),
    )

    /**
     * La fila Servicios: con uno, su nombre y su estado («TorBox · Funcionando»); con varios, el orden («TorBox, luego
     * Premiumize») y, si alguno no funciona, el primero que falla. Sin ninguno, si las fuentes ya lo llevan ([incluido]).
     */
    fun resumenServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>, incluido: Boolean = false): String {
        val unico = servicios.activos.singleOrNull()?.servicio
        return when {
            !servicios.hayAlguno -> if (incluido) "Incluido en tus fuentes" else "Sin vincular"
            unico != null -> "${unico.nombre} · ${estado(estados[unico])}"
            else -> servicios.resumen() + servicios.orden
                .firstOrNull { estados[it] != null && estados[it] != EstadoServicio.Funciona }
                ?.let { " · ${it.nombre}: ${estado(estados[it]).lowercase()}" }.orEmpty()
        }
    }

    /** Cómo está la cuenta, en palabras; null = comprobando. */
    fun estado(e: EstadoServicio?): String = when (e) {
        EstadoServicio.Funciona -> "Funcionando"
        EstadoServicio.SinConexion -> "Sin conexión"
        EstadoServicio.Caducada -> "Caducada"
        EstadoServicio.ClaveMala -> "Clave no válida"
        EstadoServicio.Bloqueada -> "Bloqueada"
        null -> "Comprobando…"
    }

    /**
     * Las filas de Ajustes, Servicios: los activos en su orden y después los demás. [FilaServicio.valor]: el puesto y
     * el estado («1.º · Funcionando»), o «Sin vincular».
     */
    fun filasServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>): List<FilaServicio> =
        servicios.orden.mapIndexed { i, s -> FilaServicio(s, i + 1, "${i + 1}.º · ${estado(estados[s])}") } +
            Servicio.entries.filterNot(servicios::activo).map { FilaServicio(it, null, "Sin vincular") }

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
        s == enUso -> "En uso · Cambiar de cuenta"
        s == Servicio.TORBOX -> "Con un código"
        else -> "Con tu clave, desde el móvil"
    }

    /** Lo que hace al pulsar Reproducir, en la palabra de su opción. */
    fun modo(m: StreamAutoPlayMode): String = if (m == StreamAutoPlayMode.MANUAL) "Preguntar siempre" else "Automático"

    /** La altura guardada es «más arriba» desde cualquier valor por encima de «abajo». */
    fun arriba(altura: Int): Boolean = altura > AlturaSubtitulos.ABAJO.valor

    private fun tamanoPlural(v: Int) = TamanoSubtitulos.entries.firstOrNull { it.valor == v }?.plural ?: "al $v %"

    private fun cuantos(n: Int, uno: String, varios: String) = when (n) {
        0 -> "sin $varios"
        1 -> "1 $uno"
        else -> "$n $varios"
    }
}
