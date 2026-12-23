# Catapult (atajos de botones, Shh, Escudo y Buscador)

> Antes se llamaba *Clic Clac*. Es la misma app (mismo paquete `com.atajosbotones.app`), así que se
> instala encima sin perder nada. Su icono es una catapulta sobre fondo naranja, y esa misma
> catapulta es el icono de todas sus notificaciones y de los mosaicos de atajos. Los mosaicos de
> Escudo, Buscador y Shh llevan su propio icono: un escudo, una lupa y una cara mandando callar.

App Android nativa (Kotlin + Jetpack Compose) que junta cuatro herramientas en una sola app, con
**un único servicio de accesibilidad**. Cada una es un apartado del **menú lateral** (botón ☰ arriba
a la izquierda): *Atajos*, *Rutinas*, *Shh*, *LED*, *Ecualizador*, *#ModoDiablo*, *Reposo*, *Escudo*, *Buscador*, *Permisos* y *Ajustes*. Cada
apartado se abre a pantalla completa.

1. **Atajos de botones y rutinas**: asigna **combinaciones de los botones de volumen** a acciones que
   tú defines. Puede abrir una app (por ejemplo, Google Wallet), abrir un enlace o acceso directo, o
   lanzar una **rutina** de varios pasos (linterna, No molestar, modo de sonido, multimedia, bloquear
   la pantalla, captura…).
2. **Shh** (antes la app *Modo silencio*): silencia los mensajes y llamadas de contactos concretos.
   Ver [Shh](#shh-modo-silencio).
3. **Escudo**, bloqueo de anuncios en todas las apps y en cualquier red. Ver
   [Escudo](#escudo-bloqueo-de-anuncios).
4. **Buscador** al estilo de Spotlight (también con su propio icono). Ver [Buscador](#buscador).

Shh y Escudo tienen cada uno un **botón en el Centro de control** (ajustes rápidos) que enciende y
apaga toda la función con un toque, una vez configurados en su apartado.

Antes eran apps separadas. Se han unido para que la accesibilidad deje de desactivarse: ahora
hay un solo servicio que vigilar y la VPN de Escudo mantiene viva la app (ver
[Si el servicio de accesibilidad se para solo](#si-el-servicio-de-accesibilidad-se-para-solo-hyperos)).

- Android 10 o superior (minSdk 29, targetSdk 36).
- **Rutinas automáticas** al estilo de Atajos de iOS: al llegar o salir de un lugar, al conectar un
  Wi-Fi o un Bluetooth, a una hora, al enchufar el cargador, con batería baja o al abrir una app.
- Los atajos y rutinas se guardan solo en el móvil (Room + DataStore) y no van en copias de
  seguridad. El permiso de Internet solo lo usa Escudo, para descargar sus listas y reenviar el DNS.
- Todos los textos están en español.

## Qué combinaciones reconoce

| Combinación | Ejemplo |
|---|---|
| Doble pulsación | ▼ ▼ → abrir Google Wallet |
| Triple pulsación | ▲ ▲ ▲ → No molestar |
| Mantener pulsado | mantener ▲ → linterna |
| Volumen + y − a la vez | ▲+▼ → captura de pantalla |
| Secuencia (2 a 6 pulsaciones) | ▲ ▼ ▲ → rutina «Coche»: No molestar + abrir Maps |
| Agitar el móvil | agitar → linterna |
| Dos golpes de nudillo | nudillo → rodear para buscar |
| Bajar dos o tres dedos | tres dedos → abrir una app |
| Doble o triple toque en la trasera | toc toc → abrir la cámara |

**Vibración** al estilo de iOS (`logica/Haptica.kt`, 2026-12-23): un solo golpe corto en los atajos, los gestos y la pantalla de
inicio, ajustable en *Ajustes › Vibración* (16 ms de serie, elegido por el usuario probando de 8 a 26). No se usa `performHapticFeedback`: HyperOS lo cambia por un doble golpe de
15 + 26 ms. El motor del Redmi 17 5G solo se enciende y se apaga (sin fuerza ni efectos), así que no puede igualar al Taptic
Engine: solo cambia la duración. El teclado es Gboard y tiene su propio ajuste en ms (estaba en 26).

**Agitar y toques atrás** usan el acelerómetro y solo funcionan con la pantalla encendida (también
en la de bloqueo): con la pantalla apagada habría que tener el móvil despierto todo el rato. El sensor
solo se escucha si algún atajo activo los usa. Los toques se reconocen por un golpe seco que empuja el
móvil hacia ti, con el móvil quieto justo antes; los toques en la pantalla van al revés y no cuentan.
No es tan preciso como el de los Pixel: en *Ajustes › Agitar y toques atrás* se ajusta la
sensibilidad y hay un modo de prueba que enseña lo que reconoce sin ejecutar nada.

El botón de encendido no se puede usar: Android no se lo entrega a ninguna app.

Además, los atajos pueden lanzarse sin botones:

- **Ajustes rápidos**: tres botones («Atajo 1/2/3») que se asignan en el apartado *Ajustes*.
- **Widget** de pantalla de inicio: al colocarlo eliges qué atajo ejecuta.

## Rutinas automáticas (apartado «Rutinas»)

Funcionan como las *Automatizaciones* de Atajos de iOS: **cuándo** + **qué hacer**.

**Cuándo (disparadores)**

| Disparador | Cómo lo detecta | Permisos |
|---|---|---|
| Llegar a un lugar / salir de él | Geovalla de Google Play Services, que vigila el sistema sin gastar batería en la app | Ubicación «Permitir todo el tiempo» |
| Conectar o desconectar un Wi-Fi (una red concreta o cualquiera) | Servicio de accesibilidad | Accesibilidad y ubicación (para leer el nombre de la red) |
| Conectar o desconectar un Bluetooth (coche, auriculares…) | Aviso del sistema, incluso con la app cerrada | Dispositivos cercanos |
| Hora del día y días de la semana | Alarma exacta | Alarmas y recordatorios |
| Enchufar o desenchufar el cargador | Aviso del sistema | — |
| Batería por debajo del N % | Servicio de accesibilidad | Accesibilidad |
| Abrir una app o salir de ella | Servicio de accesibilidad (solo mira el nombre de la app) | Accesibilidad |

**Opciones como en iOS:** *Preguntar antes de ejecutar* muestra un aviso con el botón «Ejecutar».
*Avisar al ejecutarse* muestra un aviso discreto cada vez que se ejecuta la rutina.

**Pasos disponibles** (también en los atajos de botones):

- **Abrir:** una app, un enlace o deep link, un acceso directo de otra app, otro de tus atajos o una de tus
  rutinas. Así una rutina también se puede lanzar con los botones, Ajustes rápidos o el widget: crea
  un atajo con el paso «Ejecutar una de tus rutinas» (se ejecutan sus pasos aunque la rutina esté
  desactivada).
- **Ajustes del móvil:** linterna, No molestar, modo de sonido, **volumen** (multimedia, tono,
  notificaciones o alarma, en %), **brillo** (en % o automático), multimedia y acciones del sistema.
- **Avisos y preguntas:**
  - **Mostrar un aviso**; al tocarlo puede abrir, por ejemplo, el panel del Wi-Fi.
  - **Preguntar Sí / No**; si respondes No, la rutina se detiene.
  - **Elegir de un menú**, donde cada opción tiene sus propios pasos.
  - Vibrar.
- **Lógica:**
  - **Si…** con *Entonces* y *Si no*. Puede comprobar si estás en un Wi-Fi o un Bluetooth
    concreto, si el móvil está cargando, si la batería está baja, la franja horaria, los días o
    No molestar. La condición se puede invertir.
  - **Repetir** N veces.
  - **Esperar** y **Detener aquí**.

  Los pasos de lógica se pueden anidar unos dentro de otros.

Las preguntas y los menús se abren en pantalla si estás usando el móvil. Si no, llegan como
notificación con botones y esperan tu respuesta hasta 10 minutos.

En el apartado hay **ideas para empezar**: *Llego a casa*, *Salgo de casa*, *En el coche* (con
menú de destino), *Hora de dormir*, *Cargando de noche* y *Batería baja*.

> **Wi-Fi, Bluetooth y datos móviles:** desde Android 10, ninguna app normal puede activarlos o
> desactivarlos por su cuenta. Las rutinas muestran un aviso que, al tocarlo, abre el panel del
> Wi-Fi o del Bluetooth, para cambiarlo con un toque. Hacerlo sin tocar nada requeriría Shizuku
> (permisos ADB).

## Compartir atajos y rutinas

Con el botón de compartir (en los apartados *Atajos* y *Rutinas*, en cada editor o en
*Ajustes › Compartir e importar*) se envían uno o varios atajos y rutinas como un archivo
`.clicclac` por WhatsApp, Telegram, correo… El archivo sale solo por la app que elijas.

- Si un atajo o una rutina usa «Ejecutar uno de tus atajos / rutinas», lo llamado se incluye solo.
- **No se envían datos personales:** la ubicación de las zonas, el nombre de tu Wi-Fi ni tus
  dispositivos Bluetooth (tampoco los de los pasos «Si»). Quien importa elige los suyos; hasta
  entonces la rutina avisa «falta elegirlo» y no se puede guardar.
- **Importar:** al tocar el archivo recibido se abre Catapult con una vista previa de lo que trae
  (y qué apps no tienes instaladas). También desde *Ajustes › Importar archivo*.
- Las rutinas se importan **desactivadas** para revisarlas antes. Los atajos se importan activos,
  salvo que su combinación de botones ya la use otro atajo tuyo.

## Lo que Android permite (y lo que no)

- **Pantalla encendida (también en la pantalla de bloqueo)**: funciona. Los botones se leen con un
  *servicio de accesibilidad* con `flagRequestFilterKeyEvents`.
- **Pantalla apagada**: no funciona. Android no entrega los botones a las apps con la pantalla
  apagada. Sin root no hay forma fiable de hacerlo.
- **Botón de encendido**: no se puede usar. El sistema no se lo pasa a ninguna app.
- **Móvil bloqueado**: si el atajo abre algo (app, enlace o acceso directo), la app muestra una
  pantalla transparente que pide desbloquear (huella o PIN) y después lo abre. Esto se puede
  desactivar en cada atajo. La linterna, el sonido, etc. funcionan sin desbloquear.
- **Retraso del volumen normal**: para distinguir una pulsación simple de una doble, la app
  retiene la pulsación unos 350 ms y, si no era un atajo, cambia el volumen igualmente. Solo afecta
  a los botones que usas en algún atajo. El tiempo se ajusta en *Ajustes*.
- **Llamadas**: durante una llamada, o mientras suena el teléfono, los botones funcionan como siempre.
- **Accesos directos**: los que aparecen al mantener pulsado un icono solo puede abrirlos el
  launcher. La app ofrece los accesos directos «clásicos» que las apps comparten con otras
  (marcar un contacto, una ruta…) y cualquier **enlace o deep link** (`https://…`, `geo:…`,
  `intent:…`).
- **Google Wallet**: HyperOS ya trae su propio atajo, que funciona incluso con la pantalla
  apagada: doble pulsación del botón de encendido. Búscalo en Ajustes con «botón de encendido» o
  «Wallet». Para pagar, Wallet pide igualmente el desbloqueo.
- **Toque en la parte trasera** de Xiaomi: solo ofrece acciones del sistema, no abre apps de
  terceros, así que no se puede usar como disparador.

## Si el servicio de accesibilidad se para solo (HyperOS)

HyperOS cierra con frecuencia las apps en segundo plano. Si cierra Catapult, Android deja su servicio
de accesibilidad **parado** (sigue saliendo activado en Ajustes, pero no hace nada) o lo **desactiva**.
No lo vuelve a arrancar hasta que lo desactivas y lo activas a mano. Para evitarlo, la app hace esto:

- **Un solo servicio de accesibilidad** para los botones, las rutinas y el gesto del Buscador. Antes
  eran dos apps con un servicio cada una, el doble de cosas que se podían caer.
- **Notificación fija «Catapult está activo»** (*Ajustes › Mantener Catapult activo*, activado por
  defecto). Convierte el proceso en servicio en primer plano, que HyperOS respeta mucho más.
  - Es de **importancia baja**: silenciosa, pero visible. Con la importancia mínima HyperOS la
    escondía y parecía que no estaba.
  - Si la quitas deslizándola (Android 14+ lo permite), **vuelve a aparecer al momento**.
  - Si el sistema la retira o falla la puesta en primer plano, se **reintenta en cada comprobación**.
- **Vigilante cada 10 minutos, también con la pantalla apagada.** Usa una alarma exacta que
  despierta el móvil y funciona en reposo (con «Alarmas y recordatorios» concedido; sin él, casi
  exacta). Android no deja despertar a una app en reposo más de una vez cada ~9 minutos, así que no
  se puede bajar de 10. En cada comprobación:
  - Vuelve a poner la notificación fija si falta.
  - Reactiva la accesibilidad si se ha parado (con el permiso de ADB).
  - Si no puede reactivarla, te avisa con una notificación que lleva directo a Accesibilidad. Tiene
    un botón «No avisar más» por si la has desactivado tú.

  Gasto: despertar el móvil unos segundos cada 10 minutos, menos de un 1 % de batería al día.
- **Escudo como ancla.** Con Escudo encendido (y mejor con «VPN siempre activa»), el sistema casi
  nunca cierra la app y, si lo hace, Android vuelve a arrancar la VPN. Mientras la VPN está en
  marcha, revisa la accesibilidad **cada 30 segundos** y la reactiva al momento.
- **Tarjeta en la pantalla principal** cuando está activado pero parado, con los pasos para arreglarlo.
- **Errores controlados.** Un fallo interno ya no cierra la app; el último error se guarda en *Ajustes*.
- **Muy recomendable:** concede una vez por ADB el permiso para que la app se reactive sola sin
  avisarte. Se mantiene entre actualizaciones (no si desinstalas):

  ```
  adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS
  ```

Aun así, revisa los ajustes de Xiaomi de la sección siguiente: inicio automático, batería «Sin
restricciones» y candado en recientes.

## Iconos (imagen propia en la pantalla de inicio)

Como la opción de Atajos de iOS de añadir a la pantalla de inicio con la imagen que quieras. En el menú
lateral › **Iconos** › «Nuevo icono»:

- **Qué abre**: una app o uno de tus atajos de Catapult.
- **Imagen**: de la galería (selector de fotos de Android, sin permisos). Se encuadra pellizcando y
  arrastrando la vista previa o con la barra «Tamaño». Si no eliges ninguna, se usa el icono de la app.
- **Forma**: redondeado, círculo, cuadrado o sin recortar (para PNG con transparencia).
- **Nombre**, y si se muestra debajo en el widget.
- **Dónde**: «Añadir como widget» (widget 1×1 «Icono», solo la imagen, sin marcas de Catapult; no entra en
  carpetas) o «Añadir como acceso directo» (icono normal que sí entra en carpetas; en Xiaomi necesita el
  permiso «Accesos directos en la pantalla de inicio»). Si el launcher no deja colocar el widget desde la app,
  se pone a mano: mantener pulsado el inicio › Widgets › Catapult › «Icono».

Al editar un icono guardado se cambian a la vez todos sus widgets y su acceso directo. Código en `iconos/`
(`Iconos` guarda la lista en SharedPreferences `iconos` y las imágenes en `files/iconos/`: `<id>.png` el icono
final y `<id>_origen.png` la foto para poder reencuadrarla; `w_<widgetId>` enlaza cada widget con su icono).
Probado en el móvil.

## Buscador

Buscador para Android al estilo de Spotlight de iOS: apps, contactos, documentos, ajustes del teléfono,
calculadora y búsqueda web, con fondo desenfocado sobre la pantalla de inicio. Está hecho sin Compose ni
AndroidX para que se abra al instante. Tiene **su propio icono** («Buscador») en el cajón de apps.

**Cómo se abre**

- **Gesto de deslizar hacia abajo** en la pantalla de inicio o en el cajón de apps. El servicio de
  accesibilidad pone una franja invisible solo mientras el launcher está delante. Al deslizar hacia
  abajo sobre ella se abre el buscador; los toques y deslizamientos normales se reenvían al launcher.
  La posición, el alto y el ancho de la franja se ajustan en *Ajustes del Buscador › Gesto de
  deslizar*.
- **Cajón de apps**: si la barra de búsqueda del cajón recibe el foco, o se abre el buscador del
  sistema de Xiaomi desde el launcher, se abre este en su lugar.
- **Asistente digital**: elegido como asistente, se abre al mantener pulsado inicio o encendido.
- **Mosaico** de ajustes rápidos, su icono y el apartado *Buscador* del menú lateral.

**Apps**: al abrirlo no salen apps sugeridas, solo la lista completa (plegada). Cuando lo que escribes
es una app instalada, el *Mejor resultado* trae dos opciones como en Spotlight: **Abrir** y **Abrir en
Ajustes** (su página en los ajustes del sistema). Al **mantener pulsada** la app o «Abrir» salen
**Añadir a la pantalla de inicio** y **Desinstalar** (en apps del sistema, *Desinstalar
actualizaciones* o nada). En Xiaomi, el acceso directo necesita que Catapult tenga el permiso
*Accesos directos en la pantalla de inicio* (Ajustes › Apps › Catapult › Otros permisos).

Sus ajustes (menú lateral › *Buscador*, o mantener pulsado su icono) permiten elegir qué se busca,
el tema y el desenfoque, y dar los permisos de contactos y archivos.

**Con Shizuku** (build 103; el usuario eligió estas ideas de una lista; código en `buscador/Indice.kt` y
`buscador/Espacio.kt`, la orden pasa por `EnlacesBuscador.shell`, que rellena `lanzadera/Lanzadera.kt` con
`Consola`):

- **Todo el almacenamiento**: índice propio hecho con `find /storage/emulated/0/ -type f -printf` (unos 8 s
  para ~36.000 archivos en el Redmi), guardado en `files/buscador_indice.tsv` y rehecho por detrás si tiene más
  de 10 min. Ve también `Android/data`, `Android/obb` y lo que tiene `.nomedia`; deja fuera lo oculto (con
  punto) y las cachés de las apps. Los archivos de `Android/data`/`obb` se abren copiándolos con Shizuku a la
  carpeta externa de la app (FileProvider `abrir/`); el resto, directo (`external-path`). Sin Shizuku se sigue
  usando MediaStore como antes.
- **Filtros en el texto** (`Indice.filtro`): tipo (`pdf`, `fotos`, `videos`, `musica`, `documentos`, `apk`,
  `zip`, `.ext`), fecha (`hoy`, `ayer`, `esta semana`, `la semana pasada`, `este mes`, `el mes pasado`,
  `este año`, `diciembre [2025]`, `año 2024`), tamaño (`> 100 mb`, `menos de 1 gb`, `grandes`) y carpeta
  (`descargas`, `capturas`, `camara`, `whatsapp`, `telegram`, `carpeta:ruta`). Debajo de «Archivos · N» salen
  los filtros entendidos; «Ver más» enseña 50.
- **«espacio»** (también «almacenamiento», «limpiar», «cache»…): libre/total, **borrar la caché de todas las
  apps** (`pm trim-caches`, con confirmación; solo caché), archivos y carpetas que más ocupan (tocar una
  carpeta busca dentro, por tamaño) y apps que más ocupan (`dumpsys diskstats`, que el sistema mide una vez al
  día).
- **Mantener pulsada una app**: además de lo de antes, *Información* (versión, fechas, de dónde se instaló,
  tamaños), *Extraer el APK* (a `Download/Catapult/`; si va en partes, una carpeta con todas), *Forzar
  detención* y *Congelar* (`pm disable-user`; se descongela buscando «congeladas»).
- **Mantener pulsado un archivo**: abrir, compartir, copiar la ruta y borrar (con confirmación, sin papelera).

**Build 105** (el usuario eligió estas tres de una lista de ideas «para móviles de pocos recursos»):

- **Autocongelación** (`buscador/Autocongelar.kt`, como Ice Box/Hail): las apps de la lista se **suspenden**
  (`am force-stop` + `pm suspend --user 0`, con Shizuku) un minuto después de apagar la pantalla, y se
  descongelan (`pm unsuspend`) al abrirlas desde la pantalla de inicio (`lanzadera/Apps.abrir`) o el Buscador.
  Suspender, y no desactivar, para que sigan en el cajón y en el inicio. Sin servicio: un receptor de
  `SCREEN_OFF`/`SCREEN_ON` registrado en `AtajosApp`. Se añade manteniendo pulsada una app en el Buscador
  (*Autocongelar al apagar la pantalla*); buscar «autocongelar» o «congeladas» enseña la lista con «Congelarlas /
  Descongelarlas todas ahora». Ojo: si se abre una app autocongelada desde otro sitio (una notificación, la
  multitarea, un enlace), el sistema dice que está pausada; hay que abrirla desde Catapult. Mientras está
  congelada no llegan sus notificaciones (por eso no conviene para mensajería).
- **«batería»** (`buscador/Bateria.kt`): nivel, ciclos y salud si el móvil los da (`EXTRA_CYCLE_COUNT` de Android
  14, o `/sys/class/power_supply/battery/` con Shizuku), y lo que gasta cada app desde la última carga
  (`dumpsys batterystats`, sección «Estimated power use», `UID u0aNNN: mAh`) con las veces que despertó el móvil
  (`dumpsys alarm`, «Top Alarms»). Tocar una app: forzar detención, autocongelar o sus ajustes. Formatos
  comprobados en el Redmi (HyperOS): «Capacity: N, Computed drain: X», `UID u0aNNN: mAh` y
  `N wakeups, N alarms: u0aNNN:paquete` coinciden con las expresiones regulares.
- **Comandos** (`logica/ComandosBuscador.kt`, por `EnlacesBuscador.comandos`): escribir «linterna», «wifi»,
  «avión», «no molestar», «silencio», «girar»… (las funciones de los botones de la pantalla de bloqueo,
  `profundidad/Botones.funciones`) o el nombre de una rutina o un atajo, y tocarlo en «Comandos» lo ejecuta con
  el motor de las rutinas.

**Probado por ADB en el Redmi (build 105, 2026-12-17)**: el comando «Linterna» la enciende y la apaga, «Wi-Fi
(con Shizuku)» la apaga y la vuelve a encender, «rutina» y «atajo» listan las del usuario y el atajo LUMUS
(linterna) funciona; tras ejecutar, el Buscador se cierra. Autocongelación con Brújula: a los 30 s de apagar la
pantalla seguía sin congelar y a los 75 s estaba suspendida (`suspended=true`); al abrirla desde el Buscador se
descongeló y se abrió. «batería» (también por ADB): nivel, 15 ciclos y 8340 mAh de capacidad, gasto por app y despertares bien leídos.
Arreglado en la build siguiente: salía «Sistema Android» (UID 1000) en los despertares, con «Forzar detención»; ahora
se quitan los UID del sistema también ahí, y (build 108) solo salen apps con icono en la lista de apps (en la 107 aún
salían «UI del sistema» y los servicios de Google Play). Android pone la cuenta a cero al cargar, así que con el móvil enchufado
el total sale ≈ 0: en vez de «0 mAh en total» se explica. Icono de batería en el resumen. Abrir una app autocongelada desde el cajón (Brújula, build 107): se descongela y se abre al momento, sin el aviso
de «pausada». Parecía que el icono se quedaba gris tras descongelarla, pero no: el sistema da al launcher otro
icono de Brújula (claro, como el de Ajustes) que el del Buscador (oscuro), y el Buscador reutiliza el del cajón
cuando ya está dibujado. Comprobado en la build 109 (congelar con «Congelarlas todas ahora», cajón, abrir): el
icono es el mismo antes, durante y después. Aun así `Apps` escucha `onPackagesSuspended/Unsuspended` y lo
vuelve a dibujar, por si alguna app cambia de icono al suspenderla.

### En Play Store (build 112, 2026-12-17)

`buscador/PlayStore.kt`: con 3 letras o más sale «En Play Store» con 6 apps (icono, desarrollador, valoración y
«Instalada» si ya está). Lee la página de búsqueda de `play.google.com` (no hay API pública): unos 200 kB
comprimidos por búsqueda, leídos a trozos hasta tener 6 tarjetas. Dos formas de tarjeta: la de la lista
(`DdYX5`, `wMUdtb`, `w2kbF`) y la grande de cuando el nombre coincide (`vWM94c`, `LbQbAe`); si Google cambia la
página, ajustar las dos expresiones `TARJETA` y `DESTACADA`. Con wifi busca sola al dejar de escribir (700 ms);
con datos móviles solo al tocar «Buscar aquí». Resultados e iconos en memoria. Tocar una abre su ficha en Play
Store (`setPackage("com.android.vending")`, si no sale «Abrir con» cuando hay otra tienda). Se apaga con «Buscar
en la web». **Probado por ADB (build 112)**: «linterna» y «whatsapp» (con la tarjeta grande y «Instalada»).

**Probado por ADB en el Redmi (build 103)**: «pdf» encuentra los 269 PDF (también los de los datos de Telegram),
«espacio» (libre, caché ≈ 7,7 GB, archivos, carpetas y apps que más ocupan), «videos grandes» (filtros bien
entendidos; no había ninguno) e «Información» y «Extraer el APK» de una app (dos partes, en una carpeta). Sin
probar: borrar la caché, congelar/descongelar, forzar la detención, abrir y borrar archivos de `Android/data`.

**HyperOS 4**: el sistema se queda el deslizamiento hacia abajo en el inicio para bajar las notificaciones
o el centro de control. La franja ahora (1) se vuelve a evaluar al acabar las animaciones y no da por tapado
el inicio por ventanas del sistema transparentes si el inicio sigue con el foco, y (2) si el sistema le roba
el gesto a mitad (`ACTION_CANCEL`) y ya iba hacia abajo, abre el Buscador igualmente y sube el panel con
`GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE`. Probado (build 39): el problema real era que la franja tardaba
en aparecer al volver al inicio, porque la ventana de la app que se cierra sigue encima toda la animación.
Desde la build 40 la franja se pone en cuanto el launcher avisa (`TYPE_WINDOW_STATE_CHANGED`) o recibe el
foco, y se quita en cuanto otra app se pone delante.

**Límites**: ninguna app puede leer los gestos del launcher de HyperOS sin ser el launcher, por eso se
usa la franja invisible. Dentro de ella, mantener pulsado y arrastrar iconos no funciona igual. El
desenfoque necesita Android 12+ con el desenfoque entre ventanas activado.

## Escudo (bloqueo de anuncios)

Bloquea anuncios y rastreadores en **todas las apps** y en **cualquier red** (WiFi, datos, roaming),
sin root. Se abre desde el menú lateral › *Escudo*. Dentro, *Añadir al Centro de control* pone un
botón en los ajustes rápidos que enciende y apaga todo el bloqueo (VPN, listas y registro) con un
toque.

**Cómo funciona**: crea una **VPN local**, sin ningún servidor externo, que solo captura el DNS.

1. Android manda las consultas DNS a `10.111.222.2`, una dirección que solo existe dentro de la VPN.
2. Si el dominio (o un dominio padre) está en las listas, Escudo contesta `0.0.0.0` y el anuncio no
   carga.
3. Si no, reenvía la consulta al DNS de salida elegido por un socket que sale por la red real.

El resto del tráfico no pasa por la app, así que no frena la conexión. Las listas se guardan como
hashes de 64 bits ordenados: 8 bytes por dominio.

**Funciones**

- **Listas**: StevenBlack y AdGuard DNS (activas por defecto), HaGeZi Pro, HaGeZi Amenazas, telemetría
  de fabricantes y servicios (Xiaomi, Samsung, Huawei/Honor, OPPO/Realme/OnePlus, Vivo, Apple, Amazon,
  Microsoft y TikTok; listas «native» de HaGeZi) y listas propias por URL (hosts, dominios sueltos o
  `||dominio^`). Se actualizan solas una vez al día.
- **App suelta**: la misma carpeta `escudo/` se compila también como app independiente en
  `../escudo-app/` (ver su README). Por eso `escudo/` no importa nada del resto de Catapult: lo que
  necesita de fuera pasa por `escudo/Enlaces.kt`.
- **Registro** de las últimas 500 consultas; al tocar un dominio se puede permitir o bloquear siempre.
- **Dominios permitidos y bloqueados** a mano.
- **Bloquear DNS cifrado de las apps** (DoH y DNS públicos fijos), para que nadie se salte el filtro.
- **DNS de salida**: Cloudflare, Quad9, Google, AdGuard o el de la red.
- **Apps excluidas** del filtro.
- **Notificación** con contador y botón de pausa, **mosaico** y compatibilidad con **«VPN siempre
  activa»** (en Ajustes › VPN aparece como *Catapult*).

**Límites**

- Android solo permite **una VPN a la vez**.
- Los anuncios que vienen del mismo servidor que el contenido (YouTube, Instagram, Twitch) no se
  pueden quitar por DNS.
- Con «DNS privado» en un servidor concreto, Android lo usa en lugar del filtro. La app lo detecta y
  avisa.
- Google Play no admite apps que bloqueen anuncios de otras apps; esta se instala como APK.

## Shh (modo silencio)

Imita los modos de concentración de iOS, pero **para contactos concretos**: mientras Shh está activo,
los mensajes de WhatsApp, WhatsApp Business, Telegram y SMS de las personas elegidas desaparecen al
instante y sus llamadas suenan en silencio. Todo queda en una bandeja interna para revisarlo después.

- **Perfiles** (Trabajo, Dormir…) con su lista de contactos, elegidos de la agenda.
- **Mensajes**: un `NotificationListenerService` cancela la notificación si el remitente coincide (por
  nombre o por las últimas cifras del número) y la guarda en la bandeja.
- **Llamadas**: con el rol de filtrado de llamadas, suenan en silencio sin rechazarlas.
- **Bandeja** agrupada por contacto, con botón para abrir la conversación.
- **Aviso fijo** «Shh activo» con botón para desactivar, y un **resumen** al terminar.
- **Horarios** opcionales para activar un perfil a ciertas horas y días.
- **Centro de control**: icono de las tijeras («Shh»). Botón *Añadir al Centro de control* en sus
  ajustes (Android 13+); si no funciona, añádelo a mano desde el lápiz del Centro de control.

Permisos que necesita (los pide su configuración inicial): contactos, **Acceso a notificaciones** para
*Catapult* (en Xiaomi antes hay que *Permitir ajustes restringidos*), el rol de **filtrado de
llamadas** para *Catapult* y, si usas horarios, alarmas exactas.

**Si tenías la app Modo silencio**: los perfiles y la bandeja **no se pasan** a Catapult; vuelve a
elegir los contactos en Shh y desinstala la app antigua (`com.modosilencio.app`) para que no
silencien las dos a la vez. Lo mismo con la app Buscador antigua.

## LED (luz de notificaciones de colores)

Pensado para el LED RGB trasero del Redmi 17 5G. **Sin probar todavía en el móvil.**

- **LED trasero** (tarjeta de arriba): elige entre *Apagado*, *Solo notificaciones* y *Notificaciones y
  carga*. Escribe `global settings_strip_light_enable` (`0`, `1` o `2`), averiguado por ADB en el Redmi 17
  5G con HyperOS 3: el interruptor de Ajustes solo pone `0` o `2`, pero el `1` (avisa de notificaciones y
  **no se enciende al cargar**) funciona, comprobado a mano. *Mantener este modo* lo repone si alguien lo
  cambia (observador del ajuste mientras vive el proceso, y al arrancar la app). Necesita
  `WRITE_SECURE_SETTINGS`.

- **Colores por contacto o por app**: «Ana en rosa», «Telegram en azul». Si una notificación encaja con un
  contacto y con una app, manda el contacto. El contacto se reconoce igual que en Shh (nombre o últimas
  cifras del número), en cualquier app.
- **Cualquier color**, no solo los del sistema: tono, saturación e intensidad con barras, código `#RRGGBB`
  y diez colores rápidos. Botón *Probar en el LED* (se ve al apagar la pantalla).
- **Cómo lo hace**: una app no puede encender el LED directamente (sin root), pero sí elegir el color de la
  luz de sus notificaciones. Cuando llega una notificación con regla, Catapult publica a su lado una
  notificación **sin sonido ni vibración** («Luz LED · WhatsApp») en un canal con ese color; Android
  enciende el LED con la última notificación que pide luz. Al tocarla se abre lo mismo que la original, y
  desaparece sola cuando la original se va. Hay un canal por color, agrupados en «LED de colores».
- Usa el **acceso a notificaciones de Shh** (no pide otro). Si Shh silencia un mensaje, no se enciende.
- **Apagar el LED al cargar** (para otros móviles; en el Redmi basta con *Solo notificaciones*): HyperOS enciende el LED al cargar si la luz está activada y no deja
  separarlo. Si se conoce el ajuste interno que enciende el LED (tabla, nombre y valores; se averiguan por
  ADB, ver notas del proyecto), Catapult lo pone a «apagado» al enchufar y lo repone al desenchufar.
  Necesita `WRITE_SECURE_SETTINGS` y **solo funciona si el ajuste está en `secure` o `global`**: Android no
  deja a ninguna app cambiar ajustes ocultos de `system`.

Límites: si HyperOS ignora el color que piden las apps y aplica su propia paleta, no hay forma de
evitarlo sin root. La «luz de notificación» tiene que estar activada en los ajustes del móvil.

## Ecualizador (antes Auriculares)

**Ecualizador** de 10 bandas con preajustes, con `DynamicsProcessing`, para **todo el sonido del móvil**
(altavoz, cable o Bluetooth; desde 2026-12-11 ya no hace falta tener los AirPods conectados). Se aplica a la
sesión global (0) si el sistema lo permite y a las sesiones que anuncian los reproductores, y se vuelve a
aplicar al cambiar de salida de audio. El paquete sigue llamándose `auriculares/` y las opciones
SharedPreferences `auriculares`.

Historial de los AirPods: **Quitado (2026-12-06)**: batería por el anuncio Bluetooth LE de Apple (proximity pairing, tipo `0x07`),
widget «Batería AirPods», ventana al abrir el estuche, notificación y aviso de batería baja, y pausa al
quitarse un auricular. Probado en el Redmi 17 5G con AirPods Pro: con un filtro solo por fabricante `0x004C`
llegaban anuncios de Apple (de «Buscar» y AirPlay, lejanos), pero **ningún mensaje `0x07` de los AirPods**, ni
puestos ni con el estuche abierto al lado; y la batería tampoco llega por HFP (Ajustes no la muestra). La pausa
dependía del mismo anuncio (sensores de oreja). Si algún día se retoma: el código está en el historial de git
(commits «Auriculares: …» hasta la build 23, con una tarjeta de diagnóstico de los anuncios en crudo). Ojo: en
ese móvil el filtro por hardware con datos y máscara (`[0x07]`/`[0xFF]`) daba 0 resultados; hay que filtrar
solo por fabricante. Se quitó también el permiso `BLUETOOTH_SCAN`.

No se puede sin root: batería y sensores de oreja con estos AirPods, cambiar cancelación de ruido / modo
ambiente, renombrarlos o cambiar gestos (protocolo privado AAP sobre L2CAP, que Android no deja abrir).

## Barra de navegación (quitada)

Hubo una barra de navegación propia encima de la del sistema (paquete `barra/`, hasta la build 40). Se
quitó el 2026-12-11 porque el usuario ya no la usaba; el código está en el historial de git. Si con ella se
ocultó el indicador de gestos (`global hide_gesture_line` = `1`), sigue oculto: se vuelve a enseñar con
`adb shell settings put global hide_gesture_line 0` o desde las opciones de pantalla completa de HyperOS.

## Paso «Girar la pantalla automáticamente»

`Paso.Rotacion` (encender, apagar o alternar) escribe `Settings.System.ACCELEROMETER_ROTATION` con el permiso
«Modificar ajustes del sistema» (el mismo del brillo). Al apagarlo pone antes `USER_ROTATION` a la orientación
actual, como el botón del sistema. Típico: rutina «al abrir X → encender» y su contraria «al salir de X → apagar».

## Rutinas: «Crear rutina contraria»

Botón en el editor de una rutina (`datos/Contraria.kt`). El borrador pasa a ser una rutina nueva (id 0) con el
«cuándo» al revés (llegar↔salir, conectar↔desconectar, enchufar↔desenchufar, abrir↔salir de una app) y los
pasos deshechos en orden inverso: encender↔apagar (linterna, No molestar, conexiones), silencio/vibración →
sonido, congelar↔descongelar. Lo que no tiene contrario (hora, batería baja, abrir apps, volumen, brillo,
avisos…) se deja como está o fuera y se avisa en un diálogo. La original no se toca hasta pulsar «Guardar».

## Shh: «Silenciar a todos menos a estos»

(Los perfiles se llaman ahora «modos de concentración» y también cambian la pantalla de inicio, el cajón y el bloqueo, y se
encienden con rutinas: ver PANTALLA-DE-INICIO.md › «Modos de concentración».)

En la pantalla principal de Shh, «A quién silencia»: además de lo normal (silenciar a los contactos de la
lista) un perfil puede estar en modo **solo estos** (`shh/logica/ModoSolo.kt`, SharedPreferences `shh_solo`,
sin tocar Room). Entonces solo suenan las llamadas y mensajes (WhatsApp, Telegram, SMS) de la lista; el resto,
incluidos números desconocidos y ocultos, se silencia y va a la bandeja. Las notificaciones de otras apps no se
tocan (para eso, «Apps sin notificaciones»). **Sin probar en el móvil.**

## Más cosas con Shizuku

- **Pasos nuevos de rutinas y atajos** (`logica/Poderes.kt`): «Datos, wifi, avión, Bluetooth o ubicación»
  (`svc data`, `cmd wifi set-wifi-enabled` con respaldo `svc wifi`, `cmd connectivity airplane-mode`,
  `svc bluetooth`, `cmd location set-location-enabled`; encender, apagar o alternar) y «Cerrar o congelar una
  app» (`am force-stop`, `pm disable-user` / `pm enable`). Sin Shizuku en marcha, el paso avisa y sigue.
- **Permiso de ADB sin PC**: si a Catapult le falta `WRITE_SECURE_SETTINGS` (p. ej. tras reinstalar) y Shizuku
  está en marcha, `Vigilante.concederPermisoConShizuku` hace `pm grant` él mismo (también al arrancar Shizuku).
- **Shh › Apps sin notificaciones** (`shh/logica/BloqueoApps.kt`, Android 13+): reglas app + horario + días.
  Durante el horario `appops set <app> POST_NOTIFICATION ignore`; al terminar, el modo que tenía. Alarma exacta
  en cada inicio y fin (`ReceptorBloqueoApps`) y repaso al arrancar Shizuku. SharedPreferences `shh_bloqueo_apps`.
  **Sin probar en el móvil.**

## #ModoDiablo › Ajustes por juego

`diablo/AjustesJuegos.kt` (SharedPreferences `diablo_juegos`, Android 13+): para cada juego o app, modo
(estándar, rendimiento, batería, personalizado), resolución (30–100 %, de 5 en 5) y límite de fps, con las
mismas órdenes que antes se daban por ADB: `cmd game set --mode <m> --downscale <x> --fps <n> <app>` +
`cmd game mode <m> <app>`; «Quitar» hace `cmd game reset`. Ojo: `cmd game set --mode` solo acepta el **número** del
modo (1 estándar, 2 rendimiento, 3 batería, 4 personalizado; con el nombre da `NumberFormatException`) y los fps
válidos son 30, 45, 60, 90 y 120. El editor enseña lo que tiene puesto ahora
(`cmd game list-modes` / `list-configs`) y, si lo entiende, rellena los valores con ello.
Android los guarda solo; Catapult los repone al arrancar Shizuku y al apagar el #ModoDiablo.
**Arreglo**: el apagado del #ModoDiablo ponía siempre `cmd game mode standard <juego>`, lo que borraba la
resolución y los fps puestos por ADB; ahora solo deshace el modo «rendimiento» si lo puso él
(`modo_juego_tocado`), y si el juego tiene ajustes propios el encendido no los pisa. **Sin probar en el móvil.**

## Escudo › Herramientas avanzadas (solo Catapult, con Shizuku)

Fila «Herramientas avanzadas» en Escudo (`escudomas/`, fuera de `escudo/` para que Calladito siga compilando:
`Enlaces.abrirHerramientas` es null en la app suelta y la fila no sale).

- **Cortafuegos por app** (Android 13+): `cmd connectivity set-chain3-enabled true` +
  `set-package-networking-enabled false <app>`. Sin VPN. Android lo olvida al reiniciar: `AtajosApp` lo
  repone con `Shizuku.addBinderReceivedListenerSticky` en cuanto Shizuku arranca. Lista en SharedPreferences
  `escudo_mas`.
- **DNS privado del sistema** (`private_dns_mode=hostname`, `private_dns_specifier`): AdGuard, AdGuard
  Familia, Mullvad con bloqueo u otro (NextDNS). Con el permiso de ADB de Catapult o, si no, por Shizuku.
  «Apagado» lo deja en `opportunistic` (automático). Con el DNS privado puesto, la VPN de Escudo no ve las
  consultas.
- **Servicios de anuncios de Xiaomi** (MSA, systemAdSolution, analytics, daemon, hybrid, Facebook
  preinstalado): interruptor con `pm disable-user` / `pm enable` (`pm install-existing` si se quitó por ADB).
  Temas sigue funcionando sin ellos. **Sin probar en el móvil.**

## Reposo (como el StandBy de iOS)

Sección **Reposo** (paquete `reposo/`, rehecha el 2026-12-17 para parecerse lo más posible a StandBy): con el móvil
**cargando, en horizontal, quieto y bloqueado**, se enciende a pantalla completa encima del bloqueo.

- **Detección** (`Reposo.kt`): receptor de carga en tiempo de ejecución; solo mientras carga y con la opción
  encendida se escucha el acelerómetro, con un `WakeLock` parcial. «Horizontal» = gravedad en el eje X, 2,5 s
  quieto. La pantalla se abre desde el servicio de accesibilidad. Desenchufar o girar el móvil la cierra.
- **Pantalla** (`ReposoActivity` + `VistaReposo`, Canvas sin Compose; dibujo en `PintorReposo`, datos en
  `DatosReposo`): tres páginas que se pasan deslizando a un lado, como en iOS:
  - **Widgets**: dos pilas (izquierda y derecha) que se deslizan arriba y abajo por separado: Reloj de agujas,
    Calendario, Fecha, Agenda (`CalendarContract`, con el color de cada calendario), Tiempo (el de los widgets de
    Catapult, `AlmacenTiempo`), Música (sesión multimedia de la notificación, con botones), Batería (anillo y hora
    a la que se llena, `computeChargeTimeRemaining`) y Alarma. Qué va en cada pila se elige en Catapult.
  - **Fotos**: las que elige el usuario con el selector del sistema (permiso persistente, no lee la galería), con
    la hora encima; cambian solas, al tocar o al deslizar.
  - **Reloj**: cinco estilos que se cambian deslizando arriba y abajo: Digital, Analógico, Mundial (Londres, Nueva
    York, Tokio y Sídney), Solar (el cielo cambia con la hora) y Flotante (cifras de colores que se mecen).
  - Recuerda la página, el widget de cada pila y el estilo (`PosicionReposo`).
- **Notificaciones**: las nuevas salen a pantalla completa con el icono de la app; lo que dicen, según «Enseñar lo
  que dicen» de la pantalla de bloqueo (`NotifBloqueo`). Tocar la abre tras desbloquear. Arriba, los iconos de las
  apps con notificaciones pendientes.
- **Modo noche**: todo en rojo tenue (filtro de color en la capa de la vista) y brillo al mínimo, con el sensor de
  luz, de 23 a 7 o nunca.
- **Colores**: un color principal y el de cada parte (`ColorReposo`: fondo, textos, títulos, cifras de cada estilo,
  esfera, agujas, segundero, círculo de hoy, batería, controles, hora de las fotos, avisos…), con el selector de
  colores de Catapult. Cada uno sigue al principal o al de serie hasta que se cambia (preferencias `c_<NOMBRE>`).
  Interruptor **Material You** (de serie en Android 12+, preferencia `material_you`): el principal, la esfera, los
  fondos de los anillos, los textos secundarios y la batería salen del fondo de pantalla (`PrefsReposo.conYou`, no se
  guardan); los cambiados a mano mandan.
- **Mascotas pixel art** (`Sprites.kt`, originales): pasean por abajo en los widgets y el reloj.
- **Salir**: mantener pulsado pide desbloquear (como en iOS) o el botón Atrás. Todo se desplaza unos píxeles cada
  minuto contra las marcas.
- Opciones en SharedPreferences `reposo`. **Probado por ADB (builds 127-128)**: las tres páginas, las dos pilas con
  todos los widgets, los cinco estilos, la mascota y el selector de colores. Falta: fotos, notificaciones, modo noche
  y que se abra solo al cargar en horizontal.

## #ModoDiablo › Ajustes por juego

`diablo/AjustesJuegos.kt` (SharedPreferences `diablo_juegos`, Android 13+): para cada juego o app, modo
(estándar, rendimiento, batería, personalizado), resolución (30–100 %, de 5 en 5) y límite de fps, con las
mismas órdenes que antes se daban por ADB: `cmd game set --mode <m> --downscale <x> --fps <n> <app>` +
`cmd game mode <m> <app>`; «Quitar» hace `cmd game reset`. Ojo: `cmd game set --mode` solo acepta el **número** del
modo (1 estándar, 2 rendimiento, 3 batería, 4 personalizado; con el nombre da `NumberFormatException`) y los fps
válidos son 30, 45, 60, 90 y 120. El editor enseña lo que tiene puesto ahora
(`cmd game list-modes` / `list-configs`) y, si lo entiende, rellena los valores con ello.
Android los guarda solo; Catapult los repone al arrancar Shizuku y al apagar el #ModoDiablo.
**Arreglo**: el apagado del #ModoDiablo ponía siempre `cmd game mode standard <juego>`, lo que borraba la
resolución y los fps puestos por ADB; ahora solo deshace el modo «rendimiento» si lo puso él
(`modo_juego_tocado`), y si el juego tiene ajustes propios el encendido no los pisa. **Sin probar en el móvil.**

## Escudo › Herramientas avanzadas (solo Catapult, con Shizuku)

Fila «Herramientas avanzadas» en Escudo (`escudomas/`, fuera de `escudo/` para que Calladito siga compilando:
`Enlaces.abrirHerramientas` es null en la app suelta y la fila no sale).

- **Cortafuegos por app** (Android 13+): `cmd connectivity set-chain3-enabled true` +
  `set-package-networking-enabled false <app>`. Sin VPN. Android lo olvida al reiniciar: `AtajosApp` lo
  repone con `Shizuku.addBinderReceivedListenerSticky` en cuanto Shizuku arranca. Lista en SharedPreferences
  `escudo_mas`.
- **DNS privado del sistema** (`private_dns_mode=hostname`, `private_dns_specifier`): AdGuard, AdGuard
  Familia, Mullvad con bloqueo u otro (NextDNS). Con el permiso de ADB de Catapult o, si no, por Shizuku.
  «Apagado» lo deja en `opportunistic` (automático). Con el DNS privado puesto, la VPN de Escudo no ve las
  consultas.
- **Servicios de anuncios de Xiaomi** (MSA, systemAdSolution, analytics, daemon, hybrid, Facebook
  preinstalado): interruptor con `pm disable-user` / `pm enable` (`pm install-existing` si se quitó por ADB).
  Temas sigue funcionando sin ellos. **Sin probar en el móvil.**

## Reposo (como el StandBy de iOS)

Sección **Reposo** (paquete `reposo/`): con el móvil **cargando, en horizontal, quieto y bloqueado** (pantalla
apagada o en la de bloqueo), se enciende a pantalla completa un reloj grande encima del bloqueo.

- **Detección** (`Reposo.kt`): receptor de carga en tiempo de ejecución; solo mientras carga y con la opción
  encendida se escucha el acelerómetro, con un `WakeLock` parcial para que funcione con la pantalla apagada
  (enchufado, el gasto da igual). «Horizontal» = gravedad en el eje X (`|x| > 6`, `|y| < 3.5`, `|z| < 8`: de
  lado, de pie o algo inclinado, no tumbado), 2,5 s sin moverse. La pantalla se abre desde el servicio de
  accesibilidad (excepción a la prohibición de abrir actividades desde segundo plano).
- **Pantalla** (`ReposoActivity` + `VistaReposo`, Canvas sin Compose): `showWhenLocked`, `turnScreenOn`,
  pantalla siempre encendida, horizontal. Un toque la quita y pide desbloquear; no vuelve hasta cambiar de
  postura o reenchufar. Desenchufar o girar el móvil la cierra. «Probar ahora» la abre sin condiciones.
- **Diseños**: Clásico (reloj a la izquierda, columna con alarma, agenda y notificaciones), Centrado, Mínimo y
  Píxel (cifras de 3×5 cuadraditos). Colores del reloj y de los textos a elegir; fondo negro (OLED).
- **Datos**: próxima alarma (`AlarmManager.nextAlarmClock`), eventos de las próximas 36 h (`READ_CALENDAR`,
  `CalendarContract.Instances`) y notificaciones pendientes del lector de Shh
  (`FiltroNotificacionesService.activas()`), con opción de ocultar el contenido.
- **Mascotas pixel art** originales (`Sprites.kt`: gato, fantasmita, slime, pajarito, llamita o todas): dos
  fotogramas cada una, van y vienen por abajo a ~12 imágenes/s.
- **Cuidado de la pantalla**: todo se desplaza unos píxeles cada minuto. **Modo noche** (23–7 h): rojo tenue y
  brillo al mínimo; las mascotas también se tiñen de rojo.
- Opciones en SharedPreferences `reposo`. **Sin probar en el móvil.**

## #ModoDiablo (todo para el juego)

Botón 😈 del centro de control (paquete `diablo/`): con un juego abierto, se baja el panel y se toca.
Catapult cierra todas las demás apps (`am force-stop`) y les quita el permiso de funcionar en segundo plano
(`cmd appops set <app> RUN_ANY_IN_BACKGROUND ignore`), así no vuelven a arrancar mientras se juega. Al juego
le pide el modo de juego «rendimiento» y el rendimiento fijo de Android (si HyperOS los ignora, no pasa nada)
y quita el ahorro de batería. Otro toque (o «Apagar» en el aviso fijo) devuelve a cada app el permiso que
tenía antes, uno a uno, y lo demás a como estaba; las apps cerradas arrancan cuando se usen.

- **Necesita Shizuku** (`moe.shizuku.privileged.api`, Play Store). Desde Android 14 una app no puede cerrar
  otras (`killBackgroundProcesses` solo cierra las suyas) y `FORCE_STOP_PACKAGES` no se puede conceder por
  ADB; el usuario «shell» sí puede, y Shizuku se lo presta a Catapult (`diablo/Consola.kt`, llama a
  `Shizuku.newProcess` por reflexión porque dejó de ser público en la API 13). Shizuku se arranca con la
  depuración inalámbrica y **hay que volver a arrancarlo tras cada reinicio**.
- Qué app es el juego: la actividad en primer plano según `dumpsys activity activities` (con el panel
  bajado sigue siendo el juego); si falla, la última que vio el servicio de accesibilidad.
- **No se tocan nunca**: el juego, Catapult, WhatsApp, marcador y SMS por defecto, launcher, teclados,
  servicios de Google (traen los avisos de WhatsApp), Shizuku, apps con accesibilidad activa, Reloj,
  Calendario, imprescindibles de Xiaomi (lista `SISTEMA`) y las apps del sistema sin icono. Además, las que el
  usuario añada en la sección. Las demás apps de mensajes (Telegram…) no avisan hasta apagar el modo.
- Estado en SharedPreferences `diablo` (`restaurar` = `paquete=modo` de cada app tocada). Si el móvil se
  reinicia con el modo encendido, las apps **siguen frenadas** (los appops sobreviven al reinicio) hasta
  arrancar Shizuku y apagarlo. Aviso fijo ID 940_001, canal `diablo`.
- **Build 42**: el usuario notó el juego **peor** con el modo encendido. Causa probable: el «rendimiento fijo»
  (`cmd power set-fixed-performance-mode-enabled true`) fija el procesador a una velocidad estable y moderada
  (es para benchmarks); se quitó. El modo de juego «rendimiento» de Android pasa a ser opcional y apagado por
  defecto (clave `modo_juego_android`). Ahora se protegen también Play Store, Play Juegos, el proveedor de
  WebView, ARCore y Google Fit / Health Connect, que usan los juegos. Lo usa para **Pokémon GO** y **Pokémon
  Champions**.
- **Tarjetas de la multitarea** (opción, encendida por defecto): tras cerrar las apps se quitan sus tarjetas,
  menos la del juego. Forzar la detención no las quita. No hay orden de consola para eso: se leen los IDs de
  `dumpsys activity recents` y se llama a `IActivityTaskManager.removeTask` con el binder de Shizuku
  (`Consola.quitarTareas`, con `hiddenapibypass` porque es API oculta).
- **Encender solo** (lista `juegos_auto`): el servicio de accesibilidad avisa a `ModoDiablo.alCambiarApp` cada
  vez que cambia la app de delante. Al abrir uno de los juegos elegidos se enciende; si se encendió así y
  pasan 30 s fuera del juego, se apaga. SystemUI y el teclado no cuentan como salir. Tocar 😈 a mano quita
  la marca de «encendido solo».
- **Pokémon Champions se quedaba en la pantalla de título** con el modo (build 44). Cambios: en automático
  espera 20 s con el juego delante antes de encender (mientras carga se conecta e inicia sesión); se protegen
  las apps de VPN/DNS (las que declaran `android.net.VpnService`) y el navegador por defecto (inicios de
  sesión); las tarjetas se leen por bloques de `dumpsys activity recents` y nunca se quita la visible, ni una
  del juego aunque tenga otra afinidad, ni una de app protegida. Tarjeta «Último encendido» con lo que se tocó.

## Ideas del usuario de bajos recursos (build 133, 2026-12-18)

Elegidas por el usuario de una lista de ideas que no añaden nada vigilando en segundo plano. **Sin probar en el móvil.**

- **Rutinas, disparadores nuevos** (`datos/Rutina.kt`, `logica/MotorRutinas.kt`): «Auriculares» (con cable, USB o
  Bluetooth; `AudioDeviceCallback` registrado en `ServicioAtajos`, sin vigilar nada), «Notificación de una app»
  (con texto opcional que debe aparecer; se la pasa `FiltroNotificacionesService` a
  `ServicioAtajos.alNotificacion`, una vez por notificación y texto) y «Abrir o salir de una app» **solo con poca
  batería** (`App.bateriaMax`, guardado como `bateria` en el JSON; las rutinas viejas leen 0 = siempre).
- **Ajustes por app** (`porapp/`, menú lateral › «Ajustes por app», solo en la `completa`): rotación, brillo y modo
  oscuro al abrir una app; al salir a otra sin ajustes o a la pantalla de inicio de Catapult vuelven a como estaban
  (lo de antes se guarda en SharedPreferences `por_app`, clave `original`, por si se reinicia el servicio). Lo
  llama `ServicioAtajos.alCambiarVentana`. Rotación y brillo con «Modificar ajustes del sistema»; modo oscuro con
  Shizuku (`cmd uimode night`).
- **Portapapeles en el Buscador** (`buscador/Portapapeles.kt`): al abrirlo con el cuadro vacío, lo copiado en los
  últimos 10 min (nunca lo marcado como sensible) con sus acciones: enlace (abrir, compartir), teléfono (llamar,
  WhatsApp, mensaje, contacto), correo, número de seguimiento (Correos, UPS, DHL, FedEx o genérico, con
  parcelsapp), dirección (mapa, cómo llegar) o texto (Google, traducir, compartir). Se lee en
  `onWindowFocusChanged` porque Android no deja leerlo sin el foco.
- Lo del bloqueo, el dock y los mosaicos está en PANTALLA-DE-INICIO.md.

## Apariencia

En **Ajustes › Apariencia**: modo claro, oscuro o del sistema; colores del fondo de pantalla (Material You)
o un **color principal propio** (muestras, matiz/saturación/brillo o `#RRGGBB`), del que salen todos los
demás; y **negro puro** en modo oscuro. Afecta a todas las pantallas Compose (Escudo y el Buscador tienen
las suyas). Código en `tema/` (`TemaApp`, y `Paleta`/`EditorPaleta` traídos de Tesela para los widgets).

## Instalación

1. Descarga el APK de la última *Release* del repositorio, o del *artifact* de la ejecución de
   GitHub Actions.
2. Ábrelo en el móvil y permite «instalar apps desconocidas» la primera vez.
3. Abre la app y sigue el apartado **Permisos** del menú lateral.

### Permisos y ajustes en Xiaomi / HyperOS

1. **Servicio de accesibilidad** (imprescindible): *Ajustes › Ajustes adicionales › Accesibilidad
   › Apps descargadas › Catapult* › activar.
2. **Ajustes restringidos** (Android 13 o superior con APK instalado fuera de Play). Si el
   interruptor sale gris o aparece «Ajuste restringido»:
   1. Intenta activarlo una vez para que salga el aviso.
   2. Ve a *Ajustes › Apps › Administrar apps › Catapult*.
   3. Toca **⋮** (arriba a la derecha) › **Permitir ajustes restringidos** y confirma.
   4. Vuelve a Accesibilidad y actívalo.
3. **Inicio automático**: *Ajustes › Apps › Administrar apps › Catapult › Inicio
   automático* › activado.
4. **Ahorro de batería**: en la misma pantalla › *Ahorro de batería* › **Sin restricciones**.
5. **Otros permisos**: activa *Mostrar ventanas emergentes mientras se ejecuta en segundo plano*
   (sin esto no se abren apps desde los botones) y *Mostrar en la pantalla de bloqueo*.
6. **Bloquear en recientes**: en las apps recientes, mantén pulsada la tarjeta y toca el candado.
7. **No molestar** (opcional): solo si un atajo activa No molestar o pone el móvil en silencio.

El apartado *Permisos* tiene botones que llevan a cada una de estas pantallas y marca cuáles faltan.

## Compilar

No hace falta tener Android Studio. El workflow
[`.github/workflows/atajos-botones-apk.yml`](../.github/workflows/atajos-botones-apk.yml) compila el
APK de debug en cada *push* que toque `atajos-botones-app/` (o a mano con *Run workflow*). Lo sube
como *artifact* y crea una *Release* `atajos-botones-build-N`.

Versiones: Gradle 8.14.3 (wrapper verificado), AGP 8.11.1, Kotlin 2.1.21, KSP 2.1.21-2.0.2,
Room 2.7.2 y Compose BOM 2025.06.00, con JDK 21 en el runner.

En local, con JDK 17+ y el Android SDK instalados:

```powershell
cd atajos-botones-app; .\gradlew.bat assembleCompletaDebug
```

### Build personalizada del POCO C95 Pro (versión «poco»)

El mismo código se compila en dos versiones (*product flavors* de `app/build.gradle.kts`):

| Versión | Paquete | Qué lleva | Workflow → Release |
|---|---|---|---|
| `completa` | `com.atajosbotones.app` | Todo (Catapult de siempre) | `atajos-botones-apk.yml` → «Atajos de botones (build N)» |
| `poco` | `com.atajosbotones.app.poco` | Solo Atajos, Rutinas, Iconos y Escudo | `catapult-poco-apk.yml` → «Catapult POCO (build N)», `catapult-poco-N.apk` |

Cada *push* que toca `atajos-botones-app/` compila las dos. En la versión `poco`:

- El menú lateral solo enseña Atajos, Rutinas, Iconos, Escudo, Permisos y Ajustes (`Seccion.extra` en
  `ui/MainActivity.kt`).
- Al arrancar no se inician Shh, LED, Ecualizador, #ModoDiablo, Reposo ni el Buscador, y el servicio de
  accesibilidad no conecta el gesto del Buscador ni avisa al #ModoDiablo (`logica/Funciones.kt`).
- `app/src/poco/AndroidManifest.xml` quita sus servicios, actividades y receptores (lector de
  notificaciones, filtro de llamadas, asistente, segundo icono del Buscador, mosaicos de Shh y #ModoDiablo,
  pantalla de Reposo) y los permisos que solo usaban ellos (contactos, archivos, calendario, audio,
  desinstalar apps). Shizuku se queda: lo usan las Herramientas avanzadas de Escudo y algunos pasos de las
  rutinas.
- El código de esas funciones sigue compilándose porque lo comparten otras partes (Iconos usa el catálogo
  de apps del Buscador; Rutinas y Escudo usan la consola de Shizuku de `diablo/`). Si se añade algo nuevo
  que abra una de esas pantallas desde Atajos, Rutinas, Iconos o Escudo, hay que esconderlo con
  `Funciones.extras`.

Al tener otro paquete, se puede instalar a la vez que Catapult, y el permiso de ADB se concede con
`adb shell pm grant com.atajosbotones.app.poco android.permission.WRITE_SECURE_SETTINGS`.

### Instalar actualizaciones encima (misma firma)

Si no existe el secreto `ANDROID_DEBUG_KEYSTORE`, cada compilación se firma con una clave nueva.
Entonces el APK no se instala encima del anterior: habría que desinstalar, y se perderían los
atajos. Para evitarlo:

1. Genera una vez un `debug.keystore` (con `keytool`, o reutiliza el de otra app tuya) con
   contraseña `android` y alias `androiddebugkey`.
2. Conviértelo a base64. En PowerShell:
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("debug.keystore"))`
3. En el repositorio de GitHub: *Settings › Secrets and variables › Actions › New repository
   secret*, con el nombre `ANDROID_DEBUG_KEYSTORE` y el texto en base64 como valor.

## Estructura

```
app/src/main/java/com/atajosbotones/app/
├── AtajosApp.kt                 Application: base de datos, preferencias y ejecutor
├── datos/
│   ├── Modelo.kt                Teclas, disparadores, pasos y su codificación JSON
│   ├── BaseDatos.kt             Room (tabla «mapeos») y repositorio
│   ├── Preferencias.kt          DataStore: pausa, tiempos, Ajustes rápidos y widgets
│   └── Rutina.kt                Rutinas automáticas: disparadores y plantillas
├── logica/
│   ├── Detector.kt              Reconoce doble/triple/mantener/a la vez/secuencias
│   ├── Ejecutor.kt              Ejecuta los pasos de un atajo
│   ├── Permisos.kt              Estado de permisos e intents a Ajustes (incl. Xiaomi)
│   ├── MotorRutinas.kt          Eventos → rutinas, alarmas (horario) y geovallas (lugar)
│   ├── Condiciones.kt           Condiciones del paso «Si»
│   └── Avisos.kt                Notificaciones, preguntas y menús
├── servicio/
│   ├── ServicioAtajos.kt        Servicio de accesibilidad único: botones, rutinas y gesto del Buscador
│   ├── TilesAtajo.kt            Tres botones de Ajustes rápidos
│   └── Receptores.kt            Cargador, Bluetooth, alarmas, geovallas y arranque
├── buscador/                    Buscador (Views sin AndroidX): SearchActivity, ajustes, motor de
│                                búsqueda y ModuloGesto (la parte del Buscador en la accesibilidad)
├── escudo/                      Escudo: EscudoVpn (VPN local de DNS), filtro, listas y pantallas
├── shh/                         Shh (antes Modo silencio): datos, filtros de notificaciones y
│                                llamadas, mosaico y pantallas (ShhRaiz)
├── led/                         LED de colores: reglas, notificaciones «espejo» con luz y PantallaLed
├── auriculares/                 Ecualizador de todo el sonido y su pantalla
├── tema/                        Tema de la app (TemaApp) y paleta/editor de colores de widgets (de Tesela)
├── iconos/                      Iconos con imagen propia: editor, widget 1×1 y accesos directos
├── widget/                      Widget y su pantalla de configuración
└── ui/                          MainActivity con el menú lateral y pantallas Compose: atajos, rutinas, editor de pasos,
                                 permisos, ajustes, EjecutarActivity (pide el desbloqueo
                                 y ejecuta) y PreguntaActivity (menús y Sí/No)
```
