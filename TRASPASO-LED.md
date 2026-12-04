# Traspaso: LED trasero del Redmi por ADB

Documento para seguir en otro PC lo que se dejó a medias sobre el LED trasero de notificaciones del
Redmi 17 5G (HyperOS 3.0.3.9).

## Cómo usarlo en el otro PC

1. Actualiza el repositorio: `git pull`.
2. Abre Claude Code en la carpeta del repositorio. `CLAUDE.md` se carga solo y ya enlaza a este documento.
3. Pega este mensaje para que Claude retome la tarea:

```text
Lee TRASPASO-LED.md y ayúdame a seguir con el LED del Redmi: tengo el móvil conectado por cable.
Guíame paso a paso con ADB, interpreta el resultado y deja configurado el apagado del LED al cargar.
```

## Dónde estamos

- **Problema:** con la luz de notificación activada, HyperOS enciende el LED trasero siempre que el móvil
  carga, y no deja desactivar solo eso.
- **Hecho:** Catapult tiene un apartado **LED** (desde la build 17, carpeta `atajos-botones-app/.../led/`):
  - colores propios para las notificaciones de un contacto o de una app, con cualquier color RGB;
  - opción «Apagar el LED al cargar», que escribe un ajuste del sistema al enchufar y desenchufar.
- **Falta:**
  1. Saber cómo se llama el ajuste interno que enciende el LED (pasos de abajo).
  2. Dar a Catapult el permiso `WRITE_SECURE_SETTINGS` por ADB.
  3. Probar en el móvil si HyperOS respeta el color que piden las apps (botón «Probar en el LED»).

## Paso 1: preparar el móvil (una vez)

1. Ajustes › Sobre el teléfono › pulsar 7 veces en «Versión de HyperOS».
2. Ajustes › Ajustes adicionales › Opciones de desarrollador › activar **Depuración USB** y
   **Depuración USB (ajustes de seguridad)**. Esta última pide la cuenta Xiaomi.

## Paso 2: preparar el PC (una vez)

1. Descargar las **SDK Platform-Tools** de Google para Windows (zip, no se instala) y descomprimirlas.
2. Abrir PowerShell en esa carpeta (Explorador › clic derecho › «Abrir en Terminal»).
3. Conectar el móvil por cable, ejecutar `.\adb devices` y aceptar la huella en el móvil. Debe salir el
   móvil con la palabra `device`.

## Paso 3: averiguar el ajuste del LED

Con el LED **desactivado** en los ajustes del móvil:

```powershell
.\adb shell "settings list system; settings list secure; settings list global" > led-apagado.txt
```

Con el LED **activado**:

```powershell
.\adb shell "settings list system; settings list secure; settings list global" > led-encendido.txt
```

Comparar y ver el estado de las luces:

```powershell
Compare-Object (Get-Content led-apagado.txt) (Get-Content led-encendido.txt)
.\adb shell dumpsys lights
```

Las líneas que cambian dicen el nombre del ajuste y sus valores. `settings list` no dice la tabla: si no
queda claro, se pregunta con `.\adb shell settings get <system|secure|global> <nombre>`.

## Paso 4: permiso para Catapult

```powershell
.\adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS
```

Comprobar en Catapult › Ajustes › «Si el servicio se para solo»: debe decir «✔ Concedido». Se mantiene al
actualizar el APK y solo se pierde al desinstalar.

## Paso 5: qué hacer con el resultado

- **Si hay un ajuste propio para la luz de carga:** basta con
  `.\adb shell settings put <tabla> <nombre> <valor de apagado>` y no hace falta Catapult.
- **Si solo hay un interruptor para todo el LED:** en Catapult › LED › «Apagar el LED al cargar», poner la
  tabla, el nombre y los valores de encendido y apagado, pulsar «Guardar» y activar el interruptor.
  Mientras carga no habrá luz de notificaciones.
- **Límite:** solo funciona si la tabla es `secure` o `global`. Android no deja a ninguna app escribir
  ajustes ocultos de `system`. Si está ahí, la alternativa es cambiarlo a mano por ADB, o buscar otra vía.

## Detalles técnicos (para Claude)

- Código: `atajos-botones-app/app/src/main/java/com/atajosbotones/app/led/` (`Led.kt`, `LedAjustes.kt`,
  `PantallaLed.kt`). Las notificaciones llegan desde `shh/servicio/FiltroNotificacionesService.kt`.
- Colores: por cada notificación con regla se publica una notificación «espejo» silenciosa en un canal con
  `lightColor` del color elegido (un canal por color, prefijo `led_`). Desde Android 8 el parpadeo lo
  decide el sistema, no la app.
- Carga: `Led.iniciar` registra en tiempo de ejecución el receptor de `ACTION_POWER_CONNECTED/DISCONNECTED`.
  El `ReceptorEventos` del manifiesto (disparador «Cargador» de las rutinas) probablemente no recibe esos
  avisos desde Android 8: está pendiente revisarlo.
- Leer ajustes ocultos desde la app falla a menudo desde Android 12; por eso el nombre se averigua por ADB.
