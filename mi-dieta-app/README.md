# Mi dieta (app Android)

Empaqueta `www/index.html` (la app *Mi dieta*: progreso con el nutricionista,
recetario + menú semanal y lista de la compra) como app Android con Capacitor 8.

- **Guardado:** solo en el móvil (`localStorage`). No hay cuentas ni servidor.
- **Copia de seguridad:** pestaña *Progreso* → *Copia de seguridad*.
  *Exportar datos* guarda `mi-dieta-AAAA-MM-DD.json` en Documentos (si Android lo permite)
  y abre el menú de compartir para mandarlo a Drive, correo, etc.
  *Importar copia* sustituye todos los datos por los del archivo (pide confirmación).
- **Escanear papel:** *Recetas y menú* → *Recetario* → *Escanear papel*.
  Foto con la cámara o imagen de la galería → texto con Google ML Kit en el propio
  móvil (sin conexión; la primera vez Google Play Services descarga el modelo) →
  el texto, editable, se convierte en recetas → vista previa editable
  (nombre, momento del día, ingredientes, preparación) → guardar las marcadas.
  En el navegador no hay cámara/OCR, pero se puede pegar texto en el mismo cuadro.
- La app empieza vacía (sin recetas de ejemplo).

## Estructura

| Ruta | Qué es |
| --- | --- |
| `www/index.html` | La app (un único HTML) |
| `capacitor.config.json` | Nombre «Mi dieta», id `com.midieta.app` |
| `assets/salad.svg` | Icono (ensaladera); `scripts/make-icons.mjs` genera los PNG |
| `scripts/copy-vendor.mjs` | Copia el runtime de Capacitor a `www/vendor/` |
| `scripts/patch-android.mjs` | Ajusta el proyecto Android (modelo OCR, nombre) |
| `../.github/workflows/mi-dieta-apk.yml` | Compila y publica el APK |

La carpeta `android/` no se guarda en el repositorio: el workflow la genera en cada
compilación con `npx cap add android`.

## APK automático (GitHub Actions)

Cada push a `main` compila un **APK de debug firmado**, lo sube como *artifact*
(`mi-dieta-apk`) y crea una *Release* `mi-dieta-build-N` con el `.apk` adjunto.
Para compartir la app basta con pasar el enlace de la última Release.

### Clave de firma estable (recomendado, una sola vez)

Android solo deja actualizar una app si el nuevo APK está firmado con la misma clave.
Sin configurar nada, cada compilación usa una clave nueva y hay que desinstalar
(perdiendo los datos: exporta antes una copia) para instalar la siguiente versión.

1. En GitHub: *Actions* → **Mi dieta – crear clave de debug** → *Run workflow*.
2. Descarga el artifact `debug-keystore` y abre `debug.keystore.base64.txt`.
3. *Settings* → *Secrets and variables* → *Actions* → *New repository secret*:
   nombre `ANDROID_DEBUG_KEYSTORE`, valor = el contenido de ese .txt.
4. Borra el artifact descargado. A partir de ahora todos los APK comparten firma.

## Compilar en local (opcional)

Requiere Node 22+, JDK 21 y Android SDK (Android Studio).

```bash
cd mi-dieta-app
npm install
npm run build
npm run android:add      # solo la primera vez
npm run icons
npx cap sync android
npx cap open android     # o: cd android && ./gradlew assembleDebug
```

Para probar la web en el navegador: `npm run serve` y abre http://localhost:8080.

## Notas

- Las fuentes (Atkinson Hyperlegible, Bricolage Grotesque) se cargan de Google Fonts;
  sin conexión la app usa la fuente del sistema.
- El análisis del texto escaneado es heurístico: funciona mejor con hojas donde cada
  receta tiene su nombre en una línea, los ingredientes debajo (con cantidad) y la
  preparación tras «Preparación:». Los encabezados DESAYUNO / MEDIA MAÑANA (o ALMUERZO) /
  COMIDA / MERIENDA / CENA asignan el momento del día.
