# Dexteca

**WikiDex sin conexión, solo lo de los videojuegos.** La app baja al móvil, una vez, las páginas de
[WikiDex](https://www.wikidex.net) **tal cual, con todas sus imágenes**, quitando solo las secciones del anime,
el manga, las películas, el JCC, los juegos de mesa y los productos. Después todo funciona sin conexión.

Paquete `com.catapult.dexteca`, Kotlin + Compose, minSdk 29. Se compila en GitHub Actions
(`.github/workflows/dexteca-apk.yml`) → release «Dexteca (build N)», archivo `dexteca-N.apk`.
Estilo de Pokimon Shampions (`champions-app/`): `ui/Tema.kt` y `ui/Componentes.kt` vienen de allí.

## Por qué se descarga en el móvil y no va dentro del APK

Con todas las imágenes son **varios GB** (solo la página de Pikachu tiene unas 730 imágenes, ~13 MB). No cabe
en un APK ni en el repositorio. Por eso el APK es pequeño y es el móvil el que baja el contenido.

WikiDex responde «429 Too Many Requests» si se le piden páginas seguidas (probado: ~17 peticiones en ráfaga),
así que se baja **una página por segundo** (`descarga/Wiki.kt`, respetando `Retry-After`). Son unas 5.500
páginas: **la primera descarga tarda unas 2 horas** más lo que tarden las imágenes (estas vienen de
`images.wikidexcdn.net`, que no limita, y se bajan a la vez que las páginas, 16 en paralelo).

## Cómo funciona

- **Descarga** (pestaña Descarga): se eligen las secciones, «Solo con Wi-Fi» (activado por defecto) y
  «Descargar». Va en segundo plano con WorkManager y una notificación con botón «Pausar». Si se para (pausa,
  sin Wi-Fi, el sistema la corta), lo bajado se queda y al seguir continúa donde iba. Android 15 corta estas
  descargas a las 6 horas al día; WorkManager la reanuda después.
- **Actualizar**: el mismo botón. Primero lee la lista de páginas con su última revisión y solo vuelve a bajar
  las que han cambiado.
- **Índice** (`descarga/Indice.kt`), de dónde sale cada sección:
  - Pokédex: `Categoría:Lista de Pokémon por número` (el número es la clave de orden).
  - Movimientos, Habilidades: `Lista de movimientos`, `Lista de habilidades`.
  - Objetos: `Lista de objetos` menos `Objetos del anime` y `Objetos del manga`.
  - Mecánica: `Mecánica`, `Tipos`, `Estados`, `Tiempo atmosférico`, `Crianza Pokémon`, `Grupos de Huevo`,
    `Teracristalización`, `Concursos Pokémon`, `Cualidades de concurso`, `Comunicación`.
  - Juegos: `Videojuegos` (sin los del JCC).
  - Guías: páginas que empiezan por «Guía de» (sin las del JCC y alguna que no es de juegos), con sus capítulos.
  - Lugares: `Lista de rutas` y las subcategorías de `Ciudades` y `Pueblos`.
- **Limpieza** (`descarga/Limpieza.kt`, con jsoup): quita cada sección cuyo título contiene «anime», «manga»,
  «JCC», «película», «animación», «juegos de mesa», «productos»… con todo lo que tiene debajo, y luego los
  títulos que se quedan vacíos. Quita los enlaces de editar y el audio/vídeo. Del resto no toca nada. De las
  categorías saca el tipo, la generación y la clase (movimientos) para los filtros de las listas.
- **Almacén** (`datos/Almacen.kt`): índice en SQLite (`dexteca.db`), cada página en `files/paginas/<id>.html.gz`
  y cada imagen en `files/imagenes/<sha1 de la dirección>`.
- **Páginas** (`ui/PantallaArticulo.kt`): WebView con el HTML guardado y la hoja de estilos de WikiDex
  (`assets/wikidex.css`). Las imágenes se sirven desde el móvil (si alguna falta y hay conexión, se baja en ese
  momento). Los enlaces a otras páginas se abren dentro de la app; si la página no está descargada y hay
  conexión, se baja al momento (sección «Otras páginas»). En las guías salen arriba los capítulos.
- **Pestañas**: Pokédex (rejilla con buscador por nombre o número y filtros de tipo y generación), Datos
  (movimientos, habilidades, objetos y mecánica), Juegos (juegos, guías y lugares) y Descarga. La lupa de
  arriba busca en todo lo descargado.

## Licencia del contenido

El contenido es de WikiDex y sus autores, con licencia **CC BY-SA 3.0**; la app lo dice en la pestaña
Descarga y cada página tiene un botón para abrirla en la web.

## Icono

Una Pokédex roja abierta sobre fondo blanco (distinto de la Poké Ball de Pokimon Shampions para no
confundirlas). `scripts/icono.py` genera `res/drawable-xxxhdpi/ic_launcher_frente.png` y `ic_launcher_mono.png`.
Necesita `pip install pillow`.
