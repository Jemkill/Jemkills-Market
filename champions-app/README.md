# Campeones

Pokédex y creador de equipos de **Pokémon Champions** para Android, **sin conexión**: todos los datos y las
imágenes van dentro del APK. Rehace en el móvil la parte de Pokédex y Team Builder de
[championslab.xyz](https://championslab.xyz) (web no oficial), sin las estadísticas de uso, el simulador
ni lo demás de la web.

Paquete `com.catapult.campeones`, Kotlin + Compose, minSdk 29. Se compila en GitHub Actions
(`.github/workflows/campeones-apk.yml`) → release «Campeones (build N)», archivo `campeones-N.apk`.
La app no pide ningún permiso.

## Qué hace

Cuatro partes, cada una con su color (Pokédex verde azulado, Favoritos ámbar, Equipos rojo, Daño morado), con el mismo
estilo que P\*\*\* TUS y Mi dieta: barra de título grande con el icono de la parte y tarjetas con borde fino.

- **Pokédex** con los 287 Pokémon del formato, como en la web: cabecera con la temporada, la regulación y sus
  reglas, y rejilla de tarjetas. Buscador por nombre, tipo, nº, habilidad o movimiento (en español o inglés),
  botón «Filtros» (tipo, megas, favoritos, rol, generación y estadística base mínima) y desplegable para ordenar.
  Los roles se calculan como en el creador de la web (stats base y movimientos de sus sets más usados).
- **Ficha**: stats base y rango a nivel 50, megas (se cambia de forma con un toque), tabla de debilidades,
  habilidades, sets sugeridos y todos los movimientos que aprende en Champions (con descripción).
- **Equipos** (se guardan en el móvil, `equipos.json` dentro de la app): 6 huecos, dobles o individual.
  Por Pokémon: habilidad, objeto, naturaleza, 4 movimientos y **puntos de estadística** (66 en total, 32 como
  mucho por stat, cada punto suma 1 a nivel 50) con la estadística final calculada (y la de la mega).
  Avisos de las reglas (especie u objeto repetido, movimientos que no aprende, puntos sin repartir…),
  tabla de debilidades del equipo, cobertura ofensiva y orden de velocidad.
- **Favoritos** (`favoritos.json`): Pokémon marcados con la estrella (en la ficha) y sets guardados de cada
  uno. Un set se guarda desde los sets sugeridos de la ficha, desde un hueco de un equipo (estrella arriba),
  creándolo en Favoritos o importándolo en formato Showdown, y se edita con el mismo editor que los equipos.
  Desde Favoritos se mete en un equipo con un toque, y al elegir el Pokémon de un hueco hay una pestaña
  «Mis sets».
- **Importar / exportar** en formato Showdown (copiar, compartir o recibir desde otra app con «Compartir»).
  Los puntos se escriben en una línea `SPs:`; al importar se aceptan también `EVs:` (si son EVs de siempre
  se pasan a puntos, 8 EVs ≈ 1 punto).

- **Daño** (calculadora, como vgcmulticalc.com): dos Pokémon (con el editor de sets de los equipos, o cargados
  de un equipo o de Favoritos) y el daño de cada movimiento en los dos sentidos: rango en % y PS, barra de PS y
  probabilidad de KO en 1 a 4 usos (tocando un resultado salen las 16 tiradas). Campo: dobles/individual, clima y
  campos; por Pokémon: megaevolución, estado, PS actuales, cambios de stats, Reflejo, Pantalla Luz, Velo Aurora,
  Compiescolta, Mano Amiga y crítico. La fórmula (`datos/Calculadora.kt`) es la de la 9.ª generación del
  calculador de Showdown, a nivel 50; incluye los objetos y habilidades que cambian el daño y los movimientos
  especiales más usados (Juego Sucio, Plancha Corporal, Psicocarga, Meteorobola, Desarme…), los que dependen
  del peso (Patada Baja, Hierba Lazo, Cuerpo Pesado…), de la velocidad o de los PS, y los de daño fijo. El
  contacto, los puñetazos, mordiscos, cortes y sonidos cuentan para Garra Dura, Peluche, Puño Férreo, Cortante…
  En los movimientos de varios golpes sale el daño de **un solo golpe** (así lo quiere el usuario). El peso y
  esas «banderas» de los movimientos no vienen de championslab: los añade `scripts/enriquecer_datos.py` con los
  datos públicos de Showdown (lo llama `extraer_datos.py` al final). Comprobada con el ejemplo de
  vgcmulticalc (Rayo Solar de Charizard contra Dragonite con Multiescamas: 7–9).

## Actualizar a una regulación nueva (cada ~3 meses)

**Opción 1, sin PC:** GitHub › Actions › **«Campeones – actualizar datos»** › *Run workflow*.
Si la web se ha mudado, se pone la dirección nueva en el campo «Dirección de la web». El workflow
(`.github/workflows/campeones-datos.yml`) saca los datos, enseña en el resumen qué ha cambiado (Pokémon,
megas, objetos y movimientos que entran o salen), los sube a `main` y lanza la compilación del APK nuevo.
Si los datos ya estaban al día, no hace nada.

**Opción 2, desde el PC** (o pidiéndoselo a Claude), en la raíz del repositorio:

```
pip install pillow
python champions-app/scripts/extraer_datos.py
```

y subir los cambios de `champions-app/app/src/main/assets` a `main`.

Los equipos guardados no se pierden: cada miembro guarda también el nombre del Pokémon, así que se encuentra
aunque la web cambie los números. Si un Pokémon sale del formato, su hueco aparece marcado («ya no está en la
regulación», toca para cambiarlo) y los objetos que dejen de estar permitidos salen en los avisos del equipo.
La app enseña en la Pokédex la regulación de sus datos (toca «Regulación M-D» para ver fechas y reglas).

## Datos

`app/src/main/assets/datos.json` y `app/src/main/assets/sprites/*.webp` se generan con
`scripts/extraer_datos.py`, que descarga los archivos JavaScript de championslab.xyz y saca de ellos los
Pokémon, movimientos, objetos, sets, la temporada activa y las traducciones al español.
Busca cada cosa por su **forma** (p. ej. una lista de objetos `{id,name,dexNumber,types,...}`), no por nombres
concretos de Pokémon u objetos ni por nombres de archivo, para que siga funcionando cuando cambie el roster o
la web se vuelva a desplegar. Antes de escribir comprueba que hay datos razonables; si algo imprescindible
no aparece se para con un error y no cambia nada. Lo secundario (sets, traducciones, temporada) solo da un
aviso. Las imágenes que ya no se usan se borran. Con `--sprites` vuelve a bajar todas.

Si un día falla, lo normal es que la web haya cambiado la forma de algún dato: el mensaje dice cuál
(«No se encuentra la lista de …») y hay que ajustar la función `buscar_…` correspondiente.

Los nombres de los Pokémon van en inglés (son iguales en español); movimientos, habilidades, objetos,
naturalezas y tipos, en español. Los Pokémon marcados como ocultos en la web no se incluyen.

Si una compilación falla en «Publicar Release» con *403 Resource not accessible by integration*, es porque el
commit cambia también algún archivo de `.github/workflows/` y GitHub no deja que su token automático etiquete
ese commit. El APK sí se compila (queda como *artifact* de la ejecución); basta con subir otro commit que solo
toque `champions-app/` para que salga la release.

**Sin probar en el móvil.**
