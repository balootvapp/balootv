package com.nuvio.tv.balootv.nota

import android.content.Context
import android.graphics.Bitmap
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import com.nuvio.tv.balootv.fuentes.Paginas
import com.nuvio.tv.balootv.fuentes.ServidorMovil
import com.nuvio.tv.balootv.textos.Escrito
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.core.qr.QrCodeGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton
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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Cifra y descifra un texto; en las pruebas, uno de mentira. [descifrar] da null si no se puede. */
interface Cifra {
    fun cifrar(texto: String): String
    fun descifrar(cifrado: String): String?
}

/** Con una llave del almacén de Android, que no sale del dispositivo (AES-GCM; delante va el vector, que cambia cada vez). */
class CifraAndroid(private val alias: String) : Cifra {
    private fun llave(): SecretKey {
        val almacen = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (almacen.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build(),
            )
        }.generateKey()
    }

    override fun cifrar(texto: String): String {
        val c = Cipher.getInstance(MODO).apply { init(Cipher.ENCRYPT_MODE, llave()) }
        return Base64.encodeToString(c.iv + c.doFinal(texto.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
    }

    override fun descifrar(cifrado: String): String? = runCatching {
        val b = Base64.decode(cifrado, Base64.NO_WRAP)
        val c = Cipher.getInstance(MODO).apply { init(Cipher.DECRYPT_MODE, llave(), GCMParameterSpec(128, b, 0, VECTOR)) }
        String(c.doFinal(b, VECTOR, b.size - VECTOR), Charsets.UTF_8)
    }.getOrNull()

    private companion object {
        const val MODO = "AES/GCM/NoPadding"
        const val VECTOR = 12
    }
}

/** La clave de MDBList de la persona, cifrada en su propio almacén. No sale en registros ni en los diseños guardados. */
@Singleton
class ClaveMdblist internal constructor(private val almacen: DataStore<Preferences>, private val cifra: Cifra) {
    @Inject constructor(@ApplicationContext context: Context) : this(
        PreferenceDataStoreFactory.create(produceFile = { context.preferencesDataStoreFile("balootv_mdblist") }), CifraAndroid("balootv_mdblist"),
    )

    /** Null: no hay, o no se puede leer (hay que volver a escribirla). */
    val clave: Flow<String?> = almacen.data.map { it[CLAVE] }.distinctUntilChanged().map { it?.let(cifra::descifrar) }.flowOn(Dispatchers.IO)

    suspend fun poner(clave: String) {
        val cifrada = kotlinx.coroutines.withContext(Dispatchers.IO) { cifra.cifrar(clave) }
        almacen.edit { it[CLAVE] = cifrada }
    }

    suspend fun quitar() { almacen.edit { it.remove(CLAVE) } }

    internal companion object {
        val CLAVE = stringPreferencesKey("clave")

        /** Lo escrito o pegado, sin espacios; null si no puede ser una clave. */
        fun limpiar(escrito: String): String? = escrito.filterNot(Char::isWhitespace).takeIf { t -> t.length in 8..128 && t.all { it.isLetterOrDigit() || it in "-_" } }
    }
}

/** Cómo va el envío de la clave: la página para el móvil abierta ([aviso]: por qué no valió la anterior), guardada, o por qué no se puede. */
sealed interface PasoClave {
    data object Preparando : PasoClave
    data class Pagina(val direccion: String, val qr: Bitmap, val porQueNo: Escrito? = null) : PasoClave {
        val aviso: String? get() = porQueNo?.texto
    }
    /** Sin página para el móvil: se puede escribir igual con el mando. */
    data class SinPagina(val porQue: Escrito) : PasoClave {
        val motivo: String get() = porQue.texto
    }
    data object Guardada : PasoClave
}

object TextosMdblist {
    const val WEB = "mdblist.com"
    val NO_VALIDA: String get() = Frases.cuentas.claveNoValida
    val SIN_COMPROBAR: String get() = Frases.cuentas.sinComprobarClave
}

/**
 * Pide la clave de MDBList desde el móvil (la misma página de un solo uso que la clave de un servicio) o escrita con el
 * mando. Antes de guardarla se comprueba.
 */
class PedirClaveMdblist(
    private val ambito: CoroutineScope,
    private val comprobar: suspend (String) -> RespuestaMdblist,
    private val guardar: suspend (String) -> Unit,
) {
    private val _paso = MutableStateFlow<PasoClave?>(null)
    /** Null si no se está pidiendo. */
    val paso: StateFlow<PasoClave?> = _paso.asStateFlow()
    private var tarea: Job? = null

    fun abrir() {
        tarea?.cancel()
        _paso.value = PasoClave.Preparando
        tarea = ambito.launch { pagina().collect { _paso.value = it } }
    }

    fun cerrar() {
        tarea?.cancel()
        tarea = null
        _paso.value = null
    }

    /** Comprueba y guarda lo [escrito]; devuelve por qué no vale, o null si ha quedado guardada. */
    suspend fun probar(escrito: String, sigue: () -> Boolean = { true }): Escrito? {
        val clave = ClaveMdblist.limpiar(escrito) ?: return Escrito { TextosMdblist.NO_VALIDA }
        return when (comprobar(clave)) {
            RespuestaMdblist.ClaveMala -> Escrito { TextosMdblist.NO_VALIDA }
            RespuestaMdblist.Fallo -> Escrito { TextosMdblist.SIN_COMPROBAR }
            // Sin cupo también vale: la clave es buena y mañana vuelve a haber.
            is RespuestaMdblist.Notas, is RespuestaMdblist.Agotado -> {
                if (!sigue()) return Escrito { Frases.cuentas.cerradaSinGuardar }
                runCatching { guardar(clave) }.fold({ null }, { Escrito { Frases.cuentas.sinGuardarClave } })
            }
        }
    }

    private fun pagina(): Flow<PasoClave> = channelFlow {
        val ip = ServidorMovil.direccionLocal()
        if (ip == null) {
            send(PasoClave.SinPagina(Escrito { Frases.cuentas.sinRedLocal }))
            return@channelFlow
        }
        var ultima: PasoClave.Pagina? = null
        var hecha = false
        lateinit var servidor: ServidorMovil
        fun direccion(codigo: String) = "http://${ip.hostAddress}:${servidor.puerto}/$codigo"
        fun paso(codigo: String) = direccion(codigo).let { PasoClave.Pagina(it, QrCodeGenerator.generate(it, 360)) }
        servidor = ServidorMovil(
            ambito = this,
            campo = "clave",
            formulario = { accion, aviso -> Paginas.formularioMdblist(accion, aviso) },
            vacio = { Frases.cuentas.pegaTuClave },
            responderEnvio = { texto ->
                val motivo = if (hecha) Escrito { Frases.cuentas.claveYaGuardada } else probar(texto) { isActive }
                if (motivo == null) {
                    hecha = true
                    trySend(PasoClave.Guardada)
                    // Se cierra la página un poco después, con la respuesta ya en el móvil.
                    launch { delay(3_000); this@channelFlow.channel.close() }
                    Paginas.mensaje(Frases.paginasMovil.claveGuardada, Frases.paginasMovil.claveGuardadaTexto)
                } else {
                    if (!hecha) ultima?.let { trySend(it.copy(porQueNo = motivo)) }
                    Paginas.mensaje(Frases.paginasMovil.noSeHaGuardado, Frases.paginasMovil.motivoYCodigoNuevo(motivo.texto))
                }
            },
            alCambiarCodigo = { codigo -> ultima = paso(codigo).also { trySend(it) } },
        )
        if (runCatching { servidor.abrir(ip) }.isFailure) {
            send(PasoClave.SinPagina(Escrito { Frases.cuentas.sinPagina }))
            return@channelFlow
        }
        ultima = paso(servidor.codigo).also { send(it) }
        awaitClose { servidor.cerrar() }
    }.flowOn(Dispatchers.IO)
}
