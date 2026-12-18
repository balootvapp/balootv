package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.iconos.Simbolo
import com.nuvio.tv.data.local.StreamAutoPlayMode

/**
 * Las siete filas de Ajustes, en su orden. Los nombres y el orden son los mismos en el móvil, la tablet y Windows
 * (la tele y el móvil): no se cambian aquí sin cambiarlos allí.
 */
enum class SeccionAjustes(val titulo: String, val simbolo: Simbolo, val explicacion: String) {
    CUENTA(
        "Cuenta", Simbolo.CUENTA,
        "Con Trakt o SIMKL, lo que ves, Seguir viendo y tu lista llegan también al móvil y a otros aparatos. Es opcional y se usa uno a la vez; sin cuenta, la tele lo guarda aquí.",
    ),
    SERVICIOS(
        "Servicios", Simbolo.SERVICIOS,
        "Los servicios que has conectado (TorBox, Real-Debrid, Premiumize o AllDebrid). Puedes tener varios: BalooTV usa el primero y, si no tiene la película o falla, el siguiente. Pulsa uno para vincularlo, cambiar su clave, moverlo o quitarlo.",
    ),
    FUENTES("Fuentes", Simbolo.FUENTES, "De dónde salen los enlaces. Dentro se añaden, desde el móvil o con el mando, y se quitan."),
    REPRODUCCION(
        "Reproducción", Simbolo.REPRODUCCION,
        "Qué hace BalooTV al pulsar Reproducir y cómo se ven los subtítulos.",
    ),
    CATALOGO(
        "Catálogo", Simbolo.CATALOGO,
        "Lo que sale en Películas y Series: las plataformas para filtrar, las películas que aún no se pueden ver en casa, la nota en los carteles y las filas de géneros.",
    ),
    TECLADO(
        "Teclado del buscador", Simbolo.TECLADO,
        "Pulsa para cambiarlo. El de BalooTV escribe con el mando, propone títulos y deja dictar con el micrófono si la tele tiene voz; el de Android es el del sistema.",
    ),
    ACERCA_DE("Acerca de", Simbolo.INFORMACION, "La versión instalada, las actualizaciones, la caché y los créditos."),
}

/** Lo que se abre dentro de una sección: un nivel más, con su título y su explicación. */
enum class Subnivel(val titulo: String, val explicacion: String) {
    TRAKT("Trakt", "Se vincula con un código desde el móvil. Lo que la tele ya tiene guardado se queda al conectar o desconectar."),
    SIMKL("SIMKL", "Como Trakt, pero con SIMKL. Se vincula con un código desde el móvil, y lo que la tele ya tiene guardado se queda."),
    PLATAFORMAS("Plataformas", "Las que salen arriba en Películas y Series para filtrar, y en qué orden. Sin elegir ninguna se ve todo el catálogo."),
    CREDITOS("Créditos y licencias", "BalooTV es software libre. Estos son su licencia y los avisos de los servicios de los que salen sus datos."),
}

/** Las explicaciones de cada grupo de opciones dentro de una sección, que cambian a la izquierda según el foco. */
object TextosAjustes {
    const val AL_PULSAR = "En automático, BalooTV empieza solo con el mejor enlace en castellano y, si falla, prueba el siguiente. Preguntando, enseña los enlaces para elegir."
    const val SUBTITULOS = "Siempre en castellano. Aquí se elige el tamaño de la letra y a qué altura salen."
    const val SIN_ESTRENO = "Quita de Películas lo que solo está en cines y aún no se puede ver en casa."
    const val GENEROS = "Cada género marcado tiene su fila al final de Películas y Series."
    const val NOTA_CARTELES = "Pone la nota de IMDb en una esquina de cada cartel, para verla sin abrir la ficha."

    /** Lo que se lee a la izquierda con el foco en una opción de «Calidad automática». */
    fun calidad(c: CalidadAutomatica): String = "Lo que BalooTV elige solo. ${c.nombre}: ${c.ayuda.replaceFirstChar { it.lowercase() }}."

    /** Lo que se lee a la izquierda con el foco en una opción de «Audio del anime». */
    fun audioAnime(a: AudioDelAnime): String = "Cómo suena el anime al pulsar Reproducir. ${a.nombre}: ${a.ayuda.replaceFirstChar { it.lowercase() }}."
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
    val fuentesEnUso: Int,
    val version: String,
    /** Los géneros con fila en Películas y Series (Ajustes › Catálogo). */
    val generos: Int = 5,
    val tecladoAndroid: Boolean = false,
    /** Hay una versión nueva para instalar. */
    val versionNueva: Boolean = false,
    /** Ajustes › Reproducción › «Calidad automática». */
    val calidad: CalidadAutomatica = CalidadAutomatica.EQUILIBRADA,
    /** Ajustes › Reproducción › «Audio del anime». */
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
            SeccionAjustes.SERVICIOS -> resumenServicios(e.servicios, e.estados)
            SeccionAjustes.FUENTES -> when (e.fuentesEnUso) { 0 -> "Ninguna"; 1 -> "1 fuente"; else -> "${e.fuentesEnUso} fuentes" }
            // La calidad solo se nombra si no es la de fábrica: la fila no debe crecer para decir lo de siempre.
            SeccionAjustes.REPRODUCCION -> listOfNotNull(
                modo(e.modo),
                "calidad máxima".takeIf { e.calidad == CalidadAutomatica.MAXIMA },
                "anime en castellano".takeIf { e.audioAnime == AudioDelAnime.CASTELLANO },
                "subtítulos ${tamanoPlural(e.tamanoSubtitulos)}",
            ).joinToString(" · ")
            SeccionAjustes.CATALOGO ->
                "${cuantos(e.plataformasActivas, "plataforma", "plataformas")} · ${cuantos(e.generos, "género", "géneros")}".replaceFirstChar { it.uppercase() }
            SeccionAjustes.TECLADO -> if (e.tecladoAndroid) "De Android" else "De BalooTV"
            SeccionAjustes.ACERCA_DE -> if (e.versionNueva) "Hay una versión nueva" else "BalooTV ${e.version}"
        })
    }

    /** La cuenta en uso: «Trakt · usuario», «SIMKL · usuario», «Vuelve a vincular» si SIMKL caducó, o «Sin cuenta». */
    fun cuenta(e: EntradaAjustes): String = when {
        e.usuarioTrakt != null -> if (e.usuarioTrakt.isBlank()) "Trakt" else "Trakt · ${e.usuarioTrakt}"
        e.usuarioSimkl != null -> if (e.usuarioSimkl.isBlank()) "SIMKL" else "SIMKL · ${e.usuarioSimkl}"
        e.simklCaducada -> "Vuelve a vincular"
        else -> "Sin cuenta"
    }

    /** Las dos filas de Cuenta, Trakt y SIMKL, con el nombre de la conectada o por qué no lo está. */
    fun filasCuenta(e: EntradaAjustes): List<FilaCuenta> = listOf(
        FilaCuenta(Subnivel.TRAKT, e.usuarioTrakt?.ifBlank { "Conectada" } ?: "Sin conectar"),
        FilaCuenta(Subnivel.SIMKL, when {
            e.usuarioSimkl != null -> e.usuarioSimkl.ifBlank { "Conectada" }
            !e.simklDisponible -> "No disponible"
            e.simklCaducada -> "Vuelve a vincular"
            else -> "Sin conectar"
        }),
    )

    /**
     * La fila Servicios: con uno, su nombre y su estado («TorBox · Funcionando»); con varios, el orden («TorBox, luego
     * Premiumize») y, si alguno no funciona, el primero que falla.
     */
    fun resumenServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>): String {
        val unico = servicios.activos.singleOrNull()?.servicio
        return when {
            !servicios.hayAlguno -> "Sin vincular"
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
     * el estado («1.º · Funcionando»), o «Sin clave».
     */
    fun filasServicios(servicios: Servicios, estados: Map<Servicio, EstadoServicio?>): List<FilaServicio> =
        servicios.orden.mapIndexed { i, s -> FilaServicio(s, i + 1, "${i + 1}.º · ${estado(estados[s])}") } +
            Servicio.entries.filterNot(servicios::activo).map { FilaServicio(it, null, "Sin clave") }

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
        s == enUso -> "En uso · otra cuenta"
        s == Servicio.TORBOX -> "Con un código"
        else -> "Con tu clave, desde el móvil"
    }

    /** Lo que hace al pulsar Reproducir, en la palabra de su opción. */
    fun modo(m: StreamAutoPlayMode): String = if (m == StreamAutoPlayMode.MANUAL) "Preguntarme siempre" else "Automático"

    /** La altura guardada es «más arriba» desde cualquier valor por encima de «abajo». */
    fun arriba(altura: Int): Boolean = altura > AlturaSubtitulos.ABAJO.valor

    private fun tamanoPlural(v: Int) = TamanoSubtitulos.entries.firstOrNull { it.valor == v }?.plural ?: "al $v %"

    private fun cuantos(n: Int, uno: String, varios: String) = when (n) {
        0 -> "sin $varios"
        1 -> "1 $uno"
        else -> "$n $varios"
    }
}
