package com.catapult.cucharon.importar

import android.util.Base64
import android.util.Log
import com.catapult.cucharon.extraer.Extraida
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini (Google AI Studio) con la clave gratuita del usuario: ve el vídeo entero (imagen y audio),
 * lee la descripción y los comentarios del autor y devuelve la receta ordenada, en español y con medidas.
 *
 * No usa ninguna librería: la API REST de `generativelanguage.googleapis.com`. El modelo no se fija en
 * el código: se pide la lista a Google y se elige el mejor «flash» disponible, porque los nombres cambian.
 */
object Gemini {

    private const val TAG = "Gemini"
    private const val BASE = "https://generativelanguage.googleapis.com"

    /** Error con un mensaje ya pensado para enseñar al usuario. */
    class Fallo(mensaje: String, val sinCupo: Boolean = false) : Exception(mensaje)

    /** Lo que se le da a Gemini además del vídeo (todo opcional). */
    data class Contexto(
        val titulo: String = "",
        val autor: String = "",
        val descripcion: String = "",
        val comentarios: String = "",
        val subtitulos: String = "",
        val textoExtra: String = "",
    )

    // ------------------------------------------------------------------ modelos

    @Volatile private var modelosCache: Pair<String, List<String>>? = null

    /** Modelos a probar, del mejor al de más cupo. Se piden a Google una vez por clave. */
    private fun modelos(clave: String): List<String> {
        modelosCache?.let { (c, m) -> if (c == clave) return m }
        val r = peticion("GET", "$BASE/v1beta/models?pageSize=1000", clave)
        val nombres = mutableListOf<String>()
        val lista = r.optJSONArray("models") ?: JSONArray()
        for (i in 0 until lista.length()) {
            val m = lista.getJSONObject(i)
            val metodos = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
            val nombre = m.optString("name").removePrefix("models/")
            if ("generateContent" !in metodos || !nombre.startsWith("gemini")) continue
            if (listOf("image", "tts", "live", "audio", "embedding", "robotics", "computer", "exp").any { it in nombre }) continue
            nombres += nombre
        }
        val elegidos = ordenar(nombres).ifEmpty { listOf("gemini-flash-latest", "gemini-flash-lite-latest") }
        Log.i(TAG, "Modelos: $elegidos")
        modelosCache = clave to elegidos
        return elegidos
    }

    /**
     * Primero el «flash» más nuevo (el alias *-flash-latest si existe), luego los «flash-lite» (más cupo
     * gratis). Los «pro» quedan fuera: en el plan gratis casi no tienen cupo.
     */
    private fun ordenar(nombres: List<String>): List<String> {
        fun version(n: String) = Regex("gemini-(\\d+(?:\\.\\d+)?)").find(n)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        val estables = nombres.filterNot { "preview" in it || Regex("-\\d{3}$").containsMatchIn(it) }
        val flash = estables.filter { "flash" in it && "lite" !in it }
        val lite = estables.filter { "flash-lite" in it }
        fun orden(l: List<String>) = l.sortedWith(compareByDescending<String> { it.endsWith("-latest") }.thenByDescending { version(it) })
        return (orden(flash).take(2) + orden(lite).take(2)).distinct()
    }

    // ------------------------------------------------------------------ receta

    /** Receta de un vídeo de YouTube: Gemini lo ve directamente desde el enlace, sin bajarlo. */
    suspend fun deYoutube(clave: String, url: String, ctx: Contexto, aviso: (String) -> Unit): Extraida =
        receta(clave, listOf(JSONObject().put("fileData", JSONObject().put("fileUri", url))), ctx, aviso)

    /** Receta de un vídeo descargado: se sube a Google, se espera a que lo procese y se borra al acabar. */
    suspend fun deVideo(clave: String, video: File, ctx: Contexto, aviso: (String) -> Unit, progreso: (Float) -> Unit): Extraida {
        val subido = subir(clave, video, "video/mp4", progreso)
        try {
            esperarActivo(clave, subido.first)
            return receta(clave, listOf(JSONObject().put("fileData",
                JSONObject().put("mimeType", "video/mp4").put("fileUri", subido.second))), ctx, aviso)
        } finally {
            runCatching { peticion("DELETE", "$BASE/v1beta/${subido.first}", clave) }
        }
    }

    /** Receta de una foto (captura de pantalla, libro, nota...). */
    suspend fun deImagen(clave: String, imagen: ByteArray, mime: String, ctx: Contexto, aviso: (String) -> Unit): Extraida =
        receta(clave, listOf(JSONObject().put("inlineData",
            JSONObject().put("mimeType", mime).put("data", Base64.encodeToString(imagen, Base64.NO_WRAP)))), ctx, aviso)

    /** Receta solo de texto (pegado, o de un vídeo que no se pudo bajar). */
    suspend fun deTexto(clave: String, ctx: Contexto, aviso: (String) -> Unit): Extraida = receta(clave, emptyList(), ctx, aviso)

    private suspend fun receta(clave: String, medios: List<JSONObject>, ctx: Contexto, aviso: (String) -> Unit): Extraida =
        withContext(Dispatchers.IO) {
            val partes = JSONArray()
            medios.forEach { partes.put(it) }
            partes.put(JSONObject().put("text", textoContexto(ctx, medios.isNotEmpty())))
            val cuerpo = JSONObject()
                .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", IA.INSTRUCCIONES))))
                .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", partes)))
                .put("generationConfig", JSONObject()
                    .put("temperature", 0.2)
                    .put("responseMimeType", "application/json")
                    .put("responseSchema", ESQUEMA))

            var ultimo: Exception? = null
            for (modelo in modelos(clave)) {
                try {
                    val r = peticion("POST", "$BASE/v1beta/models/$modelo:generateContent", clave, cuerpo.toString(), lecturaMs = 300_000)
                    aviso("✔ Gemini ($modelo) ha visto el vídeo")
                    return@withContext aExtraida(r)
                } catch (e: Fallo) {
                    ultimo = e
                    // Sin cupo o saturado: se prueba el siguiente modelo (los «lite» tienen más cupo gratis).
                    if (e.sinCupo) { aviso("· $modelo sin cupo ahora; se prueba otro"); continue }
                    throw e
                }
            }
            throw ultimo ?: Fallo("Gemini no ha respondido")
        }

    fun textoContexto(c: Contexto, conMedio: Boolean): String = buildString {
        appendLine(if (conMedio) "Saca la receta de este vídeo de cocina. Datos que lo acompañan:" else "Saca la receta de este texto:")
        if (c.titulo.isNotBlank()) appendLine("\nTÍTULO: ${c.titulo}")
        if (c.autor.isNotBlank()) appendLine("AUTOR: ${c.autor}")
        if (c.descripcion.isNotBlank()) appendLine("\nDESCRIPCIÓN DEL AUTOR:\n${c.descripcion.take(8000)}")
        if (c.comentarios.isNotBlank()) appendLine("\nCOMENTARIOS FIJADOS O DEL AUTOR:\n${c.comentarios.take(6000)}")
        if (c.subtitulos.isNotBlank()) appendLine("\nSUBTÍTULOS:\n${c.subtitulos.take(15000)}")
        if (c.textoExtra.isNotBlank()) appendLine("\nTEXTO:\n${c.textoExtra.take(20000)}")
    }

    private fun aExtraida(r: JSONObject): Extraida {
        val candidato = r.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw Fallo(r.optJSONObject("promptFeedback")?.optString("blockReason")?.let { "Gemini no ha querido responder ($it)" }
                ?: "Gemini no ha devuelto nada")
        val partes = candidato.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val texto = (0 until partes.length()).map { partes.getJSONObject(it) }
            .filterNot { it.optBoolean("thought") }.joinToString("") { it.optString("text") }.trim()
        if (texto.isBlank()) throw Fallo("Gemini ha devuelto una respuesta vacía (${candidato.optString("finishReason")})")
        return IA.deJson(texto)
    }

    // ------------------------------------------------------------------ comprobar la clave

    /** Comprueba la clave y dice qué modelo se usará. */
    suspend fun probar(clave: String): String = withContext(Dispatchers.IO) {
        modelosCache = null
        val m = modelos(clave)
        "Clave válida. Se usará ${m.first()}" + (if (m.size > 1) " (y si se acaba el cupo, ${m.drop(1).joinToString(", ")})" else "")
    }

    // ------------------------------------------------------------------ archivos

    /** Subida «resumable» de la API de archivos. Devuelve (nombre «files/…», uri). */
    private fun subir(clave: String, archivo: File, mime: String, progreso: (Float) -> Unit): Pair<String, String> {
        val inicio = (URL("$BASE/upload/v1beta/files").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("x-goog-api-key", clave)
            setRequestProperty("X-Goog-Upload-Protocol", "resumable")
            setRequestProperty("X-Goog-Upload-Command", "start")
            setRequestProperty("X-Goog-Upload-Header-Content-Length", archivo.length().toString())
            setRequestProperty("X-Goog-Upload-Header-Content-Type", mime)
            setRequestProperty("Content-Type", "application/json")
        }
        inicio.outputStream.use { it.write(JSONObject().put("file", JSONObject().put("display_name", "chupchup")).toString().toByteArray()) }
        if (inicio.responseCode !in 200..299) throw falloHttp(inicio.responseCode, leerError(inicio))
        val destino = inicio.getHeaderField("X-Goog-Upload-URL") ?: throw Fallo("Google no ha aceptado el vídeo")
        inicio.disconnect()

        val total = archivo.length()
        val subida = (URL(destino).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 20_000
            readTimeout = 300_000
            setFixedLengthStreamingMode(total)
            setRequestProperty("X-Goog-Upload-Offset", "0")
            setRequestProperty("X-Goog-Upload-Command", "upload, finalize")
        }
        subida.outputStream.use { salida ->
            archivo.inputStream().use { entrada ->
                val buf = ByteArray(64 * 1024)
                var enviados = 0L
                while (true) {
                    val n = entrada.read(buf)
                    if (n <= 0) break
                    salida.write(buf, 0, n)
                    enviados += n
                    progreso(enviados.toFloat() / total)
                }
            }
        }
        if (subida.responseCode !in 200..299) throw falloHttp(subida.responseCode, leerError(subida))
        val f = JSONObject(subida.inputStream.bufferedReader().use { it.readText() }).getJSONObject("file")
        subida.disconnect()
        return f.getString("name") to f.getString("uri")
    }

    /** Google procesa el vídeo antes de poder usarlo (unos segundos). */
    private suspend fun esperarActivo(clave: String, nombre: String) {
        repeat(90) {
            val f = withContext(Dispatchers.IO) { peticion("GET", "$BASE/v1beta/$nombre", clave) }
            when (f.optString("state")) {
                "ACTIVE" -> return
                "FAILED" -> throw Fallo("Google no ha podido procesar el vídeo")
            }
            delay(2_000)
        }
        throw Fallo("Google tarda demasiado en procesar el vídeo")
    }

    // ------------------------------------------------------------------ HTTP

    private fun peticion(metodo: String, url: String, clave: String, cuerpo: String? = null, lecturaMs: Int = 60_000): JSONObject {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = metodo
            connectTimeout = 20_000
            readTimeout = lecturaMs
            setRequestProperty("x-goog-api-key", clave)
            if (cuerpo != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
        }
        try {
            if (cuerpo != null) con.outputStream.use { it.write(cuerpo.toByteArray()) }
            val codigo = con.responseCode
            if (codigo !in 200..299) throw falloHttp(codigo, leerError(con))
            val texto = con.inputStream.bufferedReader().use { it.readText() }
            return if (texto.isBlank()) JSONObject() else JSONObject(texto)
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("Sin conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw Fallo("Gemini tarda demasiado en responder")
        } finally {
            con.disconnect()
        }
    }

    private fun leerError(con: HttpURLConnection): String = runCatching {
        val t = con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
        JSONObject(t).optJSONObject("error")?.optString("message") ?: t
    }.getOrDefault("")

    private fun falloHttp(codigo: Int, mensaje: String): Fallo {
        Log.w(TAG, "HTTP $codigo: $mensaje")
        val m = mensaje.lowercase()
        return when {
            codigo == 429 || "quota" in m || "resource_exhausted" in m || "rate" in m ->
                Fallo("Se ha acabado el cupo gratis de Gemini por ahora (se repone cada minuto y cada día)", sinCupo = true)
            codigo == 503 || codigo == 500 || "overloaded" in m -> Fallo("Gemini está saturado ahora mismo", sinCupo = true)
            codigo == 404 -> Fallo("Ese modelo de Gemini ya no existe", sinCupo = true)
            "api key" in m || "api_key" in m || codigo == 401 || codigo == 403 ->
                Fallo("La clave de Gemini no es válida (Ajustes › Gemini)")
            "location" in m || "region" in m -> Fallo("Gemini no está disponible desde aquí: $mensaje")
            else -> Fallo("Gemini ha dado un error ($codigo): ${mensaje.take(200)}")
        }
    }

    // ------------------------------------------------------------------ formato de la respuesta

    private val ESQUEMA: JSONObject = run {
        fun texto() = JSONObject().put("type", "STRING")
        fun listaTexto() = JSONObject().put("type", "ARRAY").put("items", texto())
        val props = JSONObject()
            .put("es_receta", JSONObject().put("type", "BOOLEAN"))
            .put("titulo", texto())
            .put("raciones", texto())
            .put("tiempo", texto())
            .put("ingredientes", listaTexto())
            .put("pasos", listaTexto())
            .put("notas", texto())
        JSONObject()
            .put("type", "OBJECT")
            .put("properties", props)
            .put("required", JSONArray(listOf("es_receta", "titulo", "ingredientes", "pasos")))
            .put("propertyOrdering", JSONArray(listOf("es_receta", "titulo", "raciones", "tiempo", "ingredientes", "pasos", "notas")))
    }
}
