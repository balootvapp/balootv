package com.nuvio.tv.ui.navigation

/**
 * BalooTV: el puesto en la pila (de abajo arriba, con el reproductor el último) de la ficha a la que se vuelve al salir del vídeo, o null si no
 * hay ninguna debajo. Es la que lo abrió: entre ella y el reproductor solo puede estar la lista de enlaces. No se busca por el id del título,
 * porque el cartel lo trae de TMDB y la ficha lo pasa a IMDb: no casaban, se abría otra ficha encima y con Atrás volvía a salir la lista.
 */
internal fun fichaALaQueVolver(rutas: List<String?>): Int? {
    val debajo = rutas.indexOfLast { it != null && !it.startsWith("player/") && !it.startsWith("stream/") }
    return debajo.takeIf { it >= 0 && rutas[it]!!.startsWith("detail/") }
}

/** Al abrir otra pantalla en lugar del reproductor, hasta dónde se quita: con él, la lista de enlaces de la que salió. */
internal fun quitarConElReproductor(rutaDeDebajo: String?): String = postPlayRecommendationPopUpRoute(rutaDeDebajo)
