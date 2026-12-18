# Tesela · creador de widgets

App Android nativa (Kotlin, Jetpack Compose para la app, RemoteViews para los widgets) con widgets de
**calendario** y **reloj con el tiempo** para la pantalla de inicio. Lo único que se edita de cada widget es su
**paleta**: color de fondo, de texto, de acento y opacidad del fondo.

- minSdk 29 (Android 10) · targetSdk 36
- Todos los textos en español (los nombres de días y meses siguen el idioma del móvil).

## Widgets incluidos

Cada estilo es un widget independiente en el selector del launcher y todos se pueden redimensionar una vez
colocados (mantén pulsado el widget y arrastra los bordes). Si el estilo elegido no cabe en el nuevo tamaño, se
dibuja otro de la misma familia que sí quepa: por ejemplo, el mes en una sola fila pasa a «Fecha en línea», y la
hora con el tiempo a 4×1 pasa a «Hora y fecha». Al volver a agrandarlo recupera su estilo.

| Widget | Tamaño inicial | Al tocar |
|---|---|---|
| Calendario · Mes | 2×2 | Google Calendar (o el calendario del móvil) |
| Calendario · Mes grande | 4×3 | Calendario |
| Calendario · Hoja (taco) | 2×2 | Calendario |
| Calendario · Fecha en una fila | 4×1 | Calendario |
| Calendario · Agenda (próximos eventos) | 4×2 | Calendario |
| Calendario · Mes y hoy (mes + eventos de hoy) | 4×2 | Calendario |
| Reloj · Digital | 2×1 | Reloj (alarmas) |
| Reloj · Digital con fecha | 4×1 | Hora → Reloj · Fecha → Calendario |
| Reloj · Hora y tiempo | 2×2 | Hora → Reloj · Fecha → Calendario · Tiempo → tiempo de Google |
| Reloj · Hora y tiempo ancho | 4×2 | Igual, con lugar, descripción y mínima/máxima |
| Reloj · Previsión por horas | 5×2 | Hora → Reloj · Fecha → Calendario · Tiempo y horas → tiempo de Google |
| Reloj · Analógico | 2×2 | Reloj |
| Reloj · Analógico y tiempo | 2×2 | Reloj · Tiempo → tiempo de Google |

- La hora y las fechas usan `TextClock`/`AnalogClock`, que el sistema actualiza solo, sin gastar batería.
- El mes y la agenda se redibujan poco después de medianoche, cada 30 minutos y, la agenda, también cuando
  cambia algo en el calendario.
- Al tocar el tiempo se abre el tiempo de Google, como en el widget nativo de Android: la app de Google
  muestra su ficha del tiempo a pantalla completa. Si la app de Google no está, se abre la del fabricante
  (Xiaomi `com.miui.weather2`, etc.) y, como último recurso, una búsqueda de «tiempo».
- En Android 12+ las agujas del reloj analógico toman los colores de la paleta. En Android 10–11 se quedan
  blancas (limitación del sistema), aunque la esfera sí cambia de color.

## Colores

- Al **colocar** un widget se abre «Personaliza el widget», con una vista previa real sobre un fondo de ejemplo,
  temas rápidos (Noche, Día, Cristal, Menta…), un selector de color (muestras, matiz/saturación/brillo, código
  `#RRGGBB`) y la opacidad.
- En la app, la pestaña **Widgets** lista los widgets colocados para editar sus colores y un catálogo con
  todos los estilos (botón «Añadir» si el launcher lo permite).
- En **Ajustes** está la **paleta predeterminada**, que usan los widgets nuevos.
- En Android 12+ también se puede reconfigurar con una pulsación larga sobre el widget.
- **Material You** (2026-12-17, igual que en Catapult): temas rápidos «Material You» (sigue al modo claro u
  oscuro), «You claro» y «You oscuro», con los colores del sistema sacados del fondo de pantalla
  (`Paleta.dinamico` y `Paleta.resuelta()`). `widgets/MaterialYou.kt` repinta los widgets al cambiar el fondo o
  el modo oscuro. Elegir un color a mano lo deja fijo.

## Tiempo meteorológico

- Fuente: [Open-Meteo](https://open-meteo.com). Google no ofrece sus datos del tiempo gratis a otras apps (su
  Weather API exige proyecto en Google Cloud con facturación), así que los widgets usan Open-Meteo y al tocarlos se
  abre el tiempo de Google.
- Open-Meteo es gratuita para uso no comercial, **sin clave ni cuenta**,
  con licencia CC BY 4.0 (la atribución está en Ajustes → Acerca de).
- La petición es `api.open-meteo.com/v1/forecast?latitude=…&longitude=…&current=temperature_2m,weather_code,is_day&hourly=temperature_2m,weather_code,is_day,precipitation_probability&daily=temperature_2m_max,temperature_2m_min`
  (la previsión por horas alimenta el widget 5×2; se guardan las próximas 14 horas),
  con las coordenadas **redondeadas a 2 decimales** (~1 km).
- **Ubicación** (pestaña Tiempo):
  - *Automática*: ubicación aproximada (`ACCESS_COARSE_LOCATION`) con el `LocationManager` del sistema, sin
    Google Play Services. Solo se toma **con la app abierta**: no se pide el permiso «Permitir todo el
    tiempo». El nombre del sitio lo da el `Geocoder` del móvil.
  - *Ciudad fija*: se busca con la búsqueda de lugares de Open-Meteo (`geocoding-api.open-meteo.com`) y se
    usan siempre esas coordenadas.
- **Actualización**: WorkManager cada **30 minutos** con conexión, mientras haya algún widget que muestre el
  tiempo. También se actualiza al abrir la app si la lectura tiene más de 30 minutos.

### Xiaomi / HyperOS

Para que el tiempo se refresque en segundo plano, en *Ajustes → Apps → Tesela* activa **Inicio automático** y
pon **Ahorro de batería → Sin restricciones**. La app tiene un botón que abre esa pantalla (Ajustes → «Abrir
ajustes de la app»).

## Permisos

| Permiso | Para qué |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Consultar Open-Meteo |
| `ACCESS_COARSE_LOCATION` | Ubicación aproximada (opcional; se puede usar una ciudad fija) |
| `READ_CALENDAR` | Widget de agenda (opcional; los eventos no salen del móvil) |
| `RECEIVE_BOOT_COMPLETED` | Volver a programar el aviso de medianoche tras reiniciar |

No hay cuentas, anuncios ni analítica.

## Compilar

No hace falta tener nada instalado: el APK lo compila GitHub Actions
(`.github/workflows/widgets-apk.yml`) en cada push a `main` que toque `widgets-app/`, y también se puede lanzar
a mano (*Actions → Tesela (widgets) → Run workflow*). El resultado se publica:

- como **artifact** `tesela-apk`, y
- como **Release** `tesela-build-N`, con el archivo `tesela-N.apk` listo para descargar en el móvil.

Para compilar en local, con JDK 17+ y el Android SDK:

```bash
./gradlew assembleDebug
```

### Clave de firma (para instalar actualizaciones encima)

Si no existe el secreto `ANDROID_DEBUG_KEYSTORE`, cada compilación se firma con una clave nueva y habrá que
desinstalar la versión anterior antes de instalar la siguiente. Para evitarlo:

1. Reutiliza el mismo `debug.keystore` que las otras apps del repositorio (o genera uno con `keytool`, con
   alias `androiddebugkey` y contraseñas `android`).
2. Conviértelo a base64. En PowerShell:
   `[Convert]::ToBase64String([IO.File]::ReadAllBytes("debug.keystore"))`
3. En GitHub, ve a *Settings → Secrets and variables → Actions → New repository secret* y crea
   `ANDROID_DEBUG_KEYSTORE` con ese texto como valor.

## Estructura

```
app/src/main/java/com/tesela/widgets/
├── TeselaApp.kt               Aplicación (ámbito de corrutinas)
├── datos/                     Paleta, Open-Meteo, ubicación y agenda
├── trabajo/                   WorkManager: tiempo cada 30 min y cambios del calendario
├── widgets/                   Tipos, proveedores, Renderizador (RemoteViews) y aperturas
└── ui/                        Compose: pantallas, editor de paleta, vista previa y configuración
```
