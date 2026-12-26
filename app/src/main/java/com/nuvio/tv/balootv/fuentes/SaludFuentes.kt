package com.nuvio.tv.balootv.fuentes

import android.content.Context
import java.util.concurrent.ConcurrentHashMap

/**
 * Lo que se sabe de cada fuente por las últimas veces que se le preguntó (idea de ARVIO, `getAddonHealthBias` en
 * `StreamRepository.kt`; escrita de nuevo y sin tocar el orden de elección). Sirve para esperar menos, nunca para
 * elegir otra cosa: una fuente que suele caerse tiene un tope más corto, una que acaba de contestar 429 descansa un
 * rato, y si lo que falta por contestar son solo fuentes lentas o caídas y ya hay castellano bueno, se empieza sin
 * ellas ([InicioAnticipado.sinLasLentas]).
 *
 * [mediaMs]: media móvil de lo que tarda cuando contesta (cada respuesta pesa un cuarto, como en ARVIO).
 * [fallosSeguidos]: veces seguidas que no contestó o dio error (un 429 no cuenta: es que hay que esperar).
 * [rachaDesde]: cuándo empezó la racha de fallos con el tope entero; [ultima]: la última vez que se le preguntó.
 * [hasta429]: hasta cuándo descansa tras un 429.
 */
data class Salud(
    val mediaMs: Long = 0,
    val respuestas: Int = 0,
    val fallosSeguidos: Int = 0,
    val rachaDesde: Long = 0,
    val ultima: Long = 0,
    val hasta429: Long = 0,
)

enum class EstadoSalud { SIN_DATOS, SANA, LENTA, CAIDA }

/** Las reglas, sin estado: se prueban con un reloj inventado. */
object ReglaSalud {
    /** Media por encima de esto (con al menos [RESPUESTAS_MIN] respuestas): lenta. Las de la tele van por debajo de 1 s. */
    const val LENTA_MS = 3_000L
    const val RESPUESTAS_MIN = 2
    /** Fallos seguidos para darla por caída. */
    const val FALLOS_CAIDA = 2
    /** Una caída tiene este tope en vez del entero ([EsperaFuentes.TOPE_FUENTE_MS]). */
    const val TOPE_CAIDA_MS = 3_000L
    /** Pasado este rato desde que empezó la racha, se le vuelve a dar el tope entero: un mal día no la deja fuera. */
    const val VUELTA_A_PROBAR_MS = 30 * 60_000L
    /** Sin preguntarle en este tiempo, lo sabido no vale: como si no hubiera datos. */
    const val CADUCIDAD_MS = 24 * 60 * 60_000L
    /** Descanso tras un 429 (que ya se repitió una vez sin éxito). */
    const val DESCANSO_429_MS = 30_000L

    fun estado(s: Salud?, ahora: Long): EstadoSalud = when {
        s == null || s.ultima == 0L || ahora - s.ultima >= CADUCIDAD_MS -> EstadoSalud.SIN_DATOS
        s.fallosSeguidos >= FALLOS_CAIDA && ahora - s.rachaDesde < VUELTA_A_PROBAR_MS -> EstadoSalud.CAIDA
        s.fallosSeguidos >= FALLOS_CAIDA -> EstadoSalud.SIN_DATOS // toca volver a probar con el tope entero
        s.respuestas >= RESPUESTAS_MIN && s.mediaMs > LENTA_MS -> EstadoSalud.LENTA
        s.respuestas == 0 -> EstadoSalud.SIN_DATOS
        else -> EstadoSalud.SANA
    }

    /** El tope de esta búsqueda para la fuente. */
    fun tope(s: Salud?, ahora: Long): Long =
        if (estado(s, ahora) == EstadoSalud.CAIDA) TOPE_CAIDA_MS else EsperaFuentes.TOPE_FUENTE_MS

    fun descansando(s: Salud?, ahora: Long): Boolean = s != null && ahora < s.hasta429

    /**
     * Lo sabido tras preguntarle: [ms] lo que tardó, [ok] si contestó (con enlaces o sin ellos), [codigo] el HTTP
     * del error si lo hubo. Un 429 solo pone el descanso.
     */
    fun anotar(s: Salud?, ms: Long, ok: Boolean, codigo: Int?, ahora: Long): Salud {
        // Lo de hace más de un día no cuenta: se empieza de cero.
        val previa = if (s == null || ahora - s.ultima >= CADUCIDAD_MS) Salud() else s
        return when {
            ok -> previa.copy(
                mediaMs = if (previa.respuestas == 0) ms else (previa.mediaMs * 3 + ms) / 4,
                respuestas = previa.respuestas + 1, fallosSeguidos = 0, rachaDesde = 0, ultima = ahora,
            )
            codigo == 429 -> previa.copy(ultima = ahora, hasta429 = ahora + DESCANSO_429_MS)
            else -> {
                // La racha cuenta desde el último fallo que tuvo el tope entero (no estaba caída al preguntarle).
                val conTopeEntero = estado(s, ahora) != EstadoSalud.CAIDA
                previa.copy(
                    fallosSeguidos = previa.fallosSeguidos + 1, ultima = ahora,
                    rachaDesde = if (conTopeEntero || previa.rachaDesde == 0L) ahora else previa.rachaDesde,
                )
            }
        }
    }

    /**
     * Si un fallo sin respuesta útil cuenta para la salud: sin red, nunca (no es culpa de la fuente); con red, si no
     * llegó a contestar ([codigo] null: tiempo agotado, no conecta) o contestó con un error del servidor (5xx). Un
     * 4xx dice algo de la petición, no de si la fuente va lenta o caída. El 429 se atiende aparte.
     */
    fun cuentaComoFallo(codigo: Int?, hayRed: Boolean): Boolean = hayRed && (codigo == null || codigo >= 500)

    /** Se puede empezar sin esperar a [pendientes]: hay alguna y todas son lentas o caídas. */
    fun prescindibles(pendientes: Collection<Salud?>, ahora: Long): Boolean =
        pendientes.isNotEmpty() && pendientes.all { estado(it, ahora) == EstadoSalud.LENTA || estado(it, ahora) == EstadoSalud.CAIDA }
}

/**
 * La salud de las fuentes de la tele, por nombre de fuente, en memoria y en disco (preferencias propias, una línea
 * por fuente con números; nada de direcciones). Y qué fuentes faltan por contestar en cada búsqueda en curso.
 */
object SaludFuentes {
    private const val PREFERENCIAS = "salud_fuentes"
    private val saludes = ConcurrentHashMap<String, Salud>()
    private val pendientes = ConcurrentHashMap<String, MutableSet<String>>()
    @Volatile private var guardar: ((String, Salud) -> Unit)? = null
    var ahora: () -> Long = System::currentTimeMillis

    /** Lee lo guardado; al arrancar, fuera del hilo principal. */
    fun cargar(context: Context) {
        val prefs = context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
        prefs.all.forEach { (nombre, valor) -> leer(valor as? String)?.let { saludes.putIfAbsent(nombre, it) } }
        guardar = { nombre, s -> prefs.edit().putString(nombre, escribir(s)).apply() }
    }

    fun de(nombre: String): Salud? = saludes[nombre]

    fun tope(nombre: String): Long = ReglaSalud.tope(saludes[nombre], ahora())

    fun descansando(nombre: String): Boolean = ReglaSalud.descansando(saludes[nombre], ahora())

    fun anotar(nombre: String, ms: Long, ok: Boolean, codigo: Int?) {
        val nueva = saludes.compute(nombre) { _, s -> ReglaSalud.anotar(s, ms, ok, codigo, ahora()) }!!
        guardar?.invoke(nombre, nueva)
    }

    /**
     * Las fuentes pendientes de esta búsqueda, que se pasan a [contestada] y [acabar]: con «Actualizar», la búsqueda
     * vieja que se corta no toca las de la nueva del mismo título.
     */
    fun empezar(busqueda: String, fuentes: Collection<String>): MutableSet<String> =
        ConcurrentHashMap.newKeySet<String>().apply { addAll(fuentes) }.also { pendientes[busqueda] = it }

    fun contestada(deEsta: MutableSet<String>, fuente: String) {
        deEsta.remove(fuente)
    }

    fun acabar(busqueda: String, deEsta: MutableSet<String>) {
        pendientes.computeIfPresent(busqueda) { _, actual -> if (actual === deEsta) null else actual }
    }

    /** Hay fuentes sin contestar en [busqueda] y todas son lentas o caídas. */
    fun soloFaltanLentas(busqueda: String): Boolean {
        val faltan = pendientes[busqueda]?.toList() ?: return false
        return ReglaSalud.prescindibles(faltan.map { saludes[it] }, ahora())
    }

    /** Para las pruebas. */
    internal fun olvidar() {
        saludes.clear(); pendientes.clear(); guardar = null
    }

    internal fun escribir(s: Salud) = listOf(s.mediaMs, s.respuestas, s.fallosSeguidos, s.rachaDesde, s.ultima, s.hasta429).joinToString(";")

    internal fun leer(texto: String?): Salud? {
        val n = texto?.split(";")?.map { it.toLongOrNull() ?: return null } ?: return null
        if (n.size != 6) return null
        return Salud(n[0], n[1].toInt(), n[2].toInt(), n[3], n[4], n[5])
    }
}
