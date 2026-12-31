package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.ajustes.AlturaSubtitulos
import com.nuvio.tv.balootv.ajustes.SeccionAjustes
import com.nuvio.tv.balootv.ajustes.Subnivel
import com.nuvio.tv.balootv.ajustes.TamanoSubtitulos
import com.nuvio.tv.balootv.carteles.TextosCarteles
import com.nuvio.tv.balootv.cuenta.EstadoServicio
import com.nuvio.tv.balootv.fuentes.AudioDelAnime
import com.nuvio.tv.balootv.fuentes.CalidadAutomatica
import com.nuvio.tv.balootv.idioma.IdiomaAplicacion
import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.textos.FrasesAjustes
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra

open class FrasesAjustesIngles : FrasesAjustes() {
    // Las secciones y lo que se abre dentro.
    override fun seccion(s: SeccionAjustes): String = when (s) {
        SeccionAjustes.CUENTA -> "Account"
        SeccionAjustes.SERVICIOS -> "Services"
        SeccionAjustes.FUENTES -> "Sources"
        SeccionAjustes.REPRODUCCION -> "Playback"
        SeccionAjustes.IDIOMA -> "Language"
        SeccionAjustes.CATALOGO -> "Catalog"
        SeccionAjustes.AVANZADA -> "Advanced settings"
        SeccionAjustes.ACERCA_DE -> "About"
    }

    override fun explicacionSeccion(s: SeccionAjustes): String = when (s) {
        SeccionAjustes.CUENTA ->
            "Trakt or SIMKL sync Continue watching, your watch history, and your list with your other devices. It’s optional, and only one account is used at a time. Without one, everything stays on this device."
        SeccionAjustes.SERVICIOS ->
            "The services that play the links (TorBox, Real-Debrid, Premiumize, or AllDebrid). With several connected, the first one is used and, if it fails or doesn’t have the title, the next. You don’t need to connect any if your source addresses already include your service."
        SeccionAjustes.FUENTES ->
            "Where links come from. Add them from your phone or with the remote. Subtitle sources are in Advanced settings."
        SeccionAjustes.REPRODUCCION -> "What happens when you press Play, and the subtitle size."
        SeccionAjustes.IDIOMA -> "The app language and the content language, each set separately."
        SeccionAjustes.CATALOGO -> "Platforms, posters, text size, and the rows in Movies and TV shows."
        SeccionAjustes.AVANZADA ->
            "Subtitle sources, quality, anime audio, keyboard, and maintenance. The defaults work for most people."
        SeccionAjustes.ACERCA_DE -> "The installed version, updates, and credits."
    }

    override val avanzadaEnOriginal: String get() = "Subtitle sources, quality, keyboard, and maintenance. The defaults work for most people."

    override fun subnivel(s: Subnivel): String = when (s) {
        Subnivel.TRAKT -> "Trakt"
        Subnivel.SIMKL -> "SIMKL"
        Subnivel.PLATAFORMAS -> "Platforms"
        Subnivel.FILAS_PELICULAS -> "Movie rows"
        Subnivel.FILAS_SERIES -> "TV show rows"
        Subnivel.CARTELES -> "Posters"
        Subnivel.NOTAS -> "Ratings"
        Subnivel.MDBLIST -> "MDBList key"
        Subnivel.ETIQUETAS -> "Labels"
        Subnivel.MARCAS -> "Badges"
        Subnivel.DISENOS -> "Your designs"
        Subnivel.NOMBRE_DISENO -> "Rename"
        Subnivel.RETOCAR -> "Customize the style"
        Subnivel.CREDITOS -> "Credits and licenses"
        Subnivel.SIN_SEGUIR -> "Shows you don’t follow"
    }

    override fun series(cuantas: Int): String = if (cuantas == 1) "1 show" else "$cuantas shows"
    override fun serieSinNombre(numero: Int): String = "Show $numero"

    override fun explicacionSubnivel(s: Subnivel): String = when (s) {
        Subnivel.TRAKT -> "Connects with a code from your phone. The data saved on this device is kept when you connect or disconnect."
        Subnivel.SIMKL -> "An alternative to Trakt. Connects with a code from your phone, and the data saved on this device is kept."
        Subnivel.PLATAFORMAS -> "The ones shown as filters in Movies and TV shows, and their order. At least one always stays on."
        Subnivel.FILAS_PELICULAS, Subnivel.FILAS_SERIES -> filas
        Subnivel.CARTELES -> TextosCarteles.CARTELES
        Subnivel.NOTAS -> TextosCarteles.NOTAS
        Subnivel.MDBLIST -> TextosCarteles.MAS_WEBS
        Subnivel.ETIQUETAS -> TextosCarteles.ETIQUETAS
        Subnivel.MARCAS -> TextosCarteles.MARCAS
        Subnivel.DISENOS -> TextosCarteles.DISENOS
        Subnivel.NOMBRE_DISENO -> TextosCarteles.NOMBRE
        Subnivel.RETOCAR -> TextosCarteles.RETOCAR
        Subnivel.CREDITOS -> "BalooTV is free software. Here are its license and the notices from the services that provide data."
        Subnivel.SIN_SEGUIR ->
            "They don’t appear in “New season available” or “Episodes this week”. Your watch history, My list, and “Continue watching” don’t change. Choose one to follow it again."
    }

    // Lo que se lee a la izquierda.
    override val posicion: String
        get() = "How high subtitles sit on the screen. Higher keeps them visible if something covers the bottom."
    override val queCambiaLaAplicacion: String get() = "Changes the text in BalooTV. Movies and TV shows don’t change."
    override val queCambiaLaAplicacionEnOriginal: String
        get() = "Changes the text in BalooTV and, in original version, also the subtitles, titles, posters, and platforms."
    override val queCambiaElContenido: String
        get() = "Changes the audio to look for, titles, synopses, posters, and platforms. In original version, each title plays in its own language, and subtitles and everything else are in the app language."
    override val teclado: String
        get() = "BalooTV’s keyboard works with the remote, suggests titles, and lets you dictate if there’s a microphone. Android’s is the system keyboard."
    override val cache: String
        get() = "Clears the posters and details saved on this device, which download again when you view them. Your watch history, your list, and your settings are kept."
    override val primerosPasos: String get() = "Go through the service, account, and sources from the beginning."
    override val sinEstreno: String get() = "In Movies, hides titles that are only in theaters."
    override val ocultarVistos: String
        get() = "Watched movies and finished shows don’t appear in Movies, TV shows, and Anime. Search and My list don’t change."
    override val descripcion: String
        get() = "Text size of the description in the details and at the top of Home, Movies, and TV shows."
    override val letra: String
        get() = "Text size in menus, Settings, details, and link lists. Posters and the description have their own setting."

    override fun descripcionCon(t: TamanoLetra): String =
        if (t == TamanoLetra.NORMAL) descripcion else "$descripcion With text set to ${t.nombre}, it can’t be smaller."

    override val filas: String
        get() = "Which rows appear and in what order. Press a row to show or hide it, and the buttons on its right to move it."
    override val restablecerFilas: String get() = "Goes back to the default rows and order."
    override val ultimaFila: String get() = "At least one row has to stay"
    override val ultimaConTemporada: String get() = "At least one row that isn’t seasonal has to stay"
    override val tematica: String
        get() = "Press to show or hide the row. When shown, it also appears in the list above, where you can move it."

    override fun deTemporada(desde: String, hasta: String, tambienEnInicio: Boolean): String =
        "Appears from $desde to $hasta${if (tambienEnInicio) ", also on Home" else ""}. Press to show or hide it."

    override val queHaceElSiguienteAutomatico: String
        get() = "When the credits start, the next episode plays by itself after 10 seconds. Press Back to cancel it."
    override val difuminarSinVer: String get() = "Blurs the image of episodes you haven’t watched to avoid spoilers."

    override fun calidad(c: CalidadAutomatica): String =
        "The quality chosen when you press Play. ${c.nombre}: ${c.ayuda.replaceFirstChar { it.lowercase() }}."

    override fun audioAnime(a: AudioDelAnime): String =
        "The anime language when you press Play. ${a.nombre}: ${a.ayuda.replaceFirstChar { it.lowercase() }}."

    override val simklSinClave: String get() = "SIMKL isn’t available in this version of BalooTV."

    // Los subtítulos.
    override fun nombreTamano(t: TamanoSubtitulos): String = when (t) {
        TamanoSubtitulos.PEQUENO -> "Small"
        TamanoSubtitulos.MEDIANO -> "Medium"
        TamanoSubtitulos.GRANDE -> "Large"
    }

    /** Va delante de «subtitles», donde no hay plural. */
    override fun pluralTamano(t: TamanoSubtitulos): String = when (t) {
        TamanoSubtitulos.PEQUENO -> "small"
        TamanoSubtitulos.MEDIANO -> "medium"
        TamanoSubtitulos.GRANDE -> "large"
    }

    override fun opcionTamano(t: TamanoSubtitulos): String = "${nombreTamano(t)} size"
    override fun tamanoEnPorcentaje(v: Int): String = "$v%"

    override fun altura(a: AlturaSubtitulos): String = when (a) {
        AlturaSubtitulos.ABAJO -> "bottom"
        AlturaSubtitulos.ARRIBA -> "higher"
    }

    override fun opcionAltura(a: AlturaSubtitulos): String = when (a) {
        AlturaSubtitulos.ABAJO -> "Bottom"
        AlturaSubtitulos.ARRIBA -> "Higher"
    }

    // Los valores de las filas.
    override fun fuentes(n: Int): String = when (n) { 0 -> "None"; 1 -> "1 source"; else -> "$n sources" }

    override fun resumenReproduccion(modo: String, tamano: String): String = "$modo · $tamano subtitles"
    override fun resumenReproduccionEnCorto(modo: String): String = modo

    override fun resumenIdioma(aplicacion: IdiomaAplicacion, contenido: IdiomaContenido): String {
        val (textos, audio) = idiomaEnCorto(aplicacion) to idiomaEnCorto(contenido)
        return when {
            textos == audio -> nombreIdioma(aplicacion)
            contenido == IdiomaContenido.VERSION_ORIGINAL -> "$textos · original version"
            else -> "$textos · content in $audio"
        }
    }

    override fun resumenCatalogo(plataformas: Int, filas: Int): String =
        "${cuantos(plataformas, "platform")} · ${cuantos(filas, "row")}".replaceFirstChar { it.uppercase() }

    override fun resumenAvanzada(fuentesSubtitulos: Int, cambios: Int): String {
        val subtitulos = cuantos(fuentesSubtitulos, "subtitle source").replaceFirstChar { it.uppercase() }
        return if (cambios == 0) subtitulos else "$subtitulos · ${cuantos(cambios, "change")}"
    }

    override fun resumenAvanzadaEnCorto(cambios: Int): String = cuantos(cambios, "change").replaceFirstChar { it.uppercase() }

    /** «no rows», «1 row», «3 rows». */
    private fun cuantos(n: Int, uno: String) = when (n) {
        0 -> "no ${uno}s"
        1 -> "1 $uno"
        else -> "$n ${uno}s"
    }

    override val versionNuevaDisponible: String get() = "New version available"
    override fun versionInstalada(version: String): String = "BalooTV $version"
    override fun filasVisibles(n: Int): String = if (n == 1) "1 row" else "$n rows"
    override fun enlacesApartados(n: Int): String = when (n) { 0 -> "None"; 1 -> "1 link"; else -> "$n links" }
    override fun plataformasActivas(n: Int): String = "$n on"
    override val modoPreguntar: String get() = "Always ask"
    override val modoAutomatico: String get() = "Automatic"

    // Las cuentas y los servicios.
    override val vuelveAVincular: String get() = "Reconnect"
    override val sinCuenta: String get() = "No account"
    override val cuentaVinculada: String get() = "Connected"
    override val sinVincular: String get() = "Not connected"
    override val noDisponible: String get() = "Unavailable"
    override val incluidoEnTusFuentes: String get() = "Included in your sources"

    override fun servicioQueFalla(servicio: String, estado: String): String = " · $servicio: ${estado.lowercase()}"

    override fun estado(e: EstadoServicio?): String = when (e) {
        EstadoServicio.Funciona -> "Working"
        EstadoServicio.SinConexion -> "Unreachable"
        EstadoServicio.Caducada -> "Expired"
        EstadoServicio.ClaveMala -> "Invalid key"
        EstadoServicio.Bloqueada -> "Blocked"
        null -> "Checking…"
    }

    override fun puestoYEstado(puesto: Int, estado: String): String = "${ordinal(puesto)} · $estado"
    override val enUsoCambiarCuenta: String get() = "In use · Switch account"
    override val conUnCodigo: String get() = "With a code"
    override val conTuClave: String get() = "With your key, from your phone"

    // Las acciones de un servicio.
    override val vincular: String get() = "Connect"
    override val cambiarClave: String get() = "Change key"
    override val subir: String get() = "Move up"
    override val bajar: String get() = "Move down"
    override val subirFila: String get() = "Up"
    override val bajarFila: String get() = "Down"
    override fun pasaASer(puesto: Int): String = "Becomes ${ordinal(puesto)}"
    override val desvincular: String get() = "Disconnect"
    override val pulsaParaDesvincular: String get() = "Press again to disconnect"
    override val unicoServicio: String get() = "It’s your only service"
    override val susFuentesSeDejan: String get() = "Its sources stop being used"
    override fun desvinculado(nombre: String): String = "$nombre disconnected"
    override val traktDesvinculado: String get() = "Trakt disconnected"
    override val simklDesvinculado: String get() = "SIMKL disconnected"

    /** «1st», «2nd», «3rd», «4th», «11th», «21st». */
    private fun ordinal(n: Int): String = "$n" + when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }

    // Idioma.
    override val idiomaDeLaAplicacion: String get() = "App language"
    override val comoVerElContenido: String get() = "How you want to watch"

    override fun idiomaEnCorto(i: IdiomaAplicacion): String = when (i) {
        IdiomaAplicacion.CASTELLANO -> "Spanish (Spain)"
        IdiomaAplicacion.LATINO -> "Spanish (LatAm)"
        IdiomaAplicacion.INGLES -> "English"
    }

    override fun idiomaEnCorto(i: IdiomaContenido): String = when (i) {
        IdiomaContenido.CASTELLANO -> idiomaEnCorto(IdiomaAplicacion.CASTELLANO)
        IdiomaContenido.LATINO -> idiomaEnCorto(IdiomaAplicacion.LATINO)
        IdiomaContenido.VERSION_ORIGINAL -> versionOriginal
    }

    override val versionOriginal: String get() = "Original version"

    override val fuentesSinEseAudio: String get() = "Your current sources may not have audio in this language"

    // Reproducción y Catálogo.
    override val alPulsarReproducir: String get() = "When you press Play"
    override val subtitulos: String get() = "Subtitles"
    override val tematicas: String get() = "Themed"
    override val restablecer: String get() = "Reset"
    override val pulsaParaRestablecer: String get() = "Press again to reset"
    override val filasRestablecidas: String get() = "Rows reset"
    override val tamanoDelTexto: String get() = "Text size"
    override val tamanoDeLaDescripcion: String get() = "Description size"

    // Carteles.
    override val estilo: String get() = "Style"
    override val tamanoDeLosCarteles: String get() = "Poster size"
    override val tamanoDeLetra: String get() = "Text size"
    override val datosDelCartel: String get() = "Poster info"
    override val cartel: String get() = "Poster"
    override val genero: String get() = "Genre"
    override val ano: String get() = "Year"
    override fun siNo(si: Boolean): String = if (si) "On" else "Off"
    override val cartelesRestablecidos: String get() = "Posters reset"
    override val queNota: String get() = "Rating shown"
    override val notaDeCadaWeb: String get() = "Ratings by site"
    override val sitio: String get() = "Position"
    override val forma: String get() = "Shape"
    override val escala: String get() = "Scale"
    override val tusWebs: String get() = "Your sites"
    override val siCabe: String get() = "If it fits"
    override val anadirMasWebs: String get() = "Add more sites"

    override fun valorMdblist(e: EstadoMdblist): String = when (e) {
        EstadoMdblist.SIN_CLAVE -> "Free key"
        EstadoMdblist.FUNCIONA -> "Working"
        EstadoMdblist.AGOTADA -> "Used up for today"
        EstadoMdblist.CLAVE_MALA -> "Invalid key"
    }

    override val claveGuardada: String get() = "Key saved"
    override val tuClaveDeMdblist: String get() = "Your MDBList key"
    override val comprobandoClave: String get() = "Checking the key…"
    override val guardar: String get() = "Save"
    override val cambiarLaClave: String get() = "Change the key"
    override val escribirConElMando: String get() = "Type it with the remote"
    override val pulsaParaQuitarla: String get() = "Press again to remove it"
    override val quitarLaClave: String get() = "Remove the key"
    override val claveQuitada: String get() = "Key removed"
    override val novedades: String get() = "New releases"
    override val premios: String get() = "Awards"
    override fun elDe(estilo: String): String = "$estilo default"
    override val fondoDelTexto: String get() = "Text background"
    override val letraDelCartel: String get() = "Font"
    override val generoNotaYAno: String get() = "Genre, rating, and year"
    override val acabado: String get() = "Finish"
    override val colorDeLaEntrada: String get() = "Ticket color"
    override val colorDeLasPestanas: String get() = "Tab color"
    override val restablecerEstilo: String get() = "Reset the style"
    override val estiloRestablecido: String get() = "Style reset"

    // Tus diseños.
    override val conCambios: String get() = "With changes"
    override val sinGuardar: String get() = "Not saved"
    override val guardarLosCambios: String get() = "Save the changes"
    override val cambiosGuardados: String get() = "Changes saved"
    override fun seLlama(nombre: String): String = "It’s now called “$nombre”."
    override val pulsaParaBorrarlo: String get() = "Press again to delete it"
    override val borrarDiseno: String get() = "Delete this design"
    override val disenoBorrado: String get() = "Design deleted"
    override val guardarComoNuevo: String get() = "Save as new"
    override fun huecos(usados: Int, maximo: Int): String = "$usados of $maximo"
    override val disenoGuardado: String get() = "Design saved"

    // Marcas.
    override val logoDeLaPlataforma: String get() = "Platform logo"
    override val progreso: String get() = "Progress"
    override val enMiLista: String get() = "In My list"
    override val yaVisto: String get() = "Watched"

    // Configuración avanzada.
    override val fuentesDeSubtitulos: String get() = "Subtitle sources"
    override val posicionDeSubtitulos: String get() = "Position"
    override val calidadAutomatica: String get() = "Automatic quality"
    override val audioDelAnime: String get() = "Anime audio"
    override val siguienteAutomatico: String get() = "Autoplay next episode"
    override val ocultarSinEstreno: String get() = "Hide movies without a digital release"
    override val ocultarLoVisto: String get() = "Hide watched titles"
    override val difuminarEpisodios: String get() = "Blur unwatched episodes"
    override val buscador: String get() = "Search"
    override val tecladoDelBuscador: String get() = "Search keyboard"
    override fun nombreTeclado(android: Boolean): String = if (android) "Android" else "BalooTV"
    override val mantenimiento: String get() = "Maintenance"
    override val borrarCache: String get() = "Clear cache"
    override val cartelesYFichas: String get() = "Posters and details"
    override val cacheBorrada: String get() = "Cache cleared"
    override val restablecerEnlaces: String get() = "Restore hidden links"
    override val noHayEnlacesDescartados: String get() = "No hidden links"
    override val enlacesRestablecidos: String get() = "Hidden links restored"
    override val repetirConfiguracion: String get() = "Repeat the initial setup"
    override val servicioCuentaYFuentes: String get() = "Step by step"

    // Acerca de.
    override fun actualizarA(version: String): String = "Update to $version"
    override val permitirInstalacion: String get() = "Allow installation"
    override fun descargando(version: String): String = "Downloading BalooTV $version"
    override val reintentarActualizacion: String get() = "Try the update again"
    override val buscarActualizaciones: String get() = "Check for updates"
    override val continuaAlVolver: String get() = "Continues on return"
    override val ultimaVersion: String get() = "You have the latest version"
}
