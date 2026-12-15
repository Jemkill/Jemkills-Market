# Lanzadera (launcher al estilo Pixel)

Pantalla de inicio para Android con el aspecto de un Pixel (Material You), pensada para ir **fluida en
móviles con poca RAM** (el del usuario tiene 4 GB). Lleva de serie el **Buscador de Catapult**.
Paquete `com.catapult.lanzadera`, se instala junto a Catapult sin chocar.

## Qué hace

- **Pantalla de inicio**: «De un vistazo» arriba (fecha, próxima alarma si suena en menos de 12 h y carga de
  la batería), rejilla de apps (4 o 5 columnas, 4 a 6 filas), dock y la barra de búsqueda abajo, como en un
  Pixel. El texto pasa a oscuro solo si el fondo de pantalla es claro.
  - Mantener pulsado un icono: sus **accesos directos** (los de la app), Quitar, Cambiar icono, Información y
    Desinstalar. Si además se arrastra, el menú se cierra y el icono se mueve (también entre inicio y dock).
  - Mantener pulsado un hueco: fondo de pantalla, editar el centro de control y ajustes.
  - Acepta «Añadir a la pantalla de inicio» de otras apps (Chrome, **Iconos de Catapult**…) en `FijarActivity`.
- **Cajón de apps vertical** (deslizar hacia arriba): barra de búsqueda arriba que abre el Buscador, fila de
  las más usadas (el mismo contador que el Buscador) y todas por orden alfabético. Franja a la derecha para
  saltar por letras. Se cierra deslizando hacia abajo desde arriba de la lista. Apps ocultas en Ajustes.
- **Centro de control personalizable** (deslizar hacia abajo; se puede cambiar por el Buscador o por las
  notificaciones del sistema): hora, brillo (con automático), mosaicos de dos en dos y volumen multimedia.
  Se eligen y ordenan en Ajustes › Mosaicos (`EditarCentroActivity`). Mosaicos: Wi-Fi, Bluetooth, Internet,
  linterna, no molestar, sonido (sonido/vibración/silencio), girar pantalla, modo avión, ubicación, ahorro de
  batería, tema oscuro, notificaciones, cámara, alarmas, calculadora, Buscador, Catapult y Ajustes.
  - Android **no deja** a las apps encender wifi, Bluetooth, datos, avión ni ubicación: esos abren su panel
    del sistema (wifi e Internet salen encima, sin salir de inicio). Mantener pulsado → sus ajustes.
  - Brillo y girar pantalla necesitan «Modificar ajustes del sistema»; no molestar y silencio, el acceso a
    «No molestar». Se piden al tocarlos.
- **Iconos**: redondos como en un Pixel, **iconos temáticos** (Android 13+), **paquetes de iconos** de Play
  Store (los compatibles con Nova/Lawnchair/ADW: se lee su `appfilter.xml`; a las apps que no trae se les
  aplican su fondo, máscara y brillo) y **cambiar el icono de una sola app** eligiéndolo de cualquier paquete
  (`ElegirIconoActivity`, con buscador). Se guarda en `lanzadera` como `icono:a:paquete/clase` →
  `paquete_de_iconos|dibujo`.
- **Buscador de Catapult de serie**: la barra de búsqueda de inicio y la del cajón lo abren. En el
  Buscador, «Añadir a la pantalla de inicio» pone la app directamente en Lanzadera.

## Rendimiento (lo más importante para el usuario)

- **Sin Compose ni AppCompat**: todo son vistas normales. Única librería: `recyclerview` (cajón).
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
- Ficheros: `InicioActivity` (pantalla, gestos, menús), `Cajon`, `CentroControl` + `Mosaicos` + `Sistema`
  (brillo, volumen, panel de notificaciones), `Rejilla` (casillas y arrastre), `Gestos` (`Arrastre`,
  `Deslizable`), `Iconos` + `PaqueteIconos`, `Apps` (lista con `LauncherApps`, accesos directos),
  `Ajustes` (+ `Elemento`, `Escritorio`), `Colores` (Material You), `Pantalla` (base de los ajustes).
- Preferencias: SharedPreferences `lanzadera` (las del Buscador siguen en `ajustes`, y su contador de usos
  en `uso`).

## Sin hacer (ideas)

- Widgets de otras apps en la pantalla de inicio (`AppWidgetHost`), varias páginas, carpetas.
- El tiempo en «De un vistazo» (haría falta ubicación e Internet).
- Mosaicos que enciendan wifi/datos de verdad con Shizuku (como `logica/Poderes.kt` de Catapult).
- En Xiaomi/HyperOS, los gestos de navegación a pantalla completa con un launcher de terceros pueden ir peor
  que con el de Xiaomi (lo decide el sistema). **Sin probar en el móvil.**

## Compilación

Workflow `.github/workflows/lanzadera-apk.yml`: se lanza cuando cambia `lanzadera-app/` o la carpeta
`buscador/` de Catapult. Publica la release «Lanzadera (build N)» con `lanzadera-N.apk`, sin marcarla
como *Latest*. Firma con el secreto `ANDROID_DEBUG_KEYSTORE`, como las demás.
