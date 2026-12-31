package com.nuvio.tv.balootv.textos.latino

import com.nuvio.tv.balootv.textos.FrasesFormatos
import java.util.Locale

/** Como en México: los decimales van con punto. */
open class FrasesFormatosLatino : FrasesFormatos() {
    override val local: Locale = Locale("es", "MX")

    override val meses: List<String> = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")
}
