package com.catapult.espoti.spotify

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Base64
import com.catapult.espoti.datos.Entrada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Lectura de tus listas de Spotify con su API oficial (inicio de sesión PKCE, sin contraseñas en la app).
 * Solo se leen los nombres de las canciones: la música suena desde los archivos del móvil.
 *
 * Hace falta un «Client ID» propio: se crea gratis en developer.spotify.com (ver README).
 */
object Spotify {

    const val REDIRECCION = "espoti://callback"
    private const val PREFS = "spotify"
    private const val PERMISOS = "playlist-read-private playlist-read-collaborative user-library-read"

    class ErrorSpotify(mensaje: String) : IOException(mensaje)

    data class ListaSpotify(val id: String, val nombre: String, val total: Int, val propietario: String)

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun clientId(c: Context): String = prefs(c).getString("client_id", "").orEmpty()
    fun guardarClientId(c: Context, id: String) = prefs(c).edit().putString("client_id", id.trim()).apply()
    fun conectado(c: Context): Boolean = prefs(c).getString("refresh", null) != null
    fun desconectar(c: Context) = prefs(c).edit().remove("refresh").remove("token").remove("caduca").apply()

    // ---------- Inicio de sesión ----------

    /** Abre la página de Spotify para dar permiso. Vuelve a la app por espoti://callback. */
    fun intentInicioSesion(c: Context): Intent {
        val verificador = aleatorio(64)
        val estado = aleatorio(16)
        // Se guarda en disco: si Android cierra la app mientras estás en el navegador, no se pierde.
        prefs(c).edit().putString("verificador", verificador).putString("estado", estado).apply()
        val reto = Base64.encodeToString(
            MessageDigest.getInstance("SHA-256").digest(verificador.toByteArray()),
            Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP,
        )
        val uri = Uri.parse("https://accounts.spotify.com/authorize").buildUpon()
            .appendQueryParameter("client_id", clientId(c))
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("redirect_uri", REDIRECCION)
            .appendQueryParameter("code_challenge_method", "S256")
            .appendQueryParameter("code_challenge", reto)
            .appendQueryParameter("scope", PERMISOS)
            .appendQueryParameter("state", estado)
            .build()
        return Intent(Intent.ACTION_VIEW, uri)
    }

    /** Procesa la vuelta del navegador. Devuelve null si todo fue bien o el texto del error. */
    suspend fun completarInicioSesion(c: Context, vuelta: Uri): String? = withContext(Dispatchers.IO) {
        vuelta.getQueryParameter("error")?.let { return@withContext "Spotify no dio permiso ($it)." }
        val codigo = vuelta.getQueryParameter("code") ?: return@withContext "Spotify no devolvió el código."
        val p = prefs(c)
        if (vuelta.getQueryParameter("state") != p.getString("estado", null)) {
            return@withContext "La respuesta de Spotify no coincide. Vuelve a intentarlo."
        }
        val verificador = p.getString("verificador", null) ?: return@withContext "Vuelve a pulsar «Conectar»."
        try {
            pedirToken(
                c,
                "grant_type" to "authorization_code",
                "code" to codigo,
                "redirect_uri" to REDIRECCION,
                "client_id" to clientId(c),
                "code_verifier" to verificador,
            )
            p.edit().remove("verificador").remove("estado").apply()
            null
        } catch (e: IOException) {
            e.message ?: "No se pudo conectar con Spotify."
        }
    }

    private fun pedirToken(c: Context, vararg campos: Pair<String, String>) {
        val cuerpo = campos.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        val con = (URL("https://accounts.spotify.com/api/token").openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 15_000
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        }
        try {
            con.outputStream.use { it.write(cuerpo.toByteArray()) }
            val json = leerRespuesta(con)
            val editor = prefs(c).edit()
                .putString("token", json.getString("access_token"))
                .putLong("caduca", System.currentTimeMillis() + json.optLong("expires_in", 3600) * 1000 - 60_000)
            json.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { editor.putString("refresh", it) }
            editor.apply()
        } finally {
            con.disconnect()
        }
    }

    private fun token(c: Context): String {
        val p = prefs(c)
        val token = p.getString("token", null)
        if (token != null && System.currentTimeMillis() < p.getLong("caduca", 0)) return token
        val refresh = p.getString("refresh", null) ?: throw ErrorSpotify("Conecta tu cuenta de Spotify en Ajustes.")
        pedirToken(c, "grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId(c))
        return p.getString("token", null) ?: throw ErrorSpotify("Spotify no dio acceso.")
    }

    // ---------- Lectura ----------

    private fun get(c: Context, url: String, intento: Int = 0): JSONObject {
        val con = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Authorization", "Bearer ${token(c)}")
        }
        try {
            if (con.responseCode == 429 && intento < 3) {
                // Demasiadas peticiones: se espera lo que diga Spotify (máx. 10 s) y se reintenta una vez.
                val espera = con.getHeaderField("Retry-After")?.toLongOrNull()?.coerceIn(1, 10) ?: 3
                con.disconnect()
                Thread.sleep(espera * 1000)
                return get(c, url, intento + 1)
            }
            return leerRespuesta(con)
        } finally {
            con.disconnect()
        }
    }

    private fun leerRespuesta(con: HttpURLConnection): JSONObject {
        val codigo = con.responseCode
        val texto = (if (codigo in 200..299) con.inputStream else con.errorStream)
            ?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (codigo !in 200..299) {
            val mensaje = runCatching {
                val j = JSONObject(texto)
                j.optJSONObject("error")?.optString("message") ?: j.optString("error_description").ifEmpty { j.optString("error") }
            }.getOrNull().orEmpty()
            throw ErrorSpotify(
                when (codigo) {
                    401 -> "Spotify ha cerrado la sesión. Vuelve a conectar en Ajustes."
                    403 -> "Spotify no deja leer esto ($mensaje). Si tu app de Spotify está en modo desarrollo, añade tu cuenta en «User Management»."
                    404 -> "Esa lista no existe o no es accesible."
                    else -> "Error de Spotify $codigo: $mensaje"
                }
            )
        }
        return if (texto.isBlank()) JSONObject() else JSONObject(texto)
    }

    suspend fun misListas(c: Context): List<ListaSpotify> = withContext(Dispatchers.IO) {
        val listas = ArrayList<ListaSpotify>()
        var url: String? = "https://api.spotify.com/v1/me/playlists?limit=50"
        while (url != null) {
            val j = get(c, url)
            val items = j.optJSONArray("items")
            if (items != null) for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val total = (o.optJSONObject("tracks") ?: o.optJSONObject("items"))?.optInt("total") ?: 0
                listas += ListaSpotify(
                    id = o.optString("id"),
                    nombre = o.optString("name", "Lista"),
                    total = total,
                    propietario = o.optJSONObject("owner")?.optString("display_name").orEmpty(),
                )
            }
            url = j.optString("next").takeIf { it.isNotEmpty() && it != "null" }
        }
        listas
    }

    /** Las canciones de una lista. [id] = «guardadas» para «Canciones que te gustan». */
    suspend fun canciones(c: Context, id: String): List<Entrada> = withContext(Dispatchers.IO) {
        val entradas = ArrayList<Entrada>()
        var url: String? = if (id == GUARDADAS) "https://api.spotify.com/v1/me/tracks?limit=50"
        else "https://api.spotify.com/v1/playlists/$id/tracks?limit=100"
        while (url != null) {
            val j = get(c, url)
            val items = j.optJSONArray("items")
            if (items != null) for (i in 0 until items.length()) {
                val o = items.optJSONObject(i) ?: continue
                val pista = o.optJSONObject("track") ?: o.optJSONObject("item") ?: continue
                if (pista.optString("type", "track") != "track") continue // podcasts
                val artistas = pista.optJSONArray("artists")
                val nombres = if (artistas == null) "" else
                    (0 until artistas.length()).mapNotNull { artistas.optJSONObject(it)?.optString("name") }.joinToString(", ")
                val titulo = pista.optString("name")
                if (titulo.isBlank()) continue
                entradas += Entrada(
                    titulo = titulo,
                    artista = nombres,
                    album = pista.optJSONObject("album")?.optString("name").orEmpty(),
                    duracionMs = pista.optLong("duration_ms"),
                )
            }
            url = j.optString("next").takeIf { it.isNotEmpty() && it != "null" }
        }
        entradas
    }

    suspend fun nombreLista(c: Context, id: String): String = withContext(Dispatchers.IO) {
        if (id == GUARDADAS) "Canciones que te gustan"
        else get(c, "https://api.spotify.com/v1/playlists/$id?fields=name").optString("name", "Lista de Spotify")
    }

    const val GUARDADAS = "guardadas"

    /** Saca el id de un enlace tipo https://open.spotify.com/playlist/ID?si=… o spotify:playlist:ID. */
    fun idDeEnlace(texto: String): String? =
        Regex("""playlist[/:]([A-Za-z0-9]{10,})""").find(texto.trim())?.groupValues?.get(1)

    private fun aleatorio(largo: Int): String {
        val letras = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val r = SecureRandom()
        return (1..largo).map { letras[r.nextInt(letras.length)] }.joinToString("")
    }
}
