package com.nuvio.tv.balootv.textos

/**
 * La pantalla de novedades. Aquí van el título y la línea de cada una; qué versión las enseña, en qué orden y con qué
 * imagen se dice en `novedades/Novedades.kt`. Al preparar una versión se cambian las dos.
 */
open class FrasesNovedades {
    open fun cabecera(version: String): String = "Novedades de BalooTV $version"
    open val siguiente: String get() = "Siguiente"
    open val entendido: String get() = "Entendido"

    // La 1.4.0.
    open val plataformasTitulo: String get() = "Ya disponible en iOS, Samsung y LG"
    open val plataformasLinea: String get() = "Cómo instalar BalooTV en cada uno, en balootv.com."

    open val idiomasTitulo: String get() = "Elige los idiomas"
    open val idiomasLinea: String get() = "En Ajustes › Idioma, uno para la aplicación y otro para el contenido."

    open val personajeTitulo: String get() = "El personaje de cada actor"
    open val personajeLinea: String get() = "En la ficha, debajo de cada nombre sale a quién interpreta."

    open val dejarTitulo: String get() = "Deja de seguir una serie"
    open val dejarLinea: String get() = "Mantén pulsado OK sobre ella en «Episodios de esta semana», en Inicio."

    open val subtitulosTitulo: String get() = "Subtítulos que se corrigen solos"
    open val subtitulosLinea: String get() = "Los de fuera que van adelantados o atrasados se ajustan al empezar."

    open val historialTitulo: String get() = "Historial"
    open val historialLinea: String get() = "Todo lo que has visto, por meses, en Mi lista › Historial. Con tu cuenta de Trakt."
}
