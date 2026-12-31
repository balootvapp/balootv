package com.nuvio.tv.balootv.fuentes

import androidx.annotation.VisibleForTesting
import com.nuvio.tv.BuildConfig

/**
 * Cómo firman sus publicaciones los grupos latinos. Solo para la app de desarrollo, que la usa para medir: la lista sale al compilar
 * de un fichero que no está en el repositorio y entra solo en `debug` (ver `buildTypes` en app/build.gradle.kts).
 *
 * La app pública va siempre sin ella: ahí está vacía, [alFinal] es null y mandan las demás reglas, que en lo que se elige solo
 * aciertan igual. Se comprueba en cada pasada de las pruebas y en cada APK que se publica.
 */
object FirmasLatinas {

    private val alCompilar: List<String> = BuildConfig.FIRMAS_LATINAS.toList()

    /** Una de las firmas al final del nombre de un archivo o de una línea, entre corchetes o no. Null si no hay ninguna. */
    @Volatile
    internal var alFinal: Regex? = expresion(alCompilar)
        private set

    private fun expresion(firmas: List<String>): Regex? =
        OrigenesLocales.alternativas(firmas.map(::normalizar))
            ?.let { Regex("""(?:[-. ]|\[)(?:$it)\]?(?:\.(?:mkv|mp4)|\s*$)""", RegexOption.MULTILINE) }

    /** Otra lista, para probar con firmas inventadas. Después, [reponer]. */
    @VisibleForTesting
    internal fun poner(firmas: List<String>) {
        alFinal = expresion(firmas)
    }

    @VisibleForTesting
    internal fun reponer() {
        alFinal = expresion(alCompilar)
    }
}
