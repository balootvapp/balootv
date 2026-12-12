package com.nuvio.tv.balootv.fuentes

/**
 * Reproducir sin esperar a la fuente más lenta: solo si lo recibido ya incluye castellano seguro en 4K,
 * que nada de lo que falte puede mejorar en la práctica. Con cualquier otra cosa se espera a todas. Con varios
 * servicios, además, tiene que ser del primero: si es del segundo, el primero puede tenerla y aún no ha contestado.
 */
object InicioAnticipado {
    fun puedeEmpezar(e: Eleccion, servicios: MapaServicios = ServiciosDeEnlaces.actual): Boolean =
        e is Eleccion.Elegido && e.mejor.idioma == Idioma.CASTELLANO_SEGURO && e.mejor.calidad.alto == 2160 &&
            servicios.puesto(e.mejor.candidato.servicio) == 0
}
