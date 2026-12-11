# Espoti

Reproductor de la **música guardada en el móvil** que además **trae tus listas de Spotify** y busca sus
canciones entre tus archivos. No reproduce nada de Spotify: solo lee los nombres de las canciones.

Paquete `com.catapult.espoti`, Kotlin + Compose, minSdk 29. Se compila en GitHub Actions
(`.github/workflows/espoti-apk.yml`) → release «Espoti (build N)», archivo `espoti-N.apk`.

Nació de revisar PixelMusic, que se cerraba sola. Está escrita desde cero (no usa código de esa app); solo
se han tenido en cuenta los fallos que se vieron allí.

## Qué hace

- **Canciones, Álbumes, Artistas**: la música del móvil (MediaStore), con buscador y aleatorio. Menú de
  cada canción: reproducir a continuación, añadir a la cola, añadir a una lista.
- **Listas**: propias o importadas. Se guardan por título y artista (`files/listas.json`), así que
  sobreviven a que el móvil reindexe la música, y las canciones que no tienes salen en gris con
  «Te faltan N canciones».
- **Traer de Spotify**, de dos formas:
  1. **CSV** (sin nada de Spotify): exportar la lista con Exportify, TuneMyMusic, Soundiiz… y abrir el
     archivo. Se reconocen las columnas de título, artista, álbum y duración.
  2. **Cuenta conectada** (Ajustes › Cuenta de Spotify): todas tus listas, «Canciones que te gustan» y
     listas por enlace. Usa la API oficial con PKCE; hace falta un *Client ID* propio:
     developer.spotify.com › Create app › Redirect URI `espoti://callback` › Web API. Si la app de
     Spotify está en modo desarrollo, la cuenta tiene que estar en «User Management».
- **Emparejado** (`datos/Emparejador.kt`): compara título y artista sin tildes, mayúsculas, «(Remastered)»,
  «- Live», «feat.»…; si el artista no coincide, acepta el mismo título con duración ±4 s; y prueba
  títulos tipo «Artista - Canción» de archivos sin etiquetas.

## Lo que hace para no cerrarse

| Problema típico (visto en PixelMusic) | Qué hace Espoti |
|---|---|
| Servicio en primer plano lanzado a mano y que no llega a tiempo → Android cierra la app | Un único servicio Media3 (`ServicioMusica`); nunca se llama a `startForegroundService`/`startForeground` a mano |
| Gestor de errores que «se traga» fallos del hilo principal → la app se congela y sale «no responde» | `RegistroErrores` solo apunta el fallo en `files/errores/` y lo pasa al gestor original |
| Archivo borrado o dañado que atasca el reproductor | Se salta al siguiente (máx. 5 seguidos) |
| El sistema mata la app y se pierde la cola | Cola y posición guardadas cada 15 s y en cada cambio; se recupera al volver y con el play de los auriculares (`onPlaybackResumption`) |
| Leer miles de canciones en el hilo principal | MediaStore y archivos siempre en `Dispatchers.IO` |
| JSON dañado que hace cerrarse al arrancar | Escritura atómica (temporal + renombrar); si está dañado se aparta y se sigue |
| Quedarse sin memoria con carátulas | Coil con caché máxima del 15 % y limpieza en `onTrimMemory` |
| Ahorro de batería de Xiaomi | Ajustes › «Que el sistema no la cierre»: quitar restricciones e «Inicio automático» |

**Ajustes › Informe de cierres** enseña los últimos cierres según Android (`ApplicationExitInfo`: fallo,
«no responde» con la traza de hilos, falta de memoria, cierre del sistema…) y los errores guardados por la
app, y los comparte como texto.

## Estructura

- `EspotiApp.kt`: instala el registro de errores y configura Coil.
- `seguridad/RegistroErrores.kt`: fallos y motivos de cierre.
- `datos/`: `Biblioteca` (MediaStore), `Listas` (JSON), `Emparejador`.
- `reproductor/`: `ServicioMusica` (Media3), `Mando` (controlador para la pantalla), `EstadoGuardado`.
- `spotify/`: `Spotify` (API y PKCE), `ImportarCsv`.
- `ui/`: `MainActivity` (pestañas y vuelta de `espoti://callback`), pantallas, reproductor y ajustes.

**Sin probar en el móvil.**
