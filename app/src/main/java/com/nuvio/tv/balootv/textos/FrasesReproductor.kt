package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.reproductor.Salto

/**
 * Lo que se ve sobre el vídeo: controles, saltos, siguiente episodio, panel de audio y subtítulos, pausa y los avisos al
 * cambiar de enlace. Las frases que dicen en qué idioma se quiere ver van en [FrasesContenido].
 */
open class FrasesReproductor {
    // Los controles.
    open val pausa: String get() = "Pausa"
    open val reproducir: String get() = "Reproducir"
    open val audioYSubtitulos: String get() = "Audio y subtítulos"
    open val cambiarEnlace: String get() = "Cambiar enlace"
    open val episodios: String get() = "Episodios"
    open val siguienteEpisodio: String get() = "Siguiente episodio"
    open val detenerAlAcabar: String get() = "Detener al acabar"
    open val seDetendraAlAcabar: String get() = "Se detendrá al acabar"
    open val imagen: String get() = "Imagen"
    open val reintentar: String get() = "Reintentar"

    // Saltos y créditos.
    open fun saltar(tipo: Salto.Tipo): String = when (tipo) {
        Salto.Tipo.INTRO -> "Saltar intro"
        Salto.Tipo.RESUMEN -> "Saltar resumen"
        Salto.Tipo.CREDITOS -> "Saltar créditos"
    }

    /** El primer Atrás en los créditos: [escena] es lo que dice la ficha («Escena poscréditos»…). */
    open fun avisoEscena(escena: String): String =
        "Tiene ${escena.replaceFirstChar(Char::lowercase)}. Pulsa Atrás otra vez para salir"

    // La tarjeta de siguiente episodio y «¿Sigues viendo?».
    /** "T1 · E2 · El camino real", como en las fichas; [titulo], ya recortado o null. */
    open fun episodio(temporada: Int, episodio: Int, titulo: String?): String =
        listOfNotNull(if (temporada == 0) "Especial $episodio" else "T$temporada · E$episodio", titulo).joinToString(" · ")

    open fun empiezaEn(segundos: Int): String = "Empieza en $segundos s"
    open val aunNoEstrenado: String get() = "Aún no se ha estrenado"
    open val okParaVerlo: String get() = "Pulsa OK para verlo"
    open val okParaVerloAhora: String get() = "Pulsa OK para verlo ahora"
    open val siguesViendo: String get() = "¿Sigues viendo?"
    open fun seDetieneEn(segundos: Int): String = "se detiene en $segundos s"
    open val seguirViendo: String get() = "Seguir viendo"
    open val salir: String get() = "Salir"

    // El panel de audio y subtítulos.
    open val audio: String get() = "Audio"
    open val subtitulos: String get() = "Subtítulos"
    open val soloForzados: String get() = "Solo forzados"
    open val desactivados: String get() = "Desactivados"

    /** Ninguna fuente de subtítulos ha contestado, así que no se sabe si los hay. */
    open val subtitulosSinPreguntar: String get() = "No se ha podido preguntar por los subtítulos"

    /** La fila que despliega los subtítulos de otros idiomas, cuando no los hay en el que se busca. */
    open val verOtrosIdiomas: String get() = "Ver otros idiomas"
    open val ocultarOtrosIdiomas: String get() = "Ocultar otros idiomas"
    open val restablecer: String get() = "Restablecer"
    open val sincronizar: String get() = "Sincronizar"
    open val retrasados: String get() = "Retrasados"
    open val adelantados: String get() = "Adelantados"

    // Cómo llena la imagen la pantalla.
    open val imagenAjustar: String get() = "Ajustar"
    open val imagenRellenar: String get() = "Rellenar"
    open val imagenEstirar: String get() = "Estirar"

    /** «+0,25 s»: el [signo] ya viene puesto y las [centesimas], con sus dos cifras. */
    open fun segundosDeRetraso(signo: String, segundos: Int, centesimas: String): String = "$signo$segundos,$centesimas s"

    // El anime sin subtítulos (el título va en [FrasesContenido]).
    open fun cabeceraJapones(cabecera: String): String = "$cabecera · Japonés"

    open fun animeSinSubsTexto(esEpisodio: Boolean): String {
        val la = if (esEpisodio) "lo" else "la"
        return "Puedes ver$la sin subtítulos o dejar$la para más tarde."
    }

    open val verSinSubtitulos: String get() = "Ver sin subtítulos"
    open val ahoraNo: String get() = "Ahora no"

    // La pausa.
    open val enPausa: String get() = "En pausa"
    open val okParaSeguir: String get() = "Pulsa OK para seguir viendo"

    // Por qué se cambia de enlace.
    open val enlaceSinVideo: String get() = "Este enlace no contiene el vídeo"
    open val enlaceNoResponde: String get() = "Este enlace no responde"
    open val enlaceNoArranca: String get() = "Este enlace no arranca"
    open val enlaceNoFunciona: String get() = "Este enlace no funciona"
    open val enlaceNoListo: String get() = "Este enlace aún no está listo"
    open val allDebridPideAutorizacion: String get() = "AllDebrid pide autorización"
    open val enlaceDescartado: String get() = "Enlace descartado"

    /** [motivo] es uno de los de arriba y [enlace], la línea que describe al que se va a probar. */
    open fun probandoElSiguiente(motivo: String, enlace: String): String = "$motivo. Probando el siguiente: " + enlace

    open fun eligeOtro(motivo: String): String = "$motivo. Elige otro"
}
