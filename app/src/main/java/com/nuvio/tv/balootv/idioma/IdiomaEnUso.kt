package com.nuvio.tv.balootv.idioma

import android.content.SharedPreferences
import com.nuvio.tv.LocaleCache
import com.nuvio.tv.balootv.fuentes.PreferenciasAparato
import com.nuvio.tv.balootv.textos.Frases
import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Pone en marcha el idioma de la aplicación elegido, en el acto y sin cerrar nada: los textos propios ([Frases]), los de los
 * recursos ([LocaleCache]), las fechas (`Locale.setDefault`) y los subtítulos de la versión original. Es el único sitio que los toca, venga la elección de donde venga
 * (Ajustes, la bienvenida o la copia de seguridad).
 *
 * Manda lo guardado en [AlmacenIdioma]. Su copia en una preferencia que se lee sin esperar ([PREFERENCIAS]) es solo para que el
 * primer fotograma salga ya en él. Mientras no se elija nada no se escribe ni se cambia nada: la app sigue al sistema.
 */
object IdiomaEnUso {
    const val PREFERENCIAS = "app_locale"
    private const val ETIQUETA = "locale_tag"

    /** El idioma del sistema de la tele, de antes de poner el elegido; null si no se ha puesto ninguno (es el de siempre). */
    @Volatile private var delSistema: Locale? = null

    /** El del sistema de la tele, se elija lo que se elija en la app: es el que se dice a las fuentes. */
    val aparato: Locale get() = delSistema ?: Locale.getDefault()

    private val _elegido = MutableStateFlow<IdiomaAplicacion?>(null)
    /** El que está puesto por haberlo elegido; null si no se ha elegido ninguno. */
    val elegido: StateFlow<IdiomaAplicacion?> = _elegido.asStateFlow()

    /**
     * Si una pantalla hecha con [enPantalla] tiene que volver a crearse para salir en el [elegido]. Los textos propios cambian solos,
     * pero los de los recursos van con el idioma con el que se creó, y hay unos en español y otros en inglés. Recreada ya coincide,
     * así que no se repite.
     */
    fun hayQueRehacer(elegido: IdiomaAplicacion?, enPantalla: Locale): Boolean =
        elegido != null && Locale.forLanguageTag(elegido.etiqueta).language != enPantalla.language

    /** Al abrir la app, antes de pintar nada y de leer lo guardado. */
    fun alArrancar(preferencias: SharedPreferences) {
        val etiqueta = preferencias.getString(ETIQUETA, null)
        val idioma = IdiomaAplicacion.DISPONIBLES.firstOrNull { it.etiqueta == etiqueta }
        if (idioma == null) LocaleCache.localeTag = "" else poner(idioma)
    }

    /** Lo [guardado], al leerse y cada vez que cambia. Un nombre que esta versión no conoce es como no haber elegido. */
    @Synchronized
    fun aplicar(guardado: String?, preferencias: SharedPreferences) {
        val idioma = IdiomaAplicacion.DISPONIBLES.firstOrNull { it.name == guardado }
        if (idioma != null) {
            if (preferencias.getString(ETIQUETA, null) != idioma.etiqueta) preferencias.edit().putString(ETIQUETA, idioma.etiqueta).apply()
            if (_elegido.value != idioma) poner(idioma)
            return
        }
        // La preferencia decía otra cosa (lo guardado se ha perdido): se vuelve a lo de no haber elegido.
        if (preferencias.contains(ETIQUETA)) preferencias.edit().remove(ETIQUETA).apply()
        if (_elegido.value != null) quitar()
    }

    /**
     * Android puede volver a poner el idioma del sistema con cada cambio de configuración: se apunta [sistema], por si es otro, y
     * se repone el elegido.
     */
    @Synchronized
    fun alCambiarElSistema(sistema: Locale) {
        val idioma = _elegido.value ?: return
        delSistema = sistema
        Locale.setDefault(Locale.forLanguageTag(idioma.etiqueta))
    }

    private fun poner(idioma: IdiomaAplicacion) {
        if (delSistema == null) delSistema = Locale.getDefault()
        LocaleCache.localeTag = idioma.etiqueta
        Locale.setDefault(Locale.forLanguageTag(idioma.etiqueta))
        Frases.fijar(idioma)
        PreferenciasAparato.fijarIdiomaSubtitulos(idioma)
        _elegido.value = idioma
    }

    private fun quitar() {
        delSistema?.let(Locale::setDefault)
        delSistema = null
        LocaleCache.localeTag = ""
        Frases.fijar(IdiomaAplicacion.CASTELLANO)
        PreferenciasAparato.fijarIdiomaSubtitulos(IdiomaAplicacion.CASTELLANO)
        _elegido.value = null
    }
}
