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
2. **Tiendas fiables**: DuckDuckGo limitado con `site:` a la lista de Ajustes (Amazon, PcComponentes,
   MediaMarkt, El Corte Inglés, Fnac, Carrefour, Worten, GAME, Xtralife…). De cada ficha se saca el precio.
3. **Gemini con búsqueda de Google** (opcional, con la clave gratis de AI Studio, la misma que Chup Chup):
   encuentra más tiendas. Sus precios se **comprueban en la propia página**; si no se puede, solo se aceptan
   de tiendas de la lista.

El precio de una ficha (`PrecioWeb.kt`) sale del JSON-LD de schema.org (lo que publican casi todas las
tiendas para Google), si no de las etiquetas `meta` de precio y, en Amazon, de `priceAmount` / `a-offscreen`.
Para no colar accesorios (`Texto.coincide`): el título debe tener **todos los números** del nombre («Switch 2»
≠ «Switch») y el 75 % de las palabras, sin ninguna palabra excluida (fundas, reacondicionado…); y se tiran los
precios por debajo del 55 % de la mediana.

**Vuelos** (`buscar/Vuelos.kt`):

- **Ryanair**: su buscador de tarifas (`/api/farfnd/v4/oneWayFares`), sin cuenta. No es una API oficial.
- **Travelpayouts / Aviasales** (opcional, token gratis en travelpayouts.com): todas las aerolíneas; son precios
  vistos por otros usuarios en las últimas ~48 h.
- **Gemini** (si hay clave).
- En la ficha, botones para abrir la misma búsqueda en Google Flights y Skyscanner.

## Cuándo avisa (`Revisor.decidirAviso`)

Con el mejor precio de cada revisión: si baja del **precio objetivo**, si marca **mínimo histórico** o si baja
al menos el **% de Ajustes** (3 % de serie) desde la revisión anterior. No repite el aviso por el mismo precio;
si vuelve a subir, se olvida. La ficha y la lista enseñan además una valoración frente a los últimos 30 días
(«Mejor precio visto», «Buen momento», «Precio normal», «Caro ahora») y la gráfica del historial.

## Revisión en segundo plano

WorkManager (`trabajo/Revision.kt`): periódica cada 1, 3, 6 (de serie), 12, 24 o 48 h, con red (o solo wifi).
Al guardar un deseo se busca su precio enseguida. En HyperOS hay que activar «Inicio automático» y batería «Sin
restricciones» para que revise con la app cerrada.

Datos: `files/deseos.json` (`datos/Almacen.kt`), ajustes en SharedPreferences `ajustes`.

## Sin probar

Nada probado en el móvil todavía. Lo más frágil: que DuckDuckGo no corte las búsquedas (si pasa, la
alternativa es Gemini), que Amazon devuelva la ficha a una app (a veces da un captcha) y el buscador de Ryanair.
