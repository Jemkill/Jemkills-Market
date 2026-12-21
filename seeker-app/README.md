# Seeker

Lista de deseos que vigila precios. Guardas un producto («Nintendo Switch 2») o un vuelo (SDR → LON en
diciembre) y Seeker busca su precio cada X horas en sitios fiables, guarda el historial y te avisa cuando
es buen momento para comprar.

- Paquete `com.catapult.seeker`, minSdk 29, Kotlin + Compose, sin librerías aparte de WorkManager.
- Workflow `.github/workflows/seeker-apk.yml` → release «Seeker (build N)», archivo `seeker-N.apk`
  (sin marcar como «Latest»). Firmado con la clave compartida (`ANDROID_DEBUG_KEYSTORE`).

## De dónde saca los precios (todo gratis)

**Productos** (`buscar/`):

1. **Enlaces que guardes** (o compartas con Seeker desde Amazon, el navegador…): se lee la ficha.
2. **Tiendas fiables de su categoría** (`Tiendas.kt`, `BuscadorTiendas.kt`): cada producto tiene un tipo
   (`datos/Categoria.kt`: electrónica, videojuegos, hogar, moda, deporte, belleza, libros, juguetes,
   supermercado u otros), que se adivina por el nombre o se elige en el editor, y se busca solo en las tiendas
   de ese tipo (31 en el catálogo; Amazon y El Corte Inglés en todos). Según la tienda (`Tiendas.Modo`):
   Amazon trae el precio en el listado; MediaMarkt y GAME publican un `ItemList` de schema.org; El Corte
   Inglés da las fichas en sus enlaces; **cualquier otra** (`ENLACES`: Leroy Merlin, Zalando, Foot Locker,
   Alcampo) se busca de forma genérica: enlaces del listado cuyo texto o dirección es el producto y precio de
   la ficha (3 fichas por tienda). Las que bloquean a las apps (PcComponentes, Decathlon, Carrefour, Sephora…,
   marcadas con * en Ajustes) van por Bing con `site:`, que da poco: con la clave de Gemini salen mucho mejor.
   En Ajustes se apaga cualquier tienda y se añaden webs propias (van por Bing). **DuckDuckGo ya no
   sirve**: desde diciembre de 2026 contesta con su pantalla antirrobots (`anomaly`, HTTP 202). Probado desde
   el PC: PcComponentes, Carrefour, Worten e idealo dan 403; Mojeek y Startpage, captcha.
3. **Gemini con búsqueda de Google** (opcional, con la clave gratis de AI Studio, la misma que Chup Chup):
   encuentra más tiendas. Sus precios se **comprueban en la propia página**; si no se puede, solo se aceptan
   de tiendas de la lista.

El precio de una ficha (`PrecioWeb.kt`) sale del JSON-LD de schema.org (lo que publican casi todas las
tiendas para Google), si no de las etiquetas `meta` de precio y, en Amazon, de `priceAmount` / `a-offscreen`.
Para no colar accesorios ni juegos (`Texto.coincide`): el título debe tener **todos los números** del nombre
(«Switch 2» ≠ «Switch») y el 75 % de las palabras; delante del nombre solo puede haber relleno («Consola»),
así que «Zelda… – Nintendo Switch 2» queda fuera; sin packs ni sets («+», pack, bundle, set, estuche, miniaturas, «paquete de 3», «x3») salvo que se pidan y sin
palabras excluidas (fundas, mando, reacondicionado…). Las palabras de tipo («libro», «perfume»,
«zapatillas») no son obligatorias. En Amazon la marca que va aparte (moda: «NIKE») se añade al título.
Con 3 ofertas o más se tiran los precios por debajo del 55 % del percentil 75 (juegos baratos que se cuelen).

La lista se agrupa por tipo, con filtros arriba («Todo», cada categoría con su número, «Vuelos»).

**Vuelos** (`buscar/Vuelos.kt`):

- **Ryanair**: su buscador de tarifas (`/api/farfnd/v4/oneWayFares`), sin cuenta. No es una API oficial.
- **Travelpayouts / Aviasales** (opcional, token gratis en travelpayouts.com): todas las aerolíneas; son precios
  vistos por otros usuarios en las últimas ~48 h.
- **Gemini** (si hay clave).
- En la ficha, botones para abrir la misma búsqueda en Google Flights y Skyscanner.

Origen y destino se escriben por nombre y se eligen de una lista (`buscar/Lugares.kt`, autocompletado público
de Travelpayouts, sin token); al guardar se comprueba que el código existe («TOK» no: Tokio es **TYO**, la
ciudad entera; Narita NRT, Haneda HND). Travelpayouts se pide por meses y se filtra por el margen de días; si
no hay precio en esas fechas, el aviso dice la opción más cercana («ida 5 oct · vuelta 14 oct, 993 €»).
Son precios que otros han visto en Aviasales: para fechas exactas casi nunca hay, conviene un margen de días.

**Cadena de IAs** (`buscar/IA.kt`, como en Chup Chup; claves en Ajustes, SharedPreferences `ajustes`,
`gemini` e `ia_<SERVICIO>`): primero las que **buscan en internet** solas, Gemini (búsqueda de Google) y
**Mistral** (herramienta `web_search` de la API `/v1/conversations`; funciona con el plan gratis: probado el
2026-12-21, encontró el perfume en Primor, Druni, Sephora y El Corte Inglés). Si no dan nada, **Tavily**
(`api.tavily.com/search`, 1.000 búsquedas gratis al mes) busca dentro de las tiendas fiables
(`include_domains`) y la primera IA con clave lee los resultados: Gemini sin búsqueda (mucho más cupo),
Groq, Cerebras, OpenRouter (`:free`, se eligen de su lista) o Mistral. Groq ya no da gratis sus modelos que
buscan (`groq/compound`: 404) y OpenRouter cobra la búsqueda web. Los precios se comprueban en la ficha.

**Importar claves de Chup Chup** (Ajustes): Chup Chup las comparte con un `ContentProvider`
(`content://com.catapult.cucharon.claves`, `importar/ClavesCompartidas.kt`) protegido por el permiso de firma
`com.catapult.permiso.CLAVES_IA`, que declaran las dos apps (misma clave de firma del workflow). Probado el
2026-12-21 (Seeker 15, Chup Chup 18): Seeker tiene el permiso y ADB recibe «Permission Denial».

**Gemini y el cupo**: la búsqueda de Google de la clave gratis tiene poco cupo al día (se gastó con 9 productos
de prueba). Por eso Gemini solo se usa si las tiendas dan menos de 3 tiendas con precio, o en vuelos si nada
más encuentra. `gemini-2.5-flash` ya no se da a cuentas nuevas (404); se usan los modelos `-latest`.

### Hoteles, apartahoteles y entradas (build 17)

Dos tipos más en «Añadir»: **Hotel o apartahotel** (`Alojamiento`: dónde, entrada y salida, adultos, habitaciones,
hotel/apartahotel/da igual, estrellas mínimas) y **Evento, museo o parque** (`Evento`: qué, ciudad, día concreto o
cualquiera, número de entradas). Salen en la lista con sus propios grupos (🏨, 🎟️).

No hay ninguna API gratis de precios de hoteles ni de entradas para una app (la de hoteles de Travelpayouts,
Hotellook, da 404), así que **solo los busca la cadena de IAs** (`IA.alojamiento` / `IA.evento`): precio total de la
estancia o de las entradas, en webs de reserva fiables o la oficial, **sin reventa** (Viagogo, StubHub, TicketSwap… se
descartan por la URL). Sin ninguna IA con clave, la ficha lo dice. La ficha tiene botones a Booking y Google Hoteles,
o a una búsqueda de Google para las entradas.

### Brave como segundo buscador (build 20)

Para las tiendas marcadas con * (las que bloquean a la app), si Bing no encuentra ninguna ficha de una tienda, se
pregunta a **Brave** (`BuscadorTiendas.brave`): una sola búsqueda con todas las que faltan (`site:a OR site:b`),
como mucho una cada 5 s, y si responde 429 se deja media hora. Se probaron 9 buscadores (2026-12-21): solo Brave
daba enlaces; DuckDuckGo corta tras la primera, Google/Startpage/Ecosia piden captcha, Yahoo da error, Qwant necesita
JavaScript y Mojeek no tiene esas tiendas. **Probado en el Redmi**: la primera búsqueda dio 7 enlaces que Bing no
tenía, pero Brave **corta enseguida** (429 en el PC y en el móvil tras 3-4 búsquedas). Además, esas tiendas también
bloquean la ficha del producto (403) y ni Bing ni Brave ponen el precio en el resultado, así que un enlace de más
casi nunca da precio. Para PcComponentes, Carrefour, Druni, Sephora… lo que funciona es la cadena de IAs.

### Lo que le queda a cada IA (build 18, `buscar/Cupo.kt`)

En Ajustes › «IA para buscar» cada IA con clave tiene una barra:
- **Exacta** cuando el servicio lo dice: Groq y Cerebras mandan en las cabeceras las peticiones del día que quedan
  (`x-ratelimit-remaining-requests`), y se guarda tras cada uso o al pulsar «Probar».
- **Contada por Seeker** cuando no: Gemini (búsquedas de Google) y Mistral (búsquedas web) no dicen nada, así que
  Seeker cuenta sus peticiones del día y **aprende el límite** la primera vez que se agota. Hasta entonces la barra
  sale llena y dice «el límite se sabrá cuando se agote la primera vez». OpenRouter: 50 peticiones gratis al día;
  Tavily: 1.000 al mes.
- Una IA **agotada no se vuelve a llamar** hasta que se renueva: Gemini a medianoche de California (9:00 en España),
  el resto a medianoche UTC, Tavily el día 1. Las búsquedas web de Mistral tienen un límite por rato (no por día):
  se espera una hora. Antes la revisión perdía minutos esperando a Mistral.
- Si las IAs no pueden (sin cupo), se conservan **una vez** sus precios de la revisión anterior, marcados «de la
  revisión anterior», para que no desaparezcan de golpe.

Probado en el Redmi (build 18): Gemini «Agotado · vuelve el 22 dic, 9:00», Mistral «Agotado · vuelve el 21 dic,
14:09», OpenRouter «Quedan 50 de 50». Con las claves de Chup Chup, Mistral encontró el Good Girl en Notino (33,90),
Primor y Druni (47,95), El Corte Inglés (54,95) y Sephora; al momento su búsqueda web se bloqueó (límite del plan
gratis), así que hoteles y entradas aún no han dado precio: falta probarlos cuando Gemini o Mistral tengan cupo.
La clave de Mistral da 402 en `chat/completions` (leer resultados de Tavily), pero sí busca con `conversations`.

## Cuándo avisa (`Revisor.decidirAviso`)

Con el mejor precio de cada revisión: si baja del **precio objetivo**, si marca **mínimo histórico** o si baja
al menos el **% de Ajustes** (3 % de serie) desde la revisión anterior. No repite el aviso por el mismo precio;
si vuelve a subir, se olvida. La ficha y la lista enseñan además una valoración frente a los últimos 30 días
(«Mejor precio visto», «Buen momento», «Precio normal», «Caro ahora») y la gráfica del historial.

## Revisión en segundo plano

WorkManager (`trabajo/Revision.kt`): periódica cada 1, 3, 6 (de serie), 12, 24 o 48 h, con red (o solo wifi).
Al guardar un deseo se busca su precio enseguida. La revisión corre **en primer plano** con la notificación
silenciosa «Buscando precios…» (canal `busqueda`, servicio `dataSync`): sin eso HyperOS mataba el proceso
nada más salir de la app y la revisión se quedaba en el primer producto. En HyperOS hay que activar «Inicio automático» y batería «Sin
restricciones» para que revise con la app cerrada.

Datos: `files/deseos.json` (`datos/Almacen.kt`), ajustes en SharedPreferences `ajustes`.

## Probado por ADB en el Redmi 17 5G (build 3, 2026-12-21)

- «Nintendo Switch 2»: Amazon 479 €, MediaMarkt 489 €, GAME 499,99 € (la consola, sin juegos ni packs).
  El Corte Inglés da 403 al móvil (al PC no).
- Vuelo SDR → STN, 23 ene ± 4 días, solo ida: Ryanair 18,99 € el 27 ene; el enlace abre su web con el vuelo.
- Con objetivo 500 € llega el aviso «🛒 Nintendo Switch 2: 479 € en Amazon — Por debajo de tu precio».
- La revisión periódica queda programada en WorkManager (cada 6 h).

### Categorías (build 8, 2026-12-21)

Sin enlaces ni clave de Gemini, un producto de cada tipo:

| Producto | Mejor precio |
|---|---|
| Taladro Bosch EasyImpact 630 (hogar) | Leroy Merlin 51,99 €, Amazon 67,32 €, MediaMarkt 92,99 € |
| Nike Air Force 1 (moda) | Amazon 107,61 €, Foot Locker 119,99 € |
| Perfume Good Girl (belleza) | Amazon 75,95 € (variante Blush: Notino, Primor, Druni y Sephora no salen sin Gemini) |
| Lego Millennium Falcon (juguetes) | Amazon 329,99 € |
| Café Marcilla natural 500 g (súper) | Alcampo 7,46 € |
| Sony WH-1000XM5 (electrónica) | Amazon 227 € |
| Libro El principito | Amazon 12,30 € (build 9; en la 8 no salía: «libro» no va en el título) |

Zalando y El Corte Inglés dan 403 al móvil (al PC no). Alcampo falla a ratos (en la build 9 no contestó y
se conservó el precio anterior). La revisión acabó entera con la app en segundo plano.

Sin probar: Gemini y Travelpayouts (no hay clave/token en el móvil), compartir un enlace desde otra app y
avisos por bajada o mínimo histórico (hace falta que el precio cambie).

## Icono

Lupa con carrito y etiqueta con corazón sobre naranja y negro (dibujo elegido por el usuario), rehecho en
vectores por `icono/generar.py`: fondo, dibujo y **capa monocroma**, que Android tiñe con Material You cuando
están activados los iconos temáticos. `icono/seeker.svg` es la vista previa. Para cambiarlo, tocar las formas
del script y ejecutar `python seeker-app/icono/generar.py` desde la raíz del repo.
