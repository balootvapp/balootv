package com.nuvio.tv.balootv.textos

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
import com.nuvio.tv.balootv.ui.componentes.TamanoLetra

/**
 * Ajustes: las secciones, las filas, sus valores y lo que se lee a la izquierda. Lo que dice en qué idioma se busca va en
 * [FrasesContenido]; la vinculación de cuentas, en [FrasesCuentas], y los avisos legales, en [FrasesLegales].
 */
open class FrasesAjustes {
    // Las secciones y lo que se abre dentro.
    open fun seccion(s: SeccionAjustes): String = when (s) {
        SeccionAjustes.CUENTA -> "Cuenta"
        SeccionAjustes.SERVICIOS -> "Servicios"
        SeccionAjustes.FUENTES -> "Fuentes"
        SeccionAjustes.REPRODUCCION -> "Reproducción"
        SeccionAjustes.IDIOMA -> "Idioma"
        SeccionAjustes.CATALOGO -> "Catálogo"
        SeccionAjustes.AVANZADA -> "Configuración avanzada"
        SeccionAjustes.ACERCA_DE -> "Acerca de"
    }

    open fun explicacionSeccion(s: SeccionAjustes): String = when (s) {
        SeccionAjustes.CUENTA ->
            "Trakt o SIMKL sincronizan Seguir viendo, lo visto y tu lista con otros dispositivos. Es opcional y solo se usa una cuenta a la vez; sin ella, todo se guarda en este dispositivo."
        SeccionAjustes.SERVICIOS ->
            "Los servicios que reproducen los enlaces (TorBox, Real-Debrid, Premiumize o AllDebrid); con varios vinculados se usa el primero y, si falla o no tiene el título, el siguiente. No hace falta vincular ninguno si la dirección de tus fuentes ya incluye tu servicio."
        SeccionAjustes.FUENTES ->
            "De dónde se obtienen los enlaces. Se añaden desde el móvil o con el mando. Las de subtítulos están en Configuración avanzada."
        SeccionAjustes.REPRODUCCION -> "Qué ocurre al pulsar Reproducir y el tamaño de los subtítulos."
        SeccionAjustes.IDIOMA -> "El idioma de la aplicación y el del contenido, cada uno por separado."
        SeccionAjustes.CATALOGO -> "Las plataformas, los carteles, el tamaño del texto y las filas de Películas y Series."
        SeccionAjustes.AVANZADA ->
            "Fuentes de subtítulos, calidad, audio del anime, teclado y mantenimiento. Los valores por defecto sirven para la mayoría."
        SeccionAjustes.ACERCA_DE -> "La versión instalada, las actualizaciones y los créditos."
    }

    /** La de Configuración avanzada en versión original, donde no está la fila del audio del anime. */
    open val avanzadaEnOriginal: String
        get() = "Fuentes de subtítulos, calidad, teclado y mantenimiento. Los valores por defecto sirven para la mayoría."

    open fun subnivel(s: Subnivel): String = when (s) {
        Subnivel.TRAKT -> "Trakt"
        Subnivel.SIMKL -> "SIMKL"
        Subnivel.PLATAFORMAS -> "Plataformas"
        Subnivel.FILAS_PELICULAS -> "Filas de Películas"
        Subnivel.FILAS_SERIES -> "Filas de Series"
        Subnivel.CARTELES -> "Carteles"
        Subnivel.NOTAS -> "Notas"
        Subnivel.MDBLIST -> "Clave de MDBList"
        Subnivel.ETIQUETAS -> "Etiquetas"
        Subnivel.MARCAS -> "Marcas"
        Subnivel.DISENOS -> "Tus diseños"
        Subnivel.NOMBRE_DISENO -> "Cambiar el nombre"
        Subnivel.RETOCAR -> "Retocar el estilo"
        Subnivel.CREDITOS -> "Créditos y licencias"
        Subnivel.SIN_SEGUIR -> "Series que no sigues"
    }

    /** Cuántas series se han dejado de seguir. */
    open fun series(cuantas: Int): String = if (cuantas == 1) "1 serie" else "$cuantas series"
    /** Una de ellas de la que no se sabe el nombre. */
    open fun serieSinNombre(numero: Int): String = "Serie $numero"

    open fun explicacionSubnivel(s: Subnivel): String = when (s) {
        Subnivel.TRAKT -> "Se vincula con un código desde el móvil. Los datos guardados en este dispositivo se conservan al vincular o desvincular."
        Subnivel.SIMKL -> "Alternativa a Trakt. Se vincula con un código desde el móvil y los datos guardados en este dispositivo se conservan."
        Subnivel.PLATAFORMAS -> "Las que aparecen como filtro en Películas y Series, y su orden. Siempre queda al menos una."
        Subnivel.FILAS_PELICULAS, Subnivel.FILAS_SERIES -> filas
        Subnivel.CARTELES -> TextosCarteles.CARTELES
        Subnivel.NOTAS -> TextosCarteles.NOTAS
        Subnivel.MDBLIST -> TextosCarteles.MAS_WEBS
        Subnivel.ETIQUETAS -> TextosCarteles.ETIQUETAS
        Subnivel.MARCAS -> TextosCarteles.MARCAS
        Subnivel.DISENOS -> TextosCarteles.DISENOS
        Subnivel.NOMBRE_DISENO -> TextosCarteles.NOMBRE
        Subnivel.RETOCAR -> TextosCarteles.RETOCAR
        Subnivel.CREDITOS -> "BalooTV es software libre. Aquí están su licencia y los avisos de los servicios que aportan datos."
        Subnivel.SIN_SEGUIR ->
            "No aparecen en «Temporada nueva disponible» ni en «Episodios de esta semana». Lo visto, Mi lista y «Seguir viendo» no cambian. Si eliges una, la vuelves a seguir."
    }

    // Lo que se lee a la izquierda.
    open val posicion: String
        get() = "Altura de los subtítulos en la pantalla. Más arriba evita que queden ocultos si algo tapa la parte inferior."
    open val queCambiaLaAplicacion: String get() = "Cambia los textos de BalooTV. Las películas y las series no cambian."
    /** Viendo en versión original, donde los datos van en el idioma de la aplicación. */
    open val queCambiaLaAplicacionEnOriginal: String
        get() = "Cambia los textos de BalooTV y, en versión original, también los subtítulos, los títulos, los carteles y las plataformas."
    open val queCambiaElContenido: String
        get() = "Cambia el audio que se busca, los títulos, las sinopsis, los carteles y las plataformas. En versión original, cada título suena en su idioma, y los subtítulos y lo demás van en el de la aplicación."
    open val teclado: String
        get() = "El de BalooTV se usa con el mando, sugiere títulos y permite dictar si hay micrófono. El de Android es el del sistema."
    open val cache: String
        get() = "Borra los carteles y las fichas guardados en este dispositivo, que se descargan de nuevo al verlos. Lo visto, tu lista y los ajustes se conservan."
    open val primerosPasos: String get() = "Repasa desde el principio el servicio, la cuenta y las fuentes."
    open val sinEstreno: String get() = "Oculta en Películas los títulos que solo están en cines."
    open val ocultarVistos: String
        get() = "Las películas vistas y las series terminadas no aparecen en Películas, Series y Anime. Buscar y Mi lista no cambian."
    open val descripcion: String
        get() = "Tamaño de la letra de la descripción en la ficha y en la parte superior de Inicio, Películas y Series."
    open val letra: String
        get() = "Tamaño de la letra de los menús, Ajustes, la ficha y las listas de enlaces. Los carteles y la descripción tienen su propio ajuste."

    /** Con el texto [t], la descripción no puede ir más pequeña: se dice por qué faltan opciones. */
    open fun descripcionCon(t: TamanoLetra): String =
        if (t == TamanoLetra.NORMAL) descripcion else "$descripcion Con el texto en ${t.nombre}, no puede ser menor."

    open val filas: String
        get() = "Qué filas aparecen y en qué orden. Pulsa una fila para mostrarla u ocultarla, y los botones de su derecha para cambiarla de sitio."
    open val restablecerFilas: String get() = "Vuelve al orden y a las filas por defecto."
    open val ultimaFila: String get() = "Tiene que quedar al menos una fila"
    open val ultimaConTemporada: String get() = "Tiene que quedar al menos una fila que no sea de temporada"
    open val tematica: String
        get() = "Pulsa para mostrar u ocultar la fila. Al mostrarla aparece también en la lista superior, donde se cambia de sitio."

    /** Una fila temática de temporada: [desde] y [hasta], ya escritos. */
    open fun deTemporada(desde: String, hasta: String, tambienEnInicio: Boolean): String =
        "Aparece del $desde al $hasta${if (tambienEnInicio) ", también en Inicio" else ""}. Pulsa para mostrarla u ocultarla."

    open val queHaceElSiguienteAutomatico: String
        get() = "Al llegar a los créditos, el siguiente episodio empieza solo a los 10 segundos. Pulsa Atrás para cancelarlo."
    open val difuminarSinVer: String get() = "Difumina la imagen de los episodios que no has visto para evitar spoilers."

    open fun calidad(c: CalidadAutomatica): String =
        "Qué calidad se elige al reproducir. ${c.nombre}: ${c.ayuda.replaceFirstChar { it.lowercase() }}."

    open fun audioAnime(a: AudioDelAnime): String =
        "Idioma del anime al pulsar Reproducir. ${a.nombre}: ${a.ayuda.replaceFirstChar { it.lowercase() }}."

    open val simklSinClave: String get() = "SIMKL no está disponible en esta versión de BalooTV."

    // Los subtítulos.
    open fun nombreTamano(t: TamanoSubtitulos): String = when (t) {
        TamanoSubtitulos.PEQUENO -> "Pequeño"
        TamanoSubtitulos.MEDIANO -> "Mediano"
        TamanoSubtitulos.GRANDE -> "Grande"
    }

    open fun pluralTamano(t: TamanoSubtitulos): String = when (t) {
        TamanoSubtitulos.PEQUENO -> "pequeños"
        TamanoSubtitulos.MEDIANO -> "medianos"
        TamanoSubtitulos.GRANDE -> "grandes"
    }

    /** La opción de tamaño, en su fila. */
    open fun opcionTamano(t: TamanoSubtitulos): String = "Tamaño ${nombreTamano(t).lowercase()}"

    /** Un tamaño que no es de los tres, puesto en la pantalla heredada. */
    open fun tamanoEnPorcentaje(v: Int): String = "al $v %"

    open fun altura(a: AlturaSubtitulos): String = when (a) {
        AlturaSubtitulos.ABAJO -> "abajo"
        AlturaSubtitulos.ARRIBA -> "más arriba"
    }

    /** La altura como opción de su desplegable. */
    open fun opcionAltura(a: AlturaSubtitulos): String = altura(a).replaceFirstChar(Char::uppercase)

    // Los valores de las filas.
    open fun fuentes(n: Int): String = when (n) { 0 -> "Ninguna"; 1 -> "1 fuente"; else -> "$n fuentes" }

    open fun resumenReproduccion(modo: String, tamano: String): String = "$modo · subtítulos $tamano"

    /** Con el texto «Muy grande» no cabe el tamaño de los subtítulos junto al título de la fila: queda lo que pasa al pulsar Reproducir. */
    open fun resumenReproduccionEnCorto(modo: String): String = modo

    /** La fila «Idioma»: el nombre si los dos son el mismo, y si no, los dos en corto. */
    open fun resumenIdioma(aplicacion: IdiomaAplicacion, contenido: IdiomaContenido): String {
        val (textos, audio) = idiomaEnCorto(aplicacion) to idiomaEnCorto(contenido)
        return if (textos == audio) nombreIdioma(aplicacion) else "$textos · contenido en ${audio.lowercase()}"
    }

    open fun resumenCatalogo(plataformas: Int, filas: Int): String =
        "${cuantos(plataformas, "plataforma", "plataformas")} · ${cuantos(filas, "fila", "filas")}".replaceFirstChar { it.uppercase() }

    /** La fila «Configuración avanzada»: las fuentes de subtítulos y cuántas cosas no están de fábrica. */
    open fun resumenAvanzada(fuentesSubtitulos: Int, cambios: Int): String {
        val subtitulos = cuantos(fuentesSubtitulos, "fuente de subtítulos", "fuentes de subtítulos").replaceFirstChar { it.uppercase() }
        return when (cambios) {
            0 -> subtitulos
            1 -> "$subtitulos · 1 cambio"
            else -> "$subtitulos · $cambios cambios"
        }
    }

    /** Con el texto «Muy grande», junto a «Configuración avanzada» solo cabe cuántas cosas no están de fábrica. */
    open fun resumenAvanzadaEnCorto(cambios: Int): String = when (cambios) {
        0 -> "Sin cambios"
        1 -> "1 cambio"
        else -> "$cambios cambios"
    }

    private fun cuantos(n: Int, uno: String, varios: String) = when (n) {
        0 -> "sin $varios"
        1 -> "1 $uno"
        else -> "$n $varios"
    }

    open val versionNuevaDisponible: String get() = "Versión nueva disponible"
    open fun versionInstalada(version: String): String = "BalooTV $version"
    open fun filasVisibles(n: Int): String = if (n == 1) "1 fila" else "$n filas"
    open fun enlacesApartados(n: Int): String = when (n) { 0 -> "Ninguno"; 1 -> "1 enlace"; else -> "$n enlaces" }
    open fun plataformasActivas(n: Int): String = if (n == 1) "1 activa" else "$n activas"
    open val modoPreguntar: String get() = "Preguntar siempre"
    open val modoAutomatico: String get() = "Automático"

    // Las cuentas y los servicios.
    open val vuelveAVincular: String get() = "Vuelve a vincular"
    open val sinCuenta: String get() = "Sin cuenta"
    open val cuentaVinculada: String get() = "Vinculada"
    open val sinVincular: String get() = "Sin vincular"
    open val noDisponible: String get() = "No disponible"
    open val incluidoEnTusFuentes: String get() = "Incluido en tus fuentes"

    /** Tras el orden de los servicios, el primero que no funciona. */
    open fun servicioQueFalla(servicio: String, estado: String): String = " · $servicio: ${estado.lowercase()}"

    open fun estado(e: EstadoServicio?): String = when (e) {
        EstadoServicio.Funciona -> "Funcionando"
        EstadoServicio.SinConexion -> "Sin conexión"
        EstadoServicio.Caducada -> "Caducada"
        EstadoServicio.ClaveMala -> "Clave no válida"
        EstadoServicio.Bloqueada -> "Bloqueada"
        null -> "Comprobando…"
    }

    open fun puestoYEstado(puesto: Int, estado: String): String = "$puesto.º · $estado"
    open val enUsoCambiarCuenta: String get() = "En uso · Cambiar de cuenta"
    open val conUnCodigo: String get() = "Con un código"
    open val conTuClave: String get() = "Con tu clave, desde el móvil"

    // Las acciones de un servicio.
    open val vincular: String get() = "Vincular"
    open val cambiarClave: String get() = "Cambiar clave"
    open val subir: String get() = "Subir"
    open val bajar: String get() = "Bajar"

    /** Lo mismo en los botones estrechos junto a una fila o una plataforma, donde caben unas cinco letras. */
    open val subirFila: String get() = subir
    open val bajarFila: String get() = bajar
    open fun pasaASer(puesto: Int): String = "Pasa a ser el $puesto.º"
    open val desvincular: String get() = "Desvincular"
    open val pulsaParaDesvincular: String get() = "Pulsa otra vez para desvincular"
    open val unicoServicio: String get() = "Es tu único servicio"
    open val susFuentesSeDejan: String get() = "Sus fuentes dejan de usarse"
    open fun desvinculado(nombre: String): String = "$nombre desvinculado"
    open val traktDesvinculado: String get() = "Trakt desvinculado"
    open val simklDesvinculado: String get() = "SIMKL desvinculado"

    // Idioma. Cómo se llama cada uno se escribe igual en todos los catálogos.
    open val idiomaDeLaAplicacion: String get() = "Idioma de la aplicación"
    open val comoVerElContenido: String get() = "Cómo quieres ver el contenido"
    fun nombreIdioma(i: IdiomaAplicacion): String = when (i) {
        IdiomaAplicacion.CASTELLANO -> "Español (España)"
        IdiomaAplicacion.LATINO -> "Español (Latinoamérica)"
        IdiomaAplicacion.INGLES -> "English"
    }
    fun nombreIdioma(i: IdiomaContenido): String = when (i) {
        IdiomaContenido.CASTELLANO -> nombreIdioma(IdiomaAplicacion.CASTELLANO)
        IdiomaContenido.LATINO -> nombreIdioma(IdiomaAplicacion.LATINO)
        IdiomaContenido.VERSION_ORIGINAL -> versionOriginal
    }

    /** No es el nombre de un idioma, así que se dice en el de la aplicación. */
    open val versionOriginal: String get() = "Versión original"

    /** Donde el nombre entero no cabe: en el resumen y, con el texto «Muy grande», en su fila. */
    open fun idiomaEnCorto(i: IdiomaAplicacion): String = when (i) {
        IdiomaAplicacion.CASTELLANO -> "Castellano"
        IdiomaAplicacion.LATINO -> "Latino"
        IdiomaAplicacion.INGLES -> "Inglés"
    }
    open fun idiomaEnCorto(i: IdiomaContenido): String = when (i) {
        IdiomaContenido.CASTELLANO -> idiomaEnCorto(IdiomaAplicacion.CASTELLANO)
        IdiomaContenido.LATINO -> idiomaEnCorto(IdiomaAplicacion.LATINO)
        IdiomaContenido.VERSION_ORIGINAL -> versionOriginal
    }

    /** Al cambiar el del contenido a un doblaje que aún no se había usado (`AlmacenIdioma.cambiarContenido`). */
    open val fuentesSinEseAudio: String get() = "Tus fuentes actuales pueden no tener audio en este idioma"

    // Reproducción y Catálogo.
    open val alPulsarReproducir: String get() = "Al pulsar Reproducir"
    open val subtitulos: String get() = "Subtítulos"
    open val tematicas: String get() = "Temáticas"
    open val restablecer: String get() = "Restablecer"
    open val pulsaParaRestablecer: String get() = "Pulsa otra vez para restablecer"
    open val filasRestablecidas: String get() = "Filas restablecidas"
    open val tamanoDelTexto: String get() = "Tamaño del texto"
    open val tamanoDeLaDescripcion: String get() = "Tamaño de la descripción"

    // Carteles.
    open val estilo: String get() = "Estilo"
    open val tamanoDeLosCarteles: String get() = "Tamaño de los carteles"
    open val tamanoDeLetra: String get() = "Tamaño de letra"
    open val datosDelCartel: String get() = "Datos del cartel"
    open val cartel: String get() = "Cartel"
    open val genero: String get() = "Género"
    open val ano: String get() = "Año"
    open fun siNo(si: Boolean): String = if (si) "Sí" else "No"
    open val cartelesRestablecidos: String get() = "Carteles restablecidos"
    open val queNota: String get() = "Qué nota se ve"
    open val notaDeCadaWeb: String get() = "Nota de cada web"
    open val sitio: String get() = "Sitio"
    open val forma: String get() = "Forma"
    open val escala: String get() = "Escala"
    open val tusWebs: String get() = "Tus webs"
    open val siCabe: String get() = "Si cabe"
    open val anadirMasWebs: String get() = "Añadir más webs"

    open fun valorMdblist(e: EstadoMdblist): String = when (e) {
        EstadoMdblist.SIN_CLAVE -> "Clave gratuita"
        EstadoMdblist.FUNCIONA -> "Funcionando"
        EstadoMdblist.AGOTADA -> "Agotada por hoy"
        EstadoMdblist.CLAVE_MALA -> "Clave no válida"
    }

    open val claveGuardada: String get() = "Clave guardada"
    open val tuClaveDeMdblist: String get() = "Tu clave de MDBList"
    open val comprobandoClave: String get() = "Comprobando la clave…"
    open val guardar: String get() = "Guardar"
    open val cambiarLaClave: String get() = "Cambiar la clave"
    open val escribirConElMando: String get() = "Escribirla con el mando"
    open val pulsaParaQuitarla: String get() = "Pulsa otra vez para quitarla"
    open val quitarLaClave: String get() = "Quitar la clave"
    open val claveQuitada: String get() = "Clave quitada"
    open val novedades: String get() = "Novedades"
    open val premios: String get() = "Premios"
    open fun elDe(estilo: String): String = "El de $estilo"
    open val fondoDelTexto: String get() = "Fondo del texto"
    open val letraDelCartel: String get() = "Letra"
    open val generoNotaYAno: String get() = "Género, nota y año"
    open val acabado: String get() = "Acabado"
    open val colorDeLaEntrada: String get() = "Color de la entrada"
    open val colorDeLasPestanas: String get() = "Color de las pestañas"
    open val restablecerEstilo: String get() = "Restablecer el estilo"
    open val estiloRestablecido: String get() = "Estilo restablecido"

    // Tus diseños.
    open val conCambios: String get() = "Con cambios"
    open val sinGuardar: String get() = "Sin guardar"
    open val guardarLosCambios: String get() = "Guardar los cambios"
    open val cambiosGuardados: String get() = "Cambios guardados"
    open fun seLlama(nombre: String): String = "Ahora se llama «$nombre»."
    open val pulsaParaBorrarlo: String get() = "Pulsa otra vez para borrarlo"
    open val borrarDiseno: String get() = "Borrar este diseño"
    open val disenoBorrado: String get() = "Diseño borrado"
    open val guardarComoNuevo: String get() = "Guardar como nuevo"
    open fun huecos(usados: Int, maximo: Int): String = "$usados de $maximo"
    open val disenoGuardado: String get() = "Diseño guardado"

    // Marcas.
    open val logoDeLaPlataforma: String get() = "Logo de la plataforma"
    open val progreso: String get() = "Progreso"
    open val enMiLista: String get() = "En Mi lista"
    open val yaVisto: String get() = "Ya visto"

    // Configuración avanzada.
    open val fuentesDeSubtitulos: String get() = "Fuentes de subtítulos"
    open val posicionDeSubtitulos: String get() = "Posición"
    open val calidadAutomatica: String get() = "Calidad automática"
    open val audioDelAnime: String get() = "Audio del anime"
    open val siguienteAutomatico: String get() = "Siguiente episodio automático"
    open val ocultarSinEstreno: String get() = "Ocultar películas sin estreno digital"
    open val ocultarLoVisto: String get() = "Ocultar lo ya visto"
    open val difuminarEpisodios: String get() = "Difuminar los episodios sin ver"
    open val buscador: String get() = "Buscador"
    open val tecladoDelBuscador: String get() = "Teclado del buscador"
    open fun nombreTeclado(android: Boolean): String = if (android) "De Android" else "De BalooTV"
    open val mantenimiento: String get() = "Mantenimiento"
    open val borrarCache: String get() = "Borrar caché"
    open val cartelesYFichas: String get() = "Carteles y fichas"
    open val cacheBorrada: String get() = "Caché borrada"
    open val restablecerEnlaces: String get() = "Restablecer enlaces descartados"
    open val noHayEnlacesDescartados: String get() = "No hay enlaces descartados"
    open val enlacesRestablecidos: String get() = "Enlaces descartados restablecidos"
    open val repetirConfiguracion: String get() = "Repetir la configuración inicial"
    open val servicioCuentaYFuentes: String get() = "Servicio, cuenta y fuentes"

    // Acerca de.
    open fun actualizarA(version: String): String = "Actualizar a $version"
    open val permitirInstalacion: String get() = "Permitir la instalación"
    open fun descargando(version: String): String = "Descargando BalooTV $version"
    open val reintentarActualizacion: String get() = "Reintentar la actualización"
    open val buscarActualizaciones: String get() = "Buscar actualizaciones"
    open val continuaAlVolver: String get() = "Continúa al volver"
    open val ultimaVersion: String get() = "Última versión instalada"
}
