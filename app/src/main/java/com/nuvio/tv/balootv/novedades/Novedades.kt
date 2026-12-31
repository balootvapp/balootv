package com.nuvio.tv.balootv.novedades

import androidx.annotation.DrawableRes
import com.nuvio.tv.R
import com.nuvio.tv.balootv.actualizador.VersionUtils
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.textos.Frases

/** Una novedad: su imagen (en `drawable-nodpi`, WebP de 1216 × 684, de `scripts/balootv/imagenes_novedades.py`), un título corto y una línea. */
data class Novedad(val titulo: String, val linea: String, @DrawableRes val imagen: Int? = null)

/**
 * Lo que se enseña una vez al abrir la app recién actualizada ([PantallaNovedades]). Se escribe a mano en cada versión:
 * solo lo que se nota al usarla, lo más llamativo primero. Lo normal son de tres a cinco cosas y [MAXIMO] es el tope, para
 * una versión que trae muchas. Una versión sin nada aquí no enseña nada; `publicar.py` avisa si falta la que se va a
 * publicar. Solo se guardan las de una versión, la que se publica o la siguiente, porque las de las anteriores ya no las ve
 * nadie. Las de la siguiente pueden estar ya escritas y con sus imágenes: no se ven hasta subir la versión, y al subirla no hay
 * que tocar nada aquí.
 *
 * El título y la línea de cada una se escriben en `textos/FrasesNovedades.kt`; aquí van la versión, el orden y la imagen.
 *
 * Cada línea, de 85 letras como mucho: con más, en la letra Normal no cabe y pierde la última palabra. La imagen es
 * opcional, pero la llevan todas o ninguna (lo vigila `NovedadesTest`). Las imágenes salen a todo el mundo: sin carteles, títulos ni
 * logotipos reales (salvo los de las plataformas en que está BalooTV) y sin nombres ni direcciones de fuentes. Se pintan en `ImagenesNovedades` (banco de capturas), con los
 * títulos inventados de la demo; las de una versión anterior se borran al escribir las de la nueva.
 */
object Novedades {
    const val MAXIMO = 8

    private val POR_VERSION: Map<String, List<Novedad>>
        get() = Frases.novedades.let { f ->
            mapOf(
                "1.4.0" to listOf(
                    Novedad(f.plataformasTitulo, f.plataformasLinea, R.drawable.novedad_plataformas),
                    Novedad(f.idiomasTitulo, f.idiomasLinea, enSuIdioma(R.drawable.novedad_idiomas, latino = R.drawable.novedad_idiomas_latino, ingles = R.drawable.novedad_idiomas_ingles)),
                    Novedad(f.personajeTitulo, f.personajeLinea, enSuIdioma(R.drawable.novedad_personaje, ingles = R.drawable.novedad_personaje_ingles)),
                    Novedad(f.dejarTitulo, f.dejarLinea, enSuIdioma(R.drawable.novedad_dejar, latino = R.drawable.novedad_dejar_latino, ingles = R.drawable.novedad_dejar_ingles)),
                    Novedad(f.subtitulosTitulo, f.subtitulosLinea, enSuIdioma(R.drawable.novedad_subtitulos, ingles = R.drawable.novedad_subtitulos_ingles)),
                    Novedad(f.historialTitulo, f.historialLinea, enSuIdioma(R.drawable.novedad_historial, ingles = R.drawable.novedad_historial_ingles)),
                ),
            )
        }

    /** Las que llevan texto van con el de la aplicación. Sin [latino], en latino sale igual que en castellano. */
    @DrawableRes
    private fun enSuIdioma(@DrawableRes castellano: Int, @DrawableRes ingles: Int, @DrawableRes latino: Int = castellano): Int = when (Frases.idioma) {
        IdiomaAplicacion.CASTELLANO -> castellano
        IdiomaAplicacion.LATINO -> latino
        IdiomaAplicacion.INGLES -> ingles
    }

    /** La versión para la que están escritas, para las pruebas y las capturas: la de ahora o la siguiente. */
    internal val escritas: String get() = POR_VERSION.keys.single()

    fun de(version: String): List<Novedad> = POR_VERSION[VersionUtils.normalize(version)].orEmpty().take(MAXIMO)
}

/** Qué hacer al abrir la app. */
enum class AlAbrir { ENSENAR, GUARDAR, NADA }

object ReglaNovedades {
    /**
     * [vista]: la última versión cuyas novedades se cerraron; null si no hay (viene de una versión sin esta pantalla) o
     * no se entiende. En una instalación nueva ([primerArranque]) se apunta la versión sin enseñar nada: para quien
     * empieza todo es nuevo. Volver a una versión anterior no hace nada, para no repetirlas al actualizar otra vez.
     */
    fun alAbrir(instalada: String, vista: String?, primerArranque: Boolean, hayNovedades: Boolean): AlAbrir = when {
        primerArranque -> AlAbrir.GUARDAR
        VersionUtils.parse(vista) != null && !VersionUtils.isRemoteNewer(instalada, vista) -> AlAbrir.NADA
        hayNovedades -> AlAbrir.ENSENAR
        else -> AlAbrir.GUARDAR
    }
}
