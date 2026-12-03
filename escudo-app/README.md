# Calladito (Escudo como app suelta)

El bloqueador de anuncios y rastreadores por DNS de Catapult, como app independiente para quien no
quiera el resto (atajos, Shh, Buscador…). Se llama **Calladito** y su paquete es `com.catapult.calladito`: se puede tener instalada junto
a Catapult, pero Android solo permite **una VPN activa**, así que no enciendas las dos a la vez.

## Cómo está hecha

- **No hay código copiado.** `app/build.gradle.kts` compila directamente la carpeta
  `atajos-botones-app/app/src/main/java/com/atajosbotones/app/escudo/`. Cualquier cambio en Escudo
  (listas nuevas, arreglos) llega a las dos apps.
- El `namespace` es `com.atajosbotones.app` (el mismo que Catapult) porque ese código usa
  `com.atajosbotones.app.R`; el `applicationId` es distinto.
- Aquí solo viven el manifiesto, el icono (un pato mosqueado con una pinza de tender en el pico, sobre verde `#34C759`; `ic_escudo.xml` es aquí su silueta) y unos pocos
  recursos: `app_name` y `escudo_nombre` («Calladito»), el tema `Tema.Escudo` y `ic_escudo_aviso` (el icono del aviso
  fijo, que en Catapult es la catapulta).
- `escudo/Enlaces.kt` es el único punto de unión: Catapult rellena `Enlaces.alRefrescar` para vigilar
  su accesibilidad; aquí se queda vacío.

## Compilación

Workflow `.github/workflows/escudo-apk.yml`: se lanza cuando cambia `escudo-app/` o la carpeta
`escudo/` de Catapult. Publica la release «Calladito (build N)» con `calladito-N.apk`, sin
marcarla como *Latest* (esa sigue siendo la de Catapult). Firma con el mismo secreto
`ANDROID_DEBUG_KEYSTORE`.
