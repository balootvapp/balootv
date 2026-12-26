package com.nuvio.tv.balootv.carteles

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nuvio.tv.balootv.nota.DatoCinemeta
import com.nuvio.tv.balootv.nota.EstadoMdblist
import com.nuvio.tv.balootv.nota.NotasCarteles
import com.nuvio.tv.balootv.nota.NotasDeTitulo
import com.nuvio.tv.balootv.nota.NotasWebs
import com.nuvio.tv.balootv.nota.Premio
import com.nuvio.tv.balootv.nota.RespuestaMdblist
import com.nuvio.tv.balootv.nota.WebNota
import com.nuvio.tv.balootv.ui.EnTuLista
import com.nuvio.tv.balootv.ui.VistoEnCarteles
import com.nuvio.tv.balootv.ui.componentes.Cartel
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.InsigniaPlataforma
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.PosterShape
import com.nuvio.tv.ui.theme.NuvioTheme
import java.time.LocalDate
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Demo de los carteles con títulos inventados: una fila por tamaño de letra y, en cada una, los estados de un cartel
 * (normal, a medias, visto, en Mi lista, sin nota, muy claro, sin logotipo, sin imagen…). Solo en depuración.
 *
 * `adb shell am start -n app.balootv.tv.debug/com.nuvio.tv.balootv.carteles.DemoCartelesActivity --es estilo ENTRADA`
 * con, si se quiere, `--es genero ABREVIADO|NO`, `--es nota NINGUNA`, `--es arte ORIGINAL`, `--ez ano true`,
 * `--es visto GRIS|NO`, los de «Retocar el estilo» (`fondo`, `tipo`, `forma`, `acabado`, `color`) y `--ei hoja 2` (la
 * segunda tanda de estados). Con `--ez todos true`, una fila por estilo, de tres en tres desde `--ei desde N`; con
 * `--ez retoques true`, lo mismo con cada acabado. Las notas de varias webs, con `--es nota CADA|MEDIA`, `--es sitio ABAJO`,
 * `--es formanotas BARRA`, `--ei webs 4` y `--ez sobre10 true`; las etiquetas, con `--ez novedades true`, `--ez premios true` y `--ez proximamente true`.
 */
class DemoCartelesActivity : ComponentActivity() {
    private var pedido by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pedido = intent
        setContent {
            NuvioTheme {
                val i = pedido
                var listo by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) {
                    // Cuando la aplicación ya ha puesto lo suyo, se cambia por lo de la demo.
                    while (DatosCarteles.fichas == null) delay(50)
                    delay(1_500)
                    DatosCarteles.notas = NotasCarteles({ id, _ -> Result.success((DE_IMDB[id] ?: id).let { DatoCinemeta(NOTAS[it], PREMIOS[it]) }) }, null, ambito = MainScope())
                    DatosCarteles.webs = NotasWebs(
                        { _, lote -> RespuestaMdblist.Notas(lote.ids.map { NotasDeTitulo(null, it, notasDe(DE_IMDB[it])) }, null, null) }, null, ambito = MainScope(),
                    ).apply { ponerClave("de-la-demo") }
                    // La aplicación lee la suya al arrancar, a veces después que esto.
                    launch { while (true) { DatosCarteles.mdblist = EstadoMdblist.FUNCIONA; delay(500) } }
                    VistoEnCarteles.actual = setOf("p:demo:cometa", "p:demo:hanabi")
                    EnTuLista.actual = setOf("p:demo:sal")
                    ProgresoEnCarteles.actual = mapOf("s:demo:albatros" to Avance(.4f, "T2 · E4"), "s:demo:quintanar" to Avance(.75f, "T1 · E9"))
                    listo = true
                }
                if (listo && i != null) {
                    val base = opciones(i)
                    val titulos = if (i.getIntExtra("hoja", 1) == 2) HOJA_2 else HOJA_1
                    Column(
                        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF1B2426), Color.Black))).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        filas(i, base).forEach { fila ->
                            CompositionLocalProvider(LocalOpcionesCarteles provides fila) {
                                Row(horizontalArrangement = Arrangement.spacedBy(15.dp)) {
                                    titulos.forEach { t -> key(t.id) { Cartel(t, {}, {}) } }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pedido = intent
    }

    private fun filas(i: Intent, base: OpcionesCarteles): List<OpcionesCarteles> = when {
        i.getBooleanExtra("todos", false) -> EstiloCartel.entries.drop(i.getIntExtra("desde", 0)).take(3).map { e ->
            val nota = if (i.hasExtra("nota")) base.aspecto.nota else e.deSerie.nota
            base.copy(estilo = e, aspecto = e.deSerie.copy(nota = nota, sitioNotas = if (i.hasExtra("sitio")) base.aspecto.sitioNotas else e.deSerie.sitioNotas, formaNotas = if (i.hasExtra("formanotas")) base.aspecto.formaNotas else e.deSerie.formaNotas))
        }
        i.getBooleanExtra("retoques", false) -> AcabadoCartel.entries.drop(i.getIntExtra("desde", 0)).take(3)
            .map { base.copy(aspecto = base.aspecto.copy(forma = it.forma, acabado = it)) }
        i.hasExtra("letra") -> listOf(base.copy(letra = LetraCartel.valueOf(i.getStringExtra("letra")!!)))
        else -> LetraCartel.entries.map { base.copy(letra = it) }
    }

    private fun opciones(i: Intent): OpcionesCarteles {
        val estilo = EstiloCartel.entries.firstOrNull { it.name == i.getStringExtra("estilo") } ?: EstiloCartel.CLASICO
        val a = estilo.deSerie
        return OpcionesCarteles(
            estilo = estilo,
            aspecto = AspectoCartel(
                arte = ArteCartel.entries.firstOrNull { it.name == i.getStringExtra("arte") } ?: a.arte,
                genero = GeneroEnCartel.entries.firstOrNull { it.name == i.getStringExtra("genero") } ?: a.genero,
                ano = i.getBooleanExtra("ano", a.ano),
                nota = NotaEnCartel.entries.firstOrNull { it.name == i.getStringExtra("nota") } ?: a.nota,
                fondo = FondoCartel.entries.firstOrNull { it.name == i.getStringExtra("fondo") } ?: a.fondo,
                letra = TipoLetraCartel.entries.firstOrNull { it.name == i.getStringExtra("tipo") } ?: a.letra,
                forma = FormaCartel.entries.firstOrNull { it.name == i.getStringExtra("forma") } ?: a.forma,
                acabado = AcabadoCartel.entries.firstOrNull { it.name == i.getStringExtra("acabado") } ?: a.acabado,
                color = ColorDePestana.entries.firstOrNull { it.name == i.getStringExtra("color") } ?: a.color,
                sitioNotas = SitioNota.entries.firstOrNull { it.name == i.getStringExtra("sitio") } ?: a.sitioNotas,
                formaNotas = FormaNotas.entries.firstOrNull { it.name == i.getStringExtra("formanotas") } ?: a.formaNotas,
            ),
            tamano = TamanoCartel.entries.firstOrNull { it.name == i.getStringExtra("tamano") } ?: TamanoCartel.NORMAL,
            visto = VistoEnCartel.entries.firstOrNull { it.name == i.getStringExtra("visto") } ?: VistoEnCartel.MARCA,
            webs = WebNota.entries.take(i.getIntExtra("webs", 4)).toSet(),
            escala = if (i.getBooleanExtra("sobre10", false)) EscalaNotas.SOBRE_10 else EscalaNotas.DE_CADA_WEB,
            novedades = i.getBooleanExtra("novedades", false), premios = i.getBooleanExtra("premios", false), proximamente = i.getBooleanExtra("proximamente", false),
        )
    }

    private companion object {
        val NOTAS = mapOf(
            "demo:faro" to 7.8f, "demo:albatros" to 7.9f, "demo:cometa" to 7.5f, "demo:sal" to 7.2f, "demo:soria" to 7.7f,
            "demo:quintanar" to 7.4f, "demo:hanabi" to 10f, "demo:nadie" to 6.1f, "demo:larguisimo" to 8.1f,
        )

        val PREMIOS = mapOf("demo:faro" to Premio.OSCAR, "demo:cometa" to Premio.OSCAR, "demo:albatros" to Premio.EMMY)

        /** Ids que no existen, para que las notas de varias webs los entiendan. */
        val DE_IMDB = NOTAS.keys.withIndex().associate { (i, id) -> "tt99999${10 + i}" to id }

        /** Alrededor de la de IMDb; a uno le faltan dos. */
        fun notasDe(id: String?): Map<WebNota, Float> {
            val n = (NOTAS[id] ?: return emptyMap()) * 10
            return WebNota.entries.associateWith { w -> (n + listOf(0, 13, -2, -7, 4, 1)[w.ordinal]).coerceIn(0f, 100f) }
                .filterKeys { id != "demo:cometa" || it.ordinal % 2 == 0 }
        }

        /** Una plataforma que no existe, para enseñar su marca. */
        val PLATAFORMA = InsigniaPlataforma("Plataforma de ejemplo", "file:///android_asset/carteles/plataforma.webp")

        fun titulo(
            id: String, nombre: String, genero: String?, ano: String?, serie: Boolean = false, imagen: String? = id,
            limpio: Boolean = true, logo: Boolean = true,
        ): MetaPreview {
            fun ruta(que: String) = "file:///android_asset/carteles/$imagen-$que.webp"
            return MetaPreview(
                id = "demo:$id", type = if (serie) ContentType.SERIES else ContentType.MOVIE, name = nombre,
                poster = imagen?.let { ruta("original") }, posterShape = PosterShape.POSTER, background = null, logo = null,
                description = null, releaseInfo = ano, imdbRating = null, genres = emptyList(),
                plataforma = PLATAFORMA,
                ficha = FichaCartel(
                    genero, ano, NOTAS["demo:$id"]?.minus(.3f), ruta("limpio").takeIf { limpio && imagen != null }, ruta("logo").takeIf { logo && imagen != null },
                    conImagenes = true, imdbId = DE_IMDB.entries.firstOrNull { it.value == "demo:$id" }?.key, conFechas = true,
                    // Uno que acaba de salir, otro que está en cines y una serie con temporada nueva.
                    estreno = LocalDate.now().minusDays(when (id) { "sal" -> 10; "faro", "larguisimo" -> 90; else -> 400 }).toString(),
                    enCasa = when (id) { "faro", "larguisimo" -> LocalDate.now().minusDays(5).toString(); "sal" -> null; else -> LocalDate.now().minusDays(400).toString() },
                    temporadas = listOfNotNull(LocalDate.now().minusDays(2).toString().takeIf { serie }),
                ),
            )
        }

        val HOJA_1 = listOf(
            titulo("faro", "Faro de invierno", "Drama", "2024"),
            titulo("albatros", "Pensión Albatros", "Comedia", "2025", serie = true),
            titulo("cometa", "Polvo de cometa", "Ciencia ficción", "2025"),
            titulo("sal", "Los días de sal", "Drama", "2023"),
            // Sin nota.
            titulo("ebro", "Brigada del Ebro", "Policiaca", "2024"),
            // Muy claro.
            titulo("soria", "Un maestro en Valdeorca", "Documental", "2023"),
            // Sin logotipo y con el título larguísimo.
            titulo("larguisimo", "El extraordinario y muy documentado viaje de las hermanas Quintanar al otro lado del mapa", "Aventura", "2022", imagen = "quintanar", logo = false),
            // Sin imagen.
            titulo("nadie", "Nadie en la plaza", "Misterio", "2021", imagen = null),
        )
        val HOJA_2 = listOf(
            titulo("hanabi", "Club Hanabi", "Animación", "2023"),
            titulo("quintanar", "Las hermanas Quintanar", "Ciencia ficción y fantasía", "2022", serie = true),
            // Sin cartel sin letras: se queda el original.
            titulo("faro", "Faro de invierno", "Drama", "2024", limpio = false),
            titulo("soria", "Un maestro en Valdeorca", "Documental", "2023", limpio = false),
            // Muy claro y sin logotipo.
            titulo("soria2", "Un maestro en Valdeorca", "Documental", "2023", imagen = "soria", logo = false),
            // Sin nada que escribir.
            titulo("ebro", "Brigada del Ebro", null, null),
            // Una palabra que no cabe.
            titulo("larga", "Desproporcionadamente", "Terror", "2020", imagen = "sal", logo = false),
            // Sin imagen y con el título larguísimo.
            titulo("larguisimo", "El extraordinario y muy documentado viaje de las hermanas Quintanar al otro lado del mapa", "Aventura", "2022", imagen = null),
        )
    }
}
