package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesHeredadas

open class FrasesHeredadasLatino : FrasesHeredadas() {
    override val atrasParaCerrar: String get() = "Presiona Atrás para cerrar"
    override val atrasParaSalir: String get() = "Presiona Atrás de nuevo para salir"
    override val anadidoAMiLista: String get() = "Agregado a Mi lista"
    override val sinAnadirAMiLista: String get() = "No se pudo agregar a Mi lista"
    override val sinAnadirALaLista: String get() = "No se pudo agregar a la lista"
    override val sinActualizarMiLista: String get() = "No se pudo actualizar Mi lista"
    override val sinActualizarElEpisodio: String get() = "No se pudo actualizar el estado del episodio"

    override val preparandoElVideo: String get() = "Preparando el video…"
    override val preparandoYoutube: String get() = "Preparando el video de YouTube…"
    override val youtubeSinAbrir: String get() = "No se pudo abrir este video de YouTube."
    override val enlaceCaducado: String get() = "Este enlace caducó. Buscando otros…"
    override val enlaceCaducadoAlReproducir: String get() = "\n\nEl enlace caducó. Elige otro."
    override val enlaceRetirado: String get() = "\n\nEl enlace caducó o ya no existe. Elige otro."
    override val comprobandoElFormato: String get() = "Verificando el formato…"
    override val servicioSinPreparar: String
        get() = "Tu servicio no pudo preparar este enlace. Elige otro o revisa tu cuenta en Ajustes › Servicios."
    override fun contenidoNoValido(codigo: String): String =
        "El enlace no contiene un video válido. Puede que haya caducado.\n\nElige otro enlace. [$codigo]"
    override fun formatoNoAdmitido(codigo: String): String =
        "Este dispositivo puede no admitir el formato del video. Elige otro enlace. [$codigo]"
    override val apartadoVideo: String get() = "VIDEO"

    // Lo que dice Trakt de Mi lista y de las listas.
    override val traktHaFallado: String get() = "La solicitud a Trakt falló"
    override val sinCrearLaLista: String get() = "No se pudo crear la lista"
    override val sinActualizarLaLista: String get() = "No se pudo actualizar la lista"
    override val sinEliminarLaLista: String get() = "No se pudo eliminar la lista"
    override val sinOrdenarLasListas: String get() = "No se pudieron ordenar las listas"
    override val sinPeliculasDeMiLista: String get() = "No se pudieron obtener las películas de Mi lista"
    override val sinSeriesDeMiLista: String get() = "No se pudieron obtener las series de Mi lista"
    override val sinListasDeTrakt: String get() = "No se pudieron obtener tus listas de Trakt"
    override val sinTitulosDeLaLista: String get() = "No se pudieron obtener los títulos de la lista"
    override val sinQuitarDeMiLista: String get() = "No se pudo quitar de Mi lista"
    override val sinQuitarDeLaLista: String get() = "No se pudo quitar de la lista"
    override val traktCaducado: String get() = "La sesión de Trakt caducó. Vuelve a vincular la cuenta"
    override val traktSinMasListas: String get() = "Tu cuenta de Trakt llegó al límite de listas"

    override val belica: String get() = "Guerra"
    override val suspense: String get() = "Suspenso"
    override val thriller: String get() = "Suspenso"
}
