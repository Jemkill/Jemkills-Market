# Campeones

Pokédex y creador de equipos de **Pokémon Champions** para Android, **sin conexión**: todos los datos y las
imágenes van dentro del APK. Rehace en el móvil la parte de Pokédex y Team Builder de
[championslab.xyz](https://championslab.xyz) (web no oficial), sin las estadísticas de uso, el simulador
ni lo demás de la web.

Paquete `com.catapult.campeones`, Kotlin + Compose, minSdk 29. Se compila en GitHub Actions
(`.github/workflows/campeones-apk.yml`) → release «Campeones (build N)», archivo `campeones-N.apk`.
La app no pide ningún permiso.

## Qué hace

- **Pokédex** con los 288 Pokémon del formato (temporada M-9, regulación M-D): buscar por nombre, tipo,
  habilidad o movimiento (en español o inglés), filtrar por tipo, generación y megas, ordenar por cualquier stat.
- **Ficha**: stats base y rango a nivel 50, megas (se cambia de forma con un toque), tabla de debilidades,
  habilidades, sets sugeridos y todos los movimientos que aprende en Champions (con descripción).
- **Equipos** (se guardan en el móvil, `equipos.json` dentro de la app): 6 huecos, dobles o individual.
  Por Pokémon: habilidad, objeto, naturaleza, 4 movimientos y **puntos de estadística** (66 en total, 32 como
  mucho por stat, cada punto suma 1 a nivel 50) con la estadística final calculada (y la de la mega).
  Avisos de las reglas (especie u objeto repetido, movimientos que no aprende, puntos sin repartir…),
  tabla de debilidades del equipo, cobertura ofensiva y orden de velocidad.
- **Importar / exportar** en formato Showdown (copiar, compartir o recibir desde otra app con «Compartir»).
  Los puntos se escriben en una línea `SPs:`; al importar se aceptan también `EVs:` (si son EVs de siempre
  se pasan a puntos, 8 EVs ≈ 1 punto).

## Datos

`app/src/main/assets/datos.json` y `app/src/main/assets/sprites/*.webp` se generan con
`scripts/extraer_datos.py`, que descarga los archivos JavaScript de championslab.xyz y saca de ellos los
Pokémon, movimientos, objetos, sets y las traducciones al español. Cuando empiece una temporada nueva:

```
pip install pillow
python champions-app/scripts/extraer_datos.py            # datos + imágenes nuevas
python champions-app/scripts/extraer_datos.py --sprites  # además vuelve a bajar todas las imágenes
```

Si la web cambia su estructura, el script avisa de qué marca no encuentra (busca los datos por trozos de texto
como `[{id:3,name:"Venusaur"`, porque los nombres de los archivos cambian en cada despliegue).
Los nombres de los Pokémon van en inglés (son iguales en español); movimientos, habilidades, objetos,
naturalezas y tipos, en español.

**Sin probar en el móvil.**
