# Radar

Tráfico aéreo en directo sobre un mapa moderno, sin anuncios. Paquete `com.catapult.radar`.

Nació el 2026-12-21 porque el usuario quería una estética más moderna para «Air Traffic»
(`eu.flightapps.airtraffic`, de Google Play). No se modificó ese APK: es de otro desarrollador y, al volver
a firmarlo, su clave de Google Maps deja de funcionar. Esta app está hecha desde cero con fuentes gratuitas
y sin claves (el repositorio es público).

## Qué hace

- **Mapa vectorial oscuro** (también claro y detallado) con los aviones como iconos que giran con el rumbo y
  se tiñen según la altitud (naranja bajo → verde → cian → azul → violeta en crucero alto; rojo si hay
  emergencia). Helicópteros con su propio icono. Los nombres de los vuelos aparecen al acercar el mapa.
- **Movimiento suave**: entre actualizaciones (cada 6 s por defecto) los aviones avanzan solos según su
  velocidad y rumbo (`RadarModelo.predecir`, como mucho 20 s).
- **Ficha del avión** (panel inferior de cristal): foto de Planespotters con su autor, vuelo IATA e ICAO,
  aerolínea y modelo, ruta origen → destino con barra de progreso y llegada estimada, altitud, velocidad,
  vertical y rumbo; «Más datos» (matrícula, propietario, país, hex, squawk, categoría).
  Botones **Seguir** (la cámara va con el avión; se suelta al mover el mapa con el dedo), **Favorito** y
  **Compartir** (enlace a globe.adsb.lol).
- En el mapa, del avión elegido: **estela** de lo recorrido desde que se abrió la app (cada tramo del color de
  su altitud), **ruta prevista** como arco ortodrómico discontinuo y halo que late.
- **Buscador**: filtra al momento lo que hay en el mapa y, con «Buscar en todo el mundo», pregunta a adsb.lol
  por vuelo (acepta IATA como `IB3456` para las aerolíneas comunes), matrícula o código hex.
  Con el cuadro vacío enseña los **favoritos** y si están volando ahora.
- **Ajustes**: estilo del mapa, unidades (métricas o de aviación), nombres, estela, ocultar los que están en
  tierra, intervalo de actualización y créditos de las fuentes.
- Botón «Mi ubicación» (el permiso se pide al pulsarlo) y leyenda de colores de altitud.

## Fuentes (todas gratis, sin cuenta)

| Qué | De dónde | Notas |
|---|---|---|
| Posiciones | `api.adsb.lol/v2/point/{lat}/{lon}/{radio NM}` (máx. 250) | Si responde 429, espera 30 s. |
| Buscar | `api.adsb.lol/v2/callsign/…`, `/v2/reg/…`, `/v2/hex/…` | |
| Ruta | `api.adsbdb.com/v0/callsign/{indicativo}` | Sin ceros delante del número: `IBE0151` → `IBE151` (`Api.indicativoNormalizado`). Rutas de base de datos: pueden no ser las de hoy. |
| Ficha | `api.adsbdb.com/v0/aircraft/{hex}` | |
| Foto | `api.planespotters.net/pub/photos/hex/{hex}` | Hay que enseñar el autor y enlazar a la foto (se hace). |
| Mapa | OpenFreeMap (`positron`, `liberty` y un `dark` propio) con MapLibre 12 | Fuente de las etiquetas: `Noto Sans Regular`. Nombres en español (`name:es`), también en los estilos remotos (`ControladorMapa.nombresEnEspanol`). |

(La ruta de adsb.lol, `api/0/routeset`, devolvía vacío el 2026-12-21; por eso se usa adsbdb.)

## Mapa oscuro

El `dark` de OpenFreeMap era casi negro (el usuario dijo que apenas se veía). La app lleva su propio estilo
`app/src/main/assets/estilo_oscuro.json` en azul noche (agua más oscura que la tierra, fronteras, carreteras y
aeropuertos visibles, nombres claros y en español), generado con `python -I radar-app/estilos/oscuro.py`
a partir del original (los colores están en el script). Las teselas siguen viniendo de OpenFreeMap.

## Código

- `datos/Api.kt`: todas las peticiones (HttpURLConnection + org.json, sin librerías) y cachés.
- `datos/Modelos.kt`, `datos/Formato.kt` (unidades, colores de altitud, distancias),
  `datos/Ajustes.kt` (SharedPreferences `radar`: ajustes, última cámara y favoritos).
- `ui/RadarModelo.kt`: bucle de actualización (solo con la app a la vista), estelas y selección.
- `ui/Mapa.kt`: `ControladorMapa`, todas las capas de MapLibre (iconos SDF teñidos por propiedad `color`).
- `ui/MainActivity.kt` (pantalla principal y repintado 2 veces por segundo), `ui/PanelAvion.kt`,
  `ui/PantallaBuscar.kt`, `ui/PantallaAjustes.kt`, `ui/Tema.kt` (siempre oscuro, acento cian).

Solo `arm64-v8a` (MapLibre lleva código nativo). Workflow `radar-apk.yml` → release «Radar (build N)»,
`radar-N.apk`, firmado con la clave compartida.

**Probado por ADB en el Redmi (build 1, 2026-12-21)**: arranca, carga los aviones teñidos por altitud y «atrás» funciona. La ficha del avión y el buscador, sin probar.
