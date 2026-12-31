# Créditos y licencias

BalooTV se distribuye bajo la **GPL-3.0** (ver [`LICENSE`](LICENSE)). Si repartes una versión modificada, tiene que
seguir siendo GPL-3.0 y con su código disponible.

## De dónde viene

BalooTV es un fork de [NuvioTV](https://github.com/NuvioMedia/NuvioTV) 1.1.0-beta.7 (commit en `UPSTREAM_COMMIT`),
GPL-3.0. Conserva su reproductor y buena parte de su base; el resto se ha rehecho. Gracias a quienes lo hacen.

## Componentes de terceros

| Componente | Para qué | Licencia |
|---|---|---|
| [AndroidX Media3 / ExoPlayer](https://github.com/androidx/media) (incluidas las AAR de `app/libs/`) | Reproductor | Apache-2.0 |
| [FFmpeg](https://ffmpeg.org) (extensión de Media3 y `nextlib-mediainfo`) | Decodificar audio y leer pistas | LGPL-2.1 o posterior |
| `ffmpeg-decoder-downmix` | Mezcla a estéreo; adapta código de [Kodi](https://github.com/xbmc/xbmc) (ver su `NOTICE.md`) | Apache-2.0 y GPL-2.0 o posterior |
| [libdovi](https://github.com/quietvoid/dovi_tool) (`DV7/libdovi`) | Convertir Dolby Vision perfil 7 a 8.1 | MIT |
| [mpv-android-lib](https://github.com/abdallahmehiz/mpv-android) / [mpv](https://mpv.io) | Reproductor alternativo | LGPL-2.1 o posterior |
| [libass](https://github.com/libass/libass) | Subtítulos ASS/SSA | ISC |
| [OkHttp](https://lysine.dev/okhttp/), [Moshi](https://github.com/square/moshi), [Retrofit](https://lysine.dev/retrofit/) | Red y JSON | Apache-2.0 |
| [Coil](https://coil-kt.github.io/coil/) | Imágenes | Apache-2.0 |
| Jetpack Compose, Compose for TV, Hilt, DataStore y demás bibliotecas de AndroidX | Interfaz y base de la app | Apache-2.0 |
| [Inter](https://rsms.me/inter/) (`app/src/main/res/font/inter_variable.ttf`) | Tipografía | SIL Open Font License 1.1 |
| [Oswald](https://github.com/googlefonts/OswaldFont) (`app/src/main/res/font/oswald_semibold.ttf`, fijada en el peso 600; licencia en `app/src/main/assets/licencias/Oswald-OFL.txt`) | Letra del estilo de cartel Editorial. Copyright 2016 The Oswald Project Authors | SIL Open Font License 1.1 |
| [ZXing](https://github.com/zxing/zxing) | Códigos QR | Apache-2.0 |
| [ARVIO](https://github.com/ProdigyV21/ARVIO) | Precarga de la fila siguiente del Inicio (`PrecargaSiguienteFila` en `app/src/main/java/com/nuvio/tv/balootv/ui/PrecargaFilas.kt`), adaptada de su `NetflixNextRowPrefetchStrategy`. Copyright ProdigyV21 y colaboradores | Apache-2.0 |

Otras ideas de ARVIO (compuerta de accesibilidad), de Nuvio Arc (precarga de fuentes con caducidad) y de Nuvio + IPTV (caché de imágenes durante la reproducción) se escribieron de nuevo, sin copiar su código.

La lista completa de dependencias está en `gradle/libs.versions.toml` y `app/build.gradle.kts`.

## Datos y servicios

- Este producto usa la API de TMDB, pero TMDB no lo respalda ni lo certifica.
- Trakt y SIMKL son servicios de terceros; BalooTV solo se conecta a ellos con la cuenta de cada usuario.
- Las notas de otras webs en los carteles son datos de MDBList (mdblist.com), con la clave de cada usuario. Los
  logotipos de esas webs son dibujos propios y sencillos; las marcas son de sus dueños.
- Otros servicios públicos a los que se conecta, sin cuenta y sin que ninguno respalde ni certifique BalooTV:
  AniList (anilist.co, las filas de Anime), IntroDB (introdb.app, saltos de intro, resumen y créditos; datos con
  licencia ODbL), AniSkip (aniskip.com), TheIntroDB (theintrodb.org) y ARM (arm.haglund.dev), para los saltos del anime y las correspondencias de
  ids del anime, Cinemeta, el catálogo público de Stremio (stremio.com, episodios, premios y nota de IMDb), OpenSubtitles
  (opensubtitles.com) por el servicio público de Stremio (subtítulos de fuera), api.tiffara.com (avisos de contenido al empezar un vídeo) y wsrv.nl (los carteles de las
  listas de SIMKL). Los tráileres se abren en YouTube, y lo más visto sale de las listas públicas de Trakt y de TMDB. Qué se les envía, en [`LEGAL.md`](LEGAL.md).
- Los logotipos de Apple, Samsung y LG de las novedades son de [Simple Icons](https://github.com/simple-icons/simple-icons) (CC0-1.0) y solo dicen
  en qué aparatos está BalooTV. Las marcas son de sus dueños, y ninguno la respalda.
- BalooTV no aloja, guarda ni proporciona contenido: cada usuario es responsable de lo que conecta y reproduce.
