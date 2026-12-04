# Todo lo que hay que hacer por ADB en el Redmi

Lista de tareas pendientes en el Redmi 17 5G (HyperOS 3.0.3.9) que necesitan un PC con ADB:

1. Dar a Catapult el permiso para reactivar sola la accesibilidad (y para gestionar el LED).
2. Averiguar el ajuste del LED trasero para apagarlo al cargar.
3. Quitar apps de Xiaomi y de serie que no uso (bloatware).
4. Opcional: aplicar el tema de la pantalla de bloqueo del gato.

## Cómo usarlo en el otro PC

1. Actualiza el repositorio con `git pull`. Si no lo tienes, guarda este archivo en cualquier carpeta.
2. Abre Claude Code en esa carpeta.
3. Pega este mensaje:

```text
Lee TRASPASO-ADB.md y guíame paso a paso con ADB: tengo el Redmi conectado por cable.
Haz las tareas en orden y, para el bloatware, sigue las instrucciones para Claude del documento
y pregúntame app por app qué quiero quitar.
```

---

## 0. Preparación (una sola vez)

### En el móvil

1. Ajustes › Sobre el teléfono › pulsa 7 veces en «Versión de HyperOS».
2. Ajustes › Ajustes adicionales › Opciones de desarrollador › activa:
   - **Depuración USB**
   - **Depuración USB (ajustes de seguridad)**. Pide iniciar sesión con la cuenta Xiaomi. Sin ella falla el
     permiso de la tarea 1.

### En el PC

1. Descarga las **SDK Platform-Tools** de Google para Windows (un zip, no se instala) y descomprímelo.
2. Abre PowerShell en esa carpeta (Explorador › clic derecho › «Abrir en Terminal»).
3. Conecta el móvil por cable y ejecuta:

```powershell
.\adb devices
```

4. Acepta en el móvil el aviso con la huella del PC (marca «Permitir siempre»). El comando debe mostrar el
   móvil con la palabra `device`.

Todos los comandos de abajo se ejecutan en esa misma ventana.

---

## 1. Permiso para Catapult

Sirve para que Catapult reactive sola la accesibilidad si HyperOS la para, y para que pueda cambiar el
ajuste del LED de la tarea 2.

```powershell
.\adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS
```

Comprueba en **Catapult › Ajustes › «Si el servicio se para solo»** que dice «✔ Concedido». Se mantiene al
actualizar Catapult y solo se pierde si la desinstalas.

Si da `SecurityException`, falta activar «Depuración USB (ajustes de seguridad)».

---

## 2. LED trasero: averiguar el ajuste que lo enciende

Problema: con la luz de notificación activada, HyperOS enciende el LED siempre que el móvil carga.

Con el LED **desactivado** en los ajustes del móvil:

```powershell
.\adb shell "settings list system; settings list secure; settings list global" > led-apagado.txt
```

**Activa** el LED en los ajustes y ejecuta:

```powershell
.\adb shell "settings list system; settings list secure; settings list global" > led-encendido.txt
```

Compara los dos archivos y mira el estado de las luces:

```powershell
Compare-Object (Get-Content led-apagado.txt) (Get-Content led-encendido.txt)
```

```powershell
.\adb shell dumpsys lights
```

Las líneas que cambian dan el nombre del ajuste y sus dos valores. Para saber en qué tabla está, se pregunta
en cada una (la que no devuelva `null` es la buena):

```powershell
.\adb shell settings get secure NOMBRE_DEL_AJUSTE
```

Qué hacer con el resultado:

- **Hay un ajuste propio para la luz de carga:** se apaga con
  `.\adb shell settings put <tabla> <nombre> <valor de apagado>` y listo.
- **Solo hay un interruptor para todo el LED:** en **Catapult › LED › «Apagar el LED al cargar»**, poner
  la tabla, el nombre y los valores de encendido y apagado, pulsar «Guardar» y activar el interruptor.
  Mientras carga no habrá luz de notificaciones.
- **Límite:** Catapult solo puede cambiarlo si la tabla es `secure` o `global`. Android no deja a ninguna
  app escribir ajustes ocultos de `system`.

Prueba también, sin ADB: Catapult › LED › elige un color raro (morado) › «Probar en el LED» › apaga la
pantalla. Si el LED sale morado, los colores por contacto funcionan; si sale otro color, HyperOS impone su
paleta.

Más detalle en `TRASPASO-LED.md`.

---

## 3. Quitar bloatware

### Cómo funciona y por qué es seguro

Se usa `pm uninstall --user 0`. **No borra la app del sistema**: la quita para tu usuario. No hace falta
root, no afecta a la garantía, y se puede deshacer en cualquier momento. Un restablecimiento de fábrica las
devuelve todas, y alguna actualización grande de HyperOS puede reinstalar alguna.

Quitar una app:

```powershell
.\adb shell pm uninstall --user 0 NOMBRE.DEL.PAQUETE
```

Recuperarla:

```powershell
.\adb shell cmd package install-existing NOMBRE.DEL.PAQUETE
```

### Antes de empezar: guardar la lista de apps

```powershell
.\adb shell pm list packages -s > apps-sistema-antes.txt
```

```powershell
.\adb shell pm list packages -3 > apps-instaladas-antes.txt
```

Para buscar el nombre de paquete de una app concreta (ejemplo con «browser»):

```powershell
.\adb shell "pm list packages | grep -i browser"
```

### Lo que ya sé que quiero quitar

Los nombres de paquete pueden variar entre versiones: hay que comprobarlos con la lista de arriba antes de
quitar nada.

| App | Paquete probable |
|---|---|
| Tienda de aplicaciones de Xiaomi (GetApps) | `com.xiaomi.mipicks` |
| Navegador Mi | `com.mi.globalbrowser` (en algunas ROM, `com.android.browser`) |
| YouTube Music | `com.google.android.apps.youtube.music` |

### Candidatas habituales (a decidir una por una)

**Xiaomi, normalmente seguras de quitar:**

| App | Paquete probable | Qué hace |
|---|---|---|
| Mi Video | `com.miui.videoplayer` | Reproductor de vídeo de Xiaomi |
| Música de Xiaomi | `com.miui.player` | Reproductor de música |
| Juegos (Game Center) | `com.xiaomi.glgm` | Tienda y lanzador de juegos |
| Carrusel de fondos (Glance) | `com.miui.android.fashiongallery` | Fondos con anuncios en la pantalla de bloqueo |
| App Vault | `com.mi.globalminusscreen` | Pantalla a la izquierda del inicio |
| ShareMe | `com.xiaomi.midrop` | Compartir archivos entre móviles Xiaomi |
| Radio FM | `com.miui.fm` | Radio |
| Mi Remote | `com.duokan.phone.remotecontroller` | Mando por infrarrojos |
| Servicios y comentarios | `com.miui.miservice` | Soporte de Xiaomi |
| Informes de errores | `com.miui.bugreport` | Enviar fallos a Xiaomi |
| Quick Apps | `com.miui.hybrid` | Mini apps web de Xiaomi |
| Anuncios del sistema (MSA) | `com.miui.msa.global` | Publicidad en apps de Xiaomi |
| Analíticas de Xiaomi | `com.miui.analytics` | Telemetría |

**Google y socios, seguras si no las usas:**

| App | Paquete probable |
|---|---|
| Google TV (Play Películas) | `com.google.android.videos` |
| Google Meet | `com.google.android.apps.tachyon` |
| Google One | `com.google.android.apps.subscriptions.red` |
| Facebook (servicios preinstalados) | `com.facebook.appmanager`, `com.facebook.services`, `com.facebook.system` |
| Netflix (preinstalado) | `com.netflix.partner.activation` |
| Amazon (preinstalado) | `com.amazon.appmanager` |

**Útiles que solo se quitan si de verdad no las usas:** Notas (`com.miui.notes`), Tiempo
(`com.miui.weather2`), Brújula (`com.miui.compass`), Calculadora (`com.miui.calculator`), Grabador de
pantalla (`com.miui.screenrecorder`), Escáner (`com.xiaomi.scanner`, lo usa la cámara para leer QR),
Bola flotante (`com.miui.touchassistant`).

### NO tocar

Quitar estas puede romper el móvil, Catapult o lo que tenemos pendiente:

| Paquete | Por qué |
|---|---|
| `com.miui.home` | Es la pantalla de inicio |
| `com.android.systemui`, `miui.systemui.plugin` | Barra de estado y centro de control |
| `com.miui.securitycenter` | Seguridad y permisos de Xiaomi (inicio automático, ahorro de batería…) |
| `com.miui.global.packageinstaller`, `com.android.packageinstaller` | Sin esto no se pueden instalar APKs, como las actualizaciones de Catapult |
| `com.android.thememanager` | Temas: lo necesita el tema del gato |
| `com.xiaomi.account`, `com.miui.cloudservice` | Cuenta Xiaomi: la pide «Depuración USB (ajustes de seguridad)» |
| `com.xiaomi.finddevice` | Buscar dispositivo |
| `com.xiaomi.joyose` | Control de rendimiento y temperatura |
| `com.xiaomi.discover` | Actualizaciones de las apps del sistema |
| `com.android.vending`, `com.google.android.gms`, `com.google.android.gsf` | Play Store y servicios de Google |
| `com.android.phone`, `com.android.providers.*`, `com.qualcomm.*`, `com.mediatek.*` | Teléfono y piezas internas del sistema |
| Cualquier cosa con `launcher`, `settings`, `keyboard`, `inputmethod` o `ims` | Teclado, ajustes, llamadas por 4G… |

En caso de duda, no se quita.

### Instrucciones para Claude (sesión del otro PC)

1. Comprueba primero que `adb devices` muestra el móvil.
2. Saca las listas `apps-sistema-antes.txt` y `apps-instaladas-antes.txt` y guárdalas en una carpeta
   `adb/` en la raíz del repositorio (créala), para poder deshacer.
3. Cruza la lista real con las tablas de arriba. Usa los nombres de paquete **reales** del móvil, no los
   probables.
4. Pregunta al usuario con preguntas de opción múltiple, por grupos de hasta 4 apps:
   - primero, confirmar las tres que ya quiere quitar (tienda de Xiaomi, Navegador Mi, YT Music);
   - después Xiaomi seguras, Google y socios, y por último las útiles;
   - para cada app, una línea de qué hace y qué se pierde si se quita;
   - si en el móvil hay apps preinstaladas que no salen en las tablas, explícalas y pregunta también.
5. Nunca propongas nada de la tabla «NO tocar». Si una app no sabes qué hace, dilo y recomienda dejarla.
6. Quita las elegidas una a una con `pm uninstall --user 0`, comprueba que dice `Success` y apúntalas en
   `adb/desinstaladas.txt` con su comando para recuperarlas.
7. Al terminar, pide reiniciar el móvil y comprobar que funcionan las llamadas, los datos, la cámara, la
   pantalla de inicio y Catapult.
8. Haz commit de la carpeta `adb/`.

---

## 4. Opcional: tema de la pantalla de bloqueo

Desde la carpeta raíz del repositorio (no desde la de Platform-Tools; usa la ruta completa a `adb` si
hace falta):

```powershell
adb push temas-hyperos/gato-navidad/gato-navidad.mtz /sdcard/Download/gato-navidad.mtz
```

```powershell
adb shell am start -n com.android.thememanager/.ApplyThemeForScreenshot -e theme_file_path /sdcard/Download/gato-navidad.mtz
```

La segunda orden abre una pantalla interna de Temas que funcionaba en MIUI y **no está comprobada en
HyperOS 3**. Si se abre, aplica solo «Pantalla de bloqueo». Si da «Activity not found» o «Permission
denial», no hay forma por aquí. HyperOS puede revertir el tema al reiniciar.

---

## Resumen rápido de comandos

| Tarea | Comando |
|---|---|
| Ver el móvil | `.\adb devices` |
| Permiso de Catapult | `.\adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS` |
| Listar apps del sistema | `.\adb shell pm list packages -s` |
| Buscar un paquete | `.\adb shell "pm list packages \| grep -i texto"` |
| Quitar una app | `.\adb shell pm uninstall --user 0 paquete` |
| Recuperar una app | `.\adb shell cmd package install-existing paquete` |
| Leer un ajuste | `.\adb shell settings get <system\|secure\|global> nombre` |
| Cambiar un ajuste | `.\adb shell settings put <system\|secure\|global> nombre valor` |
