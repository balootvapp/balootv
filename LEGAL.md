# Aviso legal y privacidad

Última actualización: 31 de diciembre de 2026.

## Qué es BalooTV

BalooTV es un proyecto gratuito y de código abierto. Es un reproductor y un organizador. Enseña fichas de películas y
series, recuerda por dónde ibas y reproduce lo que conecta cada usuario. Está en estos aparatos:

- Android TV, Google TV y Fire TV, que es la app de este repositorio.
- Móviles y tablets Android ([BalooTV para móvil](https://github.com/balootvapp/balootv-movil)).
- Windows ([BalooTV para Windows](https://github.com/balootvapp/balootv-escritorio)).
- Teles Samsung (Tizen) y LG (webOS).
- iOS, desde el navegador.

Lo que dice este aviso vale para todos. Donde un aparato hace algo distinto, se dice.

**Idiomas.** La aplicación se puede poner en castellano, español latino o inglés, y el contenido, en castellano, en
español latino o en versión original. BalooTV ordena según ese idioma lo que hayas conectado. No dobla, no subtitula ni
traduce nada, y no puede asegurar que un título exista en el idioma que elijas.

## Qué no es

- No aloja, no guarda y no distribuye películas, series ni ningún otro contenido.
- No trae contenido ni enlaces, y ni la app ni el repositorio recomiendan de dónde sacarlo. Recién instalada, la app
  está vacía.
- No tiene servidores propios. Todo ocurre en el aparato del usuario.

## Responsabilidad del usuario

La app está pensada para contenido que es tuyo o que tienes derecho a ver. Lo que conectes a la app es de terceros;
tú decides qué conectas y respondes del uso que hagas de ello, según la ley de tu país.

## Sin relación con terceros

BalooTV es un proyecto independiente y sin ánimo de lucro. No está afiliada a Nuvio, Trakt, SIMKL, TMDB, YouTube, Google,
Amazon, Apple, Microsoft, Samsung ni LG, ni tiene relación con ningún servidor, addon, catálogo, fuente o proveedor de
contenido, y ninguno de ellos la avala. Los nombres y los logotipos de esas marcas son de sus dueños y solo se usan para
decir en qué aparatos funciona y de dónde sale cada dato.

- Este producto usa la API de TMDB, pero no está respaldado ni certificado por TMDB.
- BalooTV usa Trakt para el historial y las listas, pero no está avalada ni certificada por Trakt. *BalooTV uses Trakt
  but is not endorsed or certified by Trakt.*
- BalooTV usa SIMKL para el historial y las listas, pero no está avalada ni certificada por SIMKL. *BalooTV uses SIMKL
  but is not endorsed or certified by SIMKL.*
- Las filas de lo más visto salen de las listas públicas de Trakt y de TMDB, también sin cuenta de Trakt.
- Los tráileres están en YouTube. TMDB dice cuál es el de cada título y la app abre su enlace. BalooTV no los aloja, no
  los descarga y no los reproduce por su cuenta. YouTube no respalda ni certifica BalooTV.
- Las filas de Anime salen de AniList (anilist.co), que no respalda ni certifica BalooTV.
- Los saltos de intro, resumen y créditos en series de anime usan AniSkip (api.aniskip.com), con datos enviados por sus
  usuarios y sin clave, y ARM (arm.haglund.dev), que relaciona ids de IMDb con los de AniList y MyAnimeList. Ni AniSkip
  ni ARM respaldan ni certifican BalooTV, y ninguno de los dos pide mención obligatoria; se nombran aquí a título informativo.
  Cuando ni AniSkip ni IntroDB tienen el episodio, se pregunta a TheIntroDB (theintrodb.org), sin clave y gratis para
  aplicaciones sin ánimo de lucro. Tampoco respalda ni certifica BalooTV.
- Los saltos de intro, resumen y créditos del resto usan IntroDB (introdb.app), pública, sin clave y con datos bajo
  licencia ODbL. La lista de episodios de las series, los premios y la nota de IMDb salen de Cinemeta, el catálogo público de
  Stremio (stremio.com). Los subtítulos de fuera vienen de OpenSubtitles (opensubtitles.com) por el servicio público
  de Stremio. Ninguno de ellos respalda ni certifica BalooTV.

- Las notas de Rotten Tomatoes, Metacritic, Trakt y Letterboxd de los carteles son datos de MDBList (mdblist.com) y solo
  se piden si añades tu clave. La media de varias webs la calcula BalooTV. Ni MDBList ni ninguna de esas webs respalda
  ni certifica BalooTV; sus nombres y logotipos son de sus dueños.

Los títulos, las carátulas y las marcas que aparecen en la app pertenecen a sus dueños.

## Licencia

BalooTV está basada en [NuvioTV](https://github.com/NuvioMedia/NuvioTV) y se publica, como ella, con licencia
[GPL-3.0](LICENSE). Se ofrece tal cual, sin garantía de ningún tipo.

## Privacidad

En corto: BalooTV no recoge datos tuyos. No hay cuenta de BalooTV, ni anuncios, ni analítica, ni servidores del
proyecto a los que llegue nada.

**Qué se queda en tu aparato.** Tus ajustes (también los idiomas que eliges), los datos de acceso de lo que conectes, la
sesión de Trakt o de SIMKL si la usas, lo que ves si no usas ninguna de las dos, las series que has dejado de seguir y un
registro de fallos de la app. Todo se guarda en tu aparato y se borra al desinstalar la app o al borrar sus datos. El
registro de fallos no se envía a ningún sitio.

**Con quién habla la app.** Se conecta directamente, desde tu aparato, con estos servicios. Como en cualquier conexión,
cada uno ve tu dirección IP y lo que le pides, y lo trata según su propia política:

- TMDB: carátulas y datos de las fichas, en el idioma y para el país que correspondan a lo que hayas elegido en
  Ajustes › Idioma.
- Trakt, sin cuenta: las listas públicas de lo más visto. Se piden aunque no hayas vinculado nada y no se envía ningún
  dato tuyo.
- Trakt, con tu cuenta (opcional): solo si entras en ella. La app lee y actualiza tu historial, tu progreso («Seguir
  viendo») y tus listas, y quita del calendario de Trakt las series que dejas de seguir. Puedes salir cuando quieras desde
  los ajustes de la app y retirar el permiso desde tu cuenta de Trakt.
- SIMKL (opcional): solo si entras con tu cuenta, en lugar de Trakt. La app lee y actualiza tu historial, tu progreso
  («Seguir viendo») y tus listas. Puedes salir cuando quieras desde los ajustes de la app y retirar el permiso desde
  tu cuenta de SIMKL. Los carteles de tus listas de SIMKL se piden a través de wsrv.nl, un servicio de imágenes de terceros.
- YouTube: solo si pulsas «Tráiler». El enlace se abre en la app de vídeos o en el navegador que tengas, y a partir de ahí
  vale la política de YouTube y la de esa app. BalooTV solo le pasa la dirección del vídeo.
- MDBList (opcional): solo si añades tu clave. Se envían esa clave y los identificadores de los títulos que ves en
  pantalla, para recibir sus notas. La clave se guarda cifrada en tu aparato y puedes quitarla cuando quieras.
- AniList: las listas de la pestaña Anime y, en series de anime, saber qué episodio es para los saltos.
- AniSkip (api.aniskip.com): en series de anime, los tramos de intro, resumen y créditos de cada episodio. Son datos que
  envían sus usuarios; no lleva clave.
- ARM (arm.haglund.dev): en series de anime, relaciona el id de IMDb con los de AniList y MyAnimeList para poder pedir
  esos tramos a AniSkip, y marca como visto el anime que llega de SIMKL con ids de Kitsu, MyAnimeList o AniList.
- TheIntroDB (api.theintrodb.org): en series de anime, y solo si ni AniSkip ni IntroDB tienen el episodio, dónde están la
  intro, el resumen y los créditos. Se envían el identificador de IMDb, los números del episodio y la duración del vídeo.
- IntroDB (api.introdb.app): dónde están la intro, el resumen y los créditos de un episodio o una película, para
  saltarlos. Solo se envían el identificador de IMDb y, en una serie, los números del episodio.
- Cinemeta (el catálogo público de Stremio): la lista de episodios de las series, los premios y la nota de IMDb.
- OpenSubtitles, por el servicio público de Stremio: subtítulos en tu idioma cuando el vídeo no los trae y, si no los hay,
  los de inglés y los del idioma original, que solo se ponen si los eliges tú. Se envían el identificador de IMDb, los
  números del episodio y datos del fichero que suena (nombre, tamaño y huella, si se conocen), para encontrar los que
  casan con él.
- api.tiffara.com: al empezar un vídeo, los avisos de contenido (la guía parental de IMDb). Solo se envía el
  identificador de IMDb.
- Lo que tú conectes: con tus propios datos de acceso; recibe la consulta de lo que quieres reproducir.
- GitHub: en Android TV, Android y Windows, para comprobar si hay una versión nueva y descargarla.

**En las teles Samsung y LG y en iOS** cambia esto:

- La app se conecta con los mismos servicios, menos GitHub, wsrv.nl y api.tiffara.com.
- Los datos de acceso se guardan cifrados si el aparato lo permite. En los que no, se guardan sin cifrar.
- En iOS, la web donde está alojada la app sirve la página, como cualquier otra web. Lo guardado se borra al borrar los
  datos de esa página en el navegador. Si abres un vídeo en otra app, esa app recibe la dirección del vídeo.
- En las teles Samsung, si eliges escribir desde el móvil, la propia tele abre una página en tu red de casa mientras se ve
  el código QR. Lo que envías va directo del móvil a la tele, sin cifrar dentro de tu red, y la página se cierra al salir de
  esa pantalla o a los diez minutos.

Ninguno de esos datos pasa por el proyecto. Si esta política cambia, se actualiza este fichero y su fecha.

## Cómo pedir una retirada

BalooTV no aloja contenido, así que no puede retirar películas ni series: no las tiene. Lo que sí está en nuestra mano
es lo que publicamos: este repositorio y la propia app (textos, imágenes, marcas).

Si crees que algo de eso vulnera tus derechos, abre una
[incidencia](https://github.com/balootvapp/balootv/issues) con quién eres (y en nombre de quién actúas, si es el
caso), qué quieres que se retire y dónde está, y qué derecho tienes sobre ello. Lo revisamos y respondemos lo antes
posible. También puedes usar el [procedimiento de GitHub](https://docs.github.com/es/site-policy/content-removal-policies).

Si lo que quieres retirar lo ofrece un servicio de terceros, hay que pedírselo a quien lo aloja: BalooTV no tiene
control sobre ellos.

## Contacto

Fallos, propuestas y avisos: las [incidencias del repositorio](https://github.com/balootvapp/balootv/issues).
