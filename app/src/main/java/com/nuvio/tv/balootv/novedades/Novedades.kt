package com.nuvio.tv.balootv.novedades

import androidx.annotation.DrawableRes
import com.nuvio.tv.R
import com.nuvio.tv.balootv.actualizador.VersionUtils

/** Una novedad: su imagen (en `drawable-nodpi`, WebP de 1216 × 684, de `scripts/balootv/imagenes_novedades.py`), un título corto y una línea. */
data class Novedad(val titulo: String, val linea: String, @DrawableRes val imagen: Int? = null)

/**
 * Lo que se enseña una vez al abrir la app recién actualizada ([PantallaNovedades]). Se escribe a mano en cada versión:
 * solo lo que se nota al usarla, lo más llamativo primero. Lo normal son de tres a cinco cosas y [MAXIMO] es el tope, para
 * una versión que trae muchas. Una versión sin nada aquí no enseña nada; `publicar.py` avisa si falta la que se va a
 * publicar. Solo se guardan las de la versión que se publica: las de las anteriores ya no las ve nadie.
 *
 * Cada línea, de 85 letras como mucho: con más, en la letra Normal no cabe y pierde la última palabra. La imagen es
 * opcional, pero la llevan todas o ninguna (lo vigila `NovedadesTest`). Las imágenes salen a todo el mundo: sin carteles, títulos ni
 * logotipos reales y sin nombres ni direcciones de fuentes. Se pintan en `ImagenesNovedades` (banco de capturas), con los
 * títulos inventados de la demo; las de una versión anterior se borran al escribir las de la nueva.
 */
object Novedades {
    const val MAXIMO = 8

    private val POR_VERSION: Map<String, List<Novedad>> = mapOf(
        "1.3.0" to listOf(
            Novedad("Estilos y tamaños de cartel", "Diez estilos y tres tamaños en Ajustes › Catálogo › Carteles, con «Ver en pantalla».", R.drawable.novedad_carteles),
            Novedad("Notas, etiquetas y premios", "En cada cartel, las notas que elijas y etiquetas de novedad, Óscar o Emmy.", R.drawable.novedad_notas),
            Novedad("Filas de Películas y Series", "En Ajustes › Catálogo puedes ordenarlas, ocultarlas y añadir filas temáticas.", R.drawable.novedad_filas),
            Novedad("Episodios de esta semana", "Una fila de Inicio con los episodios de los próximos 7 días de las series que sigues.", R.drawable.novedad_episodios),
            Novedad("Tamaño del texto", "En Ajustes › Catálogo, Normal, Grande o Muy grande para menús, fichas y listas.", R.drawable.novedad_texto),
            Novedad("Configuración avanzada", "Una sección nueva de Ajustes con las opciones menos habituales, por grupos.", R.drawable.novedad_avanzada),
            Novedad("Ocultar lo ya visto", "En Configuración avanzada › Catálogo. Afecta a Películas, Series y Anime.", R.drawable.novedad_visto),
            Novedad("Buscar a pantalla completa", "Al pasar a los resultados, el teclado se recoge. Con Atrás vuelve con lo escrito.", R.drawable.novedad_buscar),
        ),
    )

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
