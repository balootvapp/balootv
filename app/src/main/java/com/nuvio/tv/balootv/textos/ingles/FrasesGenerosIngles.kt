package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.textos.FrasesGeneros

open class FrasesGenerosIngles : FrasesGeneros() {
    override val accionYAventura: String get() = "Action & adventure"
    override val cienciaFiccionYFantasia: String get() = "Sci-fi & fantasy"
    override val belicaYPolitica: String get() = "War & politics"
    override val infantil: String get() = "Kids"
    override val noticias: String get() = "News"
    override val reality: String get() = "Reality"
    override val telenovela: String get() = "Soap"
    override val entrevistas: String get() = "Talk show"
    override val accion: String get() = "Action"
    override val aventura: String get() = "Adventure"
    override val animacion: String get() = "Animation"
    override val comedia: String get() = "Comedy"
    override val crimen: String get() = "Crime"
    override val documental: String get() = "Documentary"
    override val drama: String get() = "Drama"
    override val familia: String get() = "Family"
    override val fantasia: String get() = "Fantasy"
    override val historia: String get() = "History"
    override val terror: String get() = "Horror"
    override val musica: String get() = "Music"
    override val misterio: String get() = "Mystery"
    override val romance: String get() = "Romance"
    override val cienciaFiccion: String get() = "Science fiction"
    override val peliculaDeTv: String get() = "TV movie"
    override val suspense: String get() = "Thriller"
    override val belica: String get() = "War"
    override val western: String get() = "Western"
    override val biografia: String get() = "Biography"

    override fun abreviado(genero: String): String? = when (genero) {
        cienciaFiccion, cienciaFiccionYFantasia -> "Sci-fi"
        documental -> "Doc"
        historia -> "Hist"
        biografia -> "Bio"
        peliculaDeTv -> "TV"
        accionYAventura -> accion
        belicaYPolitica -> belica
        else -> null
    }
}
