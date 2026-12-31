package com.nuvio.tv.balootv.ajustes

import android.graphics.Bitmap
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.cuenta.ClaveEnUso
import com.nuvio.tv.balootv.cuenta.CuentaServicio
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.cuenta.PasoVinculo
import com.nuvio.tv.balootv.cuenta.Servicio
import com.nuvio.tv.balootv.cuenta.VinculoTorbox
import com.nuvio.tv.balootv.fuentes.Paginas
import com.nuvio.tv.balootv.fuentes.ServidorMovil
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.qr.QrCodeGenerator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** Por dónde va la vinculación de un servicio (Ajustes y primer arranque). */
sealed interface Vinculacion {
    val servicio: Servicio

    data class Pidiendo(override val servicio: Servicio) : Vinculacion
    /** TorBox: el código para aprobar desde el móvil (o su QR). */
    data class Codigo(val paso: PasoVinculo.Codigo, val qr: Bitmap) : Vinculacion {
        override val servicio get() = Servicio.TORBOX
    }
    /** Real-Debrid, Premiumize y AllDebrid: la página de la tele donde pegar la clave desde el móvil; [aviso] si la anterior falló. */
    data class Clave(override val servicio: Servicio, val direccion: String, val qr: Bitmap, val porQueNo: Escrito? = null) : Vinculacion {
        constructor(servicio: Servicio, direccion: String, qr: Bitmap, aviso: String) : this(servicio, direccion, qr, Escrito.fijo(aviso))
        val aviso: String? get() = porQueNo?.texto
    }
    data class Hecha(override val servicio: Servicio) : Vinculacion
    data class Fallo(override val servicio: Servicio, val porQue: Escrito) : Vinculacion {
        val motivo: String get() = porQue.texto
    }
}

/** Por qué no vale una cuenta, en palabras para la tele y el móvil; null si vale. */
fun motivoCuenta(estado: EstadoServicio): String? = when (estado) {
    EstadoServicio.Funciona -> null
    EstadoServicio.Caducada -> Frases.cuentas.sinSuscripcion
    EstadoServicio.ClaveMala -> Frases.cuentas.claveNoValida
    EstadoServicio.Bloqueada -> com.nuvio.tv.balootv.cuenta.BloqueoServicio.AVISO
    EstadoServicio.SinConexion -> Frases.cuentas.sinComprobarCuenta
}

/**
 * Vincula el servicio que se elija y, si la cuenta tiene suscripción, pasa la app a él (con sus fuentes). TorBox,
 * con un código; Real-Debrid, Premiumize y AllDebrid, con la clave pegada desde el móvil en una página de la tele: es la clave
 * fija que quieren los addons (el código de Real-Debrid da un token que caduca y el de Premiumize pide registrar la
 * app). Lo usan los dos ViewModel en su [ambito].
 */
class Vinculador(
    private val ambito: CoroutineScope,
    private val torbox: VinculoTorbox,
    private val http: OkHttpClient,
    /** Qué se hace con una cuenta que vale: en Ajustes se añade a la lista; en el primer arranque, queda sola. */
    private val guardar: suspend (ClaveEnUso) -> Unit,
) {
    private val _estado = MutableStateFlow<Vinculacion?>(null)
    /** null si no se está vinculando. */
    val estado: StateFlow<Vinculacion?> = _estado.asStateFlow()
    private var tarea: Job? = null

    fun vincular(servicio: Servicio, alTerminar: () -> Unit = {}) {
        tarea?.cancel()
        _estado.value = Vinculacion.Pidiendo(servicio)
        tarea = ambito.launch {
            val pasos = if (servicio == Servicio.TORBOX) conCodigo() else conClave(servicio)
            pasos.collect { v ->
                _estado.value = v
                if (v is Vinculacion.Hecha) alTerminar()
            }
        }
    }

    fun cancelar() {
        tarea?.cancel()
        tarea = null
        _estado.value = null
    }

    /**
     * Comprueba [nueva] y, si vale y [sigue] (la vinculación no se ha cancelado mientras tanto), pasa la app a ella.
     * Devuelve el motivo si no vale; null si se guardó.
     */
    private suspend fun probar(nueva: ClaveEnUso, sigue: () -> Boolean = { true }): Escrito? {
        val estado = CuentaServicio(http, nueva, BuildConfig.VERSION_NAME).estado()
        if (motivoCuenta(estado) != null) return Escrito { motivoCuenta(estado).orEmpty() }
        if (!sigue()) return Escrito { Frases.cuentas.vinculacionCancelada }
        guardar(nueva)
        return null
    }

    private fun conCodigo(): Flow<Vinculacion> = flow {
        torbox.vincular().collect { paso ->
            emit(
                when (paso) {
                    is PasoVinculo.Codigo -> Vinculacion.Codigo(paso, withContext(Dispatchers.Default) { QrCodeGenerator.generate(paso.enlace, 360) })
                    is PasoVinculo.Clave -> probar(ClaveEnUso(Servicio.TORBOX, paso.clave))
                        ?.let { Vinculacion.Fallo(Servicio.TORBOX, it) } ?: Vinculacion.Hecha(Servicio.TORBOX)
                    PasoVinculo.Fallo -> Vinculacion.Fallo(Servicio.TORBOX, Escrito { Frases.cuentas.sinVincular })
                }
            )
        }
    }

    /** Abre la página de la clave mientras dura la vinculación; cada envío gasta el QR y la tele enseña el nuevo. */
    private fun conClave(servicio: Servicio): Flow<Vinculacion> = channelFlow {
        val ip = ServidorMovil.direccionLocal()
        if (ip == null) {
            send(Vinculacion.Fallo(servicio, Escrito { Frases.cuentas.sinRedLocal }))
            return@channelFlow
        }
        var ultima: Vinculacion.Clave? = null
        var hecha = false
        lateinit var servidor: ServidorMovil
        fun pagina(codigo: String) = "http://${ip.hostAddress}:${servidor.puerto}/$codigo"
        servidor = ServidorMovil(
            ambito = this,
            campo = "clave",
            formulario = { accion, aviso -> Paginas.formularioClave(servicio, accion, aviso) },
            vacio = { Frases.cuentas.pegaTuClave },
            responderEnvio = { texto ->
                // La comprobación corre en el hilo del servidor, fuera de esta tarea: si la pantalla canceló (Atrás,
                // otro servicio) mientras tanto, no se guarda nada.
                val motivo = if (hecha) Escrito { Frases.cuentas.cuentaYaVinculada } else runCatching {
                    probar(ClaveEnUso(servicio, texto.trim())) { isActive }
                }.getOrDefault(Escrito { Frases.cuentas.sinGuardarClave })
                if (motivo == null) {
                    hecha = true
                    trySend(Vinculacion.Hecha(servicio))
                    // Se cierra la página un poco después, con la respuesta ya en el móvil.
                    launch { delay(3_000); this@channelFlow.channel.close() }
                    val aviso = com.nuvio.tv.balootv.cuenta.BloqueoServicio.AL_VINCULAR.takeIf { servicio == Servicio.ALLDEBRID }
                    Paginas.mensaje(Frases.paginasMovil.cuentaVinculada, Frases.paginasMovil.cuentaVinculadaTexto(servicio.nombre, aviso))
                } else {
                    if (!hecha) ultima?.let { trySend(it.copy(porQueNo = motivo)) }
                    val siguiente = if (isActive) Frases.paginasMovil.escaneaElNuevo else Frases.paginasMovil.eligeDeNuevo
                    Paginas.mensaje(Frases.paginasMovil.noSeHaGuardado, "${motivo.texto} $siguiente")
                }
            },
            alCambiarCodigo = { codigo ->
                val url = pagina(codigo)
                ultima = Vinculacion.Clave(servicio, url, QrCodeGenerator.generate(url, 360)).also { trySend(it) }
            },
        )
        if (runCatching { servidor.abrir(ip) }.isFailure) {
            send(Vinculacion.Fallo(servicio, Escrito { Frases.cuentas.sinPaginaReintentar }))
            return@channelFlow
        }
        val url = pagina(servidor.codigo)
        ultima = Vinculacion.Clave(servicio, url, withContext(Dispatchers.Default) { QrCodeGenerator.generate(url, 360) })
            .also { send(it) }
        awaitClose { servidor.cerrar() }
    }.flowOn(Dispatchers.IO)
}
