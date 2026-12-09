# P\*\*\* TUS (carpeta `marquesina-app/`, paquete `com.catapult.marquesina`)

App **no oficial** para los autobuses urbanos de Santander. Rehace lo principal de la app oficial (tiempos, paradas,
líneas) con una estética moderna (Material 3, Material You, modo oscuro) y añade opciones nuevas. Lo secundario
(recarga, tarifas, objetos perdidos, contacto) se quitó a propósito: para eso el usuario usa la app oficial. No usa código ni datos de la app oficial:
todo sale del portal de **datos abiertos del Ayuntamiento** (`datos.santander.es`, sin clave).

Se compila solo en GitHub Actions (`.github/workflows/marquesina-apk.yml`) → release «P\*\*\* TUS (build N)»,
archivo `ptus-N.apk`. El nombre visible está en `res/values/strings.xml` (`app_name`).

**Descarga pública**: si existe el secreto `PTUS_PUBLICAR` (token de GitHub con «Contents: read and write» solo en
el repositorio público `Jemkill/ptus-app`), el workflow publica también allí cada build como `ptus.apk`. Enlace fijo a
la última versión: https://github.com/Jemkill/ptus-app/releases/latest/download/ptus.apk

## Qué hace

| Pestaña / pantalla | Qué hay |
|---|---|
| **Favoritos** | Paradas guardadas con los próximos autobuses en directo (se actualiza sola; tirar hacia abajo para forzar). Cada favorito puede llevar nombre propio, filtro de líneas, orden y si sale en el widget. |
| **Cerca** | Las 3 paradas más cercanas con tiempos en directo y la lista de las siguientes; botón para ver todas en el mapa. |
| **Viaje** | Planificador: origen (tu ubicación, una parada o cualquier punto del mapa) y destino (una parada o cualquier punto; con un punto se miran las paradas de alrededor y se suma el tramo a pie). Propone autobús directo o con **un transbordo** (en la misma parada o andando hasta N metros), con la hora real del primer autobús, la del segundo en la parada del cambio, la llegada aproximada y si el cambio cae dentro de los **60 min de transbordo gratis**. Botón para pagar y empezar la cuenta atrás. |
| **Líneas** | Todas las líneas; cada una con sus recorridos (pestañas por sentido/variante), mapa con el trazado y paradas en orden con los transbordos posibles. |
| **Tarjeta** | Saldo de la tarjeta que llevas tú: saldo inicial, «Pagar billete» resta el precio (0,40 € por defecto, se cambia arriba a la derecha) y empieza la cuenta atrás de transbordo; «Transbordo gratis» lo apunta sin cobrar; recargar, corregir, deshacer y movimientos. |
| **Buscar** | Paradas por número, nombre o calle (sin importar tildes) y líneas. |
| **Ajustes** (engranaje en Favoritos) | Tema, Material You o color propio, negro puro, cada cuánto se actualizan los tiempos y el widget, líneas por parada en el widget, segundo autobús, hora de llegada, minutos de transbordo y distancia a pie para transbordar. |

**Cuenta atrás del transbordo**: barra fija encima de las pestañas, notificación con el contador del sistema y aviso
cuando quedan 5 minutos (`Transbordo.kt`, WorkManager). La duración se cambia en Ajustes.

**Widget** (`widget/`, Jetpack Glance): paradas favoritas marcadas «en el widget», con las próximas llegadas de cada
línea, saldo o tiempo de transbordo en la cabecera y botón de actualizar. `TrabajoWidget` descarga los tiempos y se
reprograma cada 1–15 min (Ajustes); con la pantalla apagada no descarga. Alterna dos nombres de trabajo para no
cancelarse a sí mismo.

## Datos

- `paradas_bus` (paradas con lat/lon), `lineas_bus`, `lineas_bus_secuencia` (recorridos; coordenadas en UTM ED50,
  se corrigen a ETRS89 en `ApiSantander`): se guardan en archivos y se renuevan cada 3 días (`Repositorio`).
- `control_flotas_estimaciones`: tiempos en directo, se piden por parada (`query=ayto\:paradaId:N`). Trae las dos
  próximas llegadas por línea en segundos desde `fechActual`.
- Los horarios programados (`programacionTUS_horariosLineas`) están vacíos en el portal, por eso no hay horarios.
- El tiempo dentro del autobús del planificador es una estimación: distancia del recorrido a 13 km/h.

Mapas: vectoriales con MapLibre (13.0.x, la última con kotlin-stdlib 2.0) y estilos de OpenFreeMap, gratis y sin clave; estilo elegible en Ajustes. (Probado y descartado: CARTO, que ahora pide clave y sirve una imagen «API KEY REQUIRED».) Ubicación: `LocationManager`, sin Play Services.

## Sin probar

Todo: no hay SDK de Android en el PC, así que solo se ha comprobado que compila en GitHub Actions.
