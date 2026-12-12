<p align="center">
  <img src=".github/img/balootv.svg" width="112" alt="Logo de BalooTV">
</p>

<h1 align="center">BalooTV</h1>

<p align="center">
  Un reproductor multimedia para la tele, gratuito y de código abierto.<br>
  Un fork de NuvioTV pensado para ver en castellano: sencillo, ligero y sin registro.
</p>

<p align="center">
  <a href="https://github.com/balootvapp/balootv/releases/latest"><img src="https://img.shields.io/github/v/release/balootvapp/balootv?label=versi%C3%B3n&color=1D4A45" alt="Última versión"></a>
  <img src="https://img.shields.io/badge/para-Android%20TV%20%C2%B7%20Google%20TV%20%C2%B7%20Fire%20TV-1D4A45" alt="Para Android TV, Google TV y Fire TV">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/balootvapp/balootv?label=licencia&color=1D4A45" alt="Licencia GPL-3.0"></a>
</p>

<p align="center">
  <a href="https://github.com/balootvapp/balootv/releases/latest/download/BalooTV.apk"><img src="https://img.shields.io/badge/Descargar-BalooTV.apk-C8762E?style=for-the-badge&logo=android&logoColor=white" height="40" alt="Descargar BalooTV.apk"></a>
</p>

<p align="center">
  En la tele, con <b>Downloader</b>: escribe el código <b>3306277</b>.<br>
  Gratis y de código abierto (GPL-3.0). BalooTV no aloja, guarda ni proporciona contenido.
</p>

<p align="center">
  También en: <a href="https://github.com/balootvapp/balootv-movil">móvil y tablet Android</a> · <a href="https://github.com/balootvapp/balootv-escritorio">Windows</a>
</p>

- **En castellano.** La app, las fichas y las sinopsis. Si hay audio en castellano, va primero.
- **Todo ya montado.** Películas, series y anime por separado y un Inicio que ya viene hecho, sin configurar filas
  ni listas.
- **Se adapta a tu tele.** La primera vez mira el aparato y se ajusta solo.
- **Sin registro.** No creas ningún usuario ni das tu correo. Sin anuncios y sin analítica.

**En esta página:** [Qué necesitas](#qué-necesitas) · [Instalar](#instalar) · [Primer arranque](#primer-arranque) ·
[Actualizar](#actualizar) · [Preguntas frecuentes](#preguntas-frecuentes) · [Avisar de un fallo](#avisar-de-un-fallo) ·
[Lo que BalooTV no es](#lo-que-balootv-no-es) · [Colaborar](#colaborar) · [Créditos y licencia](#créditos-y-licencia)

## Qué necesitas

- Una tele o un aparato con **Android TV, Google TV o Fire TV** (Android 7 o posterior).
- Opcional: una cuenta de **Trakt** o de **SIMKL**, para recordar lo que has visto y seguir donde lo dejaste.

## Instalar

La app se instala a mano. Lo más fácil es **Downloader** con el código **3306277**, que baja `BalooTV.apk` de la
última versión. También puedes bajar el fichero de la [página de versiones](https://github.com/balootvapp/balootv/releases/latest).

### Qué APK elegir

| Fichero | Para |
|---|---|
| `BalooTV.apk` | Cualquier aparato (lleva dentro las dos de abajo). Si dudas, esta |
| `BalooTV-<versión>-armeabi-v7a.apk` | Solo aparatos de 32 bits (la mayoría de las teles y los Fire TV Stick) |
| `BalooTV-<versión>-arm64-v8a.apk` | Solo aparatos de 64 bits |

### Android TV y Google TV

1. Instala **Downloader** desde la tienda de la tele, o **Send files to TV** si prefieres mandar el fichero desde el
   móvil.
2. En Downloader, escribe el código **3306277** (o la dirección
   `github.com/balootvapp/balootv/releases/latest/download/BalooTV.apk`). Con Send files to TV, manda el APK de la
   página de versiones.
3. Si Android avisa de que no puede instalar apps de esa fuente, ve a Ajustes → Apps → Seguridad y restricciones →
   Fuentes desconocidas y activa Downloader (o Send files to TV). Vuelve atrás y repite la instalación.
4. Confirma la instalación.

### Fire TV

1. Instala **Downloader** desde la tienda de Amazon.
2. En Configuración → Mi Fire TV → Opciones para desarrolladores, activa «Instalar apps desconocidas» para Downloader.
   Si no ves «Opciones para desarrolladores», entra en Acerca de y pulsa siete veces sobre el nombre del aparato.
3. En Downloader, escribe el código **3306277** (o la dirección
   `github.com/balootvapp/balootv/releases/latest/download/BalooTV.apk`) y confirma la instalación.

## Primer arranque

La primera vez, BalooTV mira tu aparato, se ajusta a él y te guía paso a paso. Conectar Trakt o SIMKL es opcional.
Puedes repetir esos pasos cuando quieras desde Ajustes → Acerca de → «Repetir los primeros pasos».

## Actualizar

BalooTV se actualiza sola. Cuando hay una versión nueva, el Inicio avisa con «Actualizar» y «Más tarde». Si eliges
«Actualizar», baja de la página de versiones el APK de la arquitectura de tu aparato y Android te pide confirmar la
instalación.

## Preguntas frecuentes

**¿Es gratis?**
Sí. La app es gratuita y de código abierto, sin anuncios.

**Me pide permiso para instalar.**
La primera vez hay que dar a BalooTV el permiso de instalar apps desconocidas, para que pueda actualizarse sola. En
Google TV y Android TV: Ajustes → Apps → Seguridad y restricciones → Fuentes desconocidas → BalooTV. En Fire TV:
Configuración → Mi Fire TV → Opciones para desarrolladores → Instalar apps desconocidas → BalooTV. Solo se hace una vez.

**No se instala encima de la que tenía.**
Si Android no deja instalarla porque ya tienes BalooTV, desinstala la que tenías y vuelve a instalar: las versiones
anteriores iban firmadas con otra clave. Después, las actualizaciones se instalan encima y conservan tus datos.

**No suena el sonido envolvente.**
Revisa los ajustes de sonido de BalooTV y la salida de audio de tu tele o barra. Por HDMI ARC muchas barras solo
aceptan AC-3 y DTS: prueba con otra pista de audio de la ficha.

**¿Hay versión para el móvil o el ordenador?**
Sí: [BalooTV para móvil y tablet](https://github.com/balootvapp/balootv-movil), para Android, y
[BalooTV para Windows](https://github.com/balootvapp/balootv-escritorio). Con Trakt o SIMKL (una a la
vez), sigues donde lo dejaste en cualquiera de ellas.

## Avisar de un fallo

Abre una [incidencia](https://github.com/balootvapp/balootv/issues/new/choose) con el aparato, la versión de
BalooTV (Ajustes → Acerca de) y los pasos para que se repita. No pegues claves ni contraseñas de ningún servicio: si
salen en una captura, tápalas antes de enviarla.

## Lo que BalooTV no es

- **No es un servicio de vídeo ni un catálogo.** Es un reproductor que funciona en tu aparato. Reproduce medios de lo
  que tú conectas y está pensado para contenido que es tuyo o que tienes derecho a ver. **No aloja, no guarda y no
  distribuye contenido.**
- **No tiene relación con nadie más.** Es un proyecto independiente: no está afiliada a Nuvio, Trakt, SIMKL ni TMDB, ni a
  ningún servidor, addon, catálogo, fuente o proveedor de contenido.
- **No recoge nada tuyo.** Sin anuncios, sin analítica y sin cuenta de BalooTV.

Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB.

BalooTV usa Trakt para el historial y las listas, pero no está avalada ni certificada por Trakt.

*BalooTV uses Trakt but is not endorsed or certified by Trakt.*

BalooTV puede usar SIMKL para el historial y las listas, pero no está avalada ni certificada por SIMKL.

*BalooTV can use SIMKL but is not endorsed or certified by SIMKL.*

Aviso legal completo, privacidad, contacto y cómo pedir una retirada: [LEGAL.md](LEGAL.md).

## Colaborar

Qué se acepta y cómo compilar la app: [`CONTRIBUTING.md`](CONTRIBUTING.md).

## Créditos y licencia

BalooTV es un fork de [NuvioTV](https://github.com/NuvioMedia/NuvioTV) y se reparte con la misma licencia,
[GNU General Public License v3.0](LICENSE). Créditos y licencias de lo que lleva dentro, en [`NOTICE.md`](NOTICE.md).
