package com.nuvio.tv.balootv.textos

/**
 * Una frase que se guarda sin escribir: se pide cada vez que se lee, así que un aviso o un error que ya estaba puesto pasa al
 * idioma de la aplicación en cuanto se cambia. Dentro se piden [Frases] y se llevan los datos (el número, el motivo), nunca
 * la frase hecha. Dos son iguales si ahora dicen lo mismo.
 */
class Escrito(private val pedir: () -> String) {
    val texto: String get() = pedir()

    override fun equals(other: Any?): Boolean = this === other || (other is Escrito && texto == other.texto)
    override fun hashCode(): Int = texto.hashCode()
    override fun toString(): String = texto

    companion object {
        /** Lo que no escribe la app (el motivo que da un servicio, un nombre): no cambia con el idioma. */
        fun fijo(texto: String) = Escrito { texto }
    }
}
