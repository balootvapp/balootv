package com.nuvio.tv.balootv.cuenta

import com.nuvio.tv.balootv.textos.Frases

/**
 * Los servicios que preparan los enlaces de torrent. Las fuentes llevan [marcador] donde va la clave del servicio
 * (`{torbox}`, `{realdebrid}`, `{premiumize}`, `{alldebrid}`): una lista escrita para un servicio vale para cualquiera que lo pague.
 * [id] es como se guarda en la tele; no se cambia. [corto] es la etiqueta de «Cambiar enlace» (TB, RD, PM, AD), y
 * [codigo] el que usan las configuraciones en JSON de algunos addons (`"c":"tb"`).
 */
enum class Servicio(val id: String, val nombre: String, val corto: String, val codigo: String) {
    TORBOX("torbox", "TorBox", "TB", "tb"),
    REAL_DEBRID("realdebrid", "Real-Debrid", "RD", "rd"),
    PREMIUMIZE("premiumize", "Premiumize", "PM", "pm"),
    ALLDEBRID("alldebrid", "AllDebrid", "AD", "ad");

    val marcador: String get() = "{$id}"

    companion object {
        /** El servicio guardado; sin ninguno (instalaciones de antes de los varios servicios) es TorBox. */
        fun deId(id: String?): Servicio = entries.firstOrNull { it.id == id } ?: TORBOX

        /** El servicio de [id], o null si no es ninguno (una lista guardada con un id que ya no existe). */
        fun buscar(id: String?): Servicio? = entries.firstOrNull { it.id == id?.trim() }
    }
}

/** Un servicio y su clave; clave vacía = sin vincular. */
data class ClaveEnUso(val servicio: Servicio, val clave: String) {
    val vinculada: Boolean get() = clave.isNotBlank()
}

/**
 * Los servicios con clave («activos»), en el orden de prioridad que elige el usuario: el primero manda y los demás
 * entran solo si el primero no tiene la película o falla. Vacío = sin servicio, como una tele recién
 * instalada.
 */
data class Servicios(val activos: List<ClaveEnUso>) {

    /** El orden de prioridad, sin las claves. */
    val orden: List<Servicio> get() = activos.map { it.servicio }

    val hayAlguno: Boolean get() = activos.isNotEmpty()

    val primero: ClaveEnUso? get() = activos.firstOrNull()

    /** El primero, o TorBox sin clave si no hay ninguno (como una tele recién instalada). */
    val principal: ClaveEnUso get() = primero ?: ClaveEnUso(Servicio.TORBOX, "")

    fun clave(s: Servicio): ClaveEnUso? = activos.firstOrNull { it.servicio == s }

    fun activo(s: Servicio): Boolean = clave(s) != null

    /** Con la clave de [nueva] puesta o cambiada; un servicio nuevo va el último (el primero, si no había ninguno). */
    fun con(nueva: ClaveEnUso): Servicios {
        val limpia = nueva.copy(clave = nueva.clave.trim())
        if (!limpia.vinculada) return sin(limpia.servicio)
        return if (activo(limpia.servicio)) Servicios(activos.map { if (it.servicio == limpia.servicio) limpia else it })
        else Servicios(activos + limpia)
    }

    fun sin(s: Servicio): Servicios = Servicios(activos.filterNot { it.servicio == s })

    /** [s] un puesto más arriba (-1) o más abajo (+1); en el borde, igual. */
    fun mover(s: Servicio, paso: Int): Servicios {
        val i = orden.indexOf(s)
        val j = i + paso
        if (i < 0 || j !in activos.indices) return this
        val lista = activos.toMutableList()
        lista[i] = activos[j]
        lista[j] = activos[i]
        return Servicios(lista)
    }

    /** «TorBox, luego Premiumize»: los activos en orden, para el resumen de Ajustes. */
    fun resumen(): String = when (activos.size) {
        0 -> Frases.cuentas.sinServicio
        1 -> activos[0].servicio.nombre
        else -> Frases.cuentas.variosServicios(activos.map { it.servicio.nombre })
    }

    companion object {
        val NINGUNO = Servicios(emptyList())

        /**
         * Lo guardado en la tele: una clave por servicio y [orden] (ids separados por comas). Un servicio con clave
         * que falte en el orden va al final, en el orden de [Servicio]; uno sin clave no cuenta aunque esté en el
         * orden; un id desconocido o repetido se ignora.
         */
        fun leer(claves: Map<Servicio, String?>, orden: String?): Servicios {
            val conClave = Servicio.entries.filter { !claves[it].isNullOrBlank() }
            val enOrden = orden.orEmpty().split(',').mapNotNull(Servicio::buscar).distinct().filter { it in conClave }
            val todos = enOrden + conClave.filterNot { it in enOrden }
            return Servicios(todos.map { ClaveEnUso(it, claves[it].orEmpty().trim()) })
        }
    }
}
