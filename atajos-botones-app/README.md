# Clic Clac (atajos de botones)

App Android nativa (Kotlin + Jetpack Compose) para asignar **combinaciones de los botones de
volumen** a acciones que tú defines: abrir una app (por ejemplo, Google Wallet), abrir un enlace o
acceso directo, o lanzar una **rutina** de varios pasos (linterna, No molestar, modo de sonido,
multimedia, bloquear la pantalla, captura…).

- Android 10 o superior (minSdk 29, targetSdk 36).
- **Rutinas automáticas** al estilo de Atajos de iOS: al llegar o salir de un lugar, al conectar un
  Wi-Fi o un Bluetooth, a una hora, al enchufar el cargador, con batería baja o al abrir una app.
- Sin permiso de Internet: los atajos y rutinas se guardan solo en el móvil (Room + DataStore) y no
  van en copias de seguridad.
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
| Doble o triple toque en la trasera | toc toc → abrir la cámara |

**Agitar y toques atrás** usan el acelerómetro y solo funcionan con la pantalla encendida (también
en la de bloqueo): con la pantalla apagada habría que tener el móvil despierto todo el rato. El sensor
solo se escucha si algún atajo activo los usa. Los toques se reconocen por un golpe seco que empuja el
móvil hacia ti, con el móvil quieto justo antes; los toques en la pantalla van al revés y no cuentan.
No es tan preciso como el de los Pixel: en *Ajustes › Agitar y toques atrás* se ajusta la
sensibilidad y hay un modo de prueba que enseña lo que reconoce sin ejecutar nada.

El botón de encendido no se puede usar: Android no se lo entrega a ninguna app.

Además, los atajos pueden lanzarse sin botones:

- **Ajustes rápidos**: tres botones («Atajo 1/2/3») que se asignan en la pestaña *Ajustes*.
- **Widget** de pantalla de inicio: al colocarlo eliges qué atajo ejecuta.

## Rutinas automáticas (pestaña «Rutinas»)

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

En la pestaña hay **ideas para empezar**: *Llego a casa*, *Salgo de casa*, *En el coche* (con
menú de destino), *Hora de dormir*, *Cargando de noche* y *Batería baja*.

> **Wi-Fi, Bluetooth y datos móviles:** desde Android 10, ninguna app normal puede activarlos o
> desactivarlos por su cuenta. Las rutinas muestran un aviso que, al tocarlo, abre el panel del
> Wi-Fi o del Bluetooth, para cambiarlo con un toque. Hacerlo sin tocar nada requeriría Shizuku
> (permisos ADB).

## Compartir atajos y rutinas

Con el botón de compartir (en las pestañas *Atajos* y *Rutinas*, en cada editor o en
*Ajustes › Compartir e importar*) se envían uno o varios atajos y rutinas como un archivo
`.clicclac` por WhatsApp, Telegram, correo… La app sigue sin Internet: el archivo sale solo por la
app que elijas.

- Si un atajo o una rutina usa «Ejecutar uno de tus atajos / rutinas», lo llamado se incluye solo.
- **No se envían datos personales:** la ubicación de las zonas, el nombre de tu Wi-Fi ni tus
  dispositivos Bluetooth (tampoco los de los pasos «Si»). Quien importa elige los suyos; hasta
  entonces la rutina avisa «falta elegirlo» y no se puede guardar.
- **Importar:** al tocar el archivo recibido se abre Clic Clac con una vista previa de lo que trae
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

HyperOS cierra con frecuencia las apps en segundo plano. Si cierra Clic Clac, Android deja su servicio
de accesibilidad **parado** (sigue saliendo activado en Ajustes, pero no hace nada) o lo **desactiva**.
No lo vuelve a arrancar hasta que lo desactivas y lo activas a mano. Para evitarlo, la app hace esto:

- **Notificación fija «Clic Clac está activo»** (*Ajustes › Mantener Clic Clac activo*, activado por
  defecto). Convierte el proceso en servicio en primer plano, que HyperOS respeta mucho más. La
  notificación se puede ocultar desactivando su canal y sigue funcionando.
- **Vigilante cada 15 minutos.** Si detecta que el servicio se ha parado, te avisa con una
  notificación que lleva directo a Accesibilidad. Tiene un botón «No avisar más» por si lo has
  desactivado tú.
- **Tarjeta en la pantalla principal** cuando está activado pero parado, con los pasos para arreglarlo.
- **Errores controlados.** Un fallo interno ya no cierra la app; el último error se guarda en *Ajustes*.
- **Opcional (avanzado):** si concedes una vez por ADB
  `adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS`,
  la app se reactiva sola sin avisarte.

Aun así, revisa los ajustes de Xiaomi de la sección siguiente: inicio automático, batería «Sin
restricciones» y candado en recientes.

## Instalación

1. Descarga el APK de la última *Release* del repositorio, o del *artifact* de la ejecución de
   GitHub Actions.
2. Ábrelo en el móvil y permite «instalar apps desconocidas» la primera vez.
3. Abre la app y sigue la pestaña **Permisos**.

### Permisos y ajustes en Xiaomi / HyperOS

1. **Servicio de accesibilidad** (imprescindible): *Ajustes › Ajustes adicionales › Accesibilidad
   › Apps descargadas › Clic Clac* › activar.
2. **Ajustes restringidos** (Android 13 o superior con APK instalado fuera de Play). Si el
   interruptor sale gris o aparece «Ajuste restringido»:
   1. Intenta activarlo una vez para que salga el aviso.
   2. Ve a *Ajustes › Apps › Administrar apps › Clic Clac*.
   3. Toca **⋮** (arriba a la derecha) › **Permitir ajustes restringidos** y confirma.
   4. Vuelve a Accesibilidad y actívalo.
3. **Inicio automático**: *Ajustes › Apps › Administrar apps › Clic Clac › Inicio
   automático* › activado.
4. **Ahorro de batería**: en la misma pantalla › *Ahorro de batería* › **Sin restricciones**.
5. **Otros permisos**: activa *Mostrar ventanas emergentes mientras se ejecuta en segundo plano*
   (sin esto no se abren apps desde los botones) y *Mostrar en la pantalla de bloqueo*.
6. **Bloquear en recientes**: en las apps recientes, mantén pulsada la tarjeta y toca el candado.
7. **No molestar** (opcional): solo si un atajo activa No molestar o pone el móvil en silencio.

La pestaña *Permisos* tiene botones que llevan a cada una de estas pantallas y marca cuáles faltan.

## Compilar

No hace falta tener Android Studio. El workflow
[`.github/workflows/atajos-botones-apk.yml`](../.github/workflows/atajos-botones-apk.yml) compila el
APK de debug en cada *push* que toque `atajos-botones-app/` (o a mano con *Run workflow*). Lo sube
como *artifact* y crea una *Release* `atajos-botones-build-N`.

Versiones: Gradle 8.14.3 (wrapper verificado), AGP 8.11.1, Kotlin 2.1.21, KSP 2.1.21-2.0.2,
Room 2.7.2 y Compose BOM 2025.06.00, con JDK 21 en el runner.

En local, con JDK 17+ y el Android SDK instalados:

```powershell
cd atajos-botones-app; .\gradlew.bat assembleDebug
```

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
│   ├── ServicioAtajos.kt        Servicio de accesibilidad que filtra los botones de volumen
│   ├── TilesAtajo.kt            Tres botones de Ajustes rápidos
│   └── Receptores.kt            Cargador, Bluetooth, alarmas, geovallas y arranque
├── widget/                      Widget y su pantalla de configuración
└── ui/                          Pantallas Compose: atajos, rutinas, editor de pasos,
                                 permisos, ajustes, EjecutarActivity (pide el desbloqueo
                                 y ejecuta) y PreguntaActivity (menús y Sí/No)
```
