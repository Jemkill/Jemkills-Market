package com.catapult.seeker.buscar

import android.util.Log
import com.catapult.seeker.datos.Ajustes
import com.catapult.seeker.datos.Oferta
import com.catapult.seeker.datos.Vuelo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/** IAs con plan gratis (solo clave, sin tarjeta), como en Chup Chup. Se prueban en este orden. */
enum class ServicioIA(
    val nombre: String,
    /** Dónde se saca la clave. */
    val webClave: String,
    val detalle: String,
    /** Busca en internet ella sola; si no, solo lee lo que encuentra Tavily. */
    val buscaEnInternet: Boolean,
    /** API compatible con la de OpenAI (Mistral también, para leer). */
    val base: String = "",
    /** Modelos preferidos; si ninguno existe ya, se elige de la lista del servicio. */
    val preferidos: List<String> = emptyList(),
) {
    GEMINI(
        "Gemini (Google)", "https://aistudio.google.com/apikey",
        "Busca con Google. Poco cupo de búsquedas al día; sin buscar (leyendo lo de Tavily) tiene mucho más.", true,
    ),
    MISTRAL(
        "Mistral", "https://console.mistral.ai/api-keys",
        "Busca en internet con su propio buscador. Plan gratuito «Experiment» (pide un teléfono al crear la cuenta).", true,
        "https://api.mistral.ai/v1", listOf("mistral-medium-latest", "mistral-small-latest"), // large no entra en el plan gratis (403)
    ),
    GROQ(
        "Groq", "https://console.groq.com/keys",
        "No busca (ya no lo da gratis): lee lo que encuentra Tavily. Muy rápido.", false,
        "https://api.groq.com/openai/v1", listOf("openai/gpt-oss-120b", "llama-3.3-70b-versatile", "qwen/qwen3-32b"),
    ),
    CEREBRAS(
        "Cerebras", "https://cloud.cerebras.ai/",
        "No busca: lee lo que encuentra Tavily. Mucho cupo diario.", false,
        "https://api.cerebras.ai/v1", listOf("gpt-oss-120b", "llama-3.3-70b", "qwen-3-235b-a22b-instruct-2507"),
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/keys",
        "No busca: lee lo que encuentra Tavily con sus modelos «:free».", false,
        "https://openrouter.ai/api/v1",
    ),
}

/**
 * La cadena de IAs para buscar precios donde las tiendas no dejan entrar a la app:
 * 1. las que buscan solas (Gemini con Google, Mistral con su buscador);
 * 2. si no dan nada, Tavily busca en las tiendas fiables y cualquier IA de la lista lee los resultados.
 * Los precios de productos se comprueban en la ficha ([Gemini.comprobar]).
 */
object IA {

    private const val TAG = "Seeker"

    fun clave(a: Ajustes.Valores, s: ServicioIA): String =
        if (s == ServicioIA.GEMINI) a.claveGemini else a.clavesIA[s.name].orEmpty()

    fun hayAlguna(a: Ajustes.Valores) = ServicioIA.entries.any { s -> s.buscaEnInternet && clave(a, s).isNotBlank() } ||
        (a.claveTavily.isNotBlank() && ServicioIA.entries.any { clave(a, it).isNotBlank() })

    suspend fun producto(a: Ajustes.Valores, nombre: String, tiendas: List<String>, excluir: List<String>, errores: MutableList<String>): List<Oferta> =
        buscar(a, Gemini.promptProducto(nombre, tiendas, excluir), "$nombre precio", tiendas, errores) { texto, fuente ->
            Gemini.comprobar(Gemini.ofertasDe(texto), nombre, tiendas, excluir, fuente)
        }

    suspend fun vuelo(a: Ajustes.Valores, v: Vuelo, errores: MutableList<String>): List<Oferta> =
        buscar(a, Gemini.promptVuelo(v), "vuelo ${v.origen} ${v.destino} ${v.ida} precio euros", emptyList(), errores) { texto, fuente ->
            Gemini.ofertasDe(texto).map { it.copy(fuente = fuente) }
        }

    // ------------------------------------------------------------------ alojamientos y entradas

    private val WEBS_ALOJAMIENTO = listOf("booking.com", "hoteles.com", "expedia.es", "trivago.es", "kayak.es", "agoda.com", "airbnb.es", "destinia.com", "rumbo.es", "edreams.es", "logitravel.com")
    /** Reventa: precios inflados y riesgo de entradas falsas. */
    private val REVENTA = listOf("viagogo", "stubhub", "ticketswap", "seatwave", "ticombo", "gigsberg")

    suspend fun alojamiento(a: Ajustes.Valores, h: com.catapult.seeker.datos.Alojamiento, errores: MutableList<String>): List<Oferta> {
        val que = when (h.clase) {
            com.catapult.seeker.datos.ClaseAlojamiento.HOTEL -> "hotel"
            com.catapult.seeker.datos.ClaseAlojamiento.APARTAHOTEL -> "apartahotel o apartamento turístico"
            else -> "hotel o apartahotel"
        }
        val prompt = """
            Busca en internet el precio TOTAL más barato para alojarse en «${h.destino}» ($que${if (h.estrellasMin > 0) ", de ${h.estrellasMin} estrellas o más" else ""}),
            entrada el ${h.entrada} y salida el ${h.salida} (${h.noches} noches), ${h.adultos} adultos, ${h.habitaciones} habitación(es).
            Usa webs de reserva fiables (Booking, Hoteles.com, Expedia, Agoda, Trivago, Kayak, Destinia) o la web oficial del alojamiento.
            Si «${h.destino}» es un alojamiento concreto, busca solo ese.
            Responde SOLO con un JSON, sin texto alrededor, con esta forma:
            {"ofertas":[{"tienda":"Booking","precio":240.0,"url":"https://...","titulo":"nombre del alojamiento","detalle":"4★ · desayuno incluido · cancelación gratis"}]}
            Precio total de toda la estancia en euros con impuestos, como número. Como mucho 6 ofertas. Si no encuentras nada: {"ofertas":[]}
        """.trimIndent()
        return buscar(a, prompt, "${h.destino} $que precio ${h.entrada}", WEBS_ALOJAMIENTO, errores) { texto, fuente ->
            Gemini.ofertasDe(texto).filter { it.url.startsWith("http") && it.precio > 0 }.map { it.copy(fuente = fuente) }
        }
    }

    suspend fun evento(a: Ajustes.Valores, e: com.catapult.seeker.datos.Evento, errores: MutableList<String>): List<Oferta> {
        val cuando = e.fecha?.let { " para el $it" } ?: " (la fecha más cercana disponible)"
        val prompt = """
            Busca en internet el precio de ${e.entradas} entrada(s) para «${e.que}»${if (e.lugar.isNotBlank()) " en ${e.lugar}" else ""}$cuando.
            Puede ser un concierto, un espectáculo, un museo, un parque temático, un zoo, una visita…
            Usa la web oficial y vendedores autorizados (Ticketmaster, Entradas.com, Eventbrite, Fever, Tiqets, GetYourGuide,
            Civitatis, El Corte Inglés). NADA de reventa (Viagogo, StubHub, TicketSwap). Incluye descuentos u ofertas oficiales
            (comprar online, entrada + algo) si son para lo mismo.
            Responde SOLO con un JSON, sin texto alrededor, con esta forma:
            {"ofertas":[{"tienda":"Web oficial","precio":45.0,"url":"https://...","titulo":"Entrada general adulto","detalle":"12 abr 2027 · 1 día"}]}
            Precio total en euros para las ${e.entradas} entrada(s), como número. Como mucho 6 ofertas. Si no encuentras nada: {"ofertas":[]}
        """.trimIndent()
        return buscar(a, prompt, "${e.que} ${e.lugar} entradas precio", emptyList(), errores) { texto, fuente ->
            Gemini.ofertasDe(texto)
                .filter { o -> o.url.startsWith("http") && o.precio > 0 && REVENTA.none { it in o.url.lowercase() } }
                .map { it.copy(fuente = fuente) }
        }
    }

    private suspend fun buscar(
        a: Ajustes.Valores, prompt: String, consulta: String, dominios: List<String>, errores: MutableList<String>,
        ofertas: (String, String) -> List<Oferta>,
    ): List<Oferta> = withContext(Dispatchers.IO) {
        // 1. Las que buscan en internet ellas solas.
        for (s in ServicioIA.entries.filter { it.buscaEnInternet }) {
            val k = clave(a, s)
            if (k.isBlank()) continue
            val c = Cupo.deServicio(s)
            if (!Cupo.disponible(c)) { errores += "${s.nombre}: sin cupo hasta ${hora(Cupo.estado(c).agotadaHasta)}"; continue }
            try {
                val texto = if (s == ServicioIA.GEMINI) Gemini.preguntar(k, prompt) else mistralBuscando(k, prompt)
                val l = ofertas(texto, s.nombre.substringBefore(" ("))
                Log.i(TAG, "${s.nombre}: ${l.size} ofertas")
                if (l.isNotEmpty()) return@withContext l
            } catch (e: Exception) {
                errores += "${s.nombre}: ${e.message}"
            }
        }
        // 2. Tavily busca y una IA lee.
        if (a.claveTavily.isBlank()) return@withContext emptyList()
        if (!Cupo.disponible(Cupo.Clave.TAVILY)) { errores += "Tavily: sin búsquedas hasta el mes que viene"; return@withContext emptyList() }
        val resultados = try { tavily(a.claveTavily, consulta, dominios) } catch (e: Exception) {
            errores += "Tavily: ${e.message}"; return@withContext emptyList()
        }
        Log.i(TAG, "Tavily: ${resultados.size} resultados")
        if (resultados.isEmpty()) return@withContext emptyList()
        val lectura = prompt.replace("Busca en internet", "Con SOLO estos resultados de búsqueda (no inventes nada), busca") +
            "\n\nResultados:\n" + resultados.joinToString("\n\n") { "URL: ${it.first}\n${it.second}" }
        for (s in ServicioIA.entries) {
            val k = clave(a, s)
            if (k.isBlank()) continue
            if (s != ServicioIA.GEMINI && s != ServicioIA.MISTRAL && !Cupo.disponible(Cupo.deServicio(s))) continue
            try {
                val texto = if (s == ServicioIA.GEMINI) Gemini.preguntar(k, lectura, buscar = false) else chat(s, k, lectura)
                val l = ofertas(texto, "Tavily + ${s.nombre.substringBefore(" (")}")
                Log.i(TAG, "Tavily + ${s.nombre}: ${l.size} ofertas")
                return@withContext l
            } catch (e: Exception) {
                errores += "${s.nombre} (leyendo Tavily): ${e.message}"
            }
        }
        emptyList()
    }

    /** Comprueba una clave: una pregunta corta, sin búsqueda. */
    suspend fun probar(s: ServicioIA, clave: String): String = withContext(Dispatchers.IO) {
        if (s == ServicioIA.GEMINI) return@withContext Gemini.probar(clave)
        val r = chat(s, clave, "Di solo: ok")
        "✔ Funciona" + if (r.isNotBlank()) "" else " (respuesta vacía)"
    }

    suspend fun probarTavily(clave: String): String = withContext(Dispatchers.IO) {
        "✔ Funciona (${tavily(clave, "Nintendo Switch 2 precio", listOf("amazon.es")).size} resultados de prueba)"
    }

    /**
     * Las claves que el usuario ya puso en Chup Chup (su `ContentProvider`, protegido por un permiso de firma).
     * Devuelve servicio → clave de los que coinciden con los de Seeker; vacío si Chup Chup no está o es antigua.
     */
    fun clavesDeChupChup(contexto: android.content.Context): Map<ServicioIA, String> = runCatching {
        contexto.contentResolver.query(android.net.Uri.parse("content://com.catapult.cucharon.claves"), null, null, null, null)?.use { c ->
            buildMap {
                while (c.moveToNext()) {
                    val s = ServicioIA.entries.firstOrNull { it.name == c.getString(0) } ?: continue
                    c.getString(1)?.takeIf { it.isNotBlank() }?.let { put(s, it.trim()) }
                }
            }
        }
    }.getOrNull().orEmpty()

    // ------------------------------------------------------------------ servicios

    /** Chat de estilo OpenAI; si el modelo preferido ya no existe, se prueba el siguiente o uno de su lista. */
    private fun chat(s: ServicioIA, clave: String, prompt: String): String {
        var ultimo: Exception? = null
        for (m in modelos(s, clave)) {
            try {
                val cuerpo = JSONObject().put("model", m).put("temperature", 0.1)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                val c = if (s == ServicioIA.MISTRAL) null else Cupo.deServicio(s)
                val r = JSONObject(post("${s.base}/chat/completions", clave, cuerpo.toString(), cupo = c))
                c?.let { Cupo.usada(it) }
                return r.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
            } catch (e: Fallo) {
                ultimo = e
                if (!e.sinCupo) throw e
            }
        }
        throw ultimo ?: Fallo("sin modelos disponibles")
    }

    private val elegidos = mutableMapOf<ServicioIA, List<String>>()

    private fun modelos(s: ServicioIA, clave: String): List<String> = elegidos.getOrPut(s) {
        val lista = runCatching {
            val j = JSONObject(Http.get("${s.base}/models", mapOf("Authorization" to "Bearer $clave", "Accept" to "application/json")))
            val d = j.optJSONArray("data") ?: JSONArray()
            (0 until d.length()).mapNotNull { d.optJSONObject(it)?.optString("id") }
        }.getOrDefault(emptyList())
        val usables = if (s == ServicioIA.OPENROUTER) lista.filter { it.endsWith(":free") } else lista
        val preferidos = s.preferidos.filter { lista.isEmpty() || it in lista }
        // Si los preferidos ya no están, los de la lista que parecen de chat (sin voz, imagen ni guardas).
        val otros = usables.filter { id -> listOf("whisper", "tts", "guard", "embed", "vision", "image", "audio", "ocr", "moderation").none { it in id.lowercase() } }
        (preferidos + otros).distinct().take(4).ifEmpty { s.preferidos }
    }

    /** Mistral con su herramienta de búsqueda web (API «conversations»). */
    private fun mistralBuscando(clave: String, prompt: String): String {
        var ultimo: Exception? = null
        // El plan gratis limita las peticiones por minuto: si salta, se espera y se reintenta una vez.
        val intentos = ServicioIA.MISTRAL.preferidos.flatMap { listOf(it, it) }
        for ((i, m) in intentos.withIndex()) {
            if (i % 2 == 1 && ultimo?.message?.startsWith("demasiadas") != true) continue
            if (!Cupo.disponible(Cupo.Clave.MISTRAL)) break
            if (i % 2 == 1) Thread.sleep(35_000)
            try {
                val cuerpo = JSONObject().put("model", m).put("store", false)
                    .put("inputs", JSONArray().put(JSONObject().put("role", "user").put("content", prompt)))
                    .put("tools", JSONArray().put(JSONObject().put("type", "web_search")))
                    .put("completion_args", JSONObject().put("temperature", 0.1))
                val r = JSONObject(post("${ServicioIA.MISTRAL.base}/conversations", clave, cuerpo.toString(), 120_000, Cupo.Clave.MISTRAL))
                Cupo.usada(Cupo.Clave.MISTRAL)
                val salidas = r.optJSONArray("outputs") ?: JSONArray()
                return (0 until salidas.length()).mapNotNull { salidas.optJSONObject(it) }
                    .filter { it.optString("type") == "message.output" }
                    .joinToString("") { o ->
                        when (val c = o.opt("content")) {
                            is String -> c
                            is JSONArray -> (0 until c.length()).mapNotNull { c.optJSONObject(it) }
                                .filter { it.optString("type") == "text" }.joinToString("") { it.optString("text") }
                            else -> ""
                        }
                    }
            } catch (e: Fallo) {
                ultimo = e
                if (!e.sinCupo) throw e
            }
        }
        throw ultimo ?: Fallo("sin cupo hasta ${hora(Cupo.estado(Cupo.Clave.MISTRAL).agotadaHasta)}", sinCupo = true)
    }

    /** Tavily: [(url, texto)] de las primeras páginas, solo de [dominios] si se dan. */
    private fun tavily(clave: String, consulta: String, dominios: List<String>): List<Pair<String, String>> {
        val cuerpo = JSONObject().put("query", consulta).put("search_depth", "basic").put("max_results", 8)
            .put("country", "spain")
            .apply { if (dominios.isNotEmpty()) put("include_domains", JSONArray(dominios.take(50))) }
        val r = JSONObject(post("https://api.tavily.com/search", clave, cuerpo.toString(), cupo = Cupo.Clave.TAVILY))
        Cupo.usada(Cupo.Clave.TAVILY)
        val l = r.optJSONArray("results") ?: JSONArray()
        return (0 until l.length()).mapNotNull { l.optJSONObject(it) }.map {
            it.optString("url") to (it.optString("title") + "\n" + it.optString("content").take(1500))
        }.filter { it.first.startsWith("http") }
    }

    private fun hora(ms: Long): String =
        java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern(if (ms - System.currentTimeMillis() > 20 * 3600_000L) "d MMM H:mm" else "H:mm", java.util.Locale("es", "ES")))

    private fun post(url: String, clave: String, cuerpo: String, lecturaMs: Int = 60_000, cupo: Cupo.Clave? = null): String {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = lecturaMs
            doOutput = true
            setRequestProperty("Authorization", "Bearer $clave")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        try {
            con.outputStream.use { it.write(cuerpo.toByteArray()) }
            val codigo = con.responseCode
            cupo?.let { c -> Cupo.deCabeceras(c) { con.getHeaderField(it) } }
            if (codigo !in 200..299) {
                val t = runCatching { con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() }.getOrDefault("")
                val m = runCatching {
                    val j = JSONObject(t)
                    j.optJSONObject("error")?.optString("message") ?: j.optString("message").ifBlank { j.optString("detail").ifBlank { j.optString("error") } }
                }.getOrDefault(t).take(160)
                Log.w(TAG, "$url → $codigo $m")
                val ml = m.lowercase()
                // Límites por rato (Mistral: búsquedas web) o por minuto (tokens): no cuentan como cupo del día.
                val porMinuto = codigo == 429 && ("token rate limit" in ml || "per minute" in ml || "tokens per" in ml || "per-min" in ml)
                if (cupo != null && codigo == 429 && !porMinuto) {
                    val espera = con.getHeaderField("retry-after")?.toLongOrNull()?.takeIf { it in 1..86_400 }
                    Cupo.agotada(cupo, espera?.let { System.currentTimeMillis() + it * 1000 }, porRato = "web_search" in ml)
                }
                if (cupo != null && (codigo == 432 || codigo == 433)) Cupo.agotada(cupo)
                throw when {
                    codigo == 402 -> Fallo("no entra en el plan gratis", sinCupo = true)
                    codigo == 429 && "web_search" in ml -> Fallo("se han gastado las búsquedas web gratis por ahora", sinCupo = true)
                    porMinuto -> Fallo("demasiadas peticiones seguidas", sinCupo = true)
                    codigo == 403 && ("tier" in m || "not available" in m || "subscription" in m) -> Fallo("no entra en el plan gratis", sinCupo = true)
                    codigo == 401 || codigo == 403 -> Fallo("la clave no es válida")
                    codigo == 429 && ("rate limit" in m.lowercase()) -> Fallo("demasiadas peticiones seguidas", sinCupo = true)
                    codigo == 429 -> Fallo("sin cupo gratis por ahora", sinCupo = true)
                    codigo == 404 || codigo >= 500 || "model" in m.lowercase() -> Fallo("no disponible ($codigo)", sinCupo = true)
                    codigo == 432 || codigo == 433 -> Fallo("se han gastado las búsquedas gratis del mes")
                    else -> Fallo("error $codigo: $m")
                }
            }
            return con.inputStream.bufferedReader().use { it.readText() }
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("sin conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw Fallo("tarda demasiado en responder", sinCupo = true)
        } finally {
            con.disconnect()
        }
    }
}
