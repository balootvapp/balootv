package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.carteles.AcabadoCartel
import com.nuvio.tv.balootv.carteles.ArteCartel
import com.nuvio.tv.balootv.carteles.CartelesGuardados
import com.nuvio.tv.balootv.carteles.ColorDePestana
import com.nuvio.tv.balootv.carteles.EscalaNotas
import com.nuvio.tv.balootv.carteles.EstiloCartel
import com.nuvio.tv.balootv.carteles.EtiquetaCartel
import com.nuvio.tv.balootv.carteles.FondoCartel
import com.nuvio.tv.balootv.carteles.FormaCartel
import com.nuvio.tv.balootv.carteles.FormaNotas
import com.nuvio.tv.balootv.carteles.GeneroEnCartel
import com.nuvio.tv.balootv.carteles.LetraCartel
import com.nuvio.tv.balootv.carteles.NotaEnCartel
import com.nuvio.tv.balootv.carteles.ReglaEtiquetas
import com.nuvio.tv.balootv.carteles.SitioNota
import com.nuvio.tv.balootv.carteles.TipoLetraCartel
import com.nuvio.tv.balootv.carteles.VistoEnCartel
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.nota.TextosMdblist

/** Los carteles: lo que se elige en Ajustes, lo que se lee allí, las etiquetas y la vista previa. */
open class FrasesCarteles {
    // Lo que se elige.
    open fun letra(v: LetraCartel): String = when (v) {
        LetraCartel.PEQUENA -> "Pequeña"
        LetraCartel.NORMAL -> "Normal"
        LetraCartel.GRANDE -> "Grande"
        LetraCartel.MUY_GRANDE -> "Muy grande"
    }

    open fun arte(v: ArteCartel): String = when (v) {
        ArteCartel.ORIGINAL -> "Original"
        ArteCartel.LOGOTIPO -> "Con logotipo"
    }

    open fun genero(v: GeneroEnCartel): String = when (v) {
        GeneroEnCartel.NO -> "No"
        GeneroEnCartel.ENTERO -> "Entero"
        GeneroEnCartel.ABREVIADO -> "Abreviado"
    }

    open fun notaEnCartel(v: NotaEnCartel): String = when (v) {
        NotaEnCartel.NINGUNA -> "Ninguna"
        NotaEnCartel.IMDB -> "IMDb"
        NotaEnCartel.MEDIA -> "La media de tus webs"
        NotaEnCartel.CADA -> "La de cada web"
    }

    open fun escala(v: EscalaNotas): String = when (v) {
        EscalaNotas.DE_CADA_WEB -> "La de cada web"
        EscalaNotas.SOBRE_10 -> "Todas sobre 10"
    }

    open fun visto(v: VistoEnCartel): String = when (v) {
        VistoEnCartel.MARCA -> "Con una marca"
        VistoEnCartel.GRIS -> "En gris"
        VistoEnCartel.NO -> "Sin señalar"
    }

    open fun fondo(v: FondoCartel): String = when (v) {
        FondoCartel.DEL_ESTILO -> "El del estilo"
        FondoCartel.NATURAL -> "Natural"
        FondoCartel.COLOR -> "Del color del cartel"
        FondoCartel.NEGRO -> "Negro"
        FondoCartel.NINGUNO -> "Ninguno"
    }

    open fun tipoLetra(v: TipoLetraCartel): String = when (v) {
        TipoLetraCartel.NORMAL -> "Normal"
        TipoLetraCartel.ESTRECHA -> "Estrecha"
        TipoLetraCartel.MARCADA -> "Marcada"
    }

    open fun forma(v: FormaCartel): String = when (v) {
        FormaCartel.TEXTO -> "Solo texto"
        FormaCartel.PILDORA -> "Píldora"
        FormaCartel.MARCO -> "Marco"
        FormaCartel.PESTANA -> "Pestaña"
        FormaCartel.BARRA -> "Barra"
    }

    open fun acabado(v: AcabadoCartel): String = when (v) {
        AcabadoCartel.LIMPIO -> "Limpio"
        AcabadoCartel.SOMBRA -> "Con sombra"
        AcabadoCartel.SUAVE -> "Grande y suave"
        AcabadoCartel.TENIDO -> "Teñido"
        AcabadoCartel.EDITORIAL -> "Editorial"
        AcabadoCartel.CREDITOS -> "Créditos"
        AcabadoCartel.SEGUN_CARTEL -> "Según el cartel"
        AcabadoCartel.EN_COLOR -> "En color"
        AcabadoCartel.TINTE -> "Tinte"
        AcabadoCartel.BORDE -> "Con borde"
        AcabadoCartel.CRISTAL -> "Cristal"
        AcabadoCartel.DEGRADADO -> "Degradado"
    }

    open fun color(v: ColorDePestana): String = when (v) {
        ColorDePestana.DEL_CARTEL -> "El del cartel"
        ColorDePestana.CREMA -> "Crema"
        ColorDePestana.CRISTAL -> "Cristal"
        ColorDePestana.NEGRO -> "Negro"
        ColorDePestana.DEGRADADO -> "Degradado"
    }

    open fun sitio(v: SitioNota): String = when (v) {
        SitioNota.LINEA -> "En la línea"
        SitioNota.COLUMNA -> "A la derecha"
        SitioNota.ABAJO -> "Abajo"
    }

    open fun formaDeNotas(v: FormaNotas): String = when (v) {
        FormaNotas.PILDORAS -> "Píldoras"
        FormaNotas.ANILLOS -> "Anillos"
        FormaNotas.PESTANA -> "Pestaña"
        FormaNotas.BARRA -> "Barra"
        FormaNotas.GRIS -> "En gris"
        FormaNotas.ICONOS -> "Solo iconos"
    }

    open fun estilo(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "Clásico"
        EstiloCartel.ENTRADA -> "Entrada"
        EstiloCartel.ESENCIAL -> "Esencial"
        EstiloCartel.VALORACIONES -> "Valoraciones"
        EstiloCartel.RESPLANDOR -> "Resplandor"
        EstiloCartel.EDITORIAL -> "Editorial"
        EstiloCartel.NOTCH -> "Notch"
        EstiloCartel.NOIR -> "Noir"
        EstiloCartel.GLASS -> "Glass"
        EstiloCartel.RINGS -> "Rings"
    }

    open fun descripcion(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "El cartel original, sin datos añadidos."
        EstiloCartel.ENTRADA -> "Una entrada de cine del color de cada cartel. La línea de puntos muestra tu progreso."
        EstiloCartel.ESENCIAL -> "El género y la nota, debajo del título."
        EstiloCartel.VALORACIONES -> "La nota y el año, en una etiqueta."
        EstiloCartel.RESPLANDOR -> "El color del cartel sube desde abajo."
        EstiloCartel.EDITORIAL -> "Estilo de revista, con letra marcada en mayúsculas."
        EstiloCartel.NOTCH -> "Pestañas claras unidas al borde, con las notas arriba a la derecha."
        EstiloCartel.NOIR -> "Como Notch, en negro y con letra marcada."
        EstiloCartel.GLASS -> "El género y la nota en una placa de cristal, sobre el cartel difuminado."
        EstiloCartel.RINGS -> "Cada nota dentro de un anillo, debajo del título."
    }

    // La etiqueta de arriba de un cartel.
    open fun etiqueta(v: EtiquetaCartel): String = when (v) {
        EtiquetaCartel.PROXIMAMENTE -> "Próximamente"
        EtiquetaCartel.NOVEDAD -> "Novedad"
        EtiquetaCartel.TEMPORADA_NUEVA -> "Temporada nueva"
        EtiquetaCartel.OSCAR -> "Óscar"
        EtiquetaCartel.EMMY -> "Emmy"
    }

    // Lo que se lee en las filas de Ajustes.
    open fun retoques(cuantos: Int): String = when (cuantos) {
        0 -> "Sin cambios"
        1 -> "1 cambio"
        else -> "$cuantos cambios"
    }

    open fun estiloModificado(e: EstiloCartel): String = estilo(e) + ", modificado"

    /** De las cuatro marcas, cuántas están puestas. */
    open fun marcas(cuantas: Int): String = when (cuantas) {
        4 -> "Todas"
        0 -> "Ninguna"
        else -> "$cuantas de 4"
    }

    open val sinNotas: String get() = "Ninguna"
    open val soloImdb: String get() = "IMDb"
    open val eligeAlgunaWeb: String get() = "Elige alguna web"

    open fun webs(cuantas: Int): String = if (cuantas == 1) "1 web" else "$cuantas webs"

    open fun mediaDeWebs(cuantas: Int): String = "Media de ${webs(cuantas)}"

    open fun websEnSitio(cuantas: Int, s: SitioNota): String = "${webs(cuantas)}, ${sitio(s).lowercase()}"

    /** Las etiquetas activadas, en una lista. */
    open fun etiquetas(novedades: Boolean, premios: Boolean, proximamente: Boolean): String =
        listOfNotNull("novedades".takeIf { novedades }, "premios".takeIf { premios }, etiqueta(EtiquetaCartel.PROXIMAMENTE).lowercase().takeIf { proximamente })
            .let { l -> if (l.size > 1) l.dropLast(1).joinToString(", ") + " y " + l.last() else l.firstOrNull() ?: "ninguna" }.replaceFirstChar { it.uppercase() }

    // «Tus diseños».
    open fun conCambios(nombre: String): String = nombre + ", con cambios"

    open fun guardados(cuantos: Int): String = when (cuantos) {
        0 -> "Ninguno"
        1 -> "1 guardado"
        else -> "$cuantos guardados"
    }

    open fun maximo(cuantos: Int): String = "Máximo $cuantos"
    open val yaGuardado: String get() = "Ya guardado"

    /** El nombre de un diseño que se guardó sin él. */
    open val disenoSinNombre: String get() = "Personalizado"

    /** El que se le pone a uno nuevo; queda guardado así. */
    open fun disenoNuevo(numero: Int): String = "$disenoSinNombre $numero"

    // Por qué una fila está apagada.
    open val sinTexto: String get() = "Sin texto"
    open val noEnEntrada: String get() = "No en Entrada"
    open val soloConLogotipo: String get() = "Solo con logotipo"
    open val noCambiaLaNota: String get() = "No cambia la nota"
    open val enLaPestana: String get() = "En la pestaña"
    open val noTiene: String get() = "No tiene"
    open val soloConPestanas: String get() = "Solo con pestañas"
    open val conCadaWeb: String get() = "Con cada web"
    open val anadeTuClave: String get() = "Añade tu clave de MDBList"
    open val sinUsar: String get() = "Sin usar"

    // Lo que se lee a la izquierda, según la fila enfocada.
    open val comoSeVen: String get() = "Cómo se ven los carteles en toda la app."
    open val tamano: String get() = "Más grandes se ven mejor de lejos, pero caben menos en cada fila."
    open val letra: String get() = "Para el género, el año y las notas, en todos los estilos. Si una línea no cabe, se ajusta o el género aparece abreviado."
    open val genero: String get() = "Va debajo del título. Abreviado acorta los largos, como Sci-Fi o Docu."
    open val ano: String get() = "Va debajo del título. En una serie empezada se muestra tu episodio."
    open val notas: String get() = "Qué notas se ven, dónde y de qué webs."
    open val escala: String get() = "La de cada web, como 8,2 en IMDb o 86% en Rotten Tomatoes, o todas sobre 10 para compararlas."
    open val etiquetas: String get() = "Los avisos de la parte superior del cartel."
    open val novedades: String get() = "Lo que se puede ver en casa desde hace ${ReglaEtiquetas.DIAS_NOVEDAD} días o menos, también una temporada nueva. Baja un poco las marcas de arriba para dejarle sitio."
    open val premios: String get() = "Las ganadoras de un Óscar o un Emmy. Si el título lleva otra etiqueta, se muestra esa."
    open val porSalir: String get() = "Lo que aún no se puede ver en casa, como un estreno en cines. Va en gris y sin notas."
    open val masWebs: String get() = "Crea una cuenta gratuita en ${TextosMdblist.WEB} y copia tu clave en Preferences › API. Con ella llegan las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd."
    open val clave: String get() = "Con ella llegan las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd. Está cifrada en este dispositivo."
    open val cambiarClave: String get() = "Sustituye la clave de MDBList guardada en este dispositivo."
    open val quitarClave: String get() = "Quedan IMDb y TMDB. Las webs que tenías elegidas vuelven si añades otra clave."
    open val marcas: String get() = "El logo de la plataforma, el progreso, Mi lista y lo ya visto."
    open val plataforma: String get() = "La plataforma donde está disponible, arriba a la izquierda."
    open val porDondeVas: String get() = "Una barra en la parte inferior con lo que llevas visto. En el estilo Entrada son los puntos de la línea."
    open val miLista: String get() = "Un marcador en lo que has guardado. En lo ya visto solo aparece la marca de visto."
    open val visto: String get() = "Cómo se distingue lo que ya has visto."
    open val restablecer: String get() = "Vuelve a los carteles por defecto. Tus diseños guardados se conservan."
    open val disenos: String get() = "Guarda los carteles con un nombre y cambia de unos a otros."
    open val retocar: String get() = "El fondo, la letra, la forma y el color del estilo elegido. Cada estilo recuerda sus cambios."
    open val nombre: String get() = "Hasta ${CartelesGuardados.LARGO_NOMBRE} letras. Por ejemplo, Cine de noche."
    open val sinGuardar: String get() = "Los carteles que tenías antes de cambiar de diseño."
    open val guardarCambios: String get() = "Sustituye lo guardado por lo que ves ahora."
    open val borrar: String get() = "Se quita de tus diseños. Los carteles no cambian."
    open val guardarNuevo: String get() = "Guarda los carteles como están ahora. Su tamaño va aparte y no cambia con el diseño."
    open val fondo: String get() = "El degradado de la parte inferior, para que el texto se lea bien."
    open val tipoLetra: String get() = "La del género, el año y la nota que va con ellos."
    open val acabado: String get() = "El color y el relieve de la forma elegida."

    open fun explicaNota(n: NotaEnCartel): String = when (n) {
        NotaEnCartel.NINGUNA -> "Los carteles, sin notas."
        NotaEnCartel.IMDB -> "La nota de IMDb. Si no la tiene, se muestra la de TMDB o ninguna."
        NotaEnCartel.MEDIA -> "Una sola nota sobre 10, con la media de las webs que elijas. La calcula BalooTV."
        NotaEnCartel.CADA -> "Una nota por web, con su logotipo. Si a un título le falta alguna, no se sustituye por otra."
    }

    open fun explicaSitio(s: SitioNota): String =
        if (s == SitioNota.COLUMNA) "En columna. Lo ya visto y Mi lista pasan a la izquierda, bajo la plataforma." else "En fila, debajo del título."

    /** [sinCrecer]: con la fila de notas llena, su letra ya no crece. */
    open fun cabenPorCartel(maximo: Int, sinCrecer: Boolean): String =
        "Caben $maximo por cartel." + if (sinCrecer) " Con ${if (maximo > 4) "cuatro o más" else "cuatro"}, su letra no puede crecer." else ""

    open val letraSinCrecer: String get() = "$letra Con cuatro notas abajo, la de las notas no puede crecer."

    open val webConClave: String get() = "Llega con tu clave gratuita de MDBList, en «Añadir más webs»."
    open val webEnLaMedia: String get() = "Cuenta para la media."
    open fun webEnCadaUna(maximo: Int): String = "Caben $maximo por cartel. Aparecen las primeras de la lista que tenga cada título."
    open val webSinUsar: String get() = "Se usa con la media de tus webs o con la nota de cada una."

    open fun estadoMdblist(e: EstadoMdblist): String? = when (e) {
        EstadoMdblist.AGOTADA -> "Las consultas de hoy a MDBList se han agotado. Las notas que faltan llegan mañana."
        EstadoMdblist.CLAVE_MALA -> "MDBList no reconoce tu clave. Cámbiala para seguir viendo todas las notas."
        else -> null
    }

    open val formaConNotasAbajo: String get() = "Con las notas abajo no caben la pestaña ni la barra."
    open val formaDeLosDatos: String get() = "Cómo van el género, la nota y el año."
    open val colorDeLaEntrada: String get() = "El de la parte inferior de la entrada."
    open val colorDeLasPestanas: String get() = "El de todo lo que va en una pestaña."
    open fun restablecerEstilo(e: EstiloCartel): String = "Deja ${estilo(e)} con sus valores por defecto, también los datos del cartel."
    open fun disenoPorUsar(resumen: String): String = "$resumen. Pulsa para usarlo."
    open val disenoConCambios: String get() = "Tiene cambios sin guardar. Pulsa para deshacerlos."
    open fun disenoEnUso(resumen: String): String = "$resumen. Es el que está en uso."
    open val originalTapado: String get() = "El original ya incluye el título y los datos añadidos pueden taparlo. Con logotipo no ocurre."
    open val originalOLogotipo: String get() = "El original incluye el título en la imagen. Con logotipo, la imagen va sin texto y el título en la parte inferior."

    // El ejemplo y la vista previa de los carteles.
    open val ejemploEpisodio: String get() = "T2 · E4"
    open fun ejemploSerieAMedias(queda: String): String = "T2 · E4 · $queda"
    open val ejemploSiguiente: String get() = "T1 · E6"
    open val verEnPantalla: String get() = "Ver en pantalla"
    open val vistaSinConexion: String get() = "Sin conexión a internet. La vista previa se muestra al recuperarla."
    open val inicioSinConexion: String get() = "Sin conexión a internet. Pulsa Atrás y vuelve cuando la recuperes."
    open val pieVistaPrevia: String get() = "Vista previa. Pulsa Atrás para volver."
    open val seguirViendo: String get() = "Seguir viendo"
    open val paraTi: String get() = "Para ti"
    open val masVisto: String get() = "Lo más visto de la semana"
    open val imprescindibles: String get() = "Imprescindibles"
}
