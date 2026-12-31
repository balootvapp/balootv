package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.idioma.IdiomaContenido
import com.nuvio.tv.balootv.reproductor.OpcionesSubtitulos
import com.nuvio.tv.balootv.reproductor.OrdenSubtitulos
import com.nuvio.tv.balootv.reproductor.SubtitulosCastellano
import com.nuvio.tv.balootv.reproductor.SubtitulosLatino
import com.nuvio.tv.balootv.reproductor.VarianteTexto
import com.nuvio.tv.balootv.textos.Frases
import com.nuvio.tv.ui.screens.player.TrackInfo

/** Qué se hace con un enlace según el idioma en que se quiere ver el contenido. */
enum class Veredicto {
    /** Se elige solo y va en la lista principal. */
    BUENO,

    /** No es lo pedido, pero sirve si el usuario lo pide. Nunca se elige solo. */
    RESERVA,

    /** No se sabe: va plegado, en «En duda», y nunca se elige solo. */
    EN_DUDA,

    /** No sale. */
    FUERA,
}

/**
 * Lo que cambia de un idioma de los subtítulos a otro. En castellano y en latino va con el del contenido; en versión original, con el
 * de la aplicación (`ReglasOriginal`).
 */
interface ReglasSubtitulos {

    /** Si unos subtítulos están en este idioma, sea cual sea su región, por su código. */
    fun esDelIdioma(idioma: String?): Boolean = OrdenSubtitulos.esEspanol(idioma)

    /** Si lo que se lee de su texto dice algo: las palabras de España o de América y las de la traducción automática son del español. */
    val textoEnEspanol: Boolean get() = true

    /** Si unos subtítulos se ofrecen, por el idioma y el nombre de su pista o de quien los sirve. */
    fun esSubtitulo(idioma: String?, nombre: String?): Boolean

    /** Lo mismo de unos de fuera, cuyo nombre lleva el de la publicación. */
    fun esSubtituloDeFuera(idioma: String?, nombre: String?): Boolean = esSubtitulo(idioma, nombre)

    /** Si, leído el texto de unos subtítulos, son de la variante que no se ofrece. */
    fun textoApartado(variante: VarianteTexto): Boolean

    /**
     * Si, leído el texto de unos subtítulos, son del español que solo se pone a falta del otro: se siguen ofreciendo, pero se cambian si
     * hay unos mejores. Donde lo ajeno se aparta, es lo mismo que [textoApartado].
     */
    fun textoAjeno(variante: VarianteTexto): Boolean = textoApartado(variante)

    /** Si, leído el texto de unos subtítulos, son de la variante que se busca. */
    fun textoConfirmado(variante: VarianteTexto): Boolean

    /**
     * Qué español son unos subtítulos: manda lo que dice su texto ([leida]) y, si no aclara o no se ha leído, su código y su
     * nombre. [deFuera]: el nombre lleva el de la publicación, donde una palabra suelta puede ser del título.
     */
    fun varianteSubtitulo(idioma: String?, nombre: String?, leida: VarianteTexto?, deFuera: Boolean): VarianteTexto

    /** Qué español llevan las pistas de texto que no dicen cuál son, por el nombre del [fichero]. Solo cuenta en versión original. */
    fun varianteDelFichero(fichero: String?): VarianteTexto = VarianteTexto.NO_SE_SABE

    /** Entre unos subtítulos de cada [variante], van delante los de más puesto. Todas igual si solo se ofrece una. */
    fun puestoSubtitulo(variante: VarianteTexto): Int

    /** Si el código dice que son justo de la región que se busca: a igualdad de lo demás, van delante. */
    fun subtituloDeAqui(idioma: String?): Boolean

    /** Cómo se llaman en el panel unos subtítulos completos de esa [variante]. */
    fun nombreSubtitulo(variante: VarianteTexto): String

    /** Lo que cambia de lo que ofrece `SubtitulosCastellano.opciones`, sabiendo todas las pistas del vídeo. En español, nada. */
    fun repasar(opciones: OpcionesSubtitulos, internas: List<TrackInfo>): OpcionesSubtitulos = opciones

    /** Si se deja de bajar subtítulos de fuera en cuanto hay uno leído de la variante que se busca. */
    val bastaUnSubtituloConfirmado: Boolean

    /**
     * El idioma en que se buscan los subtítulos, sea cual sea el del aparato, con todas sus regiones; cuál de ellos lo decide
     * la regla del panel. Null si se busca el de los ajustes, región a región.
     */
    val objetivoSubtitulos: String?

    /** Lo mismo para mpv, que elige solo al abrir: los códigos por orden, separados por comas. */
    val objetivoSubtitulosMpv: String?

    /** Los subtítulos que valen y trae dentro un enlace de anime: 0 si no los dice y, entre los que valen, más si convienen más. */
    fun puestoSubtitulosAnime(c: Candidato): Int
}

/**
 * Lo que cambia de un idioma del contenido a otro ([IdiomaContenido]): el motor y el reproductor preguntan aquí en vez de
 * dar por hecho el castellano. Hay una pieza por idioma de [IdiomaContenido.CON_REGLAS], y en versión original una por idioma de la
 * aplicación, que es el de sus subtítulos; se pide con `contenido.reglas`.
 */
interface ReglasContenido : ReglasSubtitulos {

    /**
     * Qué se hace con un enlace del que se sabe el [idioma]. Null con los de anime ([Idioma.JAPONES] y
     * [Idioma.JAPONES_CASTELLANO]), que van por su propio camino y no compiten por el idioma.
     */
    fun veredicto(idioma: Idioma): Veredicto?

    /** El idioma con el que cuenta un enlace que ya se comprobó al reproducirlo. */
    val confirmado: Idioma

    /** El filtro rápido, antes del análisis entero: false si el nombre no puede acabar en nada que valga. */
    fun puedeValer(c: Candidato): Boolean

    /** [puedeValer] para lo pedido, contando también con lo que digan del idioma sus [titulos]. */
    fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean

    /**
     * Si varias fuentes traen el mismo fichero, vale para todas lo que diga la que decide antes en [TablaIdioma]. Si no, cada
     * enlace se queda con lo que dice el suyo.
     */
    val juntaFuentes: Boolean

    /** Si suman puntos los orígenes de confianza ([Preferencias.origenesConfianza]), que son de publicaciones de España. */
    val cuentaOrigenes: Boolean

    /**
     * Si una pista de audio está en el idioma que se busca, por su [idioma] y su [nombre] y, si no dicen nada, por el nombre
     * del enlace ([textoFuente]) o por lo que el motor decidió de él ([idiomaFuente]), que manda sobre el nombre.
     * [originalEnEspanol]: la obra se rodó en español, así que ningún audio español suyo es un doblaje ajeno.
     * [idiomaOriginal]: en cuál se rodó, como lo da TMDB, o varios separados por comas ([Rodaje]). Solo cuenta en versión original; null si no se sabe.
     */
    fun esAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma? = null, originalEnEspanol: Boolean = false, idiomaOriginal: String? = null): Boolean

    /** Si solo puede valer una pista en español o que no dice su idioma: con otro declarado, lo que diga su nombre no cuenta. */
    val soloPistasEnEspanol: Boolean get() = true

    /** Entre las que valen, la que además dice de qué región es gana a una que solo dice «español». */
    fun diceSuRegion(idioma: String?, nombre: String?): Boolean

    /**
     * Cuánto conviene que una pista suene al empezar: gana la de más puesto y con 0 no se pone nunca. Los parámetros, como en
     * [esAudio].
     */
    fun puestoAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma? = null, originalEnEspanol: Boolean = false, idiomaOriginal: String? = null): Int = when {
        !esAudio(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol, idiomaOriginal) -> 0
        diceSuRegion(idioma, nombre) -> 2
        else -> 1
    }

    /** Si una pista del otro español se enseña en el panel de audio cuando no hay ninguna de las que se buscan. */
    fun seOfreceSiNoHay(idioma: String?, nombre: String?): Boolean

    /** Cómo se llama ese audio en pantalla cuando la pista no lo dice. */
    val nombreAudio: String

    /**
     * Cómo se llama en pantalla una pista en español, si estas reglas lo dicen a su manera. Null si no es española, si no se
     * sabe o si vale la etiqueta de siempre. Los parámetros, como en [esAudio].
     */
    fun nombrePista(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): String?

    /**
     * Si, para lo que se ve en pantalla, cuenta lo que el motor decidió del enlace. En castellano solo cuenta el nombre, como
     * siempre; en los dos, al elegir la pista del principio sí cuenta.
     */
    val elEnlaceMandaEnPantalla: Boolean

    /** Si con el motor mpv también se corrige la pista del principio. En castellano se deja la suya, como siempre. */
    val corrigeEnMpv: Boolean

    /**
     * Lo que dicen las pistas reales (idioma y nombre de cada una) al reproducir: true si está el idioma que se busca, false
     * si se sabe que no, y null si no se puede saber. [sinDeclarar]: el idioma que dicen puede ser solo el que se supone
     * cuando el fichero no dice ninguno (`PistasAudio.sinDeclarar`). [comentarios]: los puestos en [pistas] de las que el fichero marca
     * como comentarios o audiodescripción; solo se miran en versión original.
     */
    fun veredictoPistas(
        pistas: List<Pair<String?, String?>>, originalEnEspanol: Boolean = false, sinDeclarar: Boolean = false, idiomaOriginal: String? = null,
        comentarios: Set<Int> = emptySet(),
    ): Boolean?

    /** Si un enlace de este [veredicto] por su nombre se aparta cuando sus pistas dicen que no trae el idioma que se busca. */
    fun seAparta(veredicto: Veredicto): Boolean

    /**
     * Si con esa pista de audio bastan los subtítulos forzados: la que se busca o el otro español de un enlace que se puso a
     * mano sabiendo que lo era. Los parámetros, como en [esAudio].
     */
    fun bastanForzados(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma? = null, originalEnEspanol: Boolean = false, idiomaOriginal: String? = null): Boolean =
        puestoAudio(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol, idiomaOriginal) > 0

    /** Qué audio trae una publicación de anime. */
    fun audioAnime(c: Candidato): AudioAnime

    /** Si un enlace de anime trae el doblaje al idioma que se busca, solo o junto al japonés. */
    fun traeDoblajeAnime(c: Candidato): Boolean

    /** El idioma de un anime que solo trae doblaje, por su nombre. Solo el [confirmado] puede sonar solo. */
    fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma

    /**
     * Cuánto conviene que una pista en español de un anime suene al empezar; con 0 no se pone. [pedido]: «Audio del anime»
     * está en doblado. [sinJapones]: el vídeo no trae pista japonesa ni ninguna sin idioma.
     */
    fun puestoDoblajeAnime(idioma: String?, nombre: String?, textoFuente: String?, pedido: Boolean, sinJapones: Boolean): Int

    /** Lo que cuenta para sus pistas el nombre de un enlace de anime, que el motor no apunta. Null si no cuenta. */
    fun idiomaEnlaceAnime(texto: String): Idioma?
}

/** El castellano de España: el seguro y el probable valen igual, y el latino no sale nunca. */
object ReglasCastellano : ReglasContenido {

    override fun veredicto(idioma: Idioma): Veredicto? = when (idioma) {
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.BUENO
        Idioma.DUDOSO -> Veredicto.EN_DUDA
        Idioma.LATINO, Idioma.SIN_ESPANOL -> Veredicto.FUERA
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
    }

    override val confirmado: Idioma get() = Idioma.CASTELLANO_SEGURO

    override fun puedeValer(c: Candidato): Boolean = ClasificadorIdioma.puedeSerEspanol(c)

    override fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean = ::puedeValer

    override val juntaFuentes: Boolean get() = false

    override val cuentaOrigenes: Boolean get() = true

    override fun esAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?): Boolean =
        AudioCastellano.esCastellano(idioma, nombre, textoFuente, idiomaFuente)

    override fun diceSuRegion(idioma: String?, nombre: String?): Boolean = AudioCastellano.deEspana(idioma, nombre)

    override fun seOfreceSiNoHay(idioma: String?, nombre: String?): Boolean = false

    override val nombreAudio: String get() = Frases.contenido.nombreAudio

    override fun nombrePista(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): String? = null

    override val elEnlaceMandaEnPantalla: Boolean get() = false

    override val corrigeEnMpv: Boolean get() = false

    override fun veredictoPistas(
        pistas: List<Pair<String?, String?>>, originalEnEspanol: Boolean, sinDeclarar: Boolean, idiomaOriginal: String?, comentarios: Set<Int>,
    ): Boolean? =
        ComprobacionAudio.veredicto(pistas)

    /** También lo que estaba en duda: al oírlo ya se sabe. */
    override fun seAparta(veredicto: Veredicto): Boolean = veredicto == Veredicto.BUENO || veredicto == Veredicto.EN_DUDA

    override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = SubtitulosCastellano.esCastellano(idioma, nombre)

    override fun textoApartado(variante: VarianteTexto): Boolean = variante == VarianteTexto.LATINO

    override fun textoConfirmado(variante: VarianteTexto): Boolean = variante == VarianteTexto.CASTELLANO

    /** Lo que se ofrece es todo castellano: lo latino ya se ha apartado. */
    override fun varianteSubtitulo(idioma: String?, nombre: String?, leida: VarianteTexto?, deFuera: Boolean): VarianteTexto = VarianteTexto.CASTELLANO

    override fun puestoSubtitulo(variante: VarianteTexto): Int = 0

    override fun subtituloDeAqui(idioma: String?): Boolean = OrdenSubtitulos.deEspana(idioma)

    override fun nombreSubtitulo(variante: VarianteTexto): String = Frases.pistas.castellano

    override val bastaUnSubtituloConfirmado: Boolean get() = false

    override val objetivoSubtitulos: String? get() = null

    override val objetivoSubtitulosMpv: String? get() = null

    override fun audioAnime(c: Candidato): AudioAnime = ClasificadorAnime.audio(c)

    override fun traeDoblajeAnime(c: Candidato): Boolean = ClasificadorAnime.audioCastellano(c)

    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma =
        ClasificadorIdioma.clasificar(c, titulos, IdiomaContenido.CASTELLANO)

    override fun puestoSubtitulosAnime(c: Candidato): Int = if (ClasificadorAnime.subtitulosEspanol(c)) 1 else 0

    private val FUENTE_LATINA = Regex("""\b(lat|latin|latino|latam|latinoam[eé]rica)\b|🇲🇽""", RegexOption.IGNORE_CASE)
    private val PISTA_DE_ESPANA = Regex("""castellano|espa[nñ]a|spain|european|\(es\)""", RegexOption.IGNORE_CASE)

    /** Si la publicación dice latino, una pista `spa` sin más puede ser la latina: solo vale la que se diga de España. */
    override fun puestoDoblajeAnime(idioma: String?, nombre: String?, textoFuente: String?, pedido: Boolean, sinJapones: Boolean): Int {
        val vale = pedido && esAudio(idioma, nombre, textoFuente) &&
            (textoFuente == null || !FUENTE_LATINA.containsMatchIn(textoFuente) || idioma?.lowercase() == "es-es" || PISTA_DE_ESPANA.containsMatchIn(nombre.orEmpty()))
        return if (vale) 1 else 0
    }

    override fun idiomaEnlaceAnime(texto: String): Idioma? = null
}

/**
 * El español latino. Bueno es solo lo que una regla asegura; el castellano queda de reserva, para quien lo pida a mano si no
 * hay latino. Una pista «spa» a secas no dice cuál es, así que ahí manda lo que se decidió del enlace.
 */
object ReglasLatino : ReglasContenido {

    override fun veredicto(idioma: Idioma): Veredicto? = when (idioma) {
        Idioma.LATINO -> Veredicto.BUENO
        Idioma.CASTELLANO_SEGURO, Idioma.CASTELLANO_PROBABLE -> Veredicto.RESERVA
        Idioma.DUDOSO -> Veredicto.EN_DUDA
        Idioma.SIN_ESPANOL -> Veredicto.FUERA
        Idioma.JAPONES, Idioma.JAPONES_CASTELLANO -> null
    }

    override val confirmado: Idioma get() = Idioma.LATINO

    override fun puedeValer(c: Candidato): Boolean = ClasificadorIdioma.puedeSerLatino(c)

    /** El título de México basta para quedar en duda, aunque el nombre no diga nada más. */
    override fun filtro(titulos: TitulosTmdb): (Candidato) -> Boolean {
        val deMexico = ClasificadorIdioma.titulosDistintos(titulos).second ?: return ::puedeValer
        // Casi todos los enlaces llegan hasta aquí y el nombre solo se parte en palabras si está la más larga del título.
        val masLarga = deMexico.split(' ').maxBy { it.length }
        return { c -> puedeValer(c) || (masLarga in c.normalizado && ClasificadorIdioma.contiene(comoPalabras(c.texto), deMexico)) }
    }

    override val juntaFuentes: Boolean get() = true

    override val cuentaOrigenes: Boolean get() = false

    override fun esAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?): Boolean =
        AudioLatino.vale(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol)

    override fun diceSuRegion(idioma: String?, nombre: String?): Boolean = AudioLatino.que(idioma, nombre) == QueEspanol.LATINO

    override fun puestoAudio(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean, idiomaOriginal: String?): Int =
        AudioLatino.puesto(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol)

    /** El castellano es la reserva: sin latino se tiene que poder poner, y volver a él desde la versión original. */
    override fun seOfreceSiNoHay(idioma: String?, nombre: String?): Boolean =
        AudioLatino.que(idioma, nombre).let { it == QueEspanol.CASTELLANO || it == QueEspanol.SIN_DECIR_CUAL }

    override val nombreAudio: String get() = Frases.contenido.nombreAudio

    /** Una «spa» sin más no se llama nunca «Castellano»: puede ser la latina. */
    override fun nombrePista(idioma: String?, nombre: String?, textoFuente: String?, idiomaFuente: Idioma?, originalEnEspanol: Boolean): String? {
        fun delEnlace() = when {
            originalEnEspanol -> Frases.pistas.espanol
            AudioLatino.vale(idioma, nombre, textoFuente, idiomaFuente) -> Frases.pistas.latino
            else -> Frases.pistas.espanol
        }
        return when (AudioLatino.que(idioma, nombre)) {
            QueEspanol.LATINO -> Frases.pistas.latino
            QueEspanol.CASTELLANO -> if (originalEnEspanol) Frases.pistas.espanol else Frases.pistas.castellano
            QueEspanol.SIN_DECIR_CUAL -> delEnlace()
            QueEspanol.SIN_IDIOMA -> if (esAudio(idioma, nombre, textoFuente, idiomaFuente, originalEnEspanol)) delEnlace() else null
            QueEspanol.NINGUNO -> null
        }
    }

    override val elEnlaceMandaEnPantalla: Boolean get() = true

    override val corrigeEnMpv: Boolean get() = true

    override fun veredictoPistas(
        pistas: List<Pair<String?, String?>>, originalEnEspanol: Boolean, sinDeclarar: Boolean, idiomaOriginal: String?, comentarios: Set<Int>,
    ): Boolean? =
        AudioLatino.veredicto(pistas, originalEnEspanol, sinDeclarar)

    /** Lo que no prometía latino (la reserva, la duda y la versión original) lo puso alguien a mano sabiendo lo que era. */
    override fun seAparta(veredicto: Veredicto): Boolean = veredicto == Veredicto.BUENO

    /** Valen todos los españoles; los latinos solo van delante. */
    override fun esSubtitulo(idioma: String?, nombre: String?): Boolean = SubtitulosLatino.esEspanol(idioma)

    override fun textoApartado(variante: VarianteTexto): Boolean = false

    override fun textoConfirmado(variante: VarianteTexto): Boolean = variante == VarianteTexto.LATINO

    override fun varianteSubtitulo(idioma: String?, nombre: String?, leida: VarianteTexto?, deFuera: Boolean): VarianteTexto =
        leida?.takeIf { it != VarianteTexto.NO_SE_SABE } ?: SubtitulosLatino.dicha(idioma, nombre, deFuera)

    override fun puestoSubtitulo(variante: VarianteTexto): Int = when (variante) {
        VarianteTexto.LATINO -> 2
        VarianteTexto.NO_SE_SABE -> 1
        VarianteTexto.CASTELLANO -> 0
    }

    override fun subtituloDeAqui(idioma: String?): Boolean = SubtitulosLatino.dicha(idioma, null, deFuera = true) == VarianteTexto.LATINO

    /** «Latino» solo si se sabe. Los de España también son «Español»: aquí no se busca distinguirlos. */
    override fun nombreSubtitulo(variante: VarianteTexto): String =
        if (variante == VarianteTexto.LATINO) Frases.pistas.latino else Frases.pistas.espanol

    override val bastaUnSubtituloConfirmado: Boolean get() = true

    override val objetivoSubtitulos: String get() = "es"

    override val objetivoSubtitulosMpv: String get() = "es-419,es-MX,es-US,es-LA,es,spa"

    override fun audioAnime(c: Candidato): AudioAnime = AnimeLatino.audio(c)

    override fun traeDoblajeAnime(c: Candidato): Boolean = AnimeLatino.doblaje(c)

    override fun idiomaDoblajeAnime(c: Candidato, titulos: TitulosTmdb): Idioma = AnimeLatino.idioma(c, titulos)

    override fun puestoSubtitulosAnime(c: Candidato): Int = AnimeLatino.subtitulos(c)

    override fun puestoDoblajeAnime(idioma: String?, nombre: String?, textoFuente: String?, pedido: Boolean, sinJapones: Boolean): Int =
        AnimeLatino.puestoDoblaje(idioma, nombre, textoFuente, pedido, sinJapones)

    override fun idiomaEnlaceAnime(texto: String): Idioma = AnimeLatino.idioma(AnimeLatino.enlace(texto))
}

/** Las reglas de este idioma del contenido. Las de la versión original dependen además del idioma de sus subtítulos. */
val IdiomaContenido.reglas: ReglasContenido
    get() = when (this) {
        IdiomaContenido.CASTELLANO -> ReglasCastellano
        IdiomaContenido.LATINO -> ReglasLatino
        IdiomaContenido.VERSION_ORIGINAL -> ReglasOriginal.con(PreferenciasAparato.idiomaSubtitulos)
    }
