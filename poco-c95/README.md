# POCO C95 Pro: quitar el bloatware por ADB antes de configurarlo

Objetivo: que el móvil quede lo más limpio posible **antes** de meter cuentas, Wi-Fi y apps.
Todo se hace con `pm uninstall --user 0`: no hace falta root, no afecta a la garantía, no borra nada del
sistema y se puede deshacer (`restaurar.ps1`). Un restablecimiento de fábrica lo devuelve todo.

Archivos de esta carpeta:

| Archivo | Qué es |
|---|---|
| `limpiar.ps1` | El script: comprueba el móvil, guarda la lista de apps, quita el bloatware y lo apunta |
| `bloatware.txt` | La lista de lo que se quita. Las líneas con `#` no se tocan (opcionales: quita la `#`) |
| `restaurar.ps1` | Recupera una app quitada, o todas |
| `registro/` | Lo crea el script: listas de apps de antes y `desinstaladas.txt` |

---

## Paso 1. En el móvil: configuración inicial mínima

La depuración USB solo se puede activar después del asistente de bienvenida, así que hay que pasarlo
**sin conectar nada**:

1. Enciende el móvil, elige idioma y región (España).
2. **Wi-Fi: «Omitir» / «Configurar más tarde».** Sin internet, ni Xiaomi ni Google instalan las apps
   «recomendadas» durante el asistente. Si el asistente obliga a conectarse, conéctate pero en la pantalla
   de **apps recomendadas desmarca todas**.
3. **Cuenta de Google: «Omitir».** Cuenta Xiaomi: omitir.
4. Desactiva todo lo opcional que pregunte: anuncios personalizados, enviar datos de uso, ubicación
   mejorada, «Servicios de Xiaomi» opcionales, etc.
5. Ya en la pantalla de inicio: **Ajustes › Sobre el teléfono** › pulsa 7 veces en «Versión de HyperOS»
   (o «Versión de MIUI»).
6. **Ajustes › Ajustes adicionales › Opciones de desarrollador** › activa **Depuración USB**.
   (No hace falta «Depuración USB (ajustes de seguridad)» para esto; esa pide cuenta Xiaomi.)

## Paso 2. En el PC

1. `git pull` en el repositorio (o copia la carpeta `poco-c95` donde sea).
2. Conecta el móvil por cable USB (de datos, no solo de carga). Si pregunta el modo USB, elige
   «Transferencia de archivos».
3. Abre PowerShell en la raíz del repositorio y ejecuta, primero de prueba (no quita nada):

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1 -Simular
```

4. En el móvil sale un aviso con la huella del PC: marca **«Permitir siempre»** y acepta.
5. Si la lista que enseña te parece bien, ejecútalo de verdad:

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\limpiar.ps1
```

Qué hace el script:

- Si no encuentra `adb`, ofrece descargar las SDK Platform-Tools oficiales de Google en
  `poco-c95\platform-tools` (no se suben a git).
- Comprueba que hay un solo móvil y que es un POCO/Xiaomi, y enseña la versión de HyperOS.
- Guarda en `registro/` la lista completa de apps antes de tocar nada.
- Enseña las apps de `bloatware.txt` que de verdad están en el móvil y pide confirmación.
- Enseña además **todas las apps de terceros instaladas de fábrica** (Facebook, juegos, etc., aunque no
  estén en la lista) y deja elegir: todas, una a una o ninguna.
- Nunca toca la lista de protegidos (pantalla de inicio, Play Store, servicios de Google, Seguridad,
  instalador de paquetes, teclado, ajustes, teléfono, Temas, cuenta Xiaomi…), ni Catapult ni las demás
  apps del repositorio.
- Apunta todo lo quitado en `registro/desinstaladas.txt`.

## Paso 3. Terminar la configuración

1. Reinicia el móvil y comprueba: llamadas, datos móviles, cámara, pantalla de inicio, teclado.
2. Ahora sí: Wi-Fi, cuenta de Google, restaurar copia, etc.
3. **Vuelve a ejecutar `limpiar.ps1`** al terminar: al entrar en Google, Play Store a veces instala apps
   «recomendadas» por detrás. El script solo quita lo que siga ahí.
4. Recomendado en el móvil, sin ADB:
   - Ajustes › Contraseñas y seguridad › Privacidad › **Servicios de anuncios** › desactivar
     recomendaciones personalizadas.
   - En cada app de Xiaomi que quede (Seguridad, Archivos, Temas, Galería…) › Ajustes ›
     **desactivar «Recibir recomendaciones»**.
   - Play Store › Ajustes: desactivar las actualizaciones automáticas de apps que no quieras.

## Si algo falla o echas algo de menos

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 com.miui.notes
```

```powershell
powershell -ExecutionPolicy Bypass -File .\poco-c95\restaurar.ps1 -Todas
```

Las apps de terceros que se quitaron del todo se vuelven a instalar desde Play Store.

Errores típicos:

| Mensaje | Qué pasa |
|---|---|
| `unauthorized` | No se ha aceptado el aviso de la huella en el móvil |
| No aparece el móvil | Cable solo de carga, o falta activar «Depuración USB» |
| `Failure [DELETE_FAILED_INTERNAL_ERROR]` | Esa app no se deja quitar así: déjala |
| `Failure [not installed for 0]` | Ya estaba quitada |

## Opcional: Catapult en el móvil nuevo

Si instalas Catapult, con el móvil conectado y **«Depuración USB (ajustes de seguridad)»** activada (pide
cuenta Xiaomi; en el Redmi hizo falta reiniciar tras activarla):

```powershell
adb shell pm grant com.atajosbotones.app android.permission.WRITE_SECURE_SETTINGS
```

(usa `.\poco-c95\platform-tools\adb.exe` si `adb` no está en el PATH).

---

## Instrucciones para Claude (sesión del otro PC)

Si el usuario pega «Lee poco-c95/README.md y ayúdame a limpiar el POCO»:

1. El POCO C95 Pro no tiene lista de paquetes comprobada: los de `bloatware.txt` son los habituales de
   POCO/Xiaomi global. Lanza primero `limpiar.ps1 -Simular` y lee `registro/apps-sistema-*.txt`.
2. Busca en esa lista bloatware que no esté en `bloatware.txt` (paquetes de Xiaomi, Google o socios que
   no estén protegidos), explica al usuario qué es cada uno y, si quiere, añádelo a `bloatware.txt`.
   Nunca añadas nada que coincida con `$protegidos` de `limpiar.ps1`; si no sabes qué hace un paquete,
   dilo y recomienda dejarlo.
3. El script pide confirmación con `Read-Host`: no se puede contestar desde la herramienta de Bash/PowerShell
   de Claude. Dile al usuario que lo ejecute él en su terminal (o en el panel Terminal de la app).
4. Al terminar, haz commit de `bloatware.txt` si cambió y de `registro/`.
