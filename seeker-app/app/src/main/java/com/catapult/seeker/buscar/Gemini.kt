package com.catapult.seeker.buscar

import android.util.Log
import com.catapult.seeker.datos.Oferta
import com.catapult.seeker.datos.Vuelo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Gemini con la búsqueda de Google (gratis con la clave de AI Studio del usuario). Opcional: ayuda a
 * encontrar precios en tiendas que DuckDuckGo no saca y precios de vuelos de cualquier aerolínea.
 * Los precios de productos se comprueban leyendo la página; si no se puede, solo se aceptan si son
 * de una tienda fiable.
 */
object Gemini {

    private const val TAG = "Seeker"
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    /** Del mejor al de más cupo gratis. Si uno no existe o se queda sin cupo, se prueba el siguiente. */
    // Los «-latest» siguen al modelo vigente (gemini-2.5-flash ya no se da a cuentas nuevas: 404).
    private val MODELOS = listOf("gemini-flash-latest", "gemini-flash-lite-latest", "gemini-3.5-flash-lite")

    suspend fun producto(clave: String, nombre: String, tiendas: List<String>, excluir: List<String>): List<Oferta> = withContext(Dispatchers.IO) {
        comprobar(ofertasDe(preguntar(clave, promptProducto(nombre, tiendas, excluir))), nombre, tiendas, excluir, "Gemini")
    }

    fun promptProducto(nombre: String, tiendas: List<String>, excluir: List<String>) = """
            Busca en internet el precio actual en España de este producto NUEVO: «$nombre».
            Mira solo tiendas online fiables, sobre todo estas: ${tiendas.joinToString(", ")}.
            No cuentes accesorios, packs con otras cosas, productos de segunda mano, reacondicionados ni
            vendedores de marketplace dudosos.${if (excluir.isNotEmpty()) " Descarta lo que sea: ${excluir.joinToString(", ")}." else ""}
            Responde SOLO con un JSON, sin texto alrededor, con esta forma:
            {"ofertas":[{"tienda":"PcComponentes","precio":449.95,"url":"https://...ficha del producto...","titulo":"nombre en la tienda"}]}
            Precio en euros con IVA, como número. Si no encuentras nada fiable: {"ofertas":[]}
        """.trimIndent()

    /** Cada precio se comprueba en su ficha (manda sobre lo que diga la IA); si no se puede, solo de tiendas fiables. */
    fun comprobar(ofertas: List<Oferta>, nombre: String, tiendas: List<String>, excluir: List<String>, fuente: String): List<Oferta> =
        ofertas.mapNotNull { o ->
            if (o.url.isBlank()) return@mapNotNull null
            // Se comprueba en la propia página; la ficha manda sobre lo que diga Gemini.
            val leido = runCatching { PrecioWeb.leer(o.url) }.getOrNull()
            when {
                leido != null && Http.esFiable(o.url, tiendas) && Texto.coincide(nombre, leido.titulo.ifBlank { o.titulo }, excluir) ->
                    o.copy(tienda = Http.tienda(o.url), precio = leido.precio, titulo = leido.titulo.ifBlank { o.titulo }, fuente = "$fuente ✔")
                Http.esFiable(o.url, tiendas) && Texto.coincide(nombre, o.titulo, excluir) ->
                    o.copy(tienda = Http.tienda(o.url), fuente = fuente)
                else -> null
            }
        }

    suspend fun vuelo(clave: String, v: Vuelo): List<Oferta> = withContext(Dispatchers.IO) {
        ofertasDe(preguntar(clave, promptVuelo(v))).map { it.copy(fuente = "Gemini") }
    }

    fun promptVuelo(v: Vuelo): String {
        val fechas = buildString {
            append("ida el ${v.ida}")
            v.vuelta?.let { append(" y vuelta el $it") } ?: append(" (solo ida)")
            if (v.flexDias > 0) append(", con ${v.flexDias} días de margen antes o después")
        }
        val prompt = """
            Busca en internet el vuelo más barato de ${v.origen} a ${v.destino}, $fechas, para ${v.pasajeros} adulto(s)${if (v.soloDirectos) ", solo directos" else ""}.
            Usa fuentes fiables (webs de las aerolíneas, Google Flights, Skyscanner, Kayak, eDreams).
            Responde SOLO con un JSON, sin texto alrededor, con esta forma:
            {"ofertas":[{"tienda":"Iberia","precio":89.0,"url":"https://...","titulo":"SDR → MAD","detalle":"15 ene 07:10, directo"}]}
            Precio total en euros para todos los pasajeros, como número. Como mucho 5 ofertas. Si no encuentras nada: {"ofertas":[]}
        """.trimIndent()
        return prompt
    }

    /** Comprueba la clave (sin búsqueda, para no gastar cupo de la búsqueda de Google). */
    suspend fun probar(clave: String): String = withContext(Dispatchers.IO) {
        for (m in MODELOS) {
            try {
                peticion("$BASE/$m:generateContent", clave, JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Di solo: ok")))))
                    .toString())
                return@withContext "✔ Funciona ($m)"
            } catch (e: Fallo) {
                if (e.sinCupo) continue else throw e
            }
        }
        throw Fallo("Ningún modelo de Gemini responde ahora mismo")
    }

    // ------------------------------------------------------------------ petición

    /** Pregunta a Gemini; con [buscar] usa la búsqueda de Google (poco cupo al día), sin ella solo lee. */
    fun preguntar(clave: String, prompt: String, buscar: Boolean = true): String {
        val cuerpo = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", prompt)))))
            .apply { if (buscar) put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject()))) }
            .put("generationConfig", JSONObject().put("temperature", 0.1))
            .toString()
        if (buscar && !Cupo.disponible(Cupo.Clave.GEMINI)) throw Fallo("se ha gastado el cupo gratis de búsquedas de Google por hoy (se renueva cada día)", sinCupo = true)
        var ultimo: Fallo? = null
        var diario = false
        for (m in MODELOS) {
            try {
                val r = peticion("$BASE/$m:generateContent", clave, cuerpo) { porDia -> if (porDia) diario = true }
                if (buscar) Cupo.usada(Cupo.Clave.GEMINI)
                val partes = r.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
                return (0 until partes.length()).joinToString("") { partes.optJSONObject(it)?.optString("text").orEmpty() }
            } catch (e: Fallo) {
                // Que un modelo retirado (404) no tape el motivo de verdad (cupo agotado, saturado…).
                if (ultimo == null || !e.message.orEmpty().startsWith("Modelo")) ultimo = e
                if (!e.sinCupo) throw e
                Log.i(TAG, "Gemini $m: ${e.message}; se prueba otro")
            }
        }
        // Agotado en todos los modelos y por el cupo del día (no el de por minuto): no se vuelve a llamar hasta mañana.
        if (buscar && diario) Cupo.agotada(Cupo.Clave.GEMINI)
        throw ultimo ?: Fallo("Gemini no responde")
    }

    fun ofertasDe(texto: String): List<Oferta> {
        val inicio = texto.indexOf('{')
        val fin = texto.lastIndexOf('}')
        if (inicio < 0 || fin <= inicio) return emptyList()
        val json = runCatching { JSONObject(texto.substring(inicio, fin + 1)) }.getOrNull() ?: return emptyList()
        val lista = json.optJSONArray("ofertas") ?: return emptyList()
        return (0 until lista.length()).mapNotNull { i ->
            val o = lista.optJSONObject(i) ?: return@mapNotNull null
            val precio = Texto.precio(o.opt("precio")?.toString()) ?: return@mapNotNull null
            Oferta(
                tienda = o.optString("tienda").ifBlank { Http.tienda(o.optString("url")) },
                precio = precio,
                url = o.optString("url"),
                titulo = o.optString("titulo"),
                detalle = o.optString("detalle"),
            )
        }
    }

    private fun peticion(url: String, clave: String, cuerpo: String, cupo: (porDia: Boolean) -> Unit = {}): JSONObject {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 20_000
            readTimeout = 120_000
            doOutput = true
            setRequestProperty("x-goog-api-key", clave)
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
        }
        try {
            con.outputStream.use { it.write(cuerpo.toByteArray()) }
            val codigo = con.responseCode
            if (codigo !in 200..299) {
                val t = runCatching { con.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty() }.getOrDefault("")
                val error = runCatching { JSONObject(t).optJSONObject("error")?.optString("message") ?: t }.getOrDefault(t)
                if (codigo == 429) cupo(!t.contains("PerMinute"))
                throw falloHttp(codigo, error)
            }
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } catch (e: java.net.UnknownHostException) {
            throw Fallo("Sin conexión a internet")
        } catch (e: java.net.SocketTimeoutException) {
            throw Fallo("Gemini tarda demasiado en responder", sinCupo = true)
        } finally {
            con.disconnect()
        }
    }

    private fun falloHttp(codigo: Int, mensaje: String): Fallo {
        Log.w(TAG, "Gemini HTTP $codigo: $mensaje")
        val m = mensaje.lowercase()
        return when {
            codigo == 429 || "quota" in m || "resource_exhausted" in m -> Fallo("se ha gastado el cupo gratis de búsquedas de Google por hoy (se renueva cada día)", sinCupo = true)
            codigo == 503 || codigo == 500 || "overloaded" in m -> Fallo("Gemini está saturado", sinCupo = true)
            codigo == 404 -> Fallo("Modelo de Gemini no disponible", sinCupo = true)
            "api key" in m || codigo == 401 || codigo == 403 -> Fallo("La clave de Gemini no es válida (Ajustes)")
            else -> Fallo("Gemini ha dado un error ($codigo): ${mensaje.take(150)}")
        }
    }
}
