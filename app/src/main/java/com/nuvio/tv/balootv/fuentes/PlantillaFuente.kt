package com.nuvio.tv.balootv.fuentes

import com.nuvio.tv.balootv.cuenta.ClaveEnUso
import com.nuvio.tv.balootv.cuenta.Servicio
import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.encodeUtf8

/**
 * Una fuente es la dirección del manifiesto de un addon de Stremio. Puede llevar el marcador de un servicio
 * ([Servicio.marcador]: `{torbox}`, `{realdebrid}`, `{premiumize}`, `{alldebrid}`) donde va su clave, para que una misma lista le
 * valga a cualquiera que lo pague: tal cual, escapado (`%7Btorbox%7D`) o dentro de una configuración en base64 (lo
 * habitual en los addons que se configuran con JSON).
 */
object PlantillaFuente {
    private val PARECE_BASE64 = Regex("^[A-Za-z0-9_+-]{8,}={0,2}$")
    private val ESCAPADO = Servicio.entries.associateWith { Regex("%7B${it.id}%7D", RegexOption.IGNORE_CASE) }

    /** El servicio cuya clave necesita [plantilla] para funcionar; null si no necesita ninguno. */
    fun pide(plantilla: String): Servicio? = Servicio.entries.firstOrNull { s ->
        plantilla.contains(s.marcador) || ESCAPADO.getValue(s).containsMatchIn(plantilla) ||
            plantilla.split('/', '?', '&').any { decodificar(it)?.contains(s.marcador) == true }
    }

    /** Si [plantilla] necesita la clave de algún servicio. */
    fun lleva(plantilla: String): Boolean = pide(plantilla) != null

    /** [plantilla] con la clave en uso en lugar de su marcador; los marcadores de otros servicios se quedan. */
    fun rellenar(plantilla: String, enUso: ClaveEnUso): String = rellenar(plantilla, enUso.servicio, enUso.clave)

    /** [plantilla] con la [clave] de TorBox (lo de antes de los varios servicios). */
    fun rellenar(plantilla: String, clave: String): String = rellenar(plantilla, Servicio.TORBOX, clave)

    fun rellenar(plantilla: String, servicio: Servicio, clave: String): String {
        val marcador = servicio.marcador
        val directo = plantilla.replace(marcador, clave).replace(ESCAPADO.getValue(servicio), clave)
        return directo.split('/').joinToString("/") { trozo ->
            val texto = decodificar(trozo)
            if (texto == null || !texto.contains(marcador)) trozo
            else codificar(texto.replace(marcador, clave), comoEn = trozo, servicio)
        }
    }

    /**
     * [plantilla] pasada al servicio [para], para pegar una fuente una vez y usarla con todos los
     * servicios activos. Solo en dos formas conocidas, y solo si después no queda ni rastro del servicio de origen:
     * - parámetro en la ruta, tras `/`, `|` o `%7C`: `torbox={torbox}` → `premiumize={premiumize}` (también escapado);
     * - un trozo en base64 con un JSON de «stores»: `{"c":"tb","t":"{torbox}"}` → `{"c":"pm","t":"{premiumize}"}`,
     *   vuelto a codificar con el mismo alfabeto y relleno que el original.
     * Para el servicio que ya pide, la plantilla tal cual (así TorBox codifica igual que antes de los varios servicios). null si no
     * pide ninguno o si su forma no es ninguna de esas: entonces solo vale para su servicio.
     */
    fun variante(plantilla: String, para: Servicio): String? {
        val origen = pide(plantilla) ?: return null
        if (origen == para) return plantilla
        val enRuta = Regex("""(/|\||%7C)${origen.id}=(\{${origen.id}\}|%7B${origen.id}%7D)""", RegexOption.IGNORE_CASE)
        val porRuta = enRuta.replace(plantilla) { m ->
            val escapado = m.groupValues[2].startsWith("%")
            m.groupValues[1] + para.id + "=" + if (escapado) "%7B${para.id}%7D" else para.marcador
        }
        val porBase64 = porRuta.split('/').joinToString("/") { trozo -> varianteBase64(trozo, origen, para) ?: trozo }
        val dentro = decodificados(porBase64)
        val limpia = !porBase64.contains(origen.id, ignoreCase = true) && !dentro.contains(origen.id, ignoreCase = true) &&
            Regex(""""c"\s*:\s*"${origen.codigo}"""").find(dentro) == null
        return porBase64.takeIf { limpia && pide(it) == para }
    }

    private fun varianteBase64(trozo: String, origen: Servicio, para: Servicio): String? {
        val texto = decodificar(trozo) ?: return null
        val almacen = Regex(""""c"(\s*:\s*)"${origen.codigo}"""")
        if (!texto.contains(origen.marcador) || !almacen.containsMatchIn(texto)) return null
        val nuevo = almacen.replace(texto) { m -> "\"c\"" + m.groupValues[1] + "\"" + para.codigo + "\"" }
            .replace(origen.marcador, para.marcador)
        return comoEl(nuevo, trozo)
    }

    /** [texto] en base64 con el alfabeto y el relleno de [original]; null si saldría una `/` (partiría la dirección). */
    private fun comoEl(texto: String, original: String): String? {
        val urlSegura = '+' !in original
        val conRelleno = original.endsWith('=') || (!urlSegura && original.length % 4 == 0)
        val bytes = texto.encodeUtf8()
        val salida = (if (urlSegura) bytes.base64Url() else bytes.base64()).let { if (conRelleno) it else it.trimEnd('=') }
        return salida.takeIf { '/' !in it }
    }

    /** Todo el texto que hay en los trozos en base64 de [url], para buscar en él. */
    private fun decodificados(url: String): String = url.split('/', '?', '&').mapNotNull(::decodificar).joinToString("\n")

    /**
     * Lo que identifica una fuente para juntar repetidas: la dirección sin `manifest.json`, en minúsculas, con los
     * trozos en base64 leídos (dos codificaciones del mismo JSON son la misma fuente) y `%7C` como `|`.
     */
    fun huella(url: String): String = url.trim().trimEnd('/').removeSuffix("/manifest.json").trimEnd('/')
        .split('/').joinToString("/") { t -> decodificar(t)?.let { "[$it]" } ?: t.lowercase().replace("%7c", "|") }

    /** Las direcciones de un texto pegado: una por línea, sin vacías, comentarios (`#`) ni repetidas. */
    fun leerLista(texto: String): List<String> =
        texto.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.distinct()

    /** Cualquier espacio en blanco, también los que no se ven. */
    private val BLANCOS = Regex("""[\s\p{Z}\u200B\u200C\u200D\u2060\uFEFF]+""")
    private val PRINCIPIO = Regex("^(https?|stremio)://", RegexOption.IGNORE_CASE)
    private val COMPLETA = Regex("""manifest\.json(\?.*)?$""", RegexOption.IGNORE_CASE)

    /**
     * Las direcciones de un texto pegado o escrito por el usuario. Al copiarlos de un chat, los enlaces largos llegan
     * partidos con saltos de línea o espacios en medio: una dirección que no acaba en `manifest.json` se une a lo que
     * la sigue (hasta la siguiente dirección) si con ello llega a acabar así; si no, se queda como está. El texto que
     * no es de ninguna sale aparte, junto el de una misma línea, para señalarlo. Sin comentarios (`#`) ni repetidas.
     * Para lo ya guardado, [leerLista].
     */
    fun leerPegado(texto: String): List<String> {
        // Cada trozo con su línea, para no juntar texto suelto de líneas distintas.
        val trozos = texto.lines().flatMapIndexed { n, linea ->
            val partes = linea.split(BLANCOS).filter { it.isNotEmpty() }
            if (partes.firstOrNull()?.startsWith("#") == true) emptyList() else partes.map { n to it }
        }
        val salida = mutableListOf<String>()
        var lineaSuelta = -1
        var i = 0
        while (i < trozos.size) {
            val (linea, trozo) = trozos[i]
            if (PRINCIPIO.containsMatchIn(trozo)) {
                var unida = trozo
                var j = i
                while (!COMPLETA.containsMatchIn(unida) && j + 1 < trozos.size && !PRINCIPIO.containsMatchIn(trozos[j + 1].second)) {
                    unida += trozos[++j].second
                }
                val entera = COMPLETA.containsMatchIn(unida)
                salida += if (entera) unida else trozo
                i = if (entera) j + 1 else i + 1
                lineaSuelta = -1
            } else {
                if (linea == lineaSuelta) salida[salida.lastIndex] = salida.last() + " " + trozo else salida += trozo
                lineaSuelta = linea
                i++
            }
        }
        return salida.distinct()
    }

    private fun decodificar(trozo: String): String? {
        if (!PARECE_BASE64.matches(trozo)) return null
        val bytes = trozo.decodeBase64() ?: return null
        val texto = runCatching { bytes.utf8() }.getOrNull() ?: return null
        // Solo cuenta si es texto de verdad: un trozo cualquiera de URL decodifica a bytes sin sentido.
        return texto.takeIf { t -> t.isNotEmpty() && t.all { it == '\n' || it == '\t' || it >= ' ' } && '�' !in t }
    }

    /**
     * TorBox, como siempre: cambiar su regla cambiaría la dirección de fuentes ya instaladas (se duplicarían y no se
     * podrían quitar). Real-Debrid, Premiumize y AllDebrid, nuevos: con `-` o `_` el original era base64 para URL y se respeta,
     * con su relleno solo si lo llevaba; si no, base64 estándar y siempre con su relleno, porque algún addon da error
     * 500 sin el `=` que le toca y con claves de otra longitud que la de TorBox (36) sí hace falta.
     */
    private fun codificar(texto: String, comoEn: String, servicio: Servicio): String {
        val bytes = texto.encodeUtf8()
        if (servicio == Servicio.TORBOX) {
            val urlSegura = '+' !in comoEn
            // Sin '=' al final puede ser que no lo necesitara: el base64 estándar se rellena si su longitud lo admite.
            val conRelleno = comoEn.endsWith('=') || (!urlSegura && comoEn.length % 4 == 0)
            val salida = if (urlSegura) bytes.base64Url() else bytes.base64()
            return if (conRelleno) salida else salida.trimEnd('=')
        }
        // Una `/` partiría la dirección en dos: entonces, el alfabeto para URL (con su relleno).
        if ('-' !in comoEn && '_' !in comoEn) return bytes.base64().takeIf { '/' !in it } ?: bytes.base64Url()
        val salida = bytes.base64Url()
        return if (comoEn.endsWith('=')) salida else salida.trimEnd('=')
    }
}
