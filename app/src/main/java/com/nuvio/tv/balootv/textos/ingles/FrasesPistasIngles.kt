package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.fuentes.Tipo
import com.nuvio.tv.balootv.reproductor.DescarteSubtitulos
import com.nuvio.tv.balootv.textos.FrasesPistas

/** Los dos españoles se distinguen siempre por su sitio; «Spanish» a secas es el de una obra rodada en español. */
open class FrasesPistasIngles : FrasesPistas() {
    override val castellano: String get() = "Spanish (Spain)"
    override fun castellanoCon(codec: String): String = "Spanish (Spain) $codec"
    override val japones: String get() = "Japanese"
    override val versionOriginal: String get() = "Original version"
    override val idiomaPorConfirmar: String get() = "Language unconfirmed"
    override val sonidoSinDatos: String get() = "Audio unknown"
    override val latino: String get() = "Spanish (LatAm)"
    override val espanol: String get() = "Spanish"

    override fun conCodec(idioma: String, codec: String): String = "$idioma $codec"
    override val estereo: String get() = "stereo"
    override val mono: String get() = "mono"
    override fun canales(n: Int): String = if (n == 1) "1 channel" else "$n channels"
    override fun numerado(nombre: String, n: Int): String = "$nombre $n"
    override fun nombreNumerado(nombre: String, n: Int): String = "$nombre · $n"
    override fun deLatinoamerica(idioma: String): String = "$idioma (LatAm)"

    override val delVideo: String get() = "Video"
    override val descargado: String get() = "Downloaded"
    override val traduccionAutomatica: String get() = "Machine translation"
    override fun noValen(d: DescarteSubtitulos, uno: Boolean, todos: Boolean): String {
        val como = when (d) {
            DescarteSubtitulos.LATINOS -> "Latin American"
            DescarteSubtitulos.AUTOMATICOS -> "machine-translated"
            DescarteSubtitulos.INCOMPLETOS -> "incomplete"
            DescarteSubtitulos.LATINOS_AUTOMATICOS -> "Latin American or machine-translated"
            DescarteSubtitulos.LATINOS_INCOMPLETOS -> "Latin American or incomplete"
            DescarteSubtitulos.AUTOMATICOS_INCOMPLETOS -> "machine-translated or incomplete"
            DescarteSubtitulos.TODO -> "Latin American, machine-translated, or incomplete"
        }
        return if (todos) (if (uno) "it’s $como" else "they’re $como") else "${mirados(uno)} ${if (uno) "is" else "are"} $como"
    }

    override fun mirados(uno: Boolean): String = if (uno) "the only one that could be checked" else "the ones that could be checked"
    override fun sinPoderLeer(uno: Boolean): String = if (uno) "it couldn’t be read" else "they couldn’t be read"
    override val audio: String get() = "Audio"

    override fun tipoEnLlano(t: Tipo): String? = when (t) {
        Tipo.REMUX -> "Remux"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.WEBDL -> "WEB"
        Tipo.MICRO -> "Light"
        Tipo.RIP -> "Re-encoded"
        Tipo.HDTV -> "Recorded from TV"
        Tipo.DESCONOCIDO -> null
    }

    override fun tipoCorto(t: Tipo): String? = when (t) {
        Tipo.MICRO -> "Micro"
        Tipo.REMUX -> "Remux"
        Tipo.WEBDL -> "WEB"
        Tipo.BLURAY -> "Blu-ray"
        Tipo.RIP -> "Rip"
        Tipo.HDTV -> "HDTV"
        Tipo.DESCONOCIDO -> null
    }
}
