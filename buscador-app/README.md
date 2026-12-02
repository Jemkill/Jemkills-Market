# Buscador

Buscador para Android al estilo de Spotlight de iOS: apps, contactos, documentos, ajustes del teléfono,
calculadora y búsqueda web, con fondo desenfocado sobre la pantalla de inicio.

Reconstruido a partir del APK original (`es.buscador.rapido`), en Kotlin y sin dependencias de AndroidX
para que se abra al instante.

## Cómo se abre

- **Gesto de deslizar hacia abajo** en la pantalla de inicio o en el cajón de apps. El servicio de
  accesibilidad pone una franja invisible solo mientras el launcher está delante. Al deslizar hacia
  abajo sobre ella se abre el buscador. Los toques y deslizamientos normales se reenvían al launcher.
  La posición, el alto y el ancho de la franja se ajustan en *Ajustes › Gesto de deslizar*.
- **Cajón de apps**: si la barra de búsqueda del cajón recibe el foco (por ejemplo, con la opción de
  HyperOS de mostrar el teclado al abrir el cajón), o se abre el buscador del sistema de Xiaomi desde el
  launcher, se abre este en su lugar.
- **Asistente digital**: elegido como asistente, se abre al mantener pulsado inicio o encendido.
- **Mosaico** de ajustes rápidos y el propio icono de la app.

## Ajustes (engranaje arriba a la derecha)

*Configuración inicial*, con acceso directo a cada pantalla del sistema:

1. Servicio de accesibilidad (gesto). Incluye la ayuda para el «ajuste restringido» de Android 13+.
2. Contactos.
3. Acceso a todos los archivos (documentos).
4. En Xiaomi: ventanas emergentes en segundo plano, inicio automático y batería sin restricciones.

También permite elegir qué se busca, el tema (automático, claro u oscuro) y el desenfoque.

## Límites de Android

- Ninguna app puede leer los gestos del launcher de HyperOS sin ser el launcher. Por eso se usa la
  franja invisible: dentro de ella, mantener pulsado y arrastrar iconos no funciona igual (los toques
  se reenvían al levantar el dedo).
- El desenfoque necesita Android 12+ y que el sistema tenga activado el desenfoque entre ventanas.
  Si no lo tiene, se usa un fondo casi opaco.

## Compilar

Se compila con GitHub Actions (`.github/workflows/buscador-apk.yml`) en cada push a `main` que toque
`buscador-app/`. El APK se publica como Release y se firma con el secreto `ANDROID_DEBUG_KEYSTORE`.

> El APK original estaba firmado con otra clave: hay que **desinstalar el Buscador antiguo** antes de
> instalar este por primera vez.
