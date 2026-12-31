package com.nuvio.tv.balootv.textos.ingles

import com.nuvio.tv.balootv.arranque.PasoPrimerArranque
import com.nuvio.tv.balootv.textos.FrasesBienvenida

open class FrasesBienvenidaIngles : FrasesBienvenida() {
    override fun titulo(paso: PasoPrimerArranque): String = when (paso) {
        PasoPrimerArranque.IDIOMA_APLICACION -> "Choose the app language"
        PasoPrimerArranque.CONTENIDO -> "How do you want to watch?"
        PasoPrimerArranque.BIENVENIDA -> "Set up BalooTV"
        PasoPrimerArranque.SERVICIO -> "Your service"
        PasoPrimerArranque.TRAKT -> "Trakt or SIMKL (optional)"
        PasoPrimerArranque.FUENTES -> "Your sources"
    }

    override val explicacionAplicacion: String
        get() = "Changes the text in BalooTV. You’ll choose the language for movies and TV shows in the next step. You can change both in Settings › Language."
    override val explicacionContenido: String
        get() = "Choose the language for audio, titles, and synopses. In original version, each title plays in its own language, with subtitles in the app language. You can change it in Settings\u00A0›\u00A0Language."
    override val explicacionServicio: String
        get() = "Connect your service account. TorBox uses a code. For Real-Debrid, Premiumize, or AllDebrid, paste your key from your phone. If your source addresses already include your service, press Not now."
    override val explicacionTrakt: String
        get() = "Syncs Continue watching and My list with your other devices. You can use one account at a time. Without one, everything stays on this device, and you can connect it later in Settings."

    override val empezar: String get() = "Start"
    override val siguiente: String get() = "Next"
    override val ahoraNo: String get() = "Not now"
    override val siYaLoIncluyen: String get() = "If your sources already include it"
    override val irAInicio: String get() = "Go to Home"
    override val sinFuentes: String get() = "No sources"
    override fun servicioVinculado(nombre: String): String = "$nombre connected"
}
