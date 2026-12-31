package com.nuvio.tv.balootv.textos.ingles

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
import com.nuvio.tv.balootv.textos.FrasesCarteles

/** El estilo «Valoraciones» es «Scores», porque «Ratings» ya es el apartado de al lado. */
open class FrasesCartelesIngles : FrasesCarteles() {
    // Lo que se elige.
    override fun letra(v: LetraCartel): String = when (v) {
        LetraCartel.PEQUENA -> "Small"
        LetraCartel.NORMAL -> "Normal"
        LetraCartel.GRANDE -> "Large"
        LetraCartel.MUY_GRANDE -> "Extra large"
    }

    override fun arte(v: ArteCartel): String = when (v) {
        ArteCartel.ORIGINAL -> "Original"
        ArteCartel.LOGOTIPO -> "With logo"
    }

    override fun genero(v: GeneroEnCartel): String = when (v) {
        GeneroEnCartel.NO -> "Off"
        GeneroEnCartel.ENTERO -> "Full"
        GeneroEnCartel.ABREVIADO -> "Short"
    }

    override fun notaEnCartel(v: NotaEnCartel): String = when (v) {
        NotaEnCartel.NINGUNA -> "None"
        NotaEnCartel.IMDB -> "IMDb"
        NotaEnCartel.MEDIA -> "Average of your sites"
        NotaEnCartel.CADA -> "One per site"
    }

    override fun escala(v: EscalaNotas): String = when (v) {
        EscalaNotas.DE_CADA_WEB -> "Each site’s own"
        EscalaNotas.SOBRE_10 -> "All out of 10"
    }

    override fun visto(v: VistoEnCartel): String = when (v) {
        VistoEnCartel.MARCA -> "With a checkmark"
        VistoEnCartel.GRIS -> "Grayed out"
        VistoEnCartel.NO -> "Not marked"
    }

    override fun fondo(v: FondoCartel): String = when (v) {
        FondoCartel.DEL_ESTILO -> "Style default"
        FondoCartel.NATURAL -> "Natural"
        FondoCartel.COLOR -> "Poster color"
        FondoCartel.NEGRO -> "Black"
        FondoCartel.NINGUNO -> "None"
    }

    override fun tipoLetra(v: TipoLetraCartel): String = when (v) {
        TipoLetraCartel.NORMAL -> "Normal"
        TipoLetraCartel.ESTRECHA -> "Narrow"
        TipoLetraCartel.MARCADA -> "Bold"
    }

    override fun forma(v: FormaCartel): String = when (v) {
        FormaCartel.TEXTO -> "Text only"
        FormaCartel.PILDORA -> "Pill"
        FormaCartel.MARCO -> "Frame"
        FormaCartel.PESTANA -> "Tab"
        FormaCartel.BARRA -> "Bar"
    }

    override fun acabado(v: AcabadoCartel): String = when (v) {
        AcabadoCartel.LIMPIO -> "Clean"
        AcabadoCartel.SOMBRA -> "Shadow"
        AcabadoCartel.SUAVE -> "Large and soft"
        AcabadoCartel.TENIDO -> "Tinted"
        AcabadoCartel.EDITORIAL -> "Editorial"
        AcabadoCartel.CREDITOS -> "Credits"
        AcabadoCartel.SEGUN_CARTEL -> "Match the poster"
        AcabadoCartel.EN_COLOR -> "In color"
        AcabadoCartel.TINTE -> "Tint"
        AcabadoCartel.BORDE -> "Outline"
        AcabadoCartel.CRISTAL -> "Glass"
        AcabadoCartel.DEGRADADO -> "Gradient"
    }

    override fun color(v: ColorDePestana): String = when (v) {
        ColorDePestana.DEL_CARTEL -> "Poster color"
        ColorDePestana.CREMA -> "Cream"
        ColorDePestana.CRISTAL -> "Glass"
        ColorDePestana.NEGRO -> "Black"
        ColorDePestana.DEGRADADO -> "Gradient"
    }

    override fun sitio(v: SitioNota): String = when (v) {
        SitioNota.LINEA -> "Inline"
        SitioNota.COLUMNA -> "On the right"
        SitioNota.ABAJO -> "At the bottom"
    }

    override fun formaDeNotas(v: FormaNotas): String = when (v) {
        FormaNotas.PILDORAS -> "Pills"
        FormaNotas.ANILLOS -> "Rings"
        FormaNotas.PESTANA -> "Tab"
        FormaNotas.BARRA -> "Bar"
        FormaNotas.GRIS -> "Gray"
        FormaNotas.ICONOS -> "Icons only"
    }

    override fun estilo(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "Classic"
        EstiloCartel.ENTRADA -> "Ticket"
        EstiloCartel.ESENCIAL -> "Essential"
        EstiloCartel.VALORACIONES -> "Scores"
        EstiloCartel.RESPLANDOR -> "Glow"
        EstiloCartel.EDITORIAL -> "Editorial"
        EstiloCartel.NOTCH -> "Notch"
        EstiloCartel.NOIR -> "Noir"
        EstiloCartel.GLASS -> "Glass"
        EstiloCartel.RINGS -> "Rings"
    }

    override fun descripcion(v: EstiloCartel): String = when (v) {
        EstiloCartel.CLASICO -> "The original poster, with no added info."
        EstiloCartel.ENTRADA -> "A movie ticket in each poster’s color. The dotted line shows your progress."
        EstiloCartel.ESENCIAL -> "Genre and rating, below the title."
        EstiloCartel.VALORACIONES -> "Rating and year, on a label."
        EstiloCartel.RESPLANDOR -> "The poster’s color rises from the bottom."
        EstiloCartel.EDITORIAL -> "Magazine style, with bold capital letters."
        EstiloCartel.NOTCH -> "Light tabs attached to the edge, with ratings at the top right."
        EstiloCartel.NOIR -> "Like Notch, in black and with bold text."
        EstiloCartel.GLASS -> "Genre and rating on a glass panel, over the blurred poster."
        EstiloCartel.RINGS -> "Each rating inside a ring, below the title."
    }

    override fun etiqueta(v: EtiquetaCartel): String = when (v) {
        EtiquetaCartel.PROXIMAMENTE -> "Coming soon"
        EtiquetaCartel.NOVEDAD -> "New"
        EtiquetaCartel.TEMPORADA_NUEVA -> "New season"
        EtiquetaCartel.OSCAR -> "Oscar"
        EtiquetaCartel.EMMY -> "Emmy"
    }

    // Lo que se lee en las filas de Ajustes.
    override fun retoques(cuantos: Int): String = when (cuantos) {
        0 -> "No changes"
        1 -> "1 change"
        else -> "$cuantos changes"
    }

    override fun estiloModificado(e: EstiloCartel): String = "${estilo(e)}, modified"

    override fun marcas(cuantas: Int): String = when (cuantas) {
        4 -> "All"
        0 -> "None"
        else -> "$cuantas of 4"
    }

    override val sinNotas: String get() = "None"
    override val soloImdb: String get() = "IMDb"
    override val eligeAlgunaWeb: String get() = "Choose a site"

    override fun webs(cuantas: Int): String = if (cuantas == 1) "1 site" else "$cuantas sites"
    override fun mediaDeWebs(cuantas: Int): String = "Average of ${webs(cuantas)}"
    override fun websEnSitio(cuantas: Int, s: SitioNota): String = "${webs(cuantas)}, ${sitio(s).lowercase()}"

    override fun etiquetas(novedades: Boolean, premios: Boolean, proximamente: Boolean): String {
        val l = listOfNotNull("new releases".takeIf { novedades }, "awards".takeIf { premios }, "coming soon".takeIf { proximamente })
        return when (l.size) {
            0 -> "None"
            1 -> l[0]
            2 -> "${l[0]} and ${l[1]}"
            else -> l.dropLast(1).joinToString(", ") + ", and " + l.last()
        }.replaceFirstChar { it.uppercase() }
    }

    // «Tus diseños».
    override fun conCambios(nombre: String): String = "$nombre, with changes"

    override fun guardados(cuantos: Int): String = if (cuantos == 0) "None" else "$cuantos saved"
    override fun maximo(cuantos: Int): String = "Up to $cuantos"
    override val yaGuardado: String get() = "Already saved"
    override val disenoSinNombre: String get() = "Custom"
    override fun disenoNuevo(numero: Int): String = "$disenoSinNombre $numero"

    // Por qué una fila está apagada.
    override val sinTexto: String get() = "No text"
    override val noEnEntrada: String get() = "Not in Ticket"
    override val soloConLogotipo: String get() = "Only with logo"
    override val noCambiaLaNota: String get() = "Rating not affected"
    override val enLaPestana: String get() = "In the tab"
    override val noTiene: String get() = "None"
    override val soloConPestanas: String get() = "Only with tabs"
    override val conCadaWeb: String get() = "With each site"
    override val anadeTuClave: String get() = "Add your MDBList key"
    override val sinUsar: String get() = "Not in use"

    // Lo que se lee a la izquierda, según la fila enfocada.
    override val comoSeVen: String get() = "How posters look throughout the app."
    override val tamano: String get() = "Larger posters are easier to see from afar, but fewer fit in each row."
    override val letra: String get() = "For the genre, year, and ratings, in every style. If a line doesn’t fit, it shrinks or the genre is shortened."
    override val genero: String get() = "Goes below the title. Short trims long names, like Sci-fi or Doc."
    override val ano: String get() = "Goes below the title. For a show you’ve started, your episode appears instead."
    override val notas: String get() = "Which ratings appear, where, and from which sites."
    override val escala: String get() = "Each site’s own, like 8.2 on IMDb or 86% on Rotten Tomatoes, or all out of 10 to compare them."
    override val etiquetas: String get() = "The notices at the top of the poster."
    override val novedades: String get() = "Titles available at home for ${ReglaEtiquetas.DIAS_NOVEDAD} days or less, including new seasons. The badges at the top move down a little to make room."
    override val premios: String get() = "Oscar or Emmy winners. If the title has another label, that one appears instead."
    override val porSalir: String get() = "Titles you can’t watch at home yet, like a movie in theaters. Shown in gray, without ratings."
    override val masWebs: String get() = "Create a free account at ${TextosMdblist.WEB} and copy your key from Preferences › API. It adds ratings from Rotten Tomatoes, Metacritic, Trakt, and Letterboxd."
    override val clave: String get() = "It adds ratings from Rotten Tomatoes, Metacritic, Trakt, and Letterboxd. It’s encrypted on this device."
    override val cambiarClave: String get() = "Replaces the MDBList key saved on this device."
    override val quitarClave: String get() = "IMDb and TMDB stay. The sites you had chosen come back if you add another key."
    override val marcas: String get() = "The platform logo, progress, My list, and watched titles."
    override val plataforma: String get() = "The platform where it’s available, at the top left."
    override val porDondeVas: String get() = "A bar at the bottom showing how much you’ve watched. In the Ticket style, it’s the dots on the line."
    override val miLista: String get() = "A bookmark on what you’ve saved. Watched titles only show the watched badge."
    override val visto: String get() = "How titles you’ve watched stand out."
    override val restablecer: String get() = "Goes back to the default posters. Your saved designs are kept."
    override val disenos: String get() = "Save your posters with a name and switch between them."
    override val retocar: String get() = "The background, font, shape, and color of the chosen style. Each style remembers its changes."
    override val nombre: String get() = "Up to ${CartelesGuardados.LARGO_NOMBRE} characters. For example, Movie night."
    override val sinGuardar: String get() = "The posters you had before switching designs."
    override val guardarCambios: String get() = "Replaces the saved design with what you see now."
    override val borrar: String get() = "Removes it from your designs. Your posters don’t change."
    override val guardarNuevo: String get() = "Saves the posters as they are now. Their size is separate and doesn’t change with the design."
    override val fondo: String get() = "The gradient at the bottom that keeps the text readable."
    override val tipoLetra: String get() = "For the genre, the year, and the rating next to them."
    override val acabado: String get() = "The color and depth of the chosen shape."

    override fun explicaNota(n: NotaEnCartel): String = when (n) {
        NotaEnCartel.NINGUNA -> "Posters without ratings."
        NotaEnCartel.IMDB -> "The IMDb rating. If there isn’t one, the TMDB rating or none."
        NotaEnCartel.MEDIA -> "A single rating out of 10, the average of the sites you choose. BalooTV calculates it."
        NotaEnCartel.CADA -> "One rating per site, with its logo. If a title is missing one, it isn’t replaced with another."
    }

    override fun explicaSitio(s: SitioNota): String =
        if (s == SitioNota.COLUMNA) "In a column. The watched and My list badges move to the left, below the platform." else "In a row, below the title."

    override fun cabenPorCartel(maximo: Int, sinCrecer: Boolean): String =
        "Up to $maximo per poster." + if (sinCrecer) " With ${if (maximo > 4) "four or more" else "four"}, their text can’t get larger." else ""

    override val letraSinCrecer: String get() = "$letra With four ratings at the bottom, their text can’t get larger."

    override val webConClave: String get() = "Available with your free MDBList key, in “Add more sites”."
    override val webEnLaMedia: String get() = "Counts toward the average."
    override fun webEnCadaUna(maximo: Int): String = "Up to $maximo per poster. The first ones on the list that each title has are shown."
    override val webSinUsar: String get() = "Used with the average of your sites or with one rating per site."

    override fun estadoMdblist(e: EstadoMdblist): String? = when (e) {
        EstadoMdblist.AGOTADA -> "You’ve reached today’s MDBList limit. The missing ratings will arrive tomorrow."
        EstadoMdblist.CLAVE_MALA -> "MDBList doesn’t recognize your key. Change it to keep seeing all ratings."
        else -> null
    }

    override val formaConNotasAbajo: String get() = "With ratings at the bottom, the tab and bar don’t fit."
    override val formaDeLosDatos: String get() = "How the genre, rating, and year appear."
    override val colorDeLaEntrada: String get() = "The color of the bottom of the ticket."
    override val colorDeLasPestanas: String get() = "The color of everything in a tab."
    override fun restablecerEstilo(e: EstiloCartel): String = "Returns ${estilo(e)} to its defaults, including the poster info."
    override fun disenoPorUsar(resumen: String): String = "$resumen. Press to use it."
    override val disenoConCambios: String get() = "It has unsaved changes. Press to undo them."
    override fun disenoEnUso(resumen: String): String = "$resumen. Currently in use."
    override val originalTapado: String get() = "The original already includes the title, and the added info may cover it. That doesn’t happen with a logo."
    override val originalOLogotipo: String get() = "The original has the title in the image. With a logo, the image has no text and the title goes at the bottom."

    // El ejemplo y la vista previa de los carteles.
    override val ejemploEpisodio: String get() = "S2 E4"
    override fun ejemploSerieAMedias(queda: String): String = "S2 E4 · $queda"
    override val ejemploSiguiente: String get() = "S1 E6"
    override val verEnPantalla: String get() = "View on screen"
    override val vistaSinConexion: String get() = "No internet connection. The preview will appear when it’s back."
    override val inicioSinConexion: String get() = "No internet connection. Press Back and return when it’s back."
    override val pieVistaPrevia: String get() = "Preview. Press Back to return."
    override val seguirViendo: String get() = "Continue watching"
    override val paraTi: String get() = "For you"
    override val masVisto: String get() = "Most watched this week"
    override val imprescindibles: String get() = "Must-see"
}
