package com.catapult.seeker.datos

import org.json.JSONArray
import org.json.JSONObject

enum class Tipo(val emoji: String) { PRODUCTO("🛒"), VUELO("✈️"), ALOJAMIENTO("🏨"), EVENTO("🎟️") }

/** Qué alojamiento se busca. */
enum class ClaseAlojamiento(val nombre: String) { CUALQUIERA("Hotel o apartahotel"), HOTEL("Hotel"), APARTAHOTEL("Apartahotel o apartamento") }

data class Alojamiento(
    /** Ciudad o zona («Tokio», «Benidorm centro»), o el nombre de un hotel concreto. */
    val destino: String,
    /** yyyy-MM-dd */
    val entrada: String,
    /** yyyy-MM-dd */
    val salida: String,
    val adultos: Int = 2,
    val habitaciones: Int = 1,
    val clase: ClaseAlojamiento = ClaseAlojamiento.CUALQUIERA,
    /** 0 = da igual. */
    val estrellasMin: Int = 0,
) {
    val noches: Long get() = runCatching { java.time.temporal.ChronoUnit.DAYS.between(java.time.LocalDate.parse(entrada), java.time.LocalDate.parse(salida)) }.getOrDefault(1)
}

/** Entradas a un evento, museo, parque… */
data class Evento(
    /** Qué: «Parque Warner», «Museo del Prado», «concierto de Rosalía». */
    val que: String,
    /** Ciudad (opcional, ayuda a no confundir). */
    val lugar: String = "",
    /** yyyy-MM-dd, o null si da igual el día. */
    val fecha: String? = null,
    val entradas: Int = 1,
)

/** Un precio encontrado en una tienda (o una aerolínea) en la última revisión. */
data class Oferta(
    val tienda: String,
    val precio: Double,
    val url: String,
    val titulo: String = "",
    /** De dónde sale: «Enlace», «Tiendas», «Gemini», «Ryanair»… */
    val fuente: String = "",
    /** Para vuelos: fechas, aerolínea, escalas. */
    val detalle: String = "",
)

/** Mejor precio de una revisión, para el historial. */
data class Punto(val fecha: Long, val precio: Double, val tienda: String)

data class Vuelo(
    /** Códigos IATA de aeropuerto o ciudad (SDR, MAD, LON…). */
    val origen: String,
    val destino: String,
    /** yyyy-MM-dd */
    val ida: String,
    /** yyyy-MM-dd, o null si es solo ida. */
    val vuelta: String? = null,
    /** Días de margen antes y después de cada fecha. */
    val flexDias: Int = 0,
    val soloDirectos: Boolean = false,
    val pasajeros: Int = 1,
)

data class Deseo(
    val id: String,
    val tipo: Tipo,
    val nombre: String,
    /** Avisar en cuanto baje de este precio. */
    val objetivo: Double? = null,
    /** Páginas concretas que el usuario quiere vigilar. */
    val enlaces: List<String> = emptyList(),
    /** Palabras que descartan un resultado (funda, mando, reacondicionado…). */
    val excluir: List<String> = emptyList(),
    /** Buscar también en las tiendas fiables, además de los enlaces. */
    val buscarEnTiendas: Boolean = true,
    /** Tipo de producto elegido a mano; null = se adivina por el nombre. */
    val categoria: Categoria? = null,
    val vuelo: Vuelo? = null,
    val alojamiento: Alojamiento? = null,
    val evento: Evento? = null,
    val ofertas: List<Oferta> = emptyList(),
    val historial: List<Punto> = emptyList(),
    val ultimaRevision: Long = 0,
    val ultimoError: String? = null,
    /** Precio del último aviso, para no repetir la misma notificación. */
    val ultimoAvisado: Double? = null,
    val creado: Long = System.currentTimeMillis(),
    val activo: Boolean = true,
) {
    val mejor: Oferta? get() = ofertas.minByOrNull { it.precio }
    val minimoHistorico: Double? get() = historial.minOfOrNull { it.precio }

    /** La elegida o, si no, la que sale del nombre. Los vuelos no tienen. */
    val categoriaEfectiva: Categoria get() = categoria ?: Categoria.detectar(nombre)
}

// ------------------------------------------------------------------ JSON

internal object Json {

    fun deseos(texto: String): List<Deseo> {
        val a = JSONArray(texto)
        return (0 until a.length()).mapNotNull { runCatching { deseo(a.getJSONObject(it)) }.getOrNull() }
    }

    fun texto(deseos: List<Deseo>): String = JSONArray().apply { deseos.forEach { put(json(it)) } }.toString()

    private fun json(d: Deseo) = JSONObject().apply {
        put("id", d.id)
        put("tipo", d.tipo.name)
        put("nombre", d.nombre)
        d.objetivo?.let { put("objetivo", it) }
        put("enlaces", JSONArray(d.enlaces))
        put("excluir", JSONArray(d.excluir))
        put("buscarEnTiendas", d.buscarEnTiendas)
        d.categoria?.let { put("categoria", it.name) }
        d.alojamiento?.let { h ->
            put("alojamiento", JSONObject().apply {
                put("destino", h.destino); put("entrada", h.entrada); put("salida", h.salida); put("adultos", h.adultos)
                put("habitaciones", h.habitaciones); put("clase", h.clase.name); put("estrellasMin", h.estrellasMin)
            })
        }
        d.evento?.let { e ->
            put("evento", JSONObject().apply {
                put("que", e.que); put("lugar", e.lugar); e.fecha?.let { put("fecha", it) }; put("entradas", e.entradas)
            })
        }
        d.vuelo?.let { v ->
            put("vuelo", JSONObject().apply {
                put("origen", v.origen); put("destino", v.destino); put("ida", v.ida)
                v.vuelta?.let { put("vuelta", it) }
                put("flexDias", v.flexDias); put("soloDirectos", v.soloDirectos); put("pasajeros", v.pasajeros)
            })
        }
        put("ofertas", JSONArray().apply {
            d.ofertas.forEach { o ->
                put(JSONObject().apply {
                    put("tienda", o.tienda); put("precio", o.precio); put("url", o.url)
                    put("titulo", o.titulo); put("fuente", o.fuente); put("detalle", o.detalle)
                })
            }
        })
        put("historial", JSONArray().apply {
            d.historial.forEach { p -> put(JSONObject().put("f", p.fecha).put("p", p.precio).put("t", p.tienda)) }
        })
        put("ultimaRevision", d.ultimaRevision)
        d.ultimoError?.let { put("ultimoError", it) }
        d.ultimoAvisado?.let { put("ultimoAvisado", it) }
        put("creado", d.creado)
        put("activo", d.activo)
    }

    private fun deseo(o: JSONObject) = Deseo(
        id = o.getString("id"),
        tipo = runCatching { Tipo.valueOf(o.getString("tipo")) }.getOrDefault(Tipo.PRODUCTO),
        nombre = o.optString("nombre"),
        objetivo = o.optDoubleONull("objetivo"),
        enlaces = o.optJSONArray("enlaces").textos(),
        excluir = o.optJSONArray("excluir").textos(),
        buscarEnTiendas = o.optBoolean("buscarEnTiendas", true),
        categoria = o.optString("categoria").ifBlank { null }?.let { c -> Categoria.entries.firstOrNull { it.name == c } },
        vuelo = o.optJSONObject("vuelo")?.let { v ->
            Vuelo(
                origen = v.optString("origen"), destino = v.optString("destino"), ida = v.optString("ida"),
                vuelta = v.optString("vuelta").ifBlank { null }, flexDias = v.optInt("flexDias"),
                soloDirectos = v.optBoolean("soloDirectos"), pasajeros = v.optInt("pasajeros", 1).coerceAtLeast(1),
            )
        },
        alojamiento = o.optJSONObject("alojamiento")?.let { h ->
            Alojamiento(
                destino = h.optString("destino"), entrada = h.optString("entrada"), salida = h.optString("salida"),
                adultos = h.optInt("adultos", 2).coerceAtLeast(1), habitaciones = h.optInt("habitaciones", 1).coerceAtLeast(1),
                clase = ClaseAlojamiento.entries.firstOrNull { it.name == h.optString("clase") } ?: ClaseAlojamiento.CUALQUIERA,
                estrellasMin = h.optInt("estrellasMin"),
            )
        },
        evento = o.optJSONObject("evento")?.let { e ->
            Evento(que = e.optString("que"), lugar = e.optString("lugar"), fecha = e.optString("fecha").ifBlank { null }, entradas = e.optInt("entradas", 1).coerceAtLeast(1))
        },
        ofertas = o.optJSONArray("ofertas").objetos().map {
            Oferta(
                tienda = it.optString("tienda"), precio = it.optDouble("precio"), url = it.optString("url"),
                titulo = it.optString("titulo"), fuente = it.optString("fuente"), detalle = it.optString("detalle"),
            )
        },
        historial = o.optJSONArray("historial").objetos().map { Punto(it.optLong("f"), it.optDouble("p"), it.optString("t")) },
        ultimaRevision = o.optLong("ultimaRevision"),
        ultimoError = o.optString("ultimoError").ifBlank { null },
        ultimoAvisado = o.optDoubleONull("ultimoAvisado"),
        creado = o.optLong("creado", System.currentTimeMillis()),
        activo = o.optBoolean("activo", true),
    )

    private fun JSONObject.optDoubleONull(k: String): Double? = if (has(k) && !isNull(k)) optDouble(k).takeIf { !it.isNaN() } else null
    private fun JSONArray?.textos(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }
    private fun JSONArray?.objetos(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
