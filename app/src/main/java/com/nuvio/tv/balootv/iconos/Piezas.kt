package com.nuvio.tv.balootv.iconos

/**
 * El vocabulario de iconos común con el móvil: cada uno significa
 * una sola cosa y es el mismo símbolo de Material Symbols Rounded en las dos apps. Los dibujos están en
 * `res/drawable/simbolo_*.xml`.
 */
enum class Simbolo {
    /** Escena durante o después de los créditos (hourglass_bottom). */
    ESCENA,
    /** «Termina a las» (sports_score). */
    TERMINA,
    /** Siguiente episodio (skip_next). */
    SIGUIENTE,
    /** Visto (check). */
    VISTO,
    /** Apuntar a Mi lista (bookmark_add). */
    APUNTAR,
    /** Ya en Mi lista (bookmark_added). */
    APUNTADA,
    /** Sale ese día: el episodio aún no se ha emitido (event). */
    SALE,
    /** Audio, siempre con el idioma en palabra (volume_up). */
    AUDIO,
    /** Subtítulos (subtitles). */
    SUBTITULOS,
    /** Fuente lista en la caché de TorBox (bolt). */
    LISTA,
    /** Fuente que TorBox tiene que bajar antes (download). */
    PREPARAR,
    /** La fuente que suena (graphic_eq). */
    REPRODUCIENDO,
    /** En pausa (pause). */
    PAUSA,
    /** Borrar, en el teclado del buscador (backspace). */
    BORRAR,
    /** Espacio, en el teclado del buscador (space_bar). */
    ESPACIO,
    /** Dictar, en el teclado del buscador (mic). Solo en la tele: el móvil dicta con su propio teclado. */
    MICROFONO,
    /** Cómo llena la imagen la pantalla, en el panel del reproductor (aspect_ratio). */
    IMAGEN,
    /** Ajustes › Cuenta: Trakt o SIMKL (account_circle). */
    CUENTA,
    /** Ajustes › Servicios: TorBox, Real-Debrid, Premiumize, AllDebrid (cloud). */
    SERVICIOS,
    /** Ajustes › Fuentes (extension). */
    FUENTES,
    /** Ajustes › Reproducción (play_circle). */
    REPRODUCCION,
    /** Ajustes › Idioma (language). */
    IDIOMA,
    /** Ajustes › Catálogo (video_library). */
    CATALOGO,
    /** Ajustes › Configuración avanzada › Teclado del buscador (keyboard). */
    TECLADO,
    /** Ajustes › Configuración avanzada (tune). */
    AVANZADA,
    /** «Cambiar nombre», junto a cada fuente (edit). */
    EDITAR,
    /** Ajustes › Acerca de (info). */
    INFORMACION,
}

/** Un trozo de una línea de la interfaz: texto, un icono del vocabulario o una insignia («4K»). */
sealed interface Pieza {
    data class Texto(val texto: String) : Pieza
    /** [descripcion] es lo que el icono sustituye, para quien no lo vea. */
    data class Icono(val simbolo: Simbolo, val descripcion: String? = null) : Pieza
    data class Insignia(val texto: String) : Pieza
    /** El «·» entre dos datos. */
    data object Separador : Pieza
}

/** Une grupos de piezas con «·», saltándose los vacíos. */
fun conSeparadores(vararg grupos: List<Pieza>): List<Pieza> =
    grupos.filter { it.isNotEmpty() }.flatMapIndexed { i, g -> if (i == 0) g else listOf(Pieza.Separador) + g }
