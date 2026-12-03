# Notas para Claude (traspaso entre equipos)

Repositorio con varias apps Android. Todas se compilan **solo en GitHub Actions** (no hay SDK de Android en
el PC). Cada push a `main` que toca la carpeta de una app lanza su workflow y publica una *Release* con el APK.
`gh` no está instalado: el estado de las compilaciones y las releases se mira en el navegador (Actions /
Releases del repositorio `Jemkill/mi-dieta-app`).

Idioma: todo (código, textos de la app, commits, README) en **español**.

## Catapult (`atajos-botones-app/`, paquete `com.atajosbotones.app`)

La app principal en la que se trabaja. Antes se llamaba *Clic Clac*; el paquete no cambia para que se instale
encima sin perder permisos. Workflow: `.github/workflows/atajos-botones-apk.yml` → release
«Atajos de botones (build N)», archivo `atajos-botones-N.apk`. El README de la carpeta lo explica todo con
detalle; esto es el resumen.

- **Kotlin + Compose**, minSdk 29, target/compile 36. Room (KSP), DataStore.
- **Menú lateral** (`ui/MainActivity.kt`, `enum Seccion`): Atajos, Rutinas, Shh, Escudo, Buscador, Permisos,
  Ajustes. Escudo y Buscador son actividades con Views (sin Compose) que se abren a pantalla completa.
- **Un único servicio de accesibilidad** (`servicio/ServicioAtajos.kt`): botones de volumen, rutinas y el
  gesto del Buscador (`buscador/ModuloGesto.kt`). Se unificaron las apps para que la accesibilidad no se
  revoque.
- **Vigilante** (`logica/Vigilante.kt`): alarma exacta cada 10 min (también en reposo) que repone la
  notificación fija y, si la accesibilidad se ha parado, la reactiva sola **si la app tiene
  `WRITE_SECURE_SETTINGS`** (se concede una vez por ADB, ver abajo); si no, avisa. Con Escudo encendido la VPN
  revisa la accesibilidad cada 30 s.
- **Shh** (`shh/`, antes la app Modo silencio): silencia mensajes y llamadas de contactos. DataStore
  `shh_ajustes`, base `modo_silencio.db`, notificaciones con IDs 910_001/910_002.
- **Escudo** (`escudo/`): bloqueo de anuncios por VPN local solo de DNS.
- **Buscador** (`buscador/`): estilo Spotlight, sin sugerencias al abrir; en el mejor resultado de una app,
  «Abrir» y «Abrir en Ajustes»; pulsación larga → «Añadir a la pantalla de inicio» / «Desinstalar».
- **Iconos**: icono de la app = catapulta blanca sobre naranja `#F57C00`. Todas las notificaciones y los
  mosaicos Atajo 1/2/3 usan `ic_catapulta`. Mosaicos con icono propio: Escudo `ic_escudo`, Buscador
  `ic_lupa`, Shh `ic_shh` (perfil mirando a la izquierda con el índice sobre los labios y el puño bajo la
  barbilla).

## Pendiente / siguiente paso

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

## Otras apps del repositorio

- `mi-dieta-app/` (workflow `mi-dieta-apk.yml`): solo se compila cuando cambia su carpeta. Antes se compilaba
  en cada push y su release salía como «Latest» tapando la de Catapult.
- `escudo-app/` → app **Calladito** (workflow `escudo-apk.yml`, release «Calladito (build N)»,
  `calladito-N.apk`, paquete `com.catapult.calladito`): Escudo como app independiente. **Compila la carpeta `escudo/` de
  Catapult sin copiarla**, así que `escudo/` no debe importar nada de fuera (lo que necesita pasa por
  `escudo/Enlaces.kt`). Los textos visibles con el nombre salen de `R.string.escudo_nombre`.
- `hercio-app/`, `widgets-app/` (Tesela): cada una con su workflow.
- `modo-silencio-app/` es la app antigua de Shh: está excluida de git en el equipo original y ya no se usa.
