package com.nuvio.tv.balootv.ajustes

import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.Servicios
import com.nuvio.tv.data.local.StreamAutoPlayMode

/** Las secciones de Ajustes más Fuentes (antes Addons). */
enum class SeccionAjustes(val titulo: String, val explicacion: String) {
    TRAKT("Trakt", "Es opcional: sirve para tener Seguir viendo y Mi lista también en tu móvil y en otros aparatos. Sin Trakt, la tele los guarda aquí."),
    FUENTE("Elegir fuente", "Cómo elige BalooTV el enlace al pulsar Reproducir. En automático empieza solo con el mejor en castellano; si falla, prueba el siguiente."),
    SUBTITULOS("Subtítulos", "Siempre en castellano; en el reproductor eliges todos, solo los forzados o ninguno. Aquí, cómo se ven."),
    SERVICIO("Servicios", "Los servicios que has conectado (TorBox, Real-Debrid, Premiumize o AllDebrid). Puedes tener varios: BalooTV usa el primero y, si no tiene la película o falla, el siguiente. Pulsa uno para vincularlo, cambiar su clave, moverlo o quitarlo."),
    PLATAFORMAS("Plataformas", "Las plataformas que salen arriba en Películas y Series para filtrar, y en qué orden. Sin elegir ninguna se ve todo el catálogo."),
    FUENTES("Fuentes", "Las fuentes que has añadido. Aquí las añades (desde el móvil o con el mando) y las quitas."),
    AVANZADO("Modo avanzado", "Para quien quiere decidir más: ocultar las películas que aún no se pueden ver en casa y elegir qué géneros salen en Películas y Series. Apagado, BalooTV lo decide todo."),
    ACERCA_DE("Acerca de", "Versión de BalooTV y limpieza de la caché."),
}

/**
 * Lo que Ajustes necesita saber para pintar sus filas. [estados]: cómo está la cuenta de cada servicio activo; sin
 * entrada o null = aún comprobando.
 */
data class EntradaAjustes(
    val usuarioTrakt: String?,
    val modo: StreamAutoPlayMode,
    val tamanoSubtitulos: Int,
    val alturaSubtitulos: Int,
    val servicios: Servicios,
    val estados: Map<Servicio, EstadoServicio?>,
    val plataformasActivas: Int,
    val fuentesEnUso: Int,
    val version: String,
    /** El modo avanzado está encendido. */
    val avanzado: Boolean = false,
)

data class FilaAjuste(val seccion: SeccionAjustes, val valor: String)

/** Una fila de Ajustes, Servicios. [puesto] null: sin clave. */
data class FilaServicio(val servicio: Servicio, val puesto: Int?, val valor: String)

enum class AccionServicio { VINCULAR, CAMBIAR_CLAVE, SUBIR, BAJAR, QUITAR }

/** Tamaños y alturas de subtítulo que ofrece Ajustes (valores de `PlayerSettingsDataStore`). */
enum class TamanoSubtitulos(val nombre: String, val valor: Int) { PEQUENO("Pequeño", 80), MEDIANO("Mediano", 100), GRANDE("Grande", 130) }

enum class AlturaSubtitulos(val nombre: String, val valor: Int) { ABAJO("abajo", 5), ARRIBA("más arriba", 15) }

object ResumenAjustes {

    fun filas(e: EntradaAjustes): List<FilaAjuste> = SeccionAjustes.entries.map { s ->
        FilaAjuste(s, when (s) {
            SeccionAjustes.TRAKT -> e.usuarioTrakt?.let { "Conectado · $it" } ?: "Sin conectar"
            SeccionAjustes.FUENTE -> if (e.modo == StreamAutoPlayMode.MANUAL) "Preguntarme siempre" else "BalooTV automático"
            SeccionAjustes.SUBTITULOS -> "${tamano(e.tamanoSubtitulos)} · ${altura(e.alturaSubtitulos)}"
            SeccionAjustes.SERVICIO -> resumenServicios(e.servicios, e.estados)
            SeccionAjustes.PLATAFORMAS -> "${e.plataformasActivas} activas"
            SeccionAjustes.FUENTES -> when (e.fuentesEnUso) { 0 -> "Ninguna"; 1 -> "1 fuente"; else -> "${e.fuentesEnUso} fuentes" }
            SeccionAjustes.AVANZADO -> if (e.avanzado) "Encendido" else "Apagado"
            SeccionAjustes.ACERCA_DE -> "BalooTV ${e.version}"
        })
    }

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

    private fun tamano(v: Int) = TamanoSubtitulos.entries.firstOrNull { it.valor == v }?.nombre ?: "$v %"

    private fun altura(v: Int) = if (v > AlturaSubtitulos.ABAJO.valor) AlturaSubtitulos.ARRIBA.nombre else AlturaSubtitulos.ABAJO.nombre
}
