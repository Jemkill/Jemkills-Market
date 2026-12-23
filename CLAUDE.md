# Notas para Claude (traspaso entre equipos)

Repositorio con varias apps Android. Todas se compilan **solo en GitHub Actions** (no hay SDK de Android en
el PC). Cada push a `main` que toca la carpeta de una app lanza su workflow y publica una *Release* con el APK.
`gh` no está instalado: el estado de las compilaciones y las releases se mira en el navegador (Actions /
Releases del repositorio `Jemkill/Jemkills-Market`, antes `mi-dieta-app`, renombrado el 2026-12-18; GitHub redirige las direcciones viejas). **El repositorio es público desde el 2026-12-17** (lo pidió el
usuario al acabarse los minutos gratis de Actions de un repositorio privado): no subir nunca claves, tokens ni datos
personales; las claves van en los *secrets* de GitHub.

Idioma: todo (código, textos de la app, commits, README) en **español**.

## Catapult (`atajos-botones-app/`, paquete `com.atajosbotones.app`)

La app principal en la que se trabaja. Antes se llamaba *Clic Clac*; el paquete no cambia para que se instale
encima sin perder permisos. Workflow: `.github/workflows/atajos-botones-apk.yml` → release
«Atajos de botones (build N)», archivo `atajos-botones-N.apk`. El README de la carpeta lo explica todo con
detalle; esto es el resumen.

- **Kotlin + Compose**, minSdk 29, target/compile 36. Room (KSP), DataStore.
- **Dos versiones (product flavors)**: `completa` (Catapult, `com.atajosbotones.app`) y `poco` (build
  personalizada para el POCO C95 Pro, `com.atajosbotones.app.poco`, workflow `catapult-poco-apk.yml` →
  release «Catapult POCO (build N)», `catapult-poco-N.apk`, sin marcar como «Latest»). La `poco` solo lleva
  Atajos, Rutinas, Iconos y Escudo: `logica/Funciones.kt` (`Funciones.extras`) apaga el resto y
  `app/src/poco/AndroidManifest.xml` quita sus componentes y permisos. Si algo nuevo de esas cuatro
  funciones abre Shh, LED, Ecualizador, #ModoDiablo, Reposo o Buscador, hay que esconderlo con
  `Funciones.extras`. Detalles en el README («Build personalizada del POCO»).
- **Menú lateral** (`ui/MainActivity.kt`, `enum Seccion`): Atajos, Rutinas, Iconos, Widgets, Shh, LED, Ecualizador, #ModoDiablo, Reposo, Escudo,
  Buscador, Permisos, Ajustes. Escudo y Buscador son actividades con Views (sin Compose) que se abren a pantalla completa.
- **Un único servicio de accesibilidad** (`servicio/ServicioAtajos.kt`): botones de volumen, rutinas, el
  gesto del Buscador (`buscador/ModuloGesto.kt`). Se unificaron las apps para que la accesibilidad no se
  revoque.
- **Vigilante** (`logica/Vigilante.kt`): alarma exacta cada 10 min (también en reposo) que repone la
  notificación fija y, si la accesibilidad se ha parado, la reactiva sola **si la app tiene
  `WRITE_SECURE_SETTINGS`** (se concede una vez por ADB, ver abajo); si no, avisa. Con Escudo encendido la VPN
  revisa la accesibilidad cada 30 s.
- **Shh** (`shh/`, antes la app Modo silencio): silencia mensajes y llamadas de contactos. Cada perfil puede
  ir al revés, «silenciar a todos menos a estos» (`shh/logica/ModoSolo.kt`). Los perfiles son **modos de concentración**
  (2026-12-22, `logica/Modos.kt`): cambian páginas de inicio, cajón y bloqueo, y se encienden con rutinas. DataStore
  `shh_ajustes`, base `modo_silencio.db`, notificaciones con IDs 910_001/910_002.
- **LED** (`led/`): colores del LED trasero por contacto o app. Publica una notificación «espejo» silenciosa
  en un canal con la luz del color elegido (uno por color, prefijo `led_`, IDs 920_001/920_002); las
  notificaciones le llegan del lector de Shh (`FiltroNotificacionesService` llama a `Led.alPublicar/alQuitar`).
  Opción de apagar el LED al cargar escribiendo un ajuste del sistema (receptor de carga registrado en
  `Led.iniciar`). DataStore `led_ajustes`. **Sin probar**: falta ver si HyperOS respeta el color de las apps.
- **Ecualizador** (`auriculares/`, en el menú «Ecualizador»): `DynamicsProcessing` para **todo el sonido**,
  sin necesidad de AirPods (2026-12-11). Opciones en SharedPreferences `auriculares`. La batería, el widget, los
  avisos y la pausa de los AirPods se **quitaron** (2026-12-06): sus AirPods Pro no mandan el anuncio BLE `0x07`.
- **Barra**: **quitada** (2026-12-11, ya no la usaba; estaba probada y funcionaba). Código en el historial de git.
- **#ModoDiablo** (`diablo/`): mosaico 😈 (`ic_diablo`) que, con un juego delante, cierra y frena en segundo
  plano todas las demás apps salvo WhatsApp, llamadas, SMS y las imprescindibles; otro toque lo deshace.
  **Necesita Shizuku** (sin root no hay otra forma en Android 14+). También borra las tarjetas de la multitarea
  y se enciende solo con los juegos elegidos (el usuario lo quiere para Pokémon GO y Pokémon Champions).
  Probado a medias en el móvil (build 41: el juego iba peor por el «rendimiento fijo», quitado en la 42).
  «Ajustes por juego» (`diablo/AjustesJuegos.kt`): modo de juego, resolución y fps a mano por app, como lo que
  se hizo por ADB en Pokémon GO y Champions (valores exactos no apuntados; el editor lee los actuales).
  **Probado en el móvil (build 53): funciona** con Pokémon Champions (personalizado, 60 %, 30 fps).
  Detalles en el README.
- **Reposo** (`reposo/`): como StandBy de iOS (rehecho el 2026-12-17): cargando + horizontal + quieto + bloqueado →
  tres páginas (widgets en dos pilas, fotos elegidas, reloj con cinco estilos), notificaciones a pantalla completa,
  modo noche rojo con el sensor de luz, colores de cada parte y las mascotas pixel art **originales** (el usuario
  quiso conservarlas). Probado por ADB (build 128) salvo fotos, avisos, noche y apertura automática. Ver README.
- **Tema** (`tema/`): Ajustes › Apariencia (`TemaApp`: modo, Material You o color propio, negro puro), usado
  por `TemaAtajos`. `Paleta`/`EditorPaleta` vienen de Tesela y los usa el widget de los AirPods.
- **Iconos** (`iconos/`): iconos con imagen propia (galería, encuadre, forma, nombre) que abren una app o un
  atajo, como «Añadir a pantalla de inicio» de Atajos de iOS. Se colocan como widget 1×1 `WidgetIcono` o como
  acceso directo fijado. SharedPreferences `iconos`, imágenes en `files/iconos/`. **Probado en el móvil**: funciona.
- **Más Shizuku**: pasos de rutinas para datos/wifi/avión/Bluetooth/ubicación y cerrar o congelar apps
  (`logica/Poderes.kt`); Catapult se concede solo `WRITE_SECURE_SETTINGS` si tiene Shizuku; Shh › «Apps sin
  notificaciones» por horario (`shh/logica/BloqueoApps.kt`). **Sin probar en el móvil.**
- **Escudo** (`escudo/`): bloqueo de anuncios por VPN local solo de DNS.
  En Catapult, «Herramientas avanzadas» (`escudomas/`, con Shizuku): cortafuegos por app, DNS privado del
  sistema y apagar los servicios de anuncios de Xiaomi. **Sin probar en el móvil.**
- **Buscador** (`buscador/`): estilo Spotlight, sin sugerencias al abrir; en el mejor resultado de una app,
  «Abrir» y «Abrir en Ajustes»; pulsación larga → «Añadir a la pantalla de inicio» / «Desinstalar».
  `buscador/` no importa nada de fuera de su carpeta; lo que necesita de la pantalla de inicio pasa por
  `buscador/Enlaces.kt` (`EnlacesBuscador`, lo rellena `lanzadera/Lanzadera.kt`). **Con Shizuku (build 103)**:
  busca en todo el almacenamiento (también `Android/data`), filtros en el texto («pdf ayer», «> 100 mb»),
  «espacio» (borrar cachés, lo que más ocupa) y más acciones de las apps (extraer APK, congelar…). **Probado por el usuario (build 104): funciona
  perfecto.** **Build 105, probada por ADB (2026-12-17): funciona**: autocongelación de apps al apagar la pantalla (`pm suspend`),
  «batería» (qué gasta cada app) y comandos («linterna», «wifi», rutinas, atajos). Ver README.
- **Pantalla de inicio** (`lanzadera/`, antes la app aparte *Lanzadera*; unida a Catapult el 2026-12-16 para
  tener una sola app): launcher al estilo Pixel/HyperOS con cajón, centro de control, carpetas, widgets,
  Shizuku, copia de la pantalla de HyperOS, **varias páginas** y **modo edición al pellizcar** (apps, widgets,
  fondo, páginas). Con vistas normales, sin Compose (el móvil tiene 4 GB). Menú lateral › «Pantalla de
  inicio» abre sus ajustes. SharedPreferences `lanzadera` (páginas: `inicio`, `inicio:1`…). El centro de
  control ofrece los mosaicos de HyperOS que puede hacer una app y los de otras apps (con Shizuku,
  `cmd statusbar click-tile`). Detalles en `atajos-botones-app/PANTALLA-DE-INICIO.md`. Desde esta unión el
  workflow compila la `completa` como **release firmada con la clave de debug** (sin R8), para que se
  instale encima de la que ya había. **Probado por ADB en el Redmi 17 5G (build 55, 2026-12-16): funciona**
  (instalada encima de la Catapult 53, Lanzadera desinstalada, Catapult es la pantalla de inicio): copia de
  HyperOS, panel del sistema desde el cajón, modo edición, páginas, arrastrar desde el cajón y un mosaico de
  otra app con Shizuku. El pellizco lo probó el usuario: funciona. **Build 64 (2026-12-16)**: deslizar hacia
  abajo por la izquierda baja las notificaciones con el aspecto de Catapult (`lanzadera/PanelNotificaciones.kt`,
  leídas por el lector de Shh) y por la derecha el centro de control; el panel de HyperOS sigue bloqueado
  también en el cajón, y ahí se baja desde el mismo borde gracias a una franja de accesibilidad
  (`lanzadera/FranjaSuperior.kt`). Probado por ADB y por el usuario: funciona. **Build 69**: notificaciones
  agrupadas, música, respuesta rápida, globos en los iconos, doble toque y dos dedos configurables, el tiempo
  en «De un vistazo» y copia de seguridad en un archivo (detalles y qué falta probar en PANTALLA-DE-INICIO.md).
- **Iconos**: icono de la app = catapulta blanca sobre naranja `#F57C00`. Todas las notificaciones y los
  mosaicos Atajo 1/2/3 usan `ic_catapulta`. Mosaicos con icono propio: Escudo `ic_escudo`, Buscador
  `ic_lupa`, Shh `ic_shh` (perfil mirando a la izquierda con el índice sobre los labios y el puño bajo la
  barbilla).

## Pendiente / siguiente paso

**EN CURSO (2026-12-16)**: el usuario pidió (además confirmó que los dos dedos y la música funcionan):
1. **Paneles de Catapult dentro de cualquier app** («fundamental»): **hecho y probado por ADB (build 75)**,
   ver PANTALLA-DE-INICIO.md › «Paneles de Catapult en todas las apps».
2. **Bloquear la isla de HyperOS**: sin root solo se puede `system notification_focus_protocol 0` (ya aplicado
   en el Redmi). Interruptor «Apagar la isla de HyperOS» en Catapult (build 76). Detalles en PANTALLA-DE-INICIO.md.
3. **Tesela con la hora en 24 h**: hecho (los `TextClock` con `format12Hour="H:mm"` y las horas del tiempo y la
   agenda en `H:mm`). Falta ver la release de Tesela instalada en el móvil.
4. **Tesela dentro de la pantalla de inicio de Catapult**: hecho (build 79, paquete `tesela/`, recursos
   `tesela_*`). **Probado por el usuario: funciona.** Desde el 2026-12-17 Tesela ya no es una app aparte
   (`widgets-app/` borrada): menú lateral › «Widgets», y la pantalla de inicio cambia sola los widgets de la app
   Tesela por los de Catapult (`lanzadera/PasarDeTesela.kt`).
5. **Iconos de la pantalla de inicio desde la galería** (petición del usuario): hecho (build 79), **probado por
   el usuario: funciona**.
6. **Pasar el launcher a un compañero**: con Shizuku Catapult se da sola la accesibilidad, el acceso a
   notificaciones y mandarlas (build 81); guía `atajos-botones-app/INSTALAR-EN-OTRO-MOVIL.md` y, dentro de la
   app, «Primeros pasos» (build 82). Sin probar en un móvil nuevo.

7. **Pantalla de bloqueo con efecto profundidad** (como iOS): hecho (builds 91-92, `profundidad/`), detalles en
   PANTALLA-DE-INICIO.md. Probado por ADB en el Redmi: recorta el sujeto (gata) y sale al apagar la pantalla.
   El usuario probó la huella y el PIN: funcionan. Con el móvil cargando y en horizontal sale Reposo en su lugar.
   Después (builds 94-99): alargar, fuentes libres y las de HyperOS leídas del móvil (`HGHT`), color con el menú de
   Tesela, zoom, y **apartado propio en el menú lateral** con un editor como el de iOS y dos botones de abajo
   configurables (funciones, apps o atajos). La build 99 está sin probar.

8. **Ideas del usuario (2026-12-17, build 112)**: notificaciones en el bloqueo como en iOS (pila probada por ADB),
   fondos de las carpetas (probado), Play Store en el Buscador (probado), Material You en los widgets de Tesela
   (en Catapult y en la app Tesela; probado por el usuario) y que deslizar por la lista de un widget no
   baje los paneles (probado con el widget de P\*\*\* TUS). Build 114: el contenido de las notificaciones del bloqueo
   solo se ve al reconocer la cara (probado que se oculta bloqueado). Detalles en PANTALLA-DE-INICIO.md y README.

9. **Ideas de bajos recursos elegidas por el usuario (build 133, 2026-12-18)**: reproductor y widgets en el
   bloqueo, disparadores de auriculares / notificación / app con poca batería, «Ajustes por app» (`porapp/`),
   portapapeles en el Buscador, deslizar hacia arriba en el dock y mantener un mosaico abre sus ajustes. Sin
   probar. Detalles en README («Ideas del usuario de bajos recursos») y PANTALLA-DE-INICIO.md.
10. **Pantalla −1** como en HyperOS (`lanzadera/MenosUno.kt`, 2026-12-18): solo
   widgets, nota, tareas y noticias con foto (el usuario quitó tarjetas, música y atajos). Fotos arregladas el 2026-12-23 (probado, build 182). Ver PANTALLA-DE-INICIO.md.

**Móvil nuevo POCO C95 Pro** (2026-12-09): el usuario copia el Redmi por cable en el asistente y luego
quiere que **Claude, desde el otro PC, quite el bloatware él solo por ADB**. Todo en `poco-c95/`: seguir las
«Instrucciones para Claude» de su README (`limpiar.ps1 -SinPreguntas`, decisiones por el chat). La lista de
paquetes no está comprobada en ese modelo. **Hecho (2026-12-11)**: bloatware quitado por ADB directamente
(el PC aún no tenía `poco-c95/`); 56 apps quitadas y ShareMe, Notas y Facemoji desactivadas con
`pm disable-user` porque HyperOS 3 da `Failure [-1000]` al quitarlas. El registro de esa limpieza se quedó en
el otro PC, sin subir (el usuario no quiso). En el POCO **no** va la Catapult completa, sino la build
personalizada **Catapult POCO** (ver abajo).

**Móvil nuevo REDMI Note 17** (2026-12-18, HyperOS 3.0, Android 16): bloatware quitado por ADB desde este PC
con la lista del POCO y algo más (54 apps quitadas, 3 desactivadas). Detalles y registro en `redmi-note-17/`.

**Todo lo que hay que hacer por ADB en el móvil está reunido en `TRASPASO-ADB.md`** (permiso de Catapult,
LED, bloatware con instrucciones para preguntar al usuario app por app, y tema). Si el usuario viene a hacer
cosas por ADB, empieza por ahí.

- **Conceder el permiso por ADB** en el móvil (Xiaomi / HyperOS) para que la accesibilidad se reactive sola:
  1. Opciones de desarrollador → «Depuración USB» y **«Depuración USB (ajustes de seguridad)»** (en Xiaomi es
     imprescindible; pide cuenta Xiaomi).
  2. Descargar las *SDK Platform-Tools* de Google (zip, no requiere instalar), conectar el móvil por cable,
     aceptar la huella y ejecutar:
     ```
     adb devices
     adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS
     ```
  3. Comprobar en Catapult › Ajustes › «Si el servicio se para solo»: debe decir «✔ Concedido».
  El permiso se mantiene al actualizar el APK; se pierde solo al desinstalar.
- Sin probar en el móvil todavía: los cambios de las builds 10 a 14 (Shh integrado, menú lateral, acciones
  del Buscador, nombre e iconos nuevos).
- **Aplicar el tema de pantalla de bloqueo por ADB** (`temas-hyperos/gato-navidad/gato-navidad.mtz`, ver
  abajo). En el Redmi 17 5G (HyperOS 3.0.3.9) la app Temas no ofrece «Importar» ni aparece en «Abrir con»;
  falta probar el truco de la región (Ajustes › Ajustes adicionales › Región › India, abrir Temas, buscar
  «Importar», volver a España) o esto, con el móvil conectado igual que arriba y desde la raíz del repo:
  ```
  adb push temas-hyperos/gato-navidad/gato-navidad.mtz /sdcard/Download/gato-navidad.mtz
  adb shell am start -n com.android.thememanager/.ApplyThemeForScreenshot -e theme_file_path /sdcard/Download/gato-navidad.mtz
  ```
  La segunda orden abre una pantalla interna de Temas para diseñadores: funcionaba en MIUI, **sin comprobar
  en HyperOS 3** (si da «Activity not found» o «Permission denial», no existe o está cerrada). Al aplicar,
  elegir solo «Pantalla de bloqueo». HyperOS puede revertir los temas no oficiales al reiniciar.
  Si funciona, idea pendiente: que «Importar en Catapult» (`ui/ImportarActivity`, que ya sale en «Abrir con»
  para cualquier `.mtz` porque acepta `application/octet-stream`) detecte los `.mtz` y lance esa pantalla.
- **Hecho (2026-12-06)**: permiso `WRITE_SECURE_SETTINGS` concedido (hizo falta reiniciar el móvil tras
  activar «ajustes de seguridad»), bloatware quitado (lista y recuperación en `adb/` del otro PC) y **ajuste
  del LED averiguado**: `global settings_strip_light_enable` = `0` apagado, `1` solo notificaciones (sin
  luz de carga), `2` notificaciones y carga. Catapult › LED › «LED trasero» lo controla. Lo de abajo queda
  como historial.
- **LED trasero de notificaciones del Redmi 17 5G** (guía completa paso a paso en `TRASPASO-LED.md`; si el
  usuario quiere seguir con el LED, empieza por ahí): si se activa en Ajustes, también se queda encendido al
  cargar y HyperOS no deja quitar eso. Una app no puede manejar el LED directamente (sin root), pero con
  `WRITE_SECURE_SETTINGS` Catapult sí puede cambiar el ajuste del sistema que lo enciende. Falta averiguar
  cómo se llama. Con el móvil por ADB, desde PowerShell:
  ```
  adb shell "settings list system; settings list secure; settings list global" > led-apagado.txt   # LED desactivado en Ajustes
  adb shell "settings list system; settings list secure; settings list global" > led-encendido.txt # tras activarlo
  Compare-Object (Get-Content led-apagado.txt) (Get-Content led-encendido.txt)
  adb shell dumpsys lights
  ```
  Con el resultado: si existe un ajuste propio para la luz de carga, basta con
  `adb shell settings put <system|secure|global> <clave> 0` y no hace falta app. Si solo hay un interruptor,
  sección «LED» de Catapult › «Apagar el LED al cargar»: poner tabla, nombre y valores. Solo funciona si la
  tabla es `secure` o `global` (Android no deja a las apps escribir ajustes ocultos de `system`).
  Ojo: `ReceptorEventos` (cargador y Bluetooth de las rutinas) está solo en el manifiesto, y desde Android 8
  `ACTION_POWER_CONNECTED/DISCONNECTED` no llegan así; el disparador «Cargador» de las rutinas
  probablemente no funcione (el LED registra su propio receptor en tiempo de ejecución).

## Temas de HyperOS (`temas-hyperos/`)

No es una app: son temas `.mtz` hechos a mano para el móvil. `gato-navidad/` es una pantalla de bloqueo con
«efecto profundidad» al estilo iOS (el Redmi no trae la opción en el sistema): fondo, reloj y encima el gato
recortado. El reloj son imágenes `num_0..9.png` naranja `#95531A`, finas y altas, copiadas del reloj de
HyperOS (`capas/reloj-referencia.webp`). Se regenera con Python (`pip install rembg onnxruntime pillow`),
desde la carpeta del tema y en este orden: `scripts/recorte.py capas/original.jpg capas/sujeto.png`,
`scripts/montaje.py capas`, `scripts/cifras.py .` y `scripts/empaquetar.py .`.

## Otras apps del repositorio

- `seeker-app/` → app **Seeker** (paquete `com.catapult.seeker`, workflow `seeker-apk.yml`, release «Seeker (build N)»,
  `seeker-N.apk`), creada el 2026-12-21 a petición del usuario: lista de deseos (productos y vuelos) que busca el
  precio cada X horas en sitios fiables y avisa de bajadas, mínimos históricos y precio objetivo. Todo gratis:
  enlaces guardados/compartidos y **categorías de producto** (adivinadas por el nombre o elegidas) que eligen
  entre 31 tiendas españolas (`buscar/Tiendas.kt`: buscador propio, búsqueda genérica por enlaces o Bing con
  `site:` para las que bloquean; DuckDuckGo ya no sirve: pantalla antirrobots) y agrupan la lista, Gemini con búsqueda de Google (clave opcional); vuelos
  con Ryanair (sin cuenta), Travelpayouts (token gratis) y Gemini. Detalles en su README. **Probado por ADB en el
  Redmi (build 3): funciona** (Switch 2 a 479 € en Amazon, vuelo de Ryanair y aviso por precio objetivo). **Build 8**: categorías probadas con un producto de cada tipo (Leroy Merlin,
  Foot Locker, Alcampo, Amazon); la revisión va en primer plano porque HyperOS la mataba. Icono nuevo elegido por el usuario (lupa con
  carrito, naranja y negro) en vectores con capa monocroma para Material You (`icono/generar.py`). **Build 11**: Travelpayouts probado con el token del usuario (código
  de ciudad TYO, no TOK; origen/destino por nombre con sugerencias) y Gemini solo cuando las tiendas dan poco. **Build 13**: cadena de IAs como en Chup Chup (`buscar/IA.kt`): Gemini y
  Mistral buscan en internet (Mistral probado con la clave de Chup Chup desde el PC); Tavily + Groq/Cerebras/
  OpenRouter leen. Botón «Importar claves de Chup Chup» (build 15; Chup Chup 18 las comparte
  con un permiso de firma, ver README de Seeker): lo pulsa el usuario, Claude no copia claves reales. **Build 17-18**: tipos «Hotel o apartahotel» y «Evento,
  museo o parque» (solo con la cadena de IAs; sin probar con precio porque Gemini y Mistral se quedaron sin cupo) y
  barra de cupo de cada IA (`buscar/Cupo.kt`, probada). Build 20: Brave de segundo buscador (corta enseguida y no da precios de las tiendas que bloquean; ver README). Pendiente (prometido
  al usuario): buscar a partir de un enlace de Amazon (EAN/modelo) en todas las tiendas y por foto (Gemini).
  Ojo: Chup Chup usa DuckDuckGo en `importar/BuscadorWeb.kt` y probablemente esa parte también haya dejado de ir.
- `radar-app/` → app **Radar** (paquete `com.catapult.radar`, workflow `radar-apk.yml`, release «Radar (build N)»,
  `radar-N.apk`, solo `arm64-v8a`), creada el 2026-12-21: el usuario pidió una estética moderna para la app de Play
  «Air Traffic» (`eu.flightapps.airtraffic`); no se toca ese APK (es de otro y su clave de Google Maps muere al
  refirmar), se hizo una propia. Tráfico aéreo en directo con MapLibre + OpenFreeMap (sin clave), adsb.lol
  (posiciones), adsbdb (rutas, sin ceros: IBE0151 → IBE151) y Planespotters (fotos, con autor). Detalles en su
  README. **Sin probar en el móvil.**
- `mi-dieta-app/` (workflow `mi-dieta-apk.yml`): solo se compila cuando cambia su carpeta. Antes se compilaba
  en cada push y su release salía como «Latest» tapando la de Catapult.
- `escudo-app/` → app **Calladito** (workflow `escudo-apk.yml`, release «Calladito (build N)»,
  `calladito-N.apk`, paquete `com.catapult.calladito`): Escudo como app independiente. **Compila la carpeta `escudo/` de
  Catapult sin copiarla**, así que `escudo/` no debe importar nada de fuera (lo que necesita pasa por
  `escudo/Enlaces.kt`). Los textos visibles con el nombre salen de `R.string.escudo_nombre`.
- `marquesina-app/` → app **P\*\*\* TUS** (así la quiere llamar el usuario; nombre en `strings.xml`), paquete
  `com.catapult.marquesina`, workflow `marquesina-apk.yml`, release «P\*\*\* TUS (build N)», `ptus-N.apk`. App no
  oficial de los autobuses urbanos de Santander que rehace la oficial (TUS, `es.santander.tusantander`) con datos
  abiertos de `datos.santander.es`: favoritos y widget Glance con tiempos en directo, cercanas, líneas, buscador,
  planificador con un transbordo y cuenta atrás de 60 min, saldo de la tarjeta (0,40 € por billete). Sin apartado
  «Más» (recarga, tarifas, objetos perdidos): el usuario no lo quiere, para eso usa la oficial.
  Detalles en su README. **Sin probar en el móvil.**
- `champions-app/` → app **Campeones**, que en el móvil se llama **Pokimon Shampions** (así la quiere el usuario; nombre en `strings.xml`) (paquete `com.catapult.campeones`, workflow `campeones-apk.yml`, release
  «Campeones (build N)», `campeones-N.apk`): Pokédex y creador de equipos de Pokémon Champions sin conexión, a
  partir de championslab.xyz (el usuario no quiere estadísticas de uso ni nada web; el tamaño del APK le da
  igual). Datos e imágenes en `app/src/main/assets`, generados con `scripts/extraer_datos.py`. Reglas: nivel
  50, 66 puntos de stat (32 máx. por stat), sin especie ni objeto repetido. Cuatro pestañas (Pokédex, Favoritos con sets
  guardados en `favoritos.json`, Equipos y Daño, una calculadora de daño como vgcmulticalc en `datos/Calculadora.kt`), cada una con su color (`ui/Tema.kt`, `enum Parte`). **Para el usuario es importante
  actualizarla con cada regulación nueva (~cada 3 meses)**: si lo pide (o pasa la web), ejecutar
  `python champions-app/scripts/extraer_datos.py [--web URL]` (necesita `pip install pillow`; sin `-I`, que
  ignora los paquetes del usuario), enseñarle el resumen de cambios y subir a `main`; o que lance el workflow
  `campeones-datos.yml` (Actions › «Campeones – actualizar datos»), que hace lo mismo y compila el APK.
  Si el script falla, la web ha cambiado la forma de algún dato: ajustar la función `buscar_…` que diga el
  error. Detalles en su README. **Sin probar en el móvil.**
- `dexteca-app/` → app **Dexteca** (paquete `com.catapult.dexteca`, workflow `dexteca-apk.yml`, release
  «Dexteca (build N)», `dexteca-N.apk`): WikiDex sin conexión **solo de videojuegos**. El usuario quiere las
  páginas **tal cual, con todas las fotos**, quitando solo anime, manga, películas y JCC. Como son varios GB, el
  APK no lleva contenido: el **móvil lo descarga** una vez (WorkManager, 1 página/s porque WikiDex da 429 si se
  va más rápido; ~2 h) y «Actualizar» solo baja lo cambiado. Estilo de Pokimon Shampions. Detalles en su
  README. **Sin probar en el móvil.**
- `espoti-app/` → app **Espoti** (paquete `com.catapult.espoti`, workflow `espoti-apk.yml`, release
  «Espoti (build N)», `espoti-N.apk`): reproductor de la música del móvil que importa listas de Spotify
  (API oficial con PKCE y *Client ID* propio del usuario, o CSV de Exportify) y las empareja con los archivos.
  Hecha desde cero tras revisar **PixelMusic** (APK de terceros que se cerraba): Media3 lleva el servicio en
  primer plano, el gestor de errores nunca se traga fallos, y Ajustes › «Informe de cierres» enseña
  `ApplicationExitInfo`. No reproduce audio de Spotify ni de YouTube. Detalles en su README. **Sin probar en el móvil.**
- `cucharon-app/` → app **Chup Chup** (antes Cucharón; carpeta y paquete `com.catapult.cucharon` sin cambiar,
  workflow `cucharon-apk.yml`, release «Chup Chup (build N)», `chupchup-N.apk`, solo `arm64-v8a`; icono: olla pixel
  art elegida por el usuario, regenerar con `icono/generar.py`): recetario que saca la receta de vídeos de TikTok,
  YouTube, Instagram… compartiéndolos con la app (el usuario quería algo como Organizeat que entienda
  español). El usuario la quiere **solo gratis** (sin API de pago) y **lo más potente posible**, con todas las
  fuentes: web enlazada (JSON-LD, también desde comentarios del autor), descripción, comentarios del autor,
  subtítulos, OCR de la portada (todo con yt-dlp/youtubedl-android); texto en pantalla (OCR de ML Kit) y audio
  (voz de Google del móvil, si no Vosk) solo si falta la receta; y como último recurso la misma receta en
  internet (DuckDuckGo). Traduce al español con ML Kit. Cola de importaciones, texto pegado. **Recetario con
  categorías** (de serie + propias, asignación automática). Extractor por reglas en `extraer/Extractor.kt` con
  pruebas JVM. «Copiar para Claude» usa su suscripción a mano (no la API). **Cadena de IAs gratis** (2026-12-14, tras ver en el móvil que las reglas sacaban recetas
  malísimas): Gemini ve el vídeo con la clave gratis del usuario y, si se agota, Groq (con Whisper), OpenRouter,
  Mistral y Cerebras leen los textos (`importar/IA.kt`, `Gemini.kt`); las reglas quedan de último recurso. Detalles en su README.
  **Probado en el móvil (build 10, 2026-12-14): saca las recetas perfectamente** con la cadena de IAs. Estética pixel
  art con la gata del usuario (`ui/Pixel.kt`, `ui/GatoCocinero.kt`). El usuario quiere subirla a una tienda en el futuro.
  Build 15 (2026-12-17): «Guardados de TikTok» (`ui/PantallaTikTok.kt`, web de TikTok en WebView; Google no deja
  iniciar sesión ahí, se entra por teléfono/SMS) **probado por el usuario: funciona y marca los ya importados**;
  importar varios enlaces en segundo plano con servicio en primer plano. El WebView necesita `MATCH_PARENT` (con
  WRAP_CONTENT, `100vh` vale 0 y TikTok sale en negro).
- `centralita-app/` → **Centralita** (paquete `com.example.centralitabridge`, workflow `centralita-apk.yml`, release
  «Centralita (build N)» con `centralita-N.apk` y `CentralitaPC.exe`): contestar, colgar y llamar con el móvil desde
  el PC (servidor TCP 8765 con token en el móvil, cliente tkinter en `pc/` por WiFi o USB con `adb forward`). Traída
  el 2026-12-21 desde un proyecto suelto; el usuario dice que no es de la empresa. Detalles en su README.
  **Probado por ADB en el Redmi 17 5G (build 1, 2026-12-21)**: el servicio arranca y, por USB, contesta (0,3 s) y
  cuelga una llamada real. Builds 2-4: modo oscuro en las dos apps, tono y voz de Windows (Helena) al entrar una
  llamada en el PC y arranque al encender (HyperOS lo bloquea si no se activa el «Inicio automático» de la app).
  Firma con la clave compartida desde la build 3. Acceso directo «Centralita PC» en el Escritorio del usuario con
  `pc/centralita.ico`. **Probado por el usuario (2026-12-21): funciona perfectamente.**
- `lanzadera-app/` (app **Lanzadera**, `com.catapult.lanzadera`): **ya no existe**, se unió a Catapult el
  2026-12-16 (ver «Pantalla de inicio» arriba). Probada antes por ADB en el **Redmi 17 5G** (build 9, HyperOS 4,
  Android 17, inicio de 5 × 8): copia de la pantalla de HyperOS, bloqueo del panel, barra de Google y gesto del
  Buscador. (En notas antiguas pone «POCO» por error: el móvil conectado era el Redmi.)
- `hercio-app/`: con su workflow.
- `widgets-app/` → app **Tesela** suelta (`com.tesela.widgets`, workflow `widgets-apk.yml`, release «Tesela – widgets
  (build N)», `tesela-N.apk`): se borró el 2026-12-17 al meterla en Catapult (`tesela/`, recursos `tesela_*`) y el
  usuario la pidió de vuelta el 2026-12-18 (restaurada de la build 9) con el widget nuevo «Resumen». Desde entonces hay
  dos copias del código: lo que se cambie en una hay que pasarlo a la otra (paquete `com.tesela.widgets` ↔
  `com.atajosbotones.app.tesela`, recursos sin prefijo ↔ `tesela_`, estilo `TextoWidget` ↔ `TeselaTexto`).
- `modo-silencio-app/` es la app antigua de Shh: está excluida de git en el equipo original y ya no se usa.
