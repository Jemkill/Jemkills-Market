# Hercio

App Android nativa (Kotlin + Jetpack Compose) para elegir **a qué tasa de refresco va cada app**
(por ejemplo, 120 Hz en el navegador y los juegos, 60 Hz en la lectura y el vídeo).

- Android 11 o superior (minSdk 30, targetSdk 36).
- Sin permiso de Internet: las reglas se guardan solo en el móvil.
- No hace falta root ni ordenador.

## Cómo funciona

1. Un **servicio de accesibilidad** detecta qué app está abierta. Solo mira el nombre del paquete,
   no lee la pantalla.
2. Pone una ventana invisible de 1×1 píxel por encima de todo y pide con ella el modo de pantalla
   de la tasa elegida (`preferredDisplayModeId`). Android hace caso a la ventana más alta que pide
   un modo, así que manda Hercio.
3. **El máximo lo marca el sistema**: para poder usar 120 Hz, el móvil tiene que estar en 120 Hz
   en *Ajustes › Pantalla*. Desde ahí, Hercio baja a 60 Hz en las apps que elijas.

En la pantalla principal hay un **probador** que fuerza 60 o 120 Hz y muestra en directo la tasa
real de la pantalla, para comprobar que funciona en tu móvil.

## Instalación paso a paso

1. Descarga el APK `hercio-N.apk` de la última *Release* «Hercio (build N)» del repositorio.
2. Ábrelo en el móvil y permite «instalar apps desconocidas» la primera vez.
3. Abre Hercio y sigue la tarjeta **Primeros pasos**:
   1. Móvil en **120 Hz** (*Ajustes › Pantalla › Frecuencia de actualización*).
   2. **Accesibilidad**: *Apps descargadas › Hercio* › activar. Si sale gris o «Ajuste
      restringido»: *Info de la app › ⋮ › Permitir ajustes restringidos* y vuelve a intentarlo.
   3. **Notificaciones**: permitir (aviso fijo para que HyperOS no cierre la app).
   4. **Batería**: «Sin restricciones».
   5. **Inicio automático** (Xiaomi): activado.
4. Usa el probador. Después asigna una tasa a cada app y elige la tasa del «Resto de apps».

## Opcional: reactivación automática (con PC)

HyperOS a veces para los servicios de accesibilidad. Si concedes una vez este permiso por ADB,
Hercio se vuelve a encender solo:

```
adb shell pm grant com.hercio.app android.permission.WRITE_SECURE_SETTINGS
```

## Limitaciones

- Algunos juegos o apps de vídeo fijan su propia tasa, y HyperOS puede tener reglas propias para
  ellos. En ese caso puede ganar el sistema.
- Mientras se reproduce una animación del sistema (abrir o cerrar apps), Android usa su tasa por
  defecto durante un momento.
