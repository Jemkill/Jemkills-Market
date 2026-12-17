# Chup Chup

(Se llamó Cucharón mientras se hacía; la carpeta y el paquete conservan ese nombre.)

Recetario que **saca la receta de vídeos de cocina** de TikTok, YouTube, Instagram, Facebook, Pinterest, X…
(cualquier web que entienda yt-dlp), también en español. **Todo gratis y en el móvil**: sin cuentas, sin API
de pago y sin IA en la nube. Nació porque Organizeat no reconocía muchos vídeos en español.

Paquete `com.catapult.cucharon`, Kotlin + Compose, minSdk 29, solo `arm64-v8a`. Se compila en GitHub Actions
(`.github/workflows/cucharon-apk.yml`) → release «Chup Chup (build N)», archivo `chupchup-N.apk`.

**Icono**: olla pixel art que eligió el usuario (`icono/chupchup-original.jpg`). `python icono/generar.py`
(desde `cucharon-app/`, necesita Pillow; `--vista ruta.png` enseña cómo queda en círculo, squircle y cuadrado)
le quita el borde y las esquinas negras, la encoge a la zona segura y genera
`app/src/main/res/drawable-nodpi/ic_launcher_imagen.png`, que es el fondo del icono adaptable.

## Cómo se usa

- En TikTok, YouTube o Instagram: **Compartir › Chup Chup**. O pegar el enlace en «Importar».
- Se pueden compartir **varios vídeos seguidos**: se ponen en cola y se importan uno tras otro.
- También se puede compartir (o elegir en «Importar») un **vídeo guardado**, una **captura/foto** o **texto**
  (una receta copiada de WhatsApp, una web…).
- O escribir una receta a mano (lápiz de la lista).

## Recetario y categorías

- La lista principal es un **recetario agrupado por categorías** (una sección por categoría, en su orden);
  arriba, filtros: Recetario, Favoritas, cada categoría con su número y «Sin categoría».
- Categorías de serie (`datos/Categorias.kt`): Desayunos, Entrantes y tapas, Ensaladas, Sopas y cremas,
  Pasta y arroz, Carnes, Pescados y marisco, Verduras y legumbres, Huevos, Masas y panes, Postres, Bebidas,
  Salsas. Se pueden añadir, renombrar (con emoji), ordenar y borrar en «Categorías» (chip de la lista o Ajustes).
  Guardadas en `files/categorias.json`; cada receta guarda los nombres en `categorias`.
- Al importar se **pone sola la categoría** que mejor encaja por el título o, si no, por los ingredientes
  (`extraer/Categorizador.kt`). Una receta puede estar en varias; se cambian desde la receta o al editarla.
- En cada receta: ingredientes que se tachan al tocarlos, pasos numerados, compartir como texto, favorita,
  editar, «Ver vídeo» y el **texto original** de cada fuente.

## IA gratis (`importar/IA.kt`, `importar/Gemini.kt`) — lo principal

El método de reglas no entiende a alguien hablando (cantidades a ojo, muletillas, modismos): las primeras
pruebas en el móvil salieron muy mal. Por eso, si hay alguna clave en **Ajustes › IA gratis**, la receta la
saca una IA. Todas tienen plan gratis solo con clave (sin tarjeta) y se prueban **en cadena**: si a una se le
acaba el cupo (HTTP 429, saturada, modelo retirado) se pasa al siguiente modelo y luego al siguiente servicio.

1. **Gemini** (aistudio.google.com/apikey): **ve el vídeo** (imagen, audio y rótulos). YouTube se le pasa por
   el enlace; el resto se baja en 480p con yt-dlp, se sube con la API de archivos (subida «resumable»), se
   espera a `ACTIVE` y se borra al acabar. Respuesta en JSON con `responseSchema`. El modelo no está fijo: se
   pide `models` y se eligen los *flash* estables más nuevos (alias `-latest` primero) y luego los *flash-lite*.
2. Si Gemini no está o se agota: se transcribe el audio (si no hay subtítulos) con **Whisper de Groq** (gratis,
   hasta 25 MB) o, sin clave de Groq, con la voz del móvil/Vosk. Y **Groq, OpenRouter (`:free`), Mistral y
   Cerebras** (API compatible con OpenAI, `response_format: json_object`) leen título, descripción,
   comentarios del autor, subtítulos y transcripción. Modelos preferidos en `ServicioIA.preferidos`; si ya no
   existen, se eligen de `/models`.
3. Si ninguna puede, el método sin IA de abajo (reglas).

Las instrucciones (`IA.INSTRUCCIONES`) piden español de España, cantidad y unidad en cada ingrediente (métrico
entre paréntesis si usa tazas/onzas/°F, «(aprox.)» si se estima, «al gusto» si no se sabe), pasos cortos e
imperativos con tiempos y temperaturas, y quitar saludos, opiniones, publicidad y «link en la bio». Las fotos
también van a Gemini; el texto pegado, a la cadena de texto. Las claves se guardan en SharedPreferences
`claves_ia`, solo en el móvil. **Bienvenida** (`ui/PantallaBienvenida.kt`): sale al abrir mientras no haya clave
de Gemini y no se haya pulsado «Ahora no» (también al actualizar desde una versión sin IA); guía paso a paso,
pega y prueba la clave. Se vuelve a abrir desde Ajustes › IA gratis › «Guía paso a paso». En el plan gratis Google puede usar lo enviado para mejorar sus modelos (son
vídeos públicos de recetas).

## Importar varios y en segundo plano (`importar/ServicioImportacion.kt`)

- «Varios enlaces a la vez» (pantalla Importar) acepta enlaces pegados como sea; también se reconocen si se
  comparten o pegan varios de golpe (`Importador.listaDeEnlaces`). Van a la cola de siempre.
- Mientras hay cola, un servicio en primer plano (`dataSync`) con notificación de progreso y «Cancelar»
  mantiene despiertos el procesador y el wifi (wake lock y wifi lock): sigue con el móvil bloqueado. Al
  acabar con la app cerrada avisa «¡N recetas listas!». El permiso de notificaciones se pide la primera vez
  que se importa. En Xiaomi puede hacer falta la batería en «Sin restricciones».

## Tamaño de las tarjetas

Con muchas recetas, el botón de cuadrícula de arriba elige el tamaño de las tarjetas del recetario: pequeñas
(solo foto y título), medianas, grandes o lista (una fila por receta con la foto pequeña). También se cambia
pellizcando la lista con dos dedos, como en la galería. Se guarda en `Ajustes` (`tamano`).

## Guardados de TikTok (`ui/PantallaTikTok.kt`)

Icono de marcador en el recetario. Es la web de TikTok (versión de escritorio, porque la móvil no enseña los
Favoritos) en un WebView; la sesión queda en sus cookies y la contraseña se escribe en la página de TikTok,
la app no la ve. Cada 2 s un script lee los enlaces `/video/` de la página y marca los que ya están en el
recetario («✔ En Chup Chup», verde) o en la cola («⏳ En cola», naranja). Botones: «Este vídeo» (el abierto)
y «Todos (N)» (los visibles que faltan). Los repetidos se reconocen por `Importador.claveVideo` (el número
del vídeo de TikTok; si no, el enlace), y `importarVarios` siempre los salta.

## Pixel art (`ui/Pixel.kt`, `ui/GatoCocinero.kt`)

Toda la estética va a juego con el icono: sprites como listas de cadenas (una por fila, «.» transparente,
cada letra un color de `PALETA_PIXEL`) pintados píxel a píxel en un `Canvas`. El gato es la gata del usuario
(blanca, mancha atigrada gris oscuro sobre un ojo y una oreja, la otra oreja marrón clara, ojos verdes):
- `GatoCocinero`: removiendo la olla mientras se importa (12 fotogramas: cuchara, parpadeo, burbujas, vapor,
  fuego) con frases que cambian.
- `CabezaGato`: su cabeza con gorro de cocinero junto al título del recetario.
- `ICONOS`: 23 dibujos de 16×16 (las 13 categorías de serie más pizza, hamburguesa, galleta, helado, olla,
  sartén, hoja, picante, cumpleaños y táper). Cada categoría guarda la clave de su dibujo (`icono` en
  `categorias.json`). Al crear una, `Categorias.adivinarIcono` la elige por palabras del nombre
  («Bollería» → pan, «Cócteles» → bebida, «Sin gluten» → hoja); en el diálogo se puede elegir a mano.
- Sin dibujo, `EmojiPixel` pinta el emoji de la categoría, lo recorta, lo reduce a 14×14 y le pone el borde
  oscuro, para que vaya a juego.

## Sin IA: de dónde saca la receta (`importar/Importador.kt`)

Por orden de fiabilidad. Las fuentes se combinan: para ingredientes y pasos se queda con la primera que
traiga una lista completa (≥3 ingredientes, ≥2 pasos) o, si ninguna, con la más larga.

| Fuente | Cómo | Archivo |
|---|---|---|
| **Web de la receta** | Si el enlace pegado es una web, o la descripción enlaza la web del autor, se lee el JSON-LD schema.org `Recipe` → receta exacta | `WebReceta.kt` |
| **Descripción** (+ capítulos de YouTube) | yt-dlp, `--write-info-json` | `Video.kt` |
| **Comentarios fijados o del autor** | yt-dlp `--write-comments` (máx. 45 s; en TikTok con miles de comentarios no da tiempo) | `Video.kt` |
| **Texto en pantalla** | Baja el vídeo (≤720p H.264), un fotograma por segundo (máx. 150) y OCR de ML Kit (modelo dentro del APK) | `Pantalla.kt` |
| **Subtítulos** | Escritos o automáticos, prefiere español (`es.*`, `spa.*`), si no inglés | `Video.kt`, `Subtitulos.kt` |
| **Portada** | OCR de la miniatura (muchas llevan el nombre o los ingredientes) | `Pantalla.kt` |
| **Audio** | WAV 16 kHz mono con yt-dlp+ffmpeg. Primero la **voz de Google del móvil** en el dispositivo (Android 13+, `SpeechRecognizer` con `EXTRA_AUDIO_SOURCE`, suele acertar más y pone puntuación); si no está o falla, **Vosk** sin conexión (modelo `vosk-model-small-es-0.42`, ~40 MB, se baja la primera vez de alphacephei.com) | `VozGoogle.kt`, `Voz.kt` |
| **Internet** (último recurso) | Si aún no hay receta, busca el título en DuckDuckGo y usa la primera web con JSON-LD `Recipe` del mismo plato; queda avisado en Notas. También a mano: «Buscar recetas parecidas en internet» en la receta | `BuscadorWeb.kt` |

Los enlaces a webs se buscan en la descripción **y en los comentarios del autor**. Todo lo que no está en
español (descripción, comentarios, subtítulos, texto en pantalla, webs) se **traduce sin conexión** con ML Kit
antes de sacar la receta (`Traductor.kt`; ~30 MB por idioma la primera vez).

Texto en pantalla y audio son lentos (hay que bajar el vídeo): por defecto **solo si con lo demás no sale la
receta**. En Ajustes: «Siempre / Solo si falta la receta / Nunca» para cada uno, e interruptores para web,
comentarios, subtítulos, traducción y búsqueda en internet, y el motor de voz (Google del móvil o Vosk). En una
receta, «Volver a sacar con audio y pantalla» lo fuerza.

## El extractor (`extraer/Extractor.kt`)

Reglas en español, sin IA:
- **Texto escrito** (`deTextoEscrito`): apartados «Ingredientes / Lo que necesitas…», «Preparación /
  Elaboración / Pasos…», «Notas / Trucos…», «Raciones», «Tiempo» (con emojis, mayúsculas, `**negrita**`…).
  Sin apartados, reconoce líneas de ingrediente (cantidad, unidad, «al gusto», viñeta + alimento) y de paso
  (verbos de cocina). Quita hashtags, menciones y líneas de «sígueme», enlaces, etc.
- **Habla** (`deHabla`, transcripción y subtítulos automáticos sin puntuación): busca «doscientos gramos de
  harina», «dos huevos», «una pizca de sal», pasa los números escritos a cifras (`Texto.leerCantidad`), añade
  alimentos nombrados sin cantidad y trocea lo dicho en pasos por conectores («luego», «después»…).
- Pruebas en `app/src/test/.../ExtractorTest.kt`; el workflow las ejecuta sin bloquear el APK.

## «Copiar para Claude» (gratis con la suscripción)

Si una receta sale mal: botón **Copiar para Claude** → copia todo el texto de todas las fuentes con unas
instrucciones y abre la app de Claude (o claude.ai). Se pega allí, se copia la respuesta y **Pegar respuesta**
la mete en la receta (Claude responde con `TÍTULO: / INGREDIENTES: / PASOS:…`, que el extractor entiende).
No usa la API: no cuesta nada aparte de la suscripción. `extraer/ParaClaude.kt`.

## Mantenimiento

- Si TikTok/YouTube cambian algo y deja de leer vídeos: Ajustes › **Actualizar el lector de vídeos**
  (actualiza yt-dlp dentro de la app; no hace falta APK nuevo). Para subir la versión base, cambiar
  `io.github.junkfood02.youtubedl-android` en `app/build.gradle.kts`.
- Datos: una receta por archivo en `files/recetas/<id>.json`, fotos en `files/fotos/`. Ajustes en
  SharedPreferences `ajustes`. Temporales en `cache/importar/` (se borran al acabar).
- Dependencias nativas grandes (Python de yt-dlp, ffmpeg, Vosk, ML Kit): el APK pesa bastante; por eso solo
  se compila `arm64-v8a`.

**Sin probar en el móvil.**
