package com.catapult.cucharon.importar

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.catapult.cucharon.extraer.Extraida
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Servicios de IA con plan gratis (solo clave, sin tarjeta). Se prueban en este orden. */
enum class ServicioIA(
    val nombre: String,
    /** Dónde se saca la clave. */
    val webClave: String,
    val detalle: String,
    /** API compatible con la de OpenAI (todos menos Gemini). */
    val base: String = "",
    /** Modelos preferidos, del mejor al peor; si ninguno existe ya, se elige de la lista del servicio. */
    val preferidos: List<String> = emptyList(),
) {
    GEMINI(
        "Gemini (Google)", "https://aistudio.google.com/apikey",
        "Ve el vídeo entero: imagen, audio y texto. La mejor opción.",
    ),
    GROQ(
        "Groq", "https://console.groq.com/keys",
        "Lee la descripción y transcribe el audio con Whisper (muy bueno). Muy rápido.",
        "https://api.groq.com/openai/v1",
        listOf("openai/gpt-oss-120b", "llama-3.3-70b-versatile", "moonshotai/kimi-k2-instruct", "qwen/qwen3-32b"),
    ),
    OPENROUTER(
        "OpenRouter", "https://openrouter.ai/keys",
        "Modelos gratuitos de varios fabricantes (los que acaban en «:free»).",
        "https://openrouter.ai/api/v1",
        listOf("deepseek/deepseek-chat-v3.1:free", "deepseek/deepseek-chat-v3-0324:free", "meta-llama/llama-3.3-70b-instruct:free",
            "qwen/qwen3-235b-a22b:free", "google/gemma-3-27b-it:free", "mistralai/mistral-small-3.2-24b-instruct:free"),
    ),
    MISTRAL(
        "Mistral", "https://console.mistral.ai/api-keys",
        "Plan gratuito «Experiment» (pide un número de teléfono al crear la cuenta).",
        "https://api.mistral.ai/v1",
        listOf("mistral-medium-latest", "mistral-small-latest", "mistral-large-latest"),
    ),
    CEREBRAS(
        "Cerebras", "https://cloud.cerebras.ai/",
        "Plan gratuito con mucho cupo diario.",
        "https://api.cerebras.ai/v1",
        listOf("gpt-oss-120b", "llama-3.3-70b", "qwen-3-235b-a22b-instruct-2507", "llama3.1-8b"),
    ),
}

/**
 * La cadena de IAs gratis: Gemini viendo el vídeo y, si se agota su cupo o falla, los demás leyendo la
 * descripción, los comentarios del autor y la transcripción del audio. Las claves se guardan en el móvil.
 */
object IA {
    private const val TAG = "IA"
    private lateinit var prefs: SharedPreferences
    private val _claves = MutableStateFlow<Map<ServicioIA, String>>(emptyMap())
    val claves: StateFlow<Map<ServicioIA, String>> = _claves.asStateFlow()

    /** Si ya se ha visto la pantalla de bienvenida (o ya hay clave de Gemini). */
    private val _bienvenidaVista = MutableStateFlow(true)
    val bienvenidaVista: StateFlow<Boolean> = _bienvenidaVista.asStateFlow()

    fun iniciar(contexto: Context) {
        prefs = contexto.getSharedPreferences("claves_ia", Context.MODE_PRIVATE)
        _claves.value = ServicioIA.entries.associateWith { prefs.getString(it.name, "").orEmpty() }.filterValues { it.isNotBlank() }
        // Sale al abrir (también al actualizar desde una versión sin IA) mientras no haya clave de Gemini.
        _bienvenidaVista.value = prefs.getBoolean("bienvenida_vista", false) || clave(ServicioIA.GEMINI) != null
    }

    fun marcarBienvenida() {
        prefs.edit().putBoolean("bienvenida_vista", true).apply()
        _bienvenidaVista.value = true
    }

    /** Desde Ajustes: volver a enseñar la guía para sacar la clave. */
    fun verBienvenida() { _bienvenidaVista.value = false }

    fun clave(s: ServicioIA): String? = _claves.value[s]?.takeIf { it.isNotBlank() }

    fun guardarClave(s: ServicioIA, clave: String) {
        val limpia = clave.trim()
        prefs.edit().putString(s.name, limpia).apply()
        _claves.value = if (limpia.isBlank()) _claves.value - s else _claves.value + (s to limpia)
        modelosCache.remove(s)
    }

    fun hayAlguna() = _claves.value.isNotEmpty()

    /** Servicios de solo texto con clave, en orden (Gemini también lee texto: va primero). */
    fun deTextoDisponibles(): List<ServicioIA> = ServicioIA.entries.filter { clave(it) != null }

    // ------------------------------------------------------------------ cadena de texto

    /**
     * Prueba los servicios de uno en uno hasta que alguno devuelva la receta. Null si ninguno pudo
     * (sin claves, sin cupo en todos o sin receta en el texto).
     */
    suspend fun recetaDeTexto(ctx: Gemini.Contexto, aviso: (String) -> Unit, saltar: Set<ServicioIA> = emptySet()): Extraida? {
        for (s in deTextoDisponibles()) {
            if (s in saltar) continue
            val clave = clave(s) ?: continue
            try {
                val e = if (s == ServicioIA.GEMINI) Gemini.deTexto(clave, ctx, aviso) else compatible(s, clave, ctx, aviso)
                if (e.ingredientes.isNotEmpty() || e.pasos.isNotEmpty()) return e
                aviso("· ${s.nombre}: no ha encontrado la receta")
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                aviso("· ${s.nombre}: ${e.message}")
            }
        }
        return null
    }

    // ------------------------------------------------------------------ API compatible con OpenAI

    private val modelosCache = mutableMapOf<ServicioIA, List<String>>()

    private fun modelos(s: ServicioIA, clave: String): List<String> {
        modelosCache[s]?.let { return it }
        val ids = runCatching {
            val a = peticion("GET", "${s.base}/models", clave).optJSONArray("data") ?: JSONArray()
            (0 until a.length()).map { a.getJSONObject(it).optString("id") }.filter { it.isNotBlank() }
        }.getOrElse { if (it is Fallo && !it.sinCupo && it.message?.contains("clave") == true) throw it; emptyList() }
        val disponibles = s.preferidos.filter { it in ids }
        val elegidos = when {
            ids.isEmpty() -> s.preferidos.take(3)
            disponibles.isNotEmpty() -> disponibles.take(3)
            s == ServicioIA.OPENROUTER -> ids.filter { it.endsWith(":free") }
                .sortedByDescending { id -> listOf("deepseek", "llama-3.3-70b", "qwen3", "gemma-3-27b", "mistral").indexOfFirst { it in id }.let { if (it < 0) -99 else -it } }
                .take(3)
            else -> ids.filterNot { id -> listOf("whisper", "tts", "embed", "guard", "vision", "audio", "moderation", "ocr").any { it in id } }.take(3)
        }
        Log.i(TAG, "${s.nombre}: $elegidos")
        modelosCache[s] = elegidos
        return elegidos
    }

    private suspend fun compatible(s: ServicioIA, clave: String, ctx: Gemini.Contexto, aviso: (String) -> Unit): Extraida =
        withContext(Dispatchers.IO) {
            val mensajes = JSONArray()
                .put(JSONObject().put("role", "system").put("content", INSTRUCCIONES + "\n\n" + FORMATO_JSON +
                    "\n\nNo ves el vídeo: tienes sus textos y la transcripción de lo que se dice. Deduce las cantidades de ahí."))
                .put(JSONObject().put("role", "user").put("content", Gemini.textoContexto(ctx, conMedio = false)))
            var ultimo: Exception? = null
            for (modelo in modelos(s, clave)) {
                val cuerpo = JSONObject()
                    .put("model", modelo)
                    .put("messages", mensajes)
                    .put("temperature", 0.2)
                    .put("max_tokens", 4096)
                    .put("response_format", JSONObject().put("type", "json_object"))
                try {
                    val r = try {
                        peticion("POST", "${s.base}/chat/completions", clave, cuerpo.toString())
                    } catch (e: Fallo) {
                        // Algún modelo no admite «response_format»: se repite sin él.
                        if (e.codigo == 400) peticion("POST", "${s.base}/chat/completions", clave, cuerpo.apply { remove("response_format") }.toString())
                        else throw e
                    }
                    val texto = r.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
                    val e = deJson(texto)
                    aviso("✔ ${s.nombre} ($modelo) ha leído el vídeo")
                    return@withContext e
                } catch (e: Fallo) {
                    ultimo = e
                    if (e.sinCupo) { aviso("· ${s.nombre} ($modelo) sin cupo ahora; se prueba otro"); continue }
                    throw e
                }
            }
            throw ultimo ?: Fallo("${s.nombre} no tiene modelos disponibles")
        }

    // ------------------------------------------------------------------ Whisper (Groq)

    /** Transcribe el audio con Whisper de Groq (gratis, muy preciso). Devuelve el texto o null si no hay clave. */
    suspend fun transcribirGroq(wav: File, aviso: (String) -> Unit): String? = withContext(Dispatchers.IO) {
        val clave = clave(ServicioIA.GROQ) ?: return@withContext null
        // El plan gratis admite archivos de hasta 25 MB (unos 13 min de audio a 16 kHz).
        if (wav.length() > 24L * 1024 * 1024) { aviso("· Audio demasiado largo para Whisper de Groq"); return@withContext null }
        for (modelo in listOf("whisper-large-v3", "whisper-large-v3-turbo")) {
            try {
                val texto = multipart("${ServicioIA.GROQ.base}/audio/transcriptions", clave, wav,
                    mapOf("model" to modelo, "response_format" to "json", "temperature" to "0"))
                    .optString("text").trim()
                aviso("✔ Audio transcrito con Whisper de Groq")
                return@withContext texto
            } catch (e: Fallo) {
                if (!e.sinCupo) { aviso("· Whisper de Groq: ${e.message}"); return@withContext null }
            }
        }
        aviso("· Whisper de Groq sin cupo ahora")
        null
    }

    private fun multipart(url: String, clave: String, archivo: File, campos: Map<String, String>): JSONObject {
        val limite = "----chupchup" + UUID.randomUUID()
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 300_000
            setRequestProperty("Authorization", "Bearer $clave")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$limite")
        }
        try {
            DataOutputStream(con.outputStream).use { o ->
                for ((k, v) in campos) {
                    o.writeBytes("--$limite\r\nContent-Disposition: form-data; name=\"$k\"\r\n\r\n")
                    o.write(v.toByteArray()); o.writeBytes("\r\n")
                }
                o.writeBytes("--$limite\r\nContent-Disposition: form-data; name=\"file\"; filename=\"audio.wav\"\r\nContent-Type: audio/wav\r\n\r\n")
                archivo.inputStream().use { it.copyTo(o) }
                o.writeBytes("\r\n--$limite--\r\n")
            }
            val codigo = con.responseCode
            if (codigo !in 200..299) throw fallo(codigo, leerError(con), "Groq")
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("Sin conexión a internet")
        } finally {
            con.disconnect()
        }
    }

    // ------------------------------------------------------------------ comprobar una clave

    suspend fun probar(s: ServicioIA, clave: String): String = withContext(Dispatchers.IO) {
        if (s == ServicioIA.GEMINI) return@withContext Gemini.probar(clave)
        modelosCache.remove(s)
        peticion("GET", "${s.base}/models", clave)
        "Clave válida. Se usará ${modelos(s, clave).firstOrNull() ?: "el primer modelo disponible"}"
    }

    // ------------------------------------------------------------------ HTTP y errores

    class Fallo(mensaje: String, val sinCupo: Boolean = false, val codigo: Int = 0) : Exception(mensaje)

    private fun peticion(metodo: String, url: String, clave: String, cuerpo: String? = null): JSONObject {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = metodo
            connectTimeout = 20_000
            readTimeout = 180_000
            setRequestProperty("Authorization", "Bearer $clave")
            setRequestProperty("HTTP-Referer", "https://github.com/Jemkill/Jemkills-Market")
            setRequestProperty("X-Title", "Chup Chup")
            if (cuerpo != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (cuerpo != null) con.outputStream.use { it.write(cuerpo.toByteArray()) }
            val codigo = con.responseCode
            if (codigo !in 200..299) throw fallo(codigo, leerError(con), url.substringAfter("//").substringBefore('/'))
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("Sin conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw Fallo("tarda demasiado en responder", sinCupo = true)
        } finally {
            con.disconnect()
        }
    }

    private fun leerError(con: HttpURLConnection): String = runCatching {
        val t = con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        val j = JSONObject(t)
        j.optJSONObject("error")?.optString("message") ?: j.optString("message").ifBlank { t }
    }.getOrDefault("")

    private fun fallo(codigo: Int, mensaje: String, donde: String): Fallo {
        Log.w(TAG, "$donde HTTP $codigo: $mensaje")
        val m = mensaje.lowercase()
        return when {
            codigo == 429 || "quota" in m || "rate limit" in m || "credits" in m -> Fallo("se ha acabado el cupo gratis por ahora", true, codigo)
            codigo in 500..599 || "overloaded" in m || "capacity" in m -> Fallo("saturado ahora mismo", true, codigo)
            codigo == 404 || "model" in m && ("not found" in m || "does not exist" in m || "decommissioned" in m) ->
                Fallo("ese modelo ya no existe", true, codigo)
            codigo == 401 || codigo == 403 || "api key" in m -> Fallo("la clave no es válida (revísala en Ajustes)", false, codigo)
            else -> Fallo("error $codigo: ${mensaje.take(160)}", false, codigo)
        }
    }

    // ------------------------------------------------------------------ instrucciones y respuesta

    /** Pasa a [Extraida] el JSON de la respuesta (con o sin ```json alrededor). */
    fun deJson(texto: String): Extraida {
        val t = texto.trim()
        val inicio = t.indexOf('{')
        val fin = t.lastIndexOf('}')
        if (inicio < 0 || fin <= inicio) throw Fallo("ha respondido algo que no se entiende")
        val j = runCatching { JSONObject(t.substring(inicio, fin + 1)) }.getOrElse { throw Fallo("ha respondido algo que no se entiende") }
        fun lista(n: String) = j.optJSONArray(n)?.let { a -> (0 until a.length()).map { a.optString(it).trim() } }
            .orEmpty().filter { it.isNotBlank() }
        val ingredientes = lista("ingredientes")
        if (!j.optBoolean("es_receta", true) && ingredientes.isEmpty()) throw Fallo("dice que en este vídeo no hay ninguna receta")
        return Extraida(
            titulo = j.optString("titulo").trim(),
            raciones = j.optString("raciones").trim(),
            tiempo = j.optString("tiempo").trim(),
            ingredientes = ingredientes,
            pasos = lista("pasos"),
            notas = j.optString("notas").trim(),
        )
    }

    val INSTRUCCIONES = """
        Eres un cocinero que pasa a limpio recetas de vídeos de redes sociales (TikTok, YouTube, Instagram...).
        Usa todo lo que tengas: lo que se ve en el vídeo (ingredientes, cantidades en pantalla, básculas,
        envases, cucharas, cómo se hace), lo que se dice, el texto escrito encima, la descripción y los
        comentarios del autor. Si la descripción o los comentarios traen cantidades, mandan sobre lo que estimes.

        Reglas:
        - Escribe SIEMPRE en español de España, aunque el vídeo esté en otro idioma. Usa los nombres de
          ingredientes habituales en España (ej. «heavy cream» → «nata para montar», «cornstarch» → «maicena»).
        - Ingredientes: uno por elemento, empezando por la cantidad y la unidad: «200 g de harina», «2 huevos»,
          «1 cucharada de aceite de oliva», «1 pizca de sal». Si el vídeo usa tazas, onzas, libras o °F, añade
          la medida métrica entre paréntesis: «1 taza de harina (125 g)». Si la cantidad no se dice pero se
          puede deducir, estímala y añade «(aprox.)». Si de verdad no se puede saber, «al gusto». Si la receta
          tiene partes (masa, relleno, salsa), añade la parte al final: «100 g de azúcar (para el almíbar)».
        - Pasos: frases cortas e imperativas, en orden, con tiempos, temperaturas y puntos de cocción
          («Hornea 25 min a 180 °C hasta que esté dorado»). Sin numerarlos.
        - Quita todo lo que no es receta: saludos, muletillas, chistes, opiniones («está buenísimo»),
          historias personales, publicidad, patrocinios, «link en la bio», peticiones de seguir o dar like.
        - notas: solo consejos útiles del autor (sustituciones, conservación, trucos). Si no hay, vacío.
        - titulo: el nombre del plato, corto (sin emojis ni hashtags), ej. «Tarta de queso al horno».
        - raciones: ej. «4 personas» o «12 galletas», si se dice o se puede deducir; si no, vacío.
        - tiempo: tiempo total aproximado, ej. «45 min», si se puede deducir; si no, vacío.
        - Si no hay ninguna receta, es_receta = false y lo demás vacío.
        - No inventes ingredientes ni pasos que no aparezcan.
    """.trimIndent()

    private val FORMATO_JSON = """
        Responde SOLO con un objeto JSON, sin nada más, con esta forma:
        {"es_receta": true, "titulo": "", "raciones": "", "tiempo": "", "ingredientes": ["..."], "pasos": ["..."], "notas": ""}
    """.trimIndent()
}
