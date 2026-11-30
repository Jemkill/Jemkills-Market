# Atajos de botones

App Android nativa (Kotlin + Jetpack Compose) para asignar **combinaciones de los botones de
volumen** a acciones que tú defines: abrir una app (por ejemplo, Google Wallet), abrir un enlace o
acceso directo, o lanzar una **rutina** de varios pasos (linterna, No molestar, modo de sonido,
multimedia, bloquear la pantalla, captura…).

- Android 10 o superior (minSdk 29, targetSdk 36).
- Sin permiso de Internet: los atajos se guardan solo en el móvil (Room + DataStore) y no van en
  copias de seguridad.
- Todos los textos están en español.

## Qué combinaciones reconoce

| Combinación | Ejemplo |
|---|---|
| Doble pulsación | ▼ ▼ → abrir Google Wallet |
| Triple pulsación | ▲ ▲ ▲ → No molestar |
| Mantener pulsado | mantener ▲ → linterna |
| Volumen + y − a la vez | ▲+▼ → captura de pantalla |
| Secuencia (2 a 6 pulsaciones) | ▲ ▼ ▲ → rutina «Coche»: No molestar + abrir Maps |

Además, los atajos pueden lanzarse sin botones:

- **Ajustes rápidos**: tres botones («Atajo 1/2/3») que se asignan en la pestaña *Ajustes*.
- **Widget** de pantalla de inicio: al colocarlo eliges qué atajo ejecuta.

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

## Instalación

1. Descarga el APK de la última *Release* del repositorio, o del *artifact* de la ejecución de
   GitHub Actions.
2. Ábrelo en el móvil y permite «instalar apps desconocidas» la primera vez.
3. Abre la app y sigue la pestaña **Permisos**.

### Permisos y ajustes en Xiaomi / HyperOS

1. **Servicio de accesibilidad** (imprescindible): *Ajustes › Ajustes adicionales › Accesibilidad
   › Apps descargadas › Atajos de botones* › activar.
2. **Ajustes restringidos** (Android 13 o superior con APK instalado fuera de Play). Si el
   interruptor sale gris o aparece «Ajuste restringido»:
   1. Intenta activarlo una vez para que salga el aviso.
   2. Ve a *Ajustes › Apps › Administrar apps › Atajos de botones*.
   3. Toca **⋮** (arriba a la derecha) › **Permitir ajustes restringidos** y confirma.
   4. Vuelve a Accesibilidad y actívalo.
3. **Inicio automático**: *Ajustes › Apps › Administrar apps › Atajos de botones › Inicio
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
│   └── Preferencias.kt          DataStore: pausa, tiempos, Ajustes rápidos y widgets
├── logica/
│   ├── Detector.kt              Reconoce doble/triple/mantener/a la vez/secuencias
│   ├── Ejecutor.kt              Ejecuta los pasos de un atajo
│   └── Permisos.kt              Estado de permisos e intents a Ajustes (incl. Xiaomi)
├── servicio/
│   ├── ServicioAtajos.kt        Servicio de accesibilidad que filtra los botones de volumen
│   └── TilesAtajo.kt            Tres botones de Ajustes rápidos
├── widget/                      Widget y su pantalla de configuración
└── ui/                          Pantallas Compose: atajos, editor, permisos, ajustes y
                                 EjecutarActivity (pide el desbloqueo y ejecuta)
```
