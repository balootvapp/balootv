package com.nuvio.tv.balootv.textos

/** Los nombres de los géneros. Cuál es cada uno según llega de TMDB está en `TextosFicha`. */
open class FrasesGeneros {
    open val accionYAventura: String get() = "Acción y aventura"
    open val cienciaFiccionYFantasia: String get() = "Ciencia ficción y fantasía"
    open val belicaYPolitica: String get() = "Bélica y política"
    open val infantil: String get() = "Infantil"
    open val noticias: String get() = "Noticias"
    open val reality: String get() = "Reality"
    open val telenovela: String get() = "Telenovela"
    open val entrevistas: String get() = "Entrevistas"
    open val accion: String get() = "Acción"
    open val aventura: String get() = "Aventura"
    open val animacion: String get() = "Animación"
    open val comedia: String get() = "Comedia"
    open val crimen: String get() = "Crimen"
    open val documental: String get() = "Documental"
    open val drama: String get() = "Drama"
    open val familia: String get() = "Familia"
    open val fantasia: String get() = "Fantasía"
    open val historia: String get() = "Historia"
    open val terror: String get() = "Terror"
    open val musica: String get() = "Música"
    open val misterio: String get() = "Misterio"
    open val romance: String get() = "Romance"
    open val cienciaFiccion: String get() = "Ciencia ficción"
    open val peliculaDeTv: String get() = "Película de TV"
    open val suspense: String get() = "Suspense"
    open val belica: String get() = "Bélica"
    open val western: String get() = "Western"
    open val biografia: String get() = "Biografía"

    /** La forma corta de [genero], escrito como sale de aquí, para los carteles; null, no tiene. */
    open fun abreviado(genero: String): String? = when (genero) {
        cienciaFiccion, cienciaFiccionYFantasia -> "Sci-Fi"
        documental -> "Docu"
        historia -> "Hist"
        biografia -> "Bio"
        peliculaDeTv -> "TV"
        accionYAventura -> accion
        belicaYPolitica -> belica
        else -> null
    }
}
