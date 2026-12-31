package com.nuvio.tv.balootv.textos

import com.nuvio.tv.balootv.arranque.PasoPrimerArranque

/**
 * El primer arranque. La presentación dice en qué idioma se ve el contenido y va en [FrasesContenido]; la vinculación de
 * cada cuenta, en [FrasesCuentas].
 */
open class FrasesBienvenida {
    open fun titulo(paso: PasoPrimerArranque): String = when (paso) {
        PasoPrimerArranque.IDIOMA_APLICACION -> "¿En qué idioma quieres la aplicación?"
        PasoPrimerArranque.CONTENIDO -> "¿Cómo quieres ver el contenido?"
        PasoPrimerArranque.BIENVENIDA -> "Configura BalooTV"
        PasoPrimerArranque.SERVICIO -> "Tu servicio"
        PasoPrimerArranque.TRAKT -> "Trakt o SIMKL (opcional)"
        PasoPrimerArranque.FUENTES -> "Tus fuentes"
    }

    open val explicacionAplicacion: String
        get() = "Cambia los textos de BalooTV. El idioma de las películas y las series se elige en el paso siguiente. Los dos se pueden cambiar en Ajustes › Idioma."
    open val explicacionContenido: String
        get() = "Elige el idioma del audio, los títulos y las sinopsis. En versión original, cada título suena en su idioma, con subtítulos en el de la aplicación. Se puede cambiar en Ajustes\u00A0›\u00A0Idioma."
    open val explicacionServicio: String
        get() = "Vincula la cuenta de tu servicio. TorBox usa un código; con Real-Debrid, Premiumize o AllDebrid, pega tu clave desde el móvil. Si la dirección de tus fuentes ya incluye tu servicio, pulsa Ahora no."
    open val explicacionTrakt: String
        get() = "Sincroniza Seguir viendo y Mi lista con otros dispositivos. Solo se usa una cuenta a la vez. Sin ninguna, todo se guarda en este dispositivo y puedes vincularla más adelante en Ajustes."

    open val empezar: String get() = "Empezar"
    open val siguiente: String get() = "Siguiente"
    open val ahoraNo: String get() = "Ahora no"
    open val siYaLoIncluyen: String get() = "Si tus fuentes ya lo incluyen"
    open val irAInicio: String get() = "Ir a Inicio"
    open val sinFuentes: String get() = "Sin fuentes"
    open fun servicioVinculado(nombre: String): String = "$nombre vinculado"
}
