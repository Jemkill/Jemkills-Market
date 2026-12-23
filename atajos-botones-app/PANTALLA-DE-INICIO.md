# Pantalla de inicio de Catapult (antes, la app Lanzadera)

Pantalla de inicio para Android con el aspecto de un Pixel (Material You), pensada para ir **fluida en
móviles con poca RAM** (el del usuario tiene 4 GB). Lleva el **Buscador de Catapult**.

Hasta el 2026-12-16 era una app aparte (*Lanzadera*, `com.catapult.lanzadera`, carpeta `lanzadera-app/`).
Desde entonces es parte de Catapult: el código está en `app/src/main/java/com/atajosbotones/app/lanzadera/`,
la actividad de inicio es `lanzadera.InicioActivity` y `AtajosApp` llama a `Lanzadera.iniciar`. Lo que había
guardado en Lanzadera no pasa a Catapult (se recupera con «Copiar mi pantalla de inicio de HyperOS»).

## Páginas y modo edición (2026-12-16)

- **Varias páginas** (`Paginador.kt`, deslizar a los lados; puntos debajo). Cada una se guarda en
  `inicio`, `inicio:1`, `inicio:2`… y su número en `paginas` (`Escritorio.todas/nuevaPagina/borrarPagina`).
  Atrás o el botón de inicio vuelven a la primera.
- **Pellizcar hacia dentro** abre el modo edición: las páginas se enmarcan y abajo sale una barra con Apps
  (varias a la vez), Widgets, Fondo, Página (nueva), Ordenar (mover o quitar la página) y Listo. Tocar un
  hueco abre el menú de añadir en esa casilla. Pellizcar hacia fuera, atrás o inicio salen.
- **Arrastrar desde el cajón**: mantener pulsada una app y moverla cierra el cajón y se suelta en la pantalla
  de inicio (en el hueco, en una carpeta o encima de otro icono para hacer carpeta).
- «Añadir a inicio» ya no se niega si la app está dentro de una carpeta (era el fallo de «no me deja poner un
  icono aunque hay hueco»); si la página está llena, va a la siguiente o a una nueva.
- Mantener pulsado algo › «Mover a otra página».
- **Probado por ADB en el Redmi 17 5G (build 55)**: modo edición, página nueva y quitarla, arrastrar desde el
  cajón, panel de HyperOS desde el cajón y mosaico de otra app (Calculadora) con Shizuku. El pellizco, sin
  probar (ADB no hace gestos de dos dedos). **El usuario lo probó después: el pellizco funciona.**

## Más funciones (2026-12-16, build 69)

Las ocho ideas que el usuario aprobó de golpe («añádelas poco a poco»):

1. **Notificaciones agrupadas por app** (`PanelNotificaciones`): plegadas se ve la última con «+N» y
   «N más · Toca aquí para verlas»; desplegadas, todas y «Mostrar menos de…». Los chats (MessagingStyle,
   `EXTRA_MESSAGES`) enseñan sus últimos 4 mensajes con quién los dice.
2. **Música**: la notificación con `EXTRA_MEDIA_SESSION` va arriba como tarjeta propia (carátula, título,
   artista; anterior / reproducir-pausa / siguiente por `MediaController`).
3. **Respuesta rápida y botones**: hasta 3 acciones de la notificación por tarjeta (fondo de acento suave,
   `tinte()`); las que llevan `RemoteInput` abren un campo en la tarjeta y lo mandan con
   `RemoteInput.addResultsToIntent`. Mientras se escribe, las notificaciones nuevas no repintan
   (`escribiendo`) y se deja hueco abajo para el teclado.
4. **Globos de notificaciones** (`Insignias.kt`, Ajustes › «Globos de notificaciones»): número naranja con
   borde blanco en la esquina del icono; las carpetas pequeñas, la suma; las grandes, en cada app. Sin fijas
   ni resúmenes; un chat cuenta sus mensajes. El lector de Shh avisa con `FiltroNotificacionesService.oyentes`
   (lista, la usan el panel y los globos).
5. **Doble toque** en un hueco (de serie, bloquear la pantalla con la accesibilidad o Shizuku).
6. **Dos dedos hacia abajo / arriba** (de serie, notificaciones / Buscador; se distingue del pellizco porque
   la separación de los dedos apenas cambia). Los tres gestos se eligen en Ajustes › Pantalla de inicio
   (`AccionesInicio.kt`: nada, bloquear, notificaciones, centro de control, cajón, Buscador, recientes o
   abrir una app).
7. **El tiempo en «De un vistazo»** (`Tiempo.kt`): Open-Meteo, gratis y sin clave, con la ubicación
   redondeada a 2 decimales (~1 km), como mucho cada 30 min y solo si «De un vistazo» está encendido; el
   dato caduca a las 3 h. El usuario tiene «De un vistazo» apagado (usa el widget del tiempo de HyperOS).
8. **Copia de seguridad** (`Copia.kt`, Ajustes › «Copia de seguridad»): todo `lanzadera` a un JSON
   (`catapult-inicio-AAAA-MM-DD.json`) con el selector de archivos; al restaurar se quitan los widgets que
   no existen en ese móvil y no se copian `barra_widget`, `era_inicio` ni el tiempo.

**Probado por ADB en el Redmi (builds 67–68)**: agrupar y desplegar, botón «Pausar» de Escudo, globo en
Fotos dentro de la carpeta Google, los ajustes de los gestos y el selector de «Guardar copia» (cancelado).
**El usuario probó el doble toque, los dos dedos y la tarjeta de música: funcionan.** **Sin probar**: responder
con el teclado, el tiempo (vistazo apagado) y restaurar una copia.

## Notificaciones, centro de control y panel de HyperOS (2026-12-16)

- **Deslizar hacia abajo, dividido como en HyperOS**: por la **mitad izquierda** bajan las notificaciones y
  por la **derecha** el centro de control (`InicioActivity.panelSegunLado`). Los dos con el aspecto de
  Catapult (mismos colores y tarjetas, `Colores`). Ajustes › «Deslizar hacia abajo» puede cambiarlo por el
  Buscador o por el panel del sistema.
- **Panel de notificaciones** (`PanelNotificaciones.kt`): hora, «Notificaciones», papelera (borrar todas) y
  rueda (ajustes de notificaciones del sistema, con la acción en texto `android.settings.NOTIFICATION_SETTINGS`
  porque la constante no es pública). Tarjetas redondeadas con icono, app, hace cuánto, título y texto;
  **tocar** abre (`contentIntent`, con permiso de abrir en segundo plano desde Android 14) y **deslizar a un
  lado** la quita si se puede. Esconde los resúmenes de grupo que tienen sus notificaciones sueltas. Las lee
  el lector de Shh (`FiltroNotificacionesService`: `activas()`, `alCambiar`, `descartar`, `descartarTodas`),
  que ya tiene el permiso; si no lo tiene, sale un aviso que lleva a darlo. Sin respuestas rápidas ni
  controles de música (para eso, el panel del sistema).
- **Panel de HyperOS bloqueado también con el cajón abierto.** Ahí, deslizar hacia abajo desde arriba baja
  el panel de Catapult (izquierda/derecha igual). **Desde el mismo borde** hace falta `FranjaSuperior.kt`:
  aunque el panel esté bloqueado, la ventana de la barra de estado se queda con los toques de arriba
  (unos 82 px) y no llegan a la app, así que el servicio de accesibilidad pone encima una ventana
  `TYPE_ACCESSIBILITY_OVERLAY` invisible del alto de la barra, solo mientras el cajón está abierto del todo
  y la app delante. **Ojo**: no se puede quitar mientras baja un panel (cortaría el gesto; era el fallo de la
  build 63). Sin accesibilidad no se pone y hay que empezar un poco más abajo (desde la barra de búsqueda).
- **Al actualizar Catapult**, Shizuku tarda en conectar: al conectar se vuelve a poner el bloqueo si la
  pantalla de inicio está delante (`Bloqueo.reponer`).
- Atrás cierra en orden: carpeta → centro de control / notificaciones → cajón → modo edición → página 1.
- **Probado por ADB en el Redmi 17 5G (build 64)**: desde el borde con el cajón abierto (izquierda →
  notificaciones, derecha → centro de control), lo mismo en la pantalla de inicio, `mDisabled1=0x10000`
  (HyperOS bloqueado) y sin cierres. El usuario también lo dio por bueno.

## Paneles de Catapult en todas las apps (2026-12-16, build 75)

El usuario los quería **dentro de cualquier app** («es fundamental»), no solo en la pantalla de inicio.

- **`FranjaSuperior`** ya no es solo del cajón: con Ajustes › «Paneles de Catapult en todas las apps» (de
  serie, encendido) y Catapult como pantalla de inicio, la ventana de accesibilidad invisible del alto de la
  barra de estado está **en todas las apps**, en vertical y con el móvil desbloqueado (con la pantalla apagada,
  el bloqueo puesto o en horizontal se quita, para no estorbar en juegos y vídeos ni dejar el bloqueo sin
  panel). La pone y quita el servicio (`ServicioAtajos`: al conectar, al girar, pantalla encendida/apagada y
  `USER_PRESENT`) y la pantalla de inicio (`alInicio`).
- **Deslizar desde el borde**: en la pantalla de inicio baja su propio panel (`abrirPanelDesdeArriba`, ahora
  también sin el cajón abierto); en otra app abre **`PanelesActivity`**, una actividad transparente
  (`Tema.Paneles`, `singleInstance`, sin animación) con los mismos `CentroControl` y `PanelNotificaciones`
  (ya no dependen de `InicioActivity`: reciben su `Deslizable`). Mientras el dedo sigue en la franja, esta le
  pasa el movimiento (`PanelesActivity.seguir/soltar`) y el panel lo sigue; si el sistema corta el gesto, se
  abre del todo. Se cierra (`finish`) al subir el panel, con Atrás o al irse a otra app (`onStop`).
- **Panel de HyperOS bloqueado en todas las apps** mientras está la franja (`Bloqueo.ponerGlobal`, con
  Shizuku); al quitarse la franja o pararse la accesibilidad se suelta (`FranjaSuperior.alPararServicio`).
- **Probado por ADB en el Redmi (build 75)**: dentro de Ajustes, izquierda → notificaciones y derecha →
  centro de control, cerrar con Atrás y deslizando hacia arriba, en la pantalla de inicio sigue igual y
  `mDisabled1=0x10000` dentro de Ajustes. (La build 74 se cerraba al abrir: `window.insetsController` antes de
  `setContentView`.)

## Pantalla de bloqueo con efecto profundidad (2026-12-16, build 91)

Lo que pidió el usuario: el efecto profundidad de iOS (la persona o el animal de la foto por delante del reloj).
En el Redmi HyperOS no trae la opción, y la vía de los temas `.mtz` está cerrada: Temas 3.4.1 no tiene
«Importar» ni la pantalla interna `ApplyThemeForScreenshot`. Así que lo hace Catapult (`profundidad/`):

- **Editor** (`EditorProfundidadActivity`, Ajustes de la pantalla de inicio › «Pantalla de bloqueo › Efecto
  profundidad»): foto de la galería, encuadre arrastrando en la vista previa, tamaño y altura del reloj, letra,
  color y fecha; «Probar»; poner la foto también de fondo de bloqueo de HyperOS (`WallpaperManager.FLAG_LOCK`)
  para que no se note la de HyperOS el instante antes.
- **Recorte**: ML Kit *Subject Segmentation* (`play-services-mlkit-subject-segmentation`, beta; el modelo lo
  baja Play Services, `meta-data com.google.mlkit.vision.DEPENDENCIES = subject_segment`; si aún no está, se
  reintenta cada 5 s durante 2 min). Se guardan `files/profundidad/fondo.jpg` y `sujeto.png` (mismo tamaño, lado
  máx. 2000 px) y el estilo en las SharedPreferences `profundidad`.
- **Dibujo** (`VistaProfundidad`): foto con «centerCrop» y el encuadre, reloj `H:mm`, sujeto con la misma matriz y
  la fecha encima de todo. El reloj va en proporción al ancho, así que la vista previa y la pantalla coinciden.
- **Pantalla** (`BloqueoProfundidadActivity`, `showWhenLocked`, vertical, tarea propia): la abre el servicio de
  accesibilidad **al apagarse la pantalla** (como Reposo, que es lo que deja abrirla en segundo plano), salvo en
  llamada (`AudioManager.mode`) o con Reposo delante. Deslizar hacia arriba → `requestDismissKeyguard` (huella o
  PIN de HyperOS); la huella directa la cierra con `USER_PRESENT`; si al encender no está bloqueado, se cierra.
- **Alargar** (build 94, petición del usuario: «como permite el de Xiaomi»): `Estilo.estirar` (1 a 3) escala las
  cifras solo en vertical alrededor del centro del reloj. El estilo del reloj es global: al cambiar de foto solo se
  reinicia el encuadre (`ox`, `oy`), nunca el reloj.
- **Fuentes «de iOS 26»** (build 95): las de Apple (SF Pro, SF Pro Rounded, New York) no se pueden meter en el APK
  (su licencia solo deja usarlas en aparatos de Apple), así que van las libres que más se parecen, variables y con
  todos los grosores, bajadas de `github.com/google/fonts` (OFL, licencias en `assets/fuentes/licencias/`): Inter
  (SF Pro), Nunito (SF Pro Rounded), Source Serif 4 (New York), Oswald (alta y estrecha, la más parecida al reloj
  alto de iOS 26 junto con «Alargar») y Big Shoulders Stencil. `Fuentes.kt`; «Fuente» y «Grosor» (fina 100 a negra
  900) en el editor; la fecha va en la misma familia a 600. Unos 2,8 MB más en el APK.
- **Alargar sin deformar** (build 96, el usuario pidió más fuentes «que se adapten mejor al alargarse»): 9 fuentes
  más con eje de ancho `wdth` (Roboto Flex 25-151, Mona Sans 75, Instrument Sans 75, Archivo 62, Encode Sans 75,
  Bricolage Grotesque 75, Anybody 50, Saira 50, Roboto Serif 50; el número es el `wdth` mínimo, sacado del `fvar`
  de cada archivo), unos 8,2 MB. Con ellas «Alargar» (`VistaProfundidad.medirReloj`) dibuja a tamaño ×k con el
  `wdth` que deja el mismo ancho (interpolando entre el normal y el mínimo); si no basta, lo que falta se estira.
  A todas se les baja el grosor al alargar (÷k^0,6 con ancho, ÷k^0,5 sin él). Las fuentes se copian una vez a
  `noBackupFilesDir/fuentes/` y se abren con `Typeface.Builder(File)` (desde los assets se copiaban enteras en
  memoria cada vez).
- **Color del reloj** (build 97): el mismo menú que los widgets de Tesela (24 muestras `COLORES_SUGERIDOS`, matiz,
  saturación, brillo y `#RRGGBB`), rehecho con vistas en `profundidad/SelectorColor.kt` porque la pantalla de inicio
  no usa Compose. Sale abajo sin oscurecer y la página sube arriba, para ver el reloj cambiar al momento; «Cancelar»
  devuelve el color de antes.
- **Fuentes de HyperOS, ancho y zoom** (build 98). El usuario vio que al alargar las cifras salían demasiado anchas
  y quería una como la del reloj de HyperOS pero de color sólido. Ese reloj es **MiSans Rounded**
  (`/product/fonts/MiSansRoundedF.ttf`, ejes `wght` 150-700, `wdth` 10-100 y **`HGHT` 10-100**: el alto, que es
  como HyperOS alarga el reloj sin deformarlo). Catapult las lee **del propio móvil** (no van en el APK, son de
  Xiaomi): MiSansRoundedF, MiSansSquareF, MiSansRCF y MiSansCondensed2T (`wdth` 10-200); en la lista solo salen si
  existen. En el Redmi hay más en `/product/fonts` (MitypeClock, MiClock…, sin ejes útiles). `VistaProfundidad.medirReloj`:
  con `HGHT`, «Alargar» sube el alto y «Ancho de las cifras» (nuevo, 0,4-1,5) busca el `wdth` por bisección; con
  solo `wdth`, más grande y más estrecha; sin ejes, se estira. Lo que no alcanzan los ejes, se estira. Se centra con
  `getTextBounds` (el `HGHT` no cambia las métricas). «Alargar» llega a ×5.
  **Zoom de la foto** (`Estilo.zoom`, 1-3, deslizador y pellizco en la vista previa, `pellizcar` deja fijo el punto
  bajo los dedos): con zoom hay margen para mover el sujeto también arriba y abajo. `Profundidad.matrizFoto` la usan
  la vista y «Poner la foto de fondo de bloqueo de HyperOS». Una foto nueva vuelve a zoom 1.
- **Apartado propio y editor como el de iOS** (build 99, el usuario pidió que se pareciera «lo máximo posible»
  al de iOS, que fuera un apartado aparte y botones de abajo configurables). Menú lateral de Catapult ›
  «Pantalla de bloqueo» (`Seccion.BLOQUEO`, solo `completa`); ya no está en los ajustes de la pantalla de inicio.
  `EditorProfundidadActivity` (reescrito, vistas, vertical): la pantalla de bloqueo a tamaño real con marco en el
  reloj; tocar el reloj → hoja «Fuente y color» (casillas con un «12» en cada fuente, grosor, fila de colores + «+»
  con el menú de Tesela, tamaño, alargar, ancho, altura, fecha) y, con la hoja abierta, arrastrar el reloj arriba o
  abajo lo alarga (como iOS 26); tocar un botón de abajo → elegir; abajo «Foto» (cambiar, recortar otra vez,
  **estilos** Natural / Blanco y negro / Duotono / Lavado de color con su tono, zoom, **efecto profundidad
  sí/no**), la pastilla del estilo y «⋯» (encender, probar, fondo de HyperOS). «Cancelar» / «OK» arriba: cancelar
  devuelve el estilo y los botones de al entrar (no la foto). Los filtros son `ColorMatrix` (`Profundidad.filtroFoto`),
  a la foto y al sujeto. Sin probar aún: deslizar entre estilos como en iOS (aquí un dedo mueve la foto).
  **Botones de abajo** (`Botones.kt`, preferencias `boton_0`/`boton_1`, por defecto linterna y cámara): una función
  (linterna, cámara segura, sonido/vibración/silencio, no molestar, música, girar, y con Shizuku wifi, Bluetooth,
  datos y avión, todas con los pasos de los atajos, sin desbloquear), una app (pide la huella o el PIN y la abre)
  o un atajo de Catapult (su motor ya pide desbloquear si abre algo). En la pantalla de bloqueo se **mantienen
  pulsados** 0,4 s (vibra y crece, como iOS); la linterna se ve blanca encendida (`TorchCallback`). Iconos
  `bloqueo_*.xml` (Material). La fecha ya no se sale por arriba con el reloj muy alto.
- **Mantener pulsado para editar y foto más pequeña** (build 101). En la pantalla de bloqueo, mantener pulsado el
  fondo 0,7 s (sin mover el dedo) vibra, pide desbloquear y abre el editor, como en iOS (también se llega por el
  menú lateral). El zoom baja hasta 0,3 (`Profundidad.ZOOM_MIN`): la foto queda más pequeña, se puede mover por
  la pantalla y lo que no cubre se rellena con la **misma foto difuminada** (`difuminada`: 24 px de ancho dibujada
  en grande, un poco oscurecida) o con **un color** (`Estilo.relleno`, `colorRelleno`); también al ponerla de
  fondo de HyperOS. En el editor, «Foto» › «Tamaño de la foto» y, por debajo de 1, «Relleno alrededor de la foto».
- **Sujeto suelto** (build 102; el usuario quería hacer más pequeño «el objeto que sale por encima del reloj», no
  la foto). `Estilo.sujetoTam` (0,25-2), `sujetoX`/`sujetoY` (fracción de la pantalla); `VistaProfundidad` escala
  el recorte alrededor del centro de lo opaco (`centroOpaco`). Si el sujeto no está como en la foto
  (`Profundidad.sujetoSuelto`), el fondo pasa a ser el relleno (foto difuminada o color), porque la foto tiene al
  sujeto dentro y saldría dos veces (no hay forma sencilla de borrarlo del fondo sin IA). Editor › «Foto» › «Al
  arrastrar o pellizcar, mover… La foto / El sujeto», «Tamaño del sujeto», «Volver a ponerlo como en la foto».
  «Poner la foto de fondo de HyperOS» sigue usando la foto entera. Mantener pulsado en el bloqueo con el editor ya
  abierto reutiliza ese (`CLEAR_TOP`).
- No va en la build del POCO.
- **Probado por ADB en el Redmi (build 92)**: la primera vez el recorte falló porque el modelo se estaba
  descargando (ahora hay «Volver a recortar»; además las fotos HDR se pasan a ARGB_8888 sRGB). Al apagar y encender
  la pantalla sale (`BAL_ALLOW_ALLOWLISTED_COMPONENT`) con el gorro de la gata tapando el reloj; deslizar hacia
  arriba la quita. Sin probar: huella y PIN con el móvil bloqueado del todo (pasados los segundos de gracia).

### Notificaciones como en iOS (build 112, 2026-12-17)

`profundidad/NotificacionesBloqueo.kt` (`PilaNotificaciones`, opciones en `NotifBloqueo`): abajo, encima de los
dos botones, hasta el 46 % del alto. Modos (editor › «⋯» › Notificaciones, prefs `notif_modo`): **Apiladas**
(la última y detrás asoman hasta dos; tocar la pila la despliega con «Mostrar menos»), **Lista**, **Número**
(una píldora «N notificaciones» que se despliega) y **Ninguna**. «Enseñar lo que dicen» (`notif_ver`, build 114):
Siempre, **Al reconocerte** (de serie, como iOS) o Nunca; sin enseñarlo, solo la app y «Notificación». «Al
reconocerte» = `KeyguardManager.isDeviceLocked` es falso (cara reconocida sin quitar el bloqueo; también en los
segundos de gracia tras apagar la pantalla); Android no avisa de ese cambio, así que con la pantalla encendida y
notificaciones se mira cada 500 ms. Con la huella el bloqueo se quita del todo, así que apenas se ve. Tocar una pide desbloquear y la abre (con `MODE_BACKGROUND_ACTIVITY_START_ALLOWED`);
deslizarla a un lado la quita. Las lee el lector de Shh. No salen las fijas, las de servicios, las de Catapult,
las ocultas en el panel de la pantalla de inicio ni las secretas en el bloqueo (del canal o de la app; el valor
«sin cambiar» del canal es `-1000`, oculto en el SDK). Fuera de las tarjetas los toques siguen a la pantalla de
bloqueo. **Probado por ADB (build 112)**: la pila (se ve la segunda asomando) y desplegarla; (build 114) con el móvil
bloqueado sale «Fotos · Notificación», sin el contenido. Sin probar: que salga al reconocer la cara, tocar una para
abrirla, deslizar para quitarla y los otros modos.

## Fondos de las carpetas (build 112, 2026-12-17)

Mantener una carpeta › «Fondo de la carpeta» (`lanzadera/FondoCarpeta.kt`): «Como las demás carpetas»,
Automático (según el fondo, lo de antes), Cristal claro, Cristal oscuro, Un color… (selector de la pantalla de
bloqueo y luego la transparencia), Material You o Sin fondo; «Usar este fondo en todas las carpetas» lo pone de
serie y quita los propios. Con color o Material You, la carpeta abierta usa ese color (texto claro u oscuro según
cuánta luz tiene). Prefs `carpeta_fondo` y `carpetafondo:<id>` («estilo;color;opacidad»). **Probado por ADB
(build 112)**: Material You en la carpeta cerrada y abierta, y vuelta a «Como las demás».

## Paquetes de iconos en un archivo (2026-12-22)

Ajustes de la pantalla de inicio › «Paquete de iconos» › «Importar archivo»: un `.zip` con `appfilter.xml`, los dibujos
en PNG (nombres `[a-z0-9_]`) y `nombre.txt` (título), sin instalar ninguna app. `PaqueteIconos.importar` lo guarda en
`files/paquetes-iconos/<título>/` y el paquete se llama «archivo:<título>»; importar otro con el mismo título lo
sustituye. `iconback` y `scale` ponen el marco a las apps que el paquete no trae. Si el paquete trae el icono de
Catapult, manda sobre el de Material You. No entra en la copia de seguridad: hay que volver a importarlo. **Probado por ADB en el Redmi (build 170)**: importar, inicio, carpetas, dock y cajón.

El paquete «Neón redondo» del usuario (redondo, líneas de luz sobre fondo oscuro) se hizo a medida de sus apps y está
**solo en su PC** (`iconos-neon/`, fuera de git: el repositorio es público y la lista de apps es suya). Se regenera con
`neon.py`, que necesita Chrome, Pillow y los SVG de Simple Icons y Lucide en `fuentes/`.

**Paquete «Estilo iOS» (2026-12-22)**: 127 iconos a medida en `iconos-ios/` del PC (`ios.py`, `estilo-ios.zip`; fuera de git
porque lleva la lista de sus apps). Puesto en el Redmi en lugar del neón; comprobados el inicio y todo el cajón.

**Paquete «iOS real» (2026-12-23)**: iconos oficiales de iOS, en `iconos-ios-reales/` del PC (`montar.py`, `ios-reales.zip`; **fuera de
git: son marcas de sus dueños**). Salen de la App Store (`itunes.apple.com/lookup?bundleId=` y `/search`, cambiando el final de
`artworkUrl512` por `512x512bb.png`), y Ajustes y App Store de Wikimedia Commons. Lo que no está en iOS lleva el dibujo de
«Estilo iOS», y el calendario también (lo pidió el usuario). Puesto en el Redmi; comprobados el inicio y todo el cajón.

## Icono de Catapult con Material You (build 130, 2026-12-17)

En la pantalla de inicio, el icono de Catapult (solo `.ui.MainActivity`, no el del Buscador) se pinta con los colores
del fondo: la catapulta (`ic_launcher_foreground`) en `system_accent1_50` sobre un círculo `system_accent1_600`
(`Iconos.catapultYou`). Se rehace al cambiar los colores del fondo (`oyenteFondo` en `InicioActivity`). Interruptor en
Ajustes › Iconos («Icono de Catapult con Material You», `Ajustes.CATAPULT_YOU`, de serie encendido); un icono elegido
a mano manda. Fuera de la pantalla de inicio de Catapult (ajustes del sistema, multitarea) sigue naranja: una app no
puede cambiar su icono del sistema. **Probado por el usuario (build 130): funciona**, también Material You en Reposo.

## Centro de control y paneles (builds 121-125, 2026-12-17)

- **Iconos de los mosaicos de otras apps**: salían como un cuadrado blanco porque `loadIcon()` en HyperOS les pone
  el fondo del tema de iconos (o da el de la app) y al teñirlo se rellenaba. Ahora se lee el recurso del mosaico tal
  cual (`Mosaicos.dibujo`); sin icono propio, el genérico. Escudo, Shh y #ModoDiablo salen con su dibujo.
- **Estado de los de Catapult** (`Mosaicos.propio`): Escudo «N bloqueados», Shh «Activado · perfil», #ModoDiablo el
  juego; se iluminan al estar encendidos. Los de otras apps dicen de qué app son.
- **Tocar los de Catapult** (`tocarPropio`) hace lo mismo que su `onClick`, directamente: con `cmd statusbar
  click-tile` HyperOS no hacía nada si el mosaico no estaba en su propio panel (`isBound: false`). Probado con Shh.
- **Deslizar a un lado** pasa de las notificaciones (izquierda) al centro de control (derecha) y al revés
  (`CambioLateral` en `Gestos.kt`), en la pantalla de inicio y en los paneles dentro de otras apps. No cambia sobre
  una notificación que se puede quitar ni sobre las barras de brillo y volumen (`tag = SIN_LATERAL`). **Probado por
  el usuario (build 125): funciona.**

## Bloqueo, dock y mosaicos (build 133, 2026-12-18)

**Sin probar en el móvil.**

- **Reproductor en el bloqueo** (`profundidad/MusicaBloqueo.kt`): carátula, título, artista, progreso y
  anterior / reproducir / siguiente encima de la pila de notificaciones, como en iOS. Lee la sesión con
  `LectorReposo.musica` (ahora pública) una vez por segundo solo mientras el bloqueo está delante; la notificación
  de la música ya no sale en la pila. **Rehecho el 2026-12-21** (lo pidió el usuario) con el aspecto de la tarjeta de
  música del panel de notificaciones: icono y nombre de la app, carátula de 64 dp, botón de reproducir redondo y
  relleno, barra que se arrastra (`seekTo`, solo si la app lo permite) con tiempo pasado y restante, fondo del color
  de la carátula, y tocar la tarjeta pide desbloquear y abre la app (`sessionActivity`). **Probado por el usuario
  (build 143): funciona perfecto.** (Por ADB no se pudo: Spotify no empieza a sonar con `KEYCODE_MEDIA_PLAY`.)
- **Widgets debajo del reloj** (`profundidad/WidgetsBloqueo.kt`): pastillas de tiempo, batería, próximo evento
  (24 h, sin los de todo el día) y alarma (si suena en menos de 24 h). Se eligen en el editor tocando el
  recuadro de debajo del reloj, como en iOS (también desde «⋯» › «Widgets debajo del reloj») (prefs `profundidad`, clave `widgets`, de serie tiempo, batería y evento). Se leen al encender la
  pantalla y cada minuto.
- **Deslizar hacia arriba en el dock**: sobre un icono de app del dock, sus atajos (el mismo menú que al
  mantenerlo, más «Al deslizar hacia arriba…» para elegir otra acción: las de los gestos o abrir una app; clave
  `dock_arriba:<clave del icono>`). Sin atajos, abre el cajón. Fuera de los iconos sigue abriendo el cajón. Se
  apaga en Ajustes de la pantalla de inicio › «Deslizar hacia arriba en el dock» (`DOCK_DESLIZAR`).
- **Mantener un mosaico del centro de control** abre su página de Ajustes (`Mosaicos.mantener`): Wi-Fi,
  Bluetooth, red móvil, no molestar, sonido, rotación, tema oscuro, modo lectura, avión, ubicación, ahorro,
  notificaciones, NFC, sincronizar, punto de acceso, enviar pantalla, Wallet, seguridad; los de otras apps, su
  `QS_TILE_PREFERENCES` o la información de la app; los de Catapult, su apartado. Los que no tienen página
  (linterna, captura…) avisan y no hacen nada. Antes, el Bluetooth y otros sin página cambiaban el ajuste al mantenerlos.

## Pantalla −1 (2026-12-18)

Como la de HyperOS (`lanzadera/MenosUno.kt`): deslizar a la derecha en la primera página la saca desde la izquierda
(la de inicio se aparta y se oscurece); deslizar a la izquierda, atrás o inicio la cierran. El `Paginador` le pasa el
gesto (`menosUno`, `haciaMenosUno`). Se apaga en Ajustes de la pantalla de inicio › «Pantalla −1» (`MENOS_UNO`).
El móvil no tiene la app de Google ni la App Vault de Xiaomi, y Android no deja meter Discover en otro launcher
(no hay API pública de los intereses de Google), así que es propia. **Solo lleva lo que quiere el usuario** (2026-12-18), en este orden: saludo y fecha, widgets,
nota, tareas y noticias. Se quitaron el reproductor, las tarjetas (tiempo, batería, evento, alarma) y los atajos y
rutinas. Contenido (prefs `menos_uno`):
- **Noticias como Google Discover** (`lanzadera/Noticias.kt`), al final (como el feed): tarjetas con foto grande,
  medio, hace cuánto, titular y su interés. De Google Noticias por RSS (`hl=es&gl=ES`): «Portada» o búsquedas de los
  intereses, de los últimos 3 días, unas 20. El RSS no trae fotos y sus enlaces van cifrados: para cada noticia se
  pide el enlace real como hace la web de Google Noticias (página `rss/articles/<id>` → `data-n-a-sg` y `data-n-a-ts`
  → POST a `_/DotsSplashUi/data/batchexecute` con `garturlreq`; probado el 2026-12-18) y de la página del medio se
  saca `og:image`, guardada a 640 px como mucho en `cache/noticias/` (60 fotos). **Ojo**: `data-n-a-sg` va al final
  de una página de ~600 KB, así que hay que leerla entera (`maximo = 1_500_000`; con 200 KB no salía ninguna foto).
  Google da 429 si se le piden muchas seguidas: pausa de 0,9 s entre noticias y, si da 429 (`LimiteGoogle`), se
  para hasta la próxima vez que se abra la pantalla (y se quitan los huecos grises); las que fallan se reintentan entonces.
  **Arreglado el 2026-12-23**: la búsqueda paraba si la pantalla no estaba `abierto`, pero se lanza al empezar a abrirse
  (progreso 0), así que se cancelaba sola y casi nunca salían, ni las ya guardadas; ahora manda `tandaFotos` (probado por ADB, build 182). Si Google cambia eso, las
  noticias siguen saliendo, sin foto y abriendo el enlace de Google. Todo se pide al abrir la pantalla −1 (como mucho
  cada 30 min, o con «Actualizar»). Los intereses se eligen en Catapult › menú lateral › «Noticias»
  (`ui/PantallaIntereses.kt`, destino `MenosUno.DESTINO_INTERESES`), al que lleva «Intereses» en la pantalla −1.
- **Nota** (se guarda sola) y **Tareas** (marcar, mantener para borrar, «Borrar hechas»).
- **Widgets** de cualquier app: «+ Añadir widget» abre `ElegirWidgetActivity` con `MENOS_UNO`; «Editar» deja
  subir, bajar y quitar.

**Sin probar en el móvil.**

## Navegación por gestos de Catapult (2026-12-21)

HyperOS no deja sus gestos con otra pantalla de inicio. Se probó `adb shell settings put global force_fsg_nav_bar 1`
en el Redmi 17 5G (HyperOS 4, Android 17): quita los botones (`navigation_mode` pasa a 2) pero el usuario comprobó
que **ni inicio, ni recientes, ni atrás funcionan**, así que se dejó en 0 (botones). Por eso los hace Catapult
(`lanzadera/GestosNavegacion.kt`, ajuste `GESTOS_NAVEGACION`, apagado de serie; Ajustes de la pantalla de inicio ›
«Navegación por gestos de Catapult»): tres franjas de accesibilidad invisibles, abajo (18 dp, justo encima de la
barra de botones) y en el centro de los bordes (14 dp). Arriba = `GLOBAL_ACTION_HOME` (en la pantalla de inicio de
Catapult se le pasa el gesto para que abra el cajón; con el cajón, un panel, una carpeta o la pantalla −1 abiertos los cierra,
`InicioActivity.algoEncima`, probado por ADB en la build 181), deslizar y quedarse quieto 220 ms = `GLOBAL_ACTION_RECENTS`,
hacia dentro desde un borde = `GLOBAL_ACTION_BACK`. Lo que no es gesto se repite debajo con `dispatchGesture`, como
`FranjaSuperior`. Solo en vertical, desbloqueado y con la pantalla encendida. Los botones del sistema siguen: quitarlos
solo se puede con `force_fsg_nav_bar`, y entonces si la accesibilidad se para no hay forma de navegar. **Probado por
ADB en el Redmi (build 145)**: arriba lleva al inicio, mantener abre las recientes de HyperOS, los dos bordes son
atrás y en la pantalla de inicio de Catapult deslizar abre el cajón. Encendido en el Redmi. Sin probar con el dedo.

**Ocultar los botones** (ajuste `OCULTAR_BOTONES`, «Ocultar los botones de navegación», build 146): Catapult escribe
`force_fsg_nav_bar = 1` con `WRITE_SECURE_SETTINGS` (`GestosNavegacion.ponerBotones`). Con la barra quitada los gestos
de Catapult siguen funcionando (probado por ADB antes de hacerlo: inicio, atrás y recientes); la franja de abajo baja
al borde al cambiar `navigation_mode` y las franjas se quedan también en horizontal. **Seguridad**: si el servicio de
accesibilidad se para (`onUnbind`/`onDestroy`), vuelve a poner 0 y los botones reaparecen; el «atrás» de HyperOS sí
funciona sin botones. **Probado por ADB (build 147)**: sin barra, la franja baja al borde e inicio, atrás y recientes funcionan.
**Fallo del 2026-12-21 (build 154)**: el usuario se quedó sin gestos ni botones. Las franjas se quitan con el móvil
bloqueado y, al desbloquear, `isKeyguardLocked` aún podía decir «bloqueado», así que no volvían; los botones seguían
ocultos. Se arregló por ADB (`pm revoke … WRITE_SECURE_SETTINGS` para que Catapult no volviera a ocultarlos y
`force_fsg_nav_bar 0`). Desde la build 155, regla: **sin franjas puestas, siempre botones** (`ponerBotones` solo pone 1
con las tres franjas en pantalla), reintentos cada 700 ms tras desbloquear y un seguro para que las franjas no se
queden «atravesables». **Probado (build 156)**: por ADB, al bloquear vuelven los botones; el usuario confirmó que al
desbloquear vuelven los gestos y se ocultan los botones. **Revisión (build 157)**: con las franjas puestas, cada 3 s
`GestosNavegacion.revision` comprueba que siguen en pantalla, que responden (sin `FLAG_NOT_TOUCHABLE` fuera de un gesto
repetido) y que el servicio es el mismo; si no, las rehace. Si Android cierra Catapult, `revisarSinServicio` (desde el
Vigilante cada 10 min y 8 s después de arrancar la app) vuelve a poner los botones.

## Deslizar entre apps, como en el iPhone (2026-12-22)

Petición del usuario. Deslizar de lado por la franja de abajo (56 dp o más, sobre todo horizontal) salta entre las apps
recientes (`lanzadera/SaltoApps.kt`, ajuste `SALTO_APPS`, encendido de serie; necesita Shizuku): hacia la derecha la
anterior, hacia la izquierda la siguiente, y desde la pantalla de inicio hacia la derecha la última usada. El orden de
las recientes se guarda 5 s desde el último salto, para que varios seguidos recorran la lista en vez de alternar entre
dos. La app no sigue al dedo como en iOS (una app no puede mover las ventanas de otras): cambia al soltar, con una
animación lateral (`res/anim/salto_*`). **Probado por ADB (build 173)**: derecha, izquierda, tope de la lista y desde el
inicio. HyperOS ignoraba la animación (ponía la suya, siempre desde la derecha): desde la build 174 se pide con
`overrideTaskTransition`, y grabando la pantalla se ve que entra por el lado del dedo en los dos sentidos.

## Gestos y bloqueo que fallaban «a ratos» (2026-12-22, build 167)

El usuario: a ratos no van ni los gestos ni la pantalla de bloqueo de Catapult. Visto por ADB a las 10:13: móvil
desbloqueado, inicio delante, servicio conectado y vivo desde hacía 33 min, pero **ninguna franja** (ni gestos ni
paneles) y botones a la vista. El vigilante de 3 s de los gestos solo corre mientras hay franjas, así que si se
quitaban (bloqueado) y se perdía el aviso al desbloquear, no volvían hasta apagar la pantalla. Cambios:
- `ServicioAtajos.latido`: con la pantalla encendida, cada 4 s `FranjaSuperior.actualizar()` y
  `GestosNavegacion.actualizar()` (no hacen nada si ya está bien).
- Bloqueo: `alApagarPantalla` ya no se salta por `BloqueoProfundidadActivity.abierta` (podía seguir a true con la
  actividad detrás de otra app); solo si está a la vista (`aLaVista`). Y `alEncenderPantalla` la vuelve a poner si al
  encender está bloqueado y no está delante.
- logcat `Catapult:W`: «gestos: no estaban puestas…» y «bloqueo: no estaba delante al encender…» para ver si pasa.

## Combinación de emergencia para los botones de navegación (2026-12-22)

Petición del usuario: volumen ▼▼▼▲▲▲ en menos de 4 s (`ServicioAtajos.mirarEmergencia` →
`GestosNavegacion.alternarBotones`) devuelve los botones y apaga «Ocultar los botones de navegación»; repetida, los
oculta. Vibra y sale un aviso. Empieza por ▼ para no disparar el atajo ▲▼ del usuario. Depende del servicio de
accesibilidad: si está parado no llega la tecla. No se puede probar por ADB (`input keyevent` no pasa por
`onKeyEvent`). **Probada por el usuario (build 168): funciona.**

## Botones ocultos también con el móvil bloqueado (2026-12-22)

Petición del usuario: ya no salen al bloquear ni un momento al desbloquear (`GestosNavegacion.actualizar`).
Desbloqueado sigue la regla «sin las tres franjas, con botones»; el latido de 4 s, `revisarSinServicio` y la
combinación ▼▼▼▲▲▲ cubren los fallos. **Probado (build 169)**: por ADB bloqueado y por el usuario al desbloquear.

## Iconos tachados en el centro de control (2026-12-22)

Petición del usuario: un mosaico apagado (`Mosaicos.encendido` = `false`) enseña su icono tachado, además del color
(`lanzadera/IconoTachado.kt`: raya en diagonal con un hueco transparente, como los `_off` de Material; coge el
tinte del ImageView). Si no se sabe el estado (`null`), el icono va tal cual. **Probado por ADB (build 165)**: bien
(bluetooth, linterna, sonido en vibración, ahorro, avión y Shh tachados). Los primeros deslizamientos justo después
de instalar no abrían los paneles sobre el bloqueo; luego sí. La franja ya no usa el panel de la pantalla de inicio
con el móvil bloqueado (`FranjaSuperior.empezar`).

## Paneles de Catapult sobre su pantalla de bloqueo (2026-12-22)

Antes, con el móvil bloqueado la franja superior se quitaba y bajaba el panel de HyperOS. Ahora, si delante está la
pantalla de bloqueo de Catapult (`BloqueoProfundidadActivity.aLaVista`, de `onStart` a `onStop`) y Catapult es la
pantalla de inicio, la franja sigue y `PanelesActivity` sale encima (`setShowWhenLocked` si está bloqueado). Con la
de HyperOS delante (p. ej. el PIN) sigue mandando su panel. Seguridad (`lanzadera/TrasDesbloquear.kt`): abrir una
app, una notificación, una acción o un ajuste pide antes desbloquear (`requestDismissKeyguard`; el panel no se cierra
hasta saber el resultado), y el texto de las notificaciones se esconde según la opción del bloqueo («Siempre», «Al
reconocerte», «Nunca»), sin botones de acción. Los mosaicos que solo cambian algo (wifi, linterna…) funcionan sin
desbloquear, como en HyperOS. **Probado por ADB (build 164)**: baja sobre el bloqueo de Catapult con el texto oculto
(«Desbloquea para ver el contenido») y la rueda de ajustes pide el PIN; al cancelarlo vuelve el bloqueo de Catapult.
El primer deslizamiento tras encender la pantalla no lo abrió (el segundo sí): vigilar. **Probado por el usuario: funciona.**

## Arreglos del bloqueo (2026-12-22)

- **Cámara**: la cámara segura se abre encima del bloqueo y al cerrarla HyperOS enseñaba su bloqueo. Ahora
  `Profundidad.alAbrirCamara` apunta su paquete y, cuando otra ventana se pone delante con el móvil aún bloqueado
  (`Profundidad.alCambiarVentana`, desde el servicio de accesibilidad), se vuelve a abrir el de Catapult.
- **Música que no salía**: `DatosReposo.musica` dependía del lector de notificaciones conectado, que puede quedarse
  desconectado tras actualizar Catapult. Si no da nada, pide las sesiones a `MediaSessionManager.getActiveSessions`
  (con el componente del lector) y pide `requestRebind`. El hilo de `MusicaBloqueo` se rehace si se cerró.
- **Botones de volumen sin atajos** (el usuario: «nunca, en ningún sitio»; sin cambios en ese código desde hace
  semanas). Sospecha: una app deja el audio en `MODE_IN_COMMUNICATION` y `enLlamada()` dejaba pasar todas las
  pulsaciones. Ahora ese modo solo cuenta como llamada si hay grabaciones activas (`activeRecordingConfigurations`),
  y cada pulsación ignorada se registra en logcat (`Catapult: botón … sin atajo: motivo`).
  **Causa real (build 162, comprobada con el usuario)**: su único atajo era «+ y − a la vez» y en HyperOS 4 /
  Android 17 el sistema se queda esa combinación antes del filtro de accesibilidad (`onKeyEvent` no recibe ninguna
  de las dos teclas; una pulsación suelta sí llega). Se cambió a la secuencia ▲▼ y **funciona**. El editor avisa
  al elegir «+ y − a la vez».
  Linterna: el usuario dice que funciona. Cámara y música sin probar (el móvil se desconectó del PC).

## Recientes de Catapult (2026-12-21)

`lanzadera/RecientesActivity.kt` + `lanzadera/Recientes.kt`, ajuste `RECIENTES_CATAPULT` (de serie encendido): al
deslizar y mantener con los gestos de Catapult, si hay Shizuku, salen unas recientes propias en vez de las de HyperOS
(que no se pueden cambiar desde otro launcher): fondo con desenfoque (`blurBehindRadius`), tarjetas en fila con la
captura, icono y nombre, botón «✕» Material You para quitarlas todas, deslizar una hacia arriba la quita, tocarla la
abre (`startActivityFromRecents`) y tocar fuera va al inicio. Todo con el binder de Shizuku (`REAL_GET_TASKS`,
`READ_FRAME_BUFFER`, `START_TASKS_FROM_RECENTS`, `REMOVE_TASKS`).
**Android 17**: las capturas ya no están en `IActivityTaskManager`, sino en `ITaskSnapshotManager`
(`IActivityTaskManager.getTaskSnapshotManager()`, envuelto también con Shizuku) con
`getTaskSnapshot(taskId, long banderas = 0, int resolución)`: 0 da «Invalidate resolution», 2 = baja (324×720), 1 =
alta. Y `TaskSnapshot.getHardwareBuffer()` devuelve null fuera del sistema aunque la imagen venga: se lee el campo
`mSnapshot`. **Probado por ADB en el Redmi (build 154)**: salen las capturas y tocar una tarjeta vuelve a la app.
Sin probar quitar tarjetas (no se cerraron apps del usuario).

**Gesto pulido (2026-12-23)**, porque el usuario lo notaba peor que inicio y atrás. Antes pedía 220 ms clavado y cada temblor de más
de 8 dp volvía a empezar; además la lista se pedía al abrir (medido: 280 ms hasta reaccionar y 170 ms más hasta una pantalla
vacía). Ahora (`GestosNavegacion.Franja.alSubir`) cuenta la **pausa**: 100 ms si el dedo venía deprisa y ha frenado (150 si iba despacio) sin salir de un círculo de 10 dp y a más de
72 dp del borde; soltar es siempre volver al inicio. (La build 183 miraba la velocidad, 50 ms por debajo de 110 dp/s o soltar casi
parado, y al usuario le abría siempre las recientes: un dedo de verdad frena al final. No volver a eso.) Build 186, por ADB: frenar y soltar no abre las recientes; frenar sin soltar, sí, también temblando. `RecientesActivity.preparar` pide lista, iconos y las dos
primeras capturas mientras se desliza (solo si el gesto pasa de 130 ms, para no gastar en cada «inicio»). **Probado por ADB (build 183)**: salta con el dedo temblando, las tarjetas están a los 53 ms en caliente (311 la primera vez) y deslizar en 120 o 250 ms sigue yendo al inicio. Falta la opinión del usuario con el dedo.

## Widgets de actividad con anillos (2026-12-22)

Petición del usuario: un widget de Google Fit mejorado, parecido al de Fitness de iOS. Tres tipos de `tesela/`
(solo en Catapult, no en la app Tesela suelta): `ACTIVIDAD` 4×2 (anillos y cifras con objetivo), `ACTIVIDAD_LINEA` 3×1
y `ACTIVIDAD_ANILLOS` 2×2. Rojo = calorías totales del día (con las de reposo, como Fit), verde = minutos de ejercicio
(minutos con 60 pasos o más, o la duración de los entrenamientos), azul = pasos. Negros de serie; con un tema Material
You los anillos toman los colores del fondo.

- **Datos** (`tesela/datos/Actividad.kt`): Fit no se puede leer directamente; los comparte en **Health Connect**, que en
  Android 14+ es del sistema (`android.health.connect`, sin librerías). Hay que conectar Fit a Health Connect dentro de
  Fit y dar permiso a Catapult (menú lateral › Widgets › Ajustes › «Actividad»). Primero se piden solo los datos de Fit;
  si hoy no ha mandado nada, los de todas las apps.
- Se relee cada 15 min (`ActividadWorker`, necesita el permiso de segundo plano) y al volver a la pantalla de inicio.
- `UsoActividad` (alias en el manifiesto) es obligatorio: sin él Android no deja pedir los permisos de salud.
- **Probado en el Redmi (build 173)** en la pantalla −1: 1.294 kcal y 152 pasos, con 1.294 y 153 en el widget de Fit.

**Segundo plano**: con el permiso `READ_HEALTH_DATA_IN_BACKGROUND` concedido, `ActividadWorker` terminó bien con la
pantalla apagada (comprobado por ADB el 2026-12-22).

## Pilas, momentos, varios bloqueos y centro de control a medida (build 175, 2026-12-22)

Elegidas por el usuario de una lista de funciones de iOS (1, 3, 7 y 12).

- **Pilas de widgets** (`lanzadera/PilaWidgets.kt`, `Elemento.Pila`, clave `p:id,id…`): soltar un widget sobre el centro
  de otro, o mantenerlo pulsado › «Crear una pila». Deslizar arriba o abajo cambia (da la vuelta al llegar al final); si
  el widget tiene una lista, primero se desplaza ella. El que se ve se guarda en `pilas_vistas`. Lo que recorra widgets
  debe usar `Elemento.widgets`, no `is Elemento.Widget`.
- **`Momento`** (`logica/Momento.kt`): siempre, horario (días y horas, puede pasar de medianoche) o con Shh encendido
  (cualquier perfil o uno). Lo comparten las páginas y las pantallas de bloqueo.
- **Páginas según el momento**: modo edición › «Opciones» › «Cuándo se ve» (`Ajustes.MOMENTOS`, una línea por página). Fuera de su momento
  la página se esconde (`Paginador.ocultas`); en él es a la que lleva el botón de inicio. Se mira al volver al inicio, cada minuto con él
  delante y al cambiar Shh. Editando se ven todas.
- **Varias pantallas de bloqueo** (`profundidad/Galeria.kt`, `GaleriaActivity`): mantener pulsado el bloqueo o el menú
  lateral abren la galería. La primera (`0`) sigue en `files/profundidad/` y SharedPreferences `profundidad` (donde también está lo común:
  encendida y notificaciones); las demás, en `files/profundidad/<id>/` y `profundidad_<id>`. `Galeria.revisar` pone la que toca al
  apagar y encender la pantalla.
- **Centro de control**: botones de tres tamaños (`TamanoMosaico`) en varias páginas (`PaginasControl`); deslizar a la
  derecha en la primera sigue pasando a las notificaciones. Se guarda en `mosaicos` como `id,id*1,|,id*4`. Se edita con el lápiz.

**Probado por ADB (builds 175-177)**: crear una pila desde el menú y arrastrando, deslizarla, sacar un widget y que siga tras
actualizar; página escondida (Shh apagado) y visible en su horario; tamaños y páginas del centro de control; galería del bloqueo y que
una pantalla nueva sin foto se descarte. También cambiar entre dos pantallas de bloqueo, a mano y por horario (con el móvil bloqueado), y que Atrás no cierre el bloqueo. **Sin probar**: encender Shh.

**Botón de inicio**: Android pausa la actividad antes de `onNewIntent`, así que `reanudada` ya es falsa aunque la pantalla de inicio
esté delante; por eso no volvía a la primera página. Se mira también `pausadaEn` (menos de 300 ms).

**Al probar por ADB**: `uiautomator dump` desconecta un momento la accesibilidad de Catapult; usar capturas.

**Atrás cerraba el bloqueo de Catapult** (visto por ADB): con targetSdk 36 Android ya no llama a `onBackPressed()`.
`atrasComoSiempre()` (`logica/Atras.kt`) lo devuelve; hay que llamarlo en toda actividad que cambie lo que hace Atrás.

## Modos de concentración (build 178, 2026-12-22)

Pedidos por el usuario. **Los perfiles de Shh son los modos** (en la app ya se llaman «modo»; en el código siguen siendo `Perfil`).
Shh › «Qué cambia en el móvil» (`shh/ui/TarjetaModo.kt`); lógica en `logica/Modos.kt`, SharedPreferences `shh_modos`:

- **Páginas** que se ven con el modo encendido (`Escritorio.escondidas`). Manda sobre el «Cuándo se ve» de cada página. Se guardan por
  número, y `alBorrarPagina`/`alMoverPagina` las siguen al quitar o mover una.
- **Cajón**: solo unas apps o todas menos unas (`Apps.delCajon`, también las más usadas). El Buscador las encuentra todas.
- **Pantalla de bloqueo** de la galería (`Galeria.revisar`, por delante de los horarios).
- Al apagar el modo no hay nada que deshacer: solo se guarda lo que quiere cada modo, nunca se toca lo de siempre.
- **Rutinas**: paso «Modo de concentración (Shh)» (`Paso.Concentracion`, `ControlModo.aplicar`): encender, apagar o alternar uno, o
  apagar el que esté. Lo encendido por una rutina no lo apaga un horario de Shh.
- **Probado por ADB (build 178)**: páginas, cajón («solo estas») y bloqueo cambian al encender y vuelven al apagar, también apagándolo
  con el móvil bloqueado; el paso de rutina, alternando con «Probar». Sin probar: «todas menos», una rutina con su disparador real y
  un horario de Shh.

## Bloquear el inicio y «Rodear para buscar» (2026-12-23)

Elegidas por el usuario de la lista de lo que tienen los Pixel y no Catapult (las otras, por si las pide: acciones y seleccionar texto en
las recientes, apps sugeridas por hora, deshacer al quitar un icono, parejas de apps, espacio privado, «De un vistazo» más completo).

- **Bloquear inicio** (`Ajustes.INICIO_BLOQUEADO`, `InicioActivity.bloqueada()`): no se mueve, añade ni quita nada, ni hay modo edición;
  apps, carpetas y atajos se abren igual. Se pone y quita al mantener pulsado un hueco **o cualquier pieza** (el usuario tiene las
  páginas llenas, sin huecos) y en Ajustes. **Probado por ADB (build 187)**: arrastrar un icono, carpeta y cajón.
- **Rodear para buscar** (`RodearActivity`): el de Google de verdad. HyperOS solo lo abre desde su launcher y `startContextualSearch` pide
  un permiso de firma, pero `IContextualSearchManager.startContextualSearchForApp(ContextualSearchConfig)` solo exige que la app esté
  **delante**: una actividad transparente lo pide y se quita. No necesita Shizuku. Se abre dejando el dedo quieto 450 ms en la
  franja de abajo (`Ajustes.RODEAR`, de serie encendido) o con los gestos de la pantalla de inicio (`AccionesInicio`, «rodear»).
  **Probado por ADB (build 187)** sobre una app y sobre el inicio.
- «Rodear» es también una acción de los atajos (segunda opción de «Añadir paso»; el usuario no la encontraba dentro de «Acción del sistema»; `AccionSistema.RODEAR`). **Probada por ADB (build 190).**
- **Gestos para activar atajos** (`Disparador.Gesto`, `TipoGesto`; petición del usuario): dos golpes de nudillo, bajar dos dedos y bajar tres. **Dos dedos: probado por el usuario (build 190), funciona** (tiene un atajo que abre «Rodear»). Nudillo y tres dedos, sin probar como atajos.
  - Nudillo (`logica/Nudillo.kt`): una ventana de 1 píxel recibe `ACTION_OUTSIDE` con cada toque y enciende el acelerómetro medio segundo;
    el segundo golpe tiene que pasar de `GOLPE` (12 m/s²; un golpe real del usuario dio 20,1; faltan sus dobles toques con la yema). El
    registro `Nudillo` apunta cada doble toque. La app de debajo también recibe los golpes. El de HyperOS está apagado en este modelo.
  - Dedos: en la pantalla de inicio desde cualquier sitio (`seguirDosDedos`, manda sobre «Dos dedos hacia abajo»); en las demás apps, desde
    la barra de estado (`FranjaSuperior`): fuera de sus ventanas Catapult no ve los toques. HyperOS usa bajar tres dedos para la
    captura (`system three_gesture_down = screen_shot`), no se le ha tocado.

## Escudo apagado tras actualizar (2026-12-22)

Al instalar la build 173, Android (VPN siempre activa) arrancó Catapult a mitad del cambio de APK; el proceso se cerró dos
veces dentro de `ActivityThread.handleBindApplication` (antes de ejecutar nada nuestro) y la VPN se quedó sin encender.
`EscudoVpn.recuperar` la vuelve a encender si el usuario la tenía encendida: 8 s después de arrancar la app y en cada
pasada del Vigilante (10 min). En logcat: «escudo: estaba apagado sin querer…». Al instalar la 174 la VPN volvió por la vía normal: la recuperación en sí está sin probar.

## Widget «Resumen» de Tesela (2026-12-18)

4×2 (`TipoWidget.RESUMEN`, `WidgetResumen`): hora, día y tiempo (de la ubicación si el tiempo está en automático) a la
izquierda y los 3 próximos eventos del calendario a la derecha, sean del día que sean (hasta un año), cada uno con un
pictograma en un círculo del color de acento según palabras del título (`tesela/datos/Pictogramas.kt`, iconos
`tesela_ev_*` dibujados a mano): tarta (cumpleaños), maletín (trabajo), balón (deporte), pesa (gimnasio), cruz
(médico), avión (viajes), cubiertos (comidas), nota (música), libro (clases), claqueta (cine), estrella (fiestas),
bolsa (compras), coche, teléfono (llamadas) y calendario (lo demás). También en la Tesela suelta (`widgets-app/`).
**Sin probar en el móvil.**

## Widgets de Tesela al cambiar el calendario (2026-12-18)

El trabajo `CalendarioWorker` (WorkManager con `addContentUriTrigger` del calendario) estaba programado en el Redmi
pero llevaba 16 h sin saltar, así que el usuario veía los widgets sin el evento nuevo. Ahora `tesela/widgets/SeguirCalendario.kt`
registra un `ContentObserver` de `CalendarContract.CONTENT_URI` al arrancar Catapult (`AtajosApp`, solo en la
completa) y redibuja los widgets con eventos 2 s después del último cambio. En la Tesela suelta, lo mismo en
`TeselaApp`, y el trabajo se queda por si Android cierra el proceso. **Probado por ADB en el Redmi (build 142)**: evento de
prueba en el calendario local → «Mes y hoy» lo enseña a los 5 s sin tocar nada, y al borrarlo desaparece.

## Widgets con lista (build 112, 2026-12-17)

Si el dedo empieza encima de algo que se desplaza dentro de un widget (lista, `ScrollView`, `StackView`…;
`desplazableEnWidget` en `Gestos.kt`), deslizar hacia abajo ya no baja las notificaciones ni el centro de control,
y hacia arriba solo abre el cajón cuando la lista ha llegado al final. Los widgets de Tesela no tienen listas
(el «Hoy» del calendario es fijo), así que con ellos el gesto sigue igual. **Probado por ADB (build 112)** con el
widget de P\*\*\* TUS: la lista se desplaza en los dos sentidos y, arriba del todo, deslizar hacia abajo no baja nada.

## Cómo llegar a Catapult siendo la pantalla de inicio (build 89)

El cajón quitaba las actividades del propio paquete, así que con Catapult de pantalla de inicio no había forma de
abrir su pantalla principal (Atajos, Rutinas, Shh, Escudo…) salvo el mosaico «Catapult» del centro de control.
Ahora el cajón enseña **Catapult** y el **Buscador** como cualquier app, y Ajustes de la pantalla de inicio tiene
arriba la fila «Catapult».

## Ocultar notificaciones en el panel (2026-12-16, build 85)

Las fijas de sistema que no se pueden quitar (el usuario tenía dos de Mi Connect, `com.xiaomi.mi_connect_service`,
«Continuity» y «Networking», servicios en primer plano que vuelven al momento aunque se pare el servicio):
**mantener pulsada** una tarjeta del panel de notificaciones de Catapult → «Ocultar las de este tipo» (su canal),
«Ocultar todas las de la app» o «Ajustes de notificaciones» de la app. Se guarda en `Ajustes.NOTIF_OCULTAS`
(«paquete» o «paquete|canal»). Se vuelven a mostrar en Ajustes › «Notificaciones ocultas». Solo afecta al panel
de Catapult (la notificación sigue existiendo). **Probado en el Redmi (build 85): funciona** (Mi Connect oculta).

**Widget «Reloj · Previsión por horas»** (build 86): las temperaturas se salían por abajo; ahora las columnas
reparten el alto y la fila de la lluvia solo sale si alguna hora la trae. **Probado por el usuario: funciona**
(con el widget de Catapult). La Tesela suelta del Redmi está firmada con otra clave (del otro PC) y no deja
instalar encima la build 8 con el arreglo: para eso habría que desinstalarla y perder sus widgets.

## La isla de HyperOS (2026-12-16)

**Build 88**: el usuario vio que con el interruptor puesto **la música sigue abriendo la isla** y que **no podía
tocarla**. Lo segundo era culpa de Catapult: la franja de accesibilidad de arriba (`FranjaSuperior`, la de los
paneles en todas las apps) tapa toda la barra de estado, isla incluida, y se quedaba todos los toques. Ahora solo
se queda el deslizamiento hacia abajo; un toque o una pulsación larga se reenvían debajo con `dispatchGesture`
(franja «atravesable» un momento, como el Buscador). Lo primero no tiene arreglo sin root: la isla de la música
la pinta SystemUI a partir de la sesión multimedia, no de las notificaciones «focus», y no hay ajuste (ni
`system`/`secure`/`global` ni lista por app: la pantalla `miui.settings.FOCUS_NOTIFICATION_SETTINGS` sale vacía).

El usuario quiere que la isla («Xiaomi HyperIsland») no salga con nada porque le lastra el móvil. **Sin root no
se puede quitar del todo**: la pinta `miui.systemui.plugin/miui.systemui.notification.
NotificationDynamicIslandPluginImpl` («Shell cannot change component state») y depende de
`persist.sys.feature.island=1` (`setprop` denegado); el proveedor `content://statusbar.notification`
(`canShowFocus`, `setShowFocus`…) pide `com.android.systemui.permission.NOTIFICATION`; desactivar el
complemento entero quitaría también el centro de control y el volumen; los ajustes de HyperIsland solo
tienen la lista de apps. **Lo que sí**: Ajustes › «Apagar la isla de HyperOS» (`Isla.kt`, con Shizuku) pone
`system notification_focus_protocol` a 0 (de serie, 3) y las apps no pueden mandar nada a la isla; `Guardian`
lo repone si HyperOS lo cambia. Lo del sistema (música, carga, llamadas) sigue.

## Tesela dentro de Catapult (2026-12-16, build 79)

El usuario quería «todo Tesela en el propio launcher como una opción más». Tesela (`widgets-app/`, widgets de
calendario y reloj con el tiempo) está copiada en `app/src/main/java/com/atajosbotones/app/tesela/` con
`scripts/portar-tesela.py`: paquete `com.atajosbotones.app.tesela`, **todos sus recursos con el prefijo
`tesela_`** (chocaban `fondo_widget` e `ic_launcher_foreground`), estilos `Tema.Tesela` y `TeselaTexto`,
preferencias `tesela_paletas` y `tesela_tiempo`. `TeselaApp` se cambió por `tesela/Tesela.kt` (`Tesela.alcance`).
Sus 13 widgets salen como widgets **de Catapult** (mantener pulsado un hueco › Widgets) y su configuración en
Ajustes de la pantalla de inicio › «Widgets (Tesela)» (`tesela.ui.MainActivity`, sin icono propio). Nueva
dependencia: WorkManager. Fuera de la build del POCO (`src/poco/AndroidManifest.xml` los quita; la fila de
ajustes va con `Funciones.extras`).
**Probado por ADB (build 79)**: los 13 proveedores registrados y sin cierres. **El usuario colocó un widget de
Tesela desde Catapult: funciona.**

**Material You (build 112, 2026-12-17)**: `Paleta.dinamico` (1 automático, 2 claro, 3 oscuro) y
`Paleta.resuelta()` saca los colores del sistema (`system_accent1/2`, `system_neutral1/2`); en el editor, temas
rápidos «Material You», «You claro» y «You oscuro». `widgets/MaterialYou.kt` repinta los widgets al cambiar el
fondo o el modo oscuro. **Probado por el usuario (build 114)**: funciona en el widget de Catapult; el que no
cambiaba era un widget de la app Tesela aparte.

**Tesela ya no es una app aparte (2026-12-17)**: el usuario la quiere «por completo como una parte de Catapult».
`widgets-app/`, su workflow y `portar-tesela.py` se borraron (están en el historial de git); el código de
`tesela/` es ahora el único. Apartado propio en el menú lateral, **«Widgets»** (como «Pantalla de bloqueo»), y los
textos ya no dicen «Tesela». `lanzadera/PasarDeTesela.kt`: mientras la app Tesela siga instalada, al volver a la
pantalla de inicio cambia sus widgets por el mismo de Catapult (misma casilla y tamaño, `bindAppWidgetIdIfAllowed`);
los colores de la app Tesela no se pueden leer, así que salen con la paleta predeterminada. Luego se puede
desinstalar Tesela.

## Iconos desde la galería (2026-12-16, build 79)

«Cambiar icono» (mantener pulsada una app) tiene «Imagen de la galería…»: selector de fotos del sistema y luego
un diálogo de encuadre como el de la sección Iconos de Catapult (vista previa que se arrastra, zoom de 1× a 4× y
forma: redondeado, círculo, cuadrado o sin recortar; usa `iconos/Iconos.componer`). Se guarda como PNG en
`files/iconos_inicio/` y en `Ajustes.ICONO + clave` queda `@galeria|archivo.png` (`IconoGaleria.kt`). La copia
de seguridad no lleva esos PNG. **Probado por el usuario: funciona.**

## Pasar Catapult a otro móvil (2026-12-16)

El usuario quiere dársela a un compañero. Guía paso a paso en `INSTALAR-EN-OTRO-MOVIL.md`. Para que sea casi
automático, `Guardian` (con Shizuku) se da también la **accesibilidad** (añade el servicio a
`secure enabled_accessibility_services`), el **acceso a las notificaciones** (`cmd notification
allow_listener`, solo en la completa) y **mandar notificaciones** (`pm grant POST_NOTIFICATIONS`); salen en
Ajustes › «Permisos». La pantalla de inicio se pasa con «Copia de seguridad».

**«Primeros pasos»** (`PrimerosPasosActivity`, build 82): la guía dentro de la app. Pasos con su estado (✔) y un
botón cada uno: Catapult como pantalla de inicio (`RoleManager`), Shizuku (instalar, abrir o «Permitir»,
con las instrucciones de la depuración inalámbrica), permisos (con Shizuku, «Darlos todos ahora» →
`Guardian.revisar`; sin él, cada uno lleva a su pantalla del sistema), restaurar una copia y más ajustes.
Se abre sola **una vez**, 3 s después de ver la pantalla de inicio, solo si falta Shizuku o la accesibilidad
(clave `primeros_pasos_vista`); siempre está en Ajustes › «Primeros pasos».

## Qué hace

- **Pantalla de inicio**: «De un vistazo» arriba (fecha, próxima alarma si suena en menos de 12 h y carga de
  la batería; se puede quitar), rejilla (3–7 columnas, 3–8 filas), dock (3–7 iconos) y la barra de búsqueda
  abajo, como en un Pixel. El texto pasa a oscuro solo si el fondo de pantalla es claro. **Cada zona con su
  cuadrícula**: inicio, dock y cajón tienen sus columnas, tamaño de icono (70–130 %) y nombres por separado.
  - Lo que hay en inicio son `Pieza`s (`Ajustes.kt`): casilla de arriba a la izquierda y cuántas ocupa. Se
    guarda en `inicio` como `x,y,w,h|clave` (el formato de la build 1, una clave por casilla, se convierte solo).
  - **Carpetas dinámicas como las de HyperOS** (`CarpetaVista.kt`): soltar un icono en el centro de otro crea
    una; soltarlo encima de una carpeta lo mete. De 1 × 1 enseña 9 apps en pequeño; **más grande** (se
    estira en pantalla, «Cambiar tamaño») las apps se abren desde fuera y la última casilla agrupa el resto.
    Abierta: nombre editable, añadir apps, mantener pulsada una app para sacarla. Con una sola app se deshace.
    Se guardan en `carpeta:id` (nombre y una clave por línea).
  - **Widgets** (`Widgets.kt`, `ElegirWidgetActivity`): mantener pulsado un hueco › «Añadir widget». Se
    estiran igual (`MarcoTamano`: marco con cuatro tiradores que encaja por casillas sin pisar nada).
  - **Copiar la pantalla de HyperOS** (`ImportarHyperOS.kt`, Ajustes › HyperOS, con Shizuku): abre el
    launcher de HyperOS, lo lee con `uiautomator dump`, abre cada carpeta con `input tap` para ver sus apps y
    saca los widgets exactos de `dumpsys appwidget` (los de su app con el tamaño más parecido). Pone la misma
    rejilla (`miui_home_screen_columns_size` y las casillas medidas), dock, carpetas con su tamaño y widgets.
    La base de datos de HyperOS (`content://com.miui.home.launcher.settings`) no se puede leer: pide un
    permiso de firma. **Lo lee un guion de shell aparte** (`empezar`, lanzado con `setsid` por Shizuku): si
    Lanzadera es la pantalla de inicio, HyperOS esconde su launcher, y al devolverle ese papel mata el proceso
    de Lanzadera («switched back to MIUI Home, killing process»). El guion deja los volcados en
    `/data/local/tmp/lanzadera-copia/`, devuelve la pantalla de inicio a Lanzadera y la abre con
    `--ez copiar_hyperos true`; `terminar` lo junta. **Probado en el POCO (2026-12-15): funciona** (29 apps,
    3 carpetas, 5 widgets, rejilla 5 × 8). Con 8 filas, a 100 % el nombre casi toca el icono de debajo: 90 %.
  - Mantener pulsado un icono: sus **accesos directos** (los de la app), Quitar, Cambiar icono, Información y
    Desinstalar. Si además se arrastra, el menú se cierra y el icono se mueve (también entre inicio y dock).
  - Mantener pulsado un hueco: fondo de pantalla, editar el centro de control y ajustes.
  - Acepta «Añadir a la pantalla de inicio» de otras apps (Chrome, **Iconos de Catapult**…) en `FijarActivity`.
- **Cajón de apps vertical** (deslizar hacia arriba): barra de búsqueda **abajo** (lo pidió el usuario, 2026-12-23; probado por ADB, build 180) que abre el Buscador, fila de
  las más usadas (el mismo contador que el Buscador) y todas por orden alfabético. Franja a la derecha para
  saltar por letras. Se cierra deslizando hacia abajo desde arriba de la lista. Apps ocultas en Ajustes.
- **Centro de control personalizable** (deslizar hacia abajo por la mitad derecha; la izquierda son las
  notificaciones, ver arriba): hora, brillo (con automático), mosaicos de dos en dos y volumen multimedia.
  Se eligen y ordenan en Ajustes › Mosaicos (`EditarCentroActivity`). Mosaicos: Wi-Fi, Bluetooth, Internet,
  linterna, no molestar, sonido (sonido/vibración/silencio), girar pantalla, modo avión, ubicación, ahorro de
  batería, tema oscuro, notificaciones, cámara, alarmas, calculadora, Buscador, Catapult y Ajustes.
  - Android **no deja** a las apps encender wifi, Bluetooth, datos, avión ni ubicación: sin Shizuku esos
    abren su panel del sistema. **Con Shizuku** se cambian de verdad: `cmd wifi set-wifi-enabled`,
    `cmd phone data`, `cmd bluetooth_manager`, `cmd connectivity airplane-mode`, `cmd location
    set-location-enabled`, `cmd power set-mode` y `cmd uimode night` (Android 17 ya no tiene `svc wifi/data`).
  - Brillo y girar pantalla necesitan «Modificar ajustes del sistema»; no molestar y silencio, el acceso a
    «No molestar». Se piden al tocarlos.
  - **Todos los del panel de HyperOS 4** (lista sacada de los recursos de `MiuiSystemUI.apk`) que una app
    puede hacer, como disponibles (no se añaden solos): vibrar, silenciar, brillo automático, modo lectura
    (`settings put system screen_paper_mode_enabled`, con Shizuku), NFC (`svc nfc`), punto de acceso (abre
    su ajuste), sincronizar, captura, bloquear, recientes y menú de apagado (con la accesibilidad de Catapult
    o, si no, `input keyevent`), escáner, grabar pantalla, enviar pantalla y Wallet. No se pueden: traducción
    y subtítulos con IA, ventana flotante, Dolby, ventilador, satélite (son internos de SystemUI).
  - **Los mosaicos de las otras apps** (`id` `t:paquete/clase`, todos los `TileService` instalados): se
    pulsan con Shizuku con `cmd statusbar click-tile`. Ese comando solo pulsa los que están en el panel del
    sistema, así que si no está se añade (`add-tile`), se pulsa y a los 6 s se quita (`remove-tile`).
- **Iconos**: redondos como en un Pixel, **iconos temáticos** (Android 13+), **paquetes de iconos** de Play
  Store (los compatibles con Nova/Lawnchair/ADW: se lee su `appfilter.xml`; a las apps que no trae se les
  aplican su fondo, máscara y brillo) y **cambiar el icono de una sola app** eligiéndolo de cualquier paquete
  (`ElegirIconoActivity`, con buscador). Se guarda en `lanzadera` como `icono:a:paquete/clase` →
  `paquete_de_iconos|dibujo`.
- **Buscador de Catapult de serie**: lo abren la barra del cajón y el **gesto de Catapult** (deslizar hacia
  abajo empezando en la franja del centro: 40 % del alto, 64 dp, 60 % del ancho, con los mismos ajustes
  `zona_*` del Buscador; desactivable). Si Catapult está instalado, su propia franja de accesibilidad va
  encima y es la que lo abre. En el Buscador, «Añadir a la pantalla de inicio» pone la app en Lanzadera.
- **Barra de abajo** (Ajustes › «Barra de búsqueda de abajo»): por defecto la **de Google**, el mismo widget
  que pone HyperOS (`googlequicksearchbox/.SearchWidgetProvider`, `BarraGoogle` en `Widgets.kt`); también
  la del Buscador o ninguna. Sin la app de Google o sin permiso de widgets, sale la del Buscador.

- **Shizuku** (`Consola.kt`, como `diablo/Consola` de Catapult; `newProcess` por reflexión, protegido en
  `proguard-rules.pro`):
  - **Panel de HyperOS bloqueado en la pantalla de inicio** (`Bloqueo` en `Guardian.kt`):
    `cmd statusbar send-disable-flag statusbar-expansion` al entrar y `… none` al salir (onPause), en una
    cola de un solo hilo para que no se adelanten. Para bajar el panel a propósito se suelta antes. Si la app
    se cierra por un error o el proceso muere, se quita (manejador de errores y al reconectar Shizuku).
    Probado por ADB: con la marca puesta, `expand-settings` y `expand-notifications` no hacen nada.
  - **Vigilante de permisos** (`Guardian`): cada 15 min (alarma inexacta, `ReceptorGuardian`, también al
    encender y al actualizar), al volver a inicio y al conectar Shizuku mira qué falta y lo concede:
    `WRITE_SECURE_SETTINGS`, `WRITE_SETTINGS`, «No molestar», contactos y archivos (Buscador), sin
    restricciones de batería, `appwidget grantbind --user 0` (en HyperOS 4 `--user current` falla) y, si el sistema le quitó ser la pantalla de inicio y el
    usuario la había elegido, `cmd role add-role-holder`. Sin Shizuku, con `WRITE_SECURE_SETTINGS` recupera
    «No molestar» escribiendo `enabled_notification_policy_access_packages`.

## Rendimiento (lo más importante para el usuario)

- **Sin Compose ni AppCompat**: todo son vistas normales. Librerías: `recyclerview` (cajón) y Shizuku.
- Las carpetas se pintan enteras en una sola vista (`CarpetaVista`) y solo piden los iconos que se ven. Los
  widgets solo escuchan actualizaciones con la pantalla de inicio delante (`onStart`/`onStop`).
- Se publica la compilación **release con R8** (`isMinifyEnabled` + `isShrinkResources`), no la debug.
- Cada icono se dibuja **una vez**, ya redondo y a un solo tamaño (52 dp), en un hilo de baja prioridad, y se
  comparte con el Buscador (`Catalogo.iconos`) para no tenerlo dos veces en memoria.
- `IconoVista` pinta icono y nombre en una sola vista (sin ImageView+TextView anidados).
- El cajón y el centro de control están siempre montados pero **INVISIBLE** (no se pintan) y abren sin
  esperas; mientras se mueven usan capa de hardware. Con uno abierto del todo, la pantalla de inicio no se
  pinta. La pantalla de inicio no usa «overlapping rendering» al desvanecerse.
- El desenfoque del Buscador viene **apagado** (es lo que más cuesta); se puede encender en sus ajustes.
- Los paquetes de iconos se leen una vez; los que se abren solo para elegir un icono se sueltan al salir.

## Cómo está hecha

- `app/build.gradle.kts` compila **sin copiar** la carpeta del Buscador de Catapult
  (`atajos-botones-app/app/src/main/java/com/atajosbotones/app/buscador/`), igual que Calladito con Escudo.
  Por eso el `namespace` es `com.atajosbotones.app` (ese código usa su `R`) y el código propio va en
  `com.catapult.lanzadera` importando `com.atajosbotones.app.R`.
- `buscador/Enlaces.kt` (`EnlacesBuscador`) es el punto de unión: `enLauncher = true` esconde en los ajustes
  del Buscador el gesto y la accesibilidad (aquí no hacen falta) y `anadirAInicio` pone apps en Lanzadera.
  `Permisos.kt` ya no importa `ServicioAtajos` (lo nombra por texto) para poder compilar aquí.
- Recursos copiados de Catapult: `anim/entrada|nada|salida.xml` e `ic_lupa.xml` (los usa el Buscador).
- Ficheros: `InicioActivity` (pantalla, gestos, menús), `Paginador`, `Cajon`, `PanelNotificaciones`,
  `FranjaSuperior`, `CentroControl` + `Mosaicos` + `Sistema`
  (brillo, volumen, panel de notificaciones), `Rejilla` (casillas y arrastre), `Gestos` (`Arrastre`,
  `Deslizable`), `Iconos` + `PaqueteIconos`, `Apps` (lista con `LauncherApps`, accesos directos),
  `Ajustes` (+ `Elemento`, `Escritorio`), `Colores` (Material You), `Pantalla` (base de los ajustes).
- Preferencias: SharedPreferences `lanzadera` (las del Buscador siguen en `ajustes`, y su contador de usos
  en `uso`).

## Sin hacer (ideas)

- La copia de HyperOS solo lee la página que está a la vista.
- En Xiaomi/HyperOS, los gestos de navegación a pantalla completa con un launcher de terceros pueden ir peor
  que con el de Xiaomi (lo decide el sistema). **Sin probar en el móvil.**

## Compilación

Workflow `.github/workflows/lanzadera-apk.yml`: se lanza cuando cambia `lanzadera-app/` o la carpeta
`buscador/` de Catapult. Publica la release «Lanzadera (build N)» con `lanzadera-N.apk`, sin marcarla
como *Latest*. Firma con el secreto `ANDROID_DEBUG_KEYSTORE`, como las demás.
