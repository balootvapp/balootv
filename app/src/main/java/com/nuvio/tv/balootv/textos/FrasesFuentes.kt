package com.nuvio.tv.balootv.textos

/** Las fuentes y los enlaces: la lista de «Cambiar enlace», las pantallas de fuentes y lo que se dice al añadir una. */
open class FrasesFuentes {
    // Las cabeceras y los avisos de la lista de enlaces.
    open val recomendado: String get() = "Recomendado"
    open val menosDe1080: String get() = "Menos de 1080p"
    open val sinPreparar: String get() = "Sin preparar"
    open val enDuda: String get() = "En duda"
    open val grupoVersionOriginal: String get() = "Versión original"
    open val ocultarEnDuda: String get() = "Ocultar en duda"
    open fun verEnDuda(n: Int): String = "Ver $n en duda"
    open val enReproduccion: String get() = "En reproducción"

    // Por qué la recomendada no es la primera de la lista.
    open val noReproduce4k: String get() = "Este dispositivo no reproduce 4K"
    open val noReproduceEsaResolucion: String get() = "Este dispositivo no reproduce esa resolución"
    open val noReproduceDolbyVision: String get() = "Este dispositivo no reproduce Dolby Vision"
    open val masLigero: String get() = "Más ligero"
    open val tituloConfirmado: String get() = "Título confirmado"
    open val igualQueElAnterior: String get() = "Igual que el episodio anterior"
    open val dePrimerServicio: String get() = "De tu primer servicio"
    open val masFiable: String get() = "Más fiable"
    open val mejorSonido: String get() = "Mejor sonido"
    open val menosComprimido: String get() = "Menos comprimido"

    /** Por qué una fuente no ha dado enlaces: acaba de decir que se le pide demasiado y no se le pregunta. */
    open val descansando: String get() = "descansando tras un 429"

    /** El nombre provisional de una fuente cuya dirección no dice su servidor. */
    open val sinServidor: String get() = "(dirección)"

    // El panel.
    open val cambiarEnlace: String get() = "Cambiar enlace"
    open val otrasOpciones: String get() = "Otras opciones · 1080p o más"
    open val noEsEsteTitulo: String get() = "No es este título"
    open val buscandoEnlaces: String get() = "Buscando enlaces…"
    open val ahoraNo: String get() = "Ahora no"

    // Al añadir una fuente.
    open fun anadida(nombre: String): String = "Añadida: $nombre"
    open fun anadidaDeSubtitulos(nombre: String): String = "Añadida como fuente de subtítulos: $nombre"
    open fun unicaDeSubtitulos(nombre: String): String = "$nombre es tu única fuente de subtítulos. Añade otra antes de quitarla"
    open val noEsDireccion: String get() = "La dirección no es válida. Tiene que empezar por https://"
    open val repetida: String get() = "Ya estaba añadida"
    open val necesitaServicio: String get() = "Necesita un servicio. Vincula antes tu cuenta en Ajustes › Servicios"
    open fun guardada(servicio: String): String = "Guardada. Se usará cuando vincules $servicio en Ajustes › Servicios"
    open val noResponde: String get() = "No responde. Comprueba la dirección o prueba más tarde"
    open val noEsFuente: String get() = "La dirección no es de una fuente válida"
    open fun sinConfigurar(nombre: String): String = "$nombre está sin configurar. Configúrala en su web y pega la dirección que te dé"
    open fun sinEnlacesNiSubtitulos(nombre: String): String = "$nombre no ofrece enlaces ni subtítulos"
    open fun sinSubtitulos(nombre: String): String = "$nombre no ofrece subtítulos"
    open fun esDeEnlaces(nombre: String): String = "$nombre es una fuente de enlaces. Añádela en Ajustes › Fuentes"
    open fun noPreparadaPara(nombre: String, servicio: String, marcador: String): String =
        "$nombre no está preparada para $servicio. Falta $marcador en la dirección"
    open fun soloTorrents(nombre: String): String =
        "$nombre solo ofrece torrents. Falta en la dirección la parte de tu servicio ({torbox}, {realdebrid}, {premiumize} o {alldebrid})"

    // La guía.
    /** Para quien llega sin ninguna fuente: qué le falta y quién lo pone. */
    open val sinContenido: String get() = "BalooTV no incluye películas ni series. Las fuentes las añades tú."
    open val pegaTusFuentes: String get() = "Pega aquí las direcciones de tus fuentes."
    open val pegaFuenteDeSubtitulos: String get() = "Pega aquí la dirección de una fuente de subtítulos."

    /** Cómo se añade una fuente (nunca cuáles: BalooTV no recomienda ninguna). */
    open val guia: String
        get() = sinContenido + " Escanea el código con el móvil y añade una o varias direcciones, una por línea (acaban en manifest.json). " +
            "Donde va la clave de tu servicio, escribe {torbox} y BalooTV pone la del servicio que uses. " +
            "Si la configuras en su web con tu servicio, pega la dirección que te dé, sin vincularlo."

    // Cuando un título no se puede reproducir.
    open val sinImdb: String
        get() = "Este título aún no tiene ficha en IMDb, necesaria para buscar enlaces. " +
            "Suele aparecer a los pocos días del estreno."
    open val ningunaFuenteLoAdmite: String get() = "Ninguna de tus fuentes admite este título."
    open val faltanFuentes: String get() = "Faltan tus fuentes"
    open val enlaceTorrent: String
        get() = "La fuente de este enlace no está preparada para tu servicio (falta " +
            "{torbox}, {realdebrid}, {premiumize} o {alldebrid} en la dirección). Elige otro enlace o corrige la fuente en Ajustes."
    open val preparandoEnlace: String get() = "Preparando el enlace…"

    // La pantalla de fuentes.
    open val tituloEnlaces: String get() = "Fuentes"
    open val tituloSubtitulos: String get() = "Fuentes de subtítulos"

    open fun instaladasDeEnlaces(n: Int): String =
        when (n) { 0 -> "Sin fuentes de enlaces"; 1 -> "1 fuente de enlaces"; else -> "$n fuentes de enlaces" }

    open fun instaladasDeSubtitulos(n: Int): String =
        when (n) { 0 -> "Sin fuentes de subtítulos"; 1 -> "1 fuente de subtítulos"; else -> "$n fuentes de subtítulos" }

    open val codigoQr: String get() = "Código QR para añadir fuentes desde el móvil"
    open val escaneaOEntra: String get() = "Con el móvil en la misma red que este dispositivo, escanea el código o entra en:"
    open val unSoloEnvio: String get() = "Cada código sirve para un solo envío."
    open val sinRedLocal: String get() = "Este dispositivo no tiene red local. Escribe la dirección con el mando."
    open val preparandoCodigo: String get() = "Preparando el código para el móvil…"
    open val escribirConElMando: String get() = "Escribir con el mando"
    open val comprobarYAnadir: String get() = "Comprobar y añadir"
    open val comprobando: String get() = "Comprobando…"
    open fun pulsaOtraVezParaQuitar(nombre: String): String = "Pulsa otra vez para quitar $nombre"
    open val cambiarNombre: String get() = "Cambiar nombre"
    open fun cambiarNombreDe(nombre: String): String = "$cambiarNombre de $nombre"
    open fun volverA(nombre: String): String = "Volver a «$nombre»"
    open val guardar: String get() = "Guardar"
    open val subir: String get() = "Subir"
    open val bajar: String get() = "Bajar"

    // Lo que dice de sí cada fuente en su fila.
    open val sinRespuesta: String get() = "Sin respuesta"
    open val desactivado: String get() = "desactivado"
    open val papelFuente: String get() = "Fuente"
    open val papelFichas: String get() = "Fichas y catálogo"
    open val papelSubtitulos: String get() = "Subtítulos"
    open val papelOtros: String get() = "Otros"
    open val noHaRespondido: String
        get() = "No ha respondido al abrir la app y no se usará hasta que responda. Si continúa así, quítala y vuelve a añadirla."
    open val soloDaFichas: String get() = "Datos de las fichas que TMDB no tiene."

    /** «TorBox», «TorBox y AllDebrid», «TorBox, Premiumize y AllDebrid». */
    open fun enLlano(nombres: List<String>): String = when (nombres.size) {
        0 -> ""
        1 -> nombres[0]
        else -> nombres.dropLast(1).joinToString(", ") + " y " + nombres.last()
    }

    // «Cómo mostrar los enlaces».
    open val comoMostrar: String get() = "Cómo mostrar los enlaces"
    open val siempreSeMuestran: String
        get() = "La calidad, el tipo, el tamaño, el idioma y si está preparado se muestran siempre."
    open val fuente: String get() = "Fuente"
    open val quienOfrece: String get() = "Quién ofrece el enlace"
    open val servicio: String get() = "Servicio"
    open val nombreDelArchivo: String get() = "Nombre del archivo"
    open val enUnaLinea: String get() = "En una línea"
    open val seVe: String get() = "Se ve"
    open val soloConVarios: String get() = "Solo con varios"
    open val siempre: String get() = "Siempre"
    open val nunca: String get() = "Nunca"
    open val ejemploFuente: String get() = "Mi fuente"
    open val ejemploOtraFuente: String get() = "Otra fuente"

    // «Calidad automática».
    open val calidadEquilibrada: String get() = "Equilibrada"
    open val ayudaEquilibrada: String get() = "Buena calidad sin archivos muy grandes"
    open val calidadMaxima: String get() = "Máxima"
    open val ayudaMaxima: String get() = "La mejor calidad que admite este dispositivo. Necesita una buena conexión"
}
