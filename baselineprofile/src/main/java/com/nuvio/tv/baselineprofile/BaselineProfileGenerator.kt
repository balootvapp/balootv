package com.nuvio.tv.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import android.view.KeyEvent
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Perfil de precompilación de BalooTV.
 *
 * Recorre lo que más se usa en la tele: el Inicio (filas a los lados y abajo), las pestañas Películas, Series y
 * Anime, una ficha abierta desde una pestaña, el buscador escribiendo unas letras, Mi lista y Ajustes. Se genera
 * en un emulador con Android 9 x86 y `adb root`; el perfil es texto y vale igual para la tele.
 *
 * Nunca se pulsa OK en el Inicio: ahí lo primero es «Seguir viendo», que reproduce. Las fichas se abren desde la
 * pestaña Películas, como en las automatizaciones de la tele.
 *
 * Se mueve con el mando (teclas del D-pad) y pausas, sin buscar textos: la app apaga la semántica de Compose
 * (`AccesibilidadCompose`), así que UiAutomator no siempre ve los textos de la pantalla.
 *
 * La tarea `:app:generateBaselineProfile` lo hace todo sola, pero corre en todos los aparatos conectados y borra los
 * datos de la app: con la tele por medio, mejor a mano y solo en el emulador. Se compilan e instalan la app y este módulo
 * en `nonMinifiedRelease` con `-Pabis=x86` y se lanza:
 *
 *     adb -s emulator-5554 shell am instrument -w -r -e androidx.benchmark.enabledRules BaselineProfile
 *         -e androidx.benchmark.suppressErrors EMULATOR -e targetAppId app.balootv.tv
 *         com.nuvio.tv.baselineprofile/androidx.test.runner.AndroidJUnitRunner
 *
 * Al acabar dice dónde ha dejado el perfil; ese fichero va, igual, a `baseline-prof.txt` y a `startup-prof.txt`.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {

    private var primeraVuelta = true

    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() {
        val paquete = InstrumentationRegistry.getArguments().getString("targetAppId") ?: "app.balootv.tv"
        // Datos limpios: el recorrido cuenta con el primer arranque en la primera vuelta. Si quedaran datos de una
        // pasada anterior, sus pulsaciones a ciegas caerían en el Inicio.
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).executeShellCommand("pm clear $paquete")
        rule.collect(packageName = paquete, includeInStartupProfile = true, maxIterations = 3) {
            pressHome()
            startActivityAndWait()
            device.wait(Until.hasObject(By.pkg(paquete).depth(0)), 10_000)
            Thread.sleep(4_000)
            primerArranque()
            inicio()
            pestanaConFicha(derecha = 1) // Películas
            pestana(derecha = 2) // Series
            pestana(derecha = 3) // Anime
            buscador()
            abrir(derecha = 4) // Mi lista: vacía en el emulador; el foco se queda en la barra
            Thread.sleep(2_000)
            ajustes()
        }
    }

    /**
     * Primer arranque: los dos idiomas (el que viene señalado, castellano), «Empezar», «Ahora no» (sin servicio), «Ahora no» (sin Trakt ni SIMKL) y «Ir a Inicio».
     * Solo sale la primera vez (la app se instala limpia al generar): en las demás vueltas abre ya en el Inicio. Sin
     * textos no se puede saber en qué pantalla está, así que se cuenta la vuelta.
     */
    private fun MacrobenchmarkScope.primerArranque() {
        if (!primeraVuelta) return
        primeraVuelta = false
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 3_000) // Idioma de la aplicación: con el emulador en inglés crea la pantalla de nuevo
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 1_500) // Idioma del contenido
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 1_500) // Empezar
        // Servicio: el foco cae en el primero de los cuatro; «Ahora no» va debajo.
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 4)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 1_500) // Ahora no
        // Trakt o SIMKL: el foco cae en «Vincular Trakt»; debajo, «Vincular SIMKL» (la compilación tiene que traer su identificador) y «Ahora no».
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 2)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 2_000) // Saltar
        // Fuentes: el foco cae en «Ir a Inicio».
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 5_000)
    }

    /** Inicio: el foco empieza en la barra; filas a la derecha y hacia abajo, y vuelta arriba. Sin OK. */
    private fun MacrobenchmarkScope.inicio() {
        Thread.sleep(3_000)
        repeat(4) {
            tecla(KeyEvent.KEYCODE_DPAD_DOWN, pausa = 600)
            tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = 6, pausa = 250)
        }
        tecla(KeyEvent.KEYCODE_DPAD_UP, veces = 3, pausa = 300)
        aLaBarra()
    }

    /** Desde la barra, va [derecha] puestos a la derecha de Inicio y lo abre. */
    private fun MacrobenchmarkScope.abrir(derecha: Int) {
        tecla(KeyEvent.KEYCODE_DPAD_LEFT, veces = 7, pausa = 150)
        tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = derecha, pausa = 200)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 3_000)
    }

    private fun MacrobenchmarkScope.pestana(derecha: Int) {
        abrir(derecha)
        repeat(3) {
            tecla(KeyEvent.KEYCODE_DPAD_DOWN, pausa = 600)
            tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = 5, pausa = 250)
        }
        aLaBarra()
    }

    /** Películas, y una ficha abierta desde su primera fila de carteles (nunca desde el Inicio). */
    private fun MacrobenchmarkScope.pestanaConFicha(derecha: Int) {
        abrir(derecha)
        // Bajo la barra va la fila de plataformas; los carteles, debajo.
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 2, pausa = 800)
        tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = 3, pausa = 250)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 4_000) // ficha
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 3, pausa = 500) // temporadas, reparto, parecidos
        tecla(KeyEvent.KEYCODE_DPAD_UP, veces = 3, pausa = 400)
        tecla(KeyEvent.KEYCODE_BACK, pausa = 1_500) // vuelve a la pestaña, sin pulsar Reproducir
        repeat(2) {
            tecla(KeyEvent.KEYCODE_DPAD_DOWN, pausa = 600)
            tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = 5, pausa = 250)
        }
        aLaBarra()
    }

    /**
     * El buscador (la lupa, tras las cinco pestañas), escribiendo cuatro letras con su teclado. Con
     * resultados, el primer Atrás vuelve al teclado y el de [aLaBarra] cierra el buscador, de vuelta al Inicio con el
     * foco en la barra. Sin resultados (sin red) ese segundo Atrás sacaría el aviso de salir: el emulador necesita red.
     */
    private fun MacrobenchmarkScope.buscador() {
        abrir(derecha = 5)
        repeat(4) {
            tecla(KeyEvent.KEYCODE_DPAD_RIGHT, pausa = 200)
            tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 700)
        }
        Thread.sleep(3_000) // resultados
        // De la cuarta letra (la «t») al final de su fila hay cinco teclas; los resultados, a su derecha.
        tecla(KeyEvent.KEYCODE_DPAD_RIGHT, veces = 8, pausa = 250)
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 2, pausa = 500)
        tecla(KeyEvent.KEYCODE_BACK, pausa = 1_500)
        aLaBarra()
    }

    /** Ajustes (el engranaje, al final de la barra): las filas, y Catálogo por dentro, sin cambiar nada. */
    private fun MacrobenchmarkScope.ajustes() {
        abrir(derecha = 6)
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 6, pausa = 400)
        // Siete filas (037: «Configuración avanzada» ocupa el sitio del teclado): dos arriba desde la última es Catálogo.
        tecla(KeyEvent.KEYCODE_DPAD_UP, veces = 2, pausa = 400) // Catálogo
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 2_000)
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 5, pausa = 400)
        otroEstilo()
        // Un solo Atrás, de vuelta a las filas de Ajustes. Uno más saldría de la app, y la regla necesita el proceso
        // vivo al final para que guarde el perfil («never flushed profiles»).
        tecla(KeyEvent.KEYCODE_BACK, pausa = 1_500)
    }

    /**
     * Carteles, la cuarta fila de Catálogo (tras Plataformas, Filas de Películas y Filas de Series): elige un estilo dos
     * puestos más abajo. Una fila de menos y el OK caería en «Filas de Series», donde mostraría u ocultaría filas. La primera vuelta va con el cartel de
     * siempre y las demás, cada una con un estilo distinto: así entran en el perfil las dos formas de pintar un cartel.
     */
    private fun MacrobenchmarkScope.otroEstilo() {
        tecla(KeyEvent.KEYCODE_DPAD_UP, veces = 12, pausa = 200) // Plataformas, la primera
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 3)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 1_500) // Carteles; el foco, en «Estilo»
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 800)
        tecla(KeyEvent.KEYCODE_DPAD_DOWN, veces = 2, pausa = 600)
        tecla(KeyEvent.KEYCODE_DPAD_CENTER, pausa = 1_500)
        tecla(KeyEvent.KEYCODE_BACK, pausa = 1_000) // de vuelta a Catálogo
    }

    /**
     * Sube el foco a la barra de pestañas: a la izquierda hasta el primer cartel de la fila y Atrás. Con el foco
     * lejos del principio, Atrás solo vuelve al primer cartel (`AtrasAlPrincipio`); en la barra, saldría de la app.
     */
    private fun MacrobenchmarkScope.aLaBarra() {
        tecla(KeyEvent.KEYCODE_DPAD_LEFT, veces = 10, pausa = 120)
        tecla(KeyEvent.KEYCODE_BACK, pausa = 1_000)
    }

    private fun MacrobenchmarkScope.tecla(codigo: Int, veces: Int = 1, pausa: Long = 400) {
        repeat(veces) {
            device.pressKeyCode(codigo)
            device.waitForIdle(1_000)
            Thread.sleep(pausa)
        }
    }
}
