package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.ajustes.SeccionAjustes
import com.nuvio.tv.balootv.ajustes.Subnivel
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.textos.FrasesAjustes

/** «Pósteres», «Calificaciones» y «Agregar más sitios» los nombran otros textos: se llaman igual en todas partes. */
open class FrasesAjustesLatino : FrasesAjustes() {
    override fun explicacionSeccion(s: SeccionAjustes): String = when (s) {
        SeccionAjustes.FUENTES ->
            "De dónde se obtienen los enlaces. Se agregan desde el celular o con el control remoto. Las de subtítulos están en Configuración avanzada."
        SeccionAjustes.REPRODUCCION -> "Qué ocurre al presionar Reproducir y el tamaño de los subtítulos."
        SeccionAjustes.CATALOGO -> "Las plataformas, los pósteres, el tamaño del texto y las filas de Películas y Series."
        SeccionAjustes.AVANZADA ->
            "Fuentes de subtítulos, calidad, audio del anime, teclado y mantenimiento. Los valores predeterminados sirven para la mayoría."
        else -> super.explicacionSeccion(s)
    }

    override val avanzadaEnOriginal: String
        get() = "Fuentes de subtítulos, calidad, teclado y mantenimiento. Los valores predeterminados sirven para la mayoría."

    override fun subnivel(s: Subnivel): String = when (s) {
        Subnivel.CARTELES -> "Pósteres"
        Subnivel.NOTAS -> "Calificaciones"
        else -> super.subnivel(s)
    }

    override fun explicacionSubnivel(s: Subnivel): String = when (s) {
        Subnivel.TRAKT -> "Se vincula con un código desde el celular. Los datos guardados en este dispositivo se conservan al vincular o desvincular."
        Subnivel.SIMKL -> "Alternativa a Trakt. Se vincula con un código desde el celular y los datos guardados en este dispositivo se conservan."
        else -> super.explicacionSubnivel(s)
    }

    // Lo que se lee a la izquierda.
    override val queCambiaLaAplicacionEnOriginal: String
        get() = "Cambia los textos de BalooTV y, en versión original, también los subtítulos, los títulos, los pósteres y las plataformas."
    override val queCambiaElContenido: String
        get() = "Cambia el audio que se busca, los títulos, las sinopsis, los pósteres y las plataformas. En versión original, cada título suena en su idioma, y los subtítulos y lo demás van en el de la aplicación."
    override val teclado: String
        get() = "El de BalooTV se usa con el control remoto, sugiere títulos y permite dictar si hay micrófono. El de Android es el del sistema."
    override val cache: String
        get() = "Borra los pósteres y las fichas guardados en este dispositivo, que se descargan de nuevo al verlos. Lo visto, tu lista y los ajustes se conservan."
    override val restablecerFilas: String get() = "Vuelve a las filas y al orden predeterminados."
    override val primerosPasos: String get() = "Repasa desde el principio los idiomas, el servicio, la cuenta y las fuentes."
    override val letra: String
        get() = "Tamaño de la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los pósteres y la descripción tienen su propio ajuste."
    override val filas: String
        get() = "Qué filas aparecen y en qué orden. Presiona una fila para mostrarla u ocultarla, y los botones de su derecha para cambiarla de lugar."
    override val tematica: String
        get() = "Presiona para mostrar u ocultar la fila. Al mostrarla aparece también en la lista superior, donde se cambia de lugar."
    override fun deTemporada(desde: String, hasta: String, tambienEnInicio: Boolean): String =
        "Aparece del $desde al $hasta${if (tambienEnInicio) ", también en Inicio" else ""}. Presiona para mostrarla u ocultarla."
    override val queHaceElSiguienteAutomatico: String
        get() = "Al llegar a los créditos, el siguiente episodio empieza solo a los 10 segundos. Presiona Atrás para cancelarlo."
    override val difuminarSinVer: String get() = "Difumina la imagen de los episodios sin ver para evitar spoilers."
    override fun audioAnime(a: AudioDelAnime): String =
        "Idioma del anime al presionar Reproducir. ${a.nombre}: ${a.ayuda.replaceFirstChar { it.lowercase() }}."

    // Las cuentas y los servicios.
    override fun estado(e: EstadoServicio?): String = if (e == null) "Verificando…" else super.estado(e)
    override val conTuClave: String get() = "Con tu clave, desde el celular"
    /** Corto, para que a su lado quepa entero lo que pasa al hacerlo. */
    override val pulsaParaDesvincular: String get() = "Presiona otra vez"

    // Reproducción y Catálogo.
    override val alPulsarReproducir: String get() = "Al presionar Reproducir"
    override val pulsaParaRestablecer: String get() = "Presiona otra vez para restablecer"

    // Pósteres.
    override val tamanoDeLosCarteles: String get() = "Tamaño de los pósteres"
    override val datosDelCartel: String get() = "Datos del póster"
    override val cartel: String get() = "Póster"
    override val cartelesRestablecidos: String get() = "Pósteres restablecidos"
    override val queNota: String get() = "Calificación visible"
    override val notaDeCadaWeb: String get() = "Calificación de cada sitio"

    /** El de la calificación en el póster. «Sitio» se leería como una web. */
    override val sitio: String get() = "Lugar"
    override val tusWebs: String get() = "Tus sitios"
    override val anadirMasWebs: String get() = "Agregar más sitios"
    override val comprobandoClave: String get() = "Verificando la clave…"
    override val escribirConElMando: String get() = "Escribirla con el control remoto"
    override val pulsaParaQuitarla: String get() = "Presiona otra vez para quitarla"
    override val generoNotaYAno: String get() = "Género, calificación y año"

    // Tus diseños y configuración avanzada.
    override val pulsaParaBorrarlo: String get() = "Presiona otra vez para borrarlo"
    override val cartelesYFichas: String get() = "Pósteres y fichas"

    /** Qué repasa lo dice la explicación; aquí la lista entera sale cortada. */
    override val servicioCuentaYFuentes: String get() = "Paso a paso"
}
