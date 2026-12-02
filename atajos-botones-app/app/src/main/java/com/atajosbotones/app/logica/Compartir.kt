package com.atajosbotones.app.logica

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.datos.CodecDisparadorRutina
import com.atajosbotones.app.datos.CodecPasos
import com.atajosbotones.app.datos.Condicion
import com.atajosbotones.app.datos.Disparador
import com.atajosbotones.app.datos.DisparadorRutina
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.PENDIENTE
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.datos.queFalta
import com.atajosbotones.app.datos.todos
import com.atajosbotones.app.datos.transformar
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONObject

/**
 * Compartir atajos y rutinas con otra persona que tenga Clic Clac, como un archivo «.clicclac»
 * que se envía con cualquier app (WhatsApp, Telegram, correo…). La app no tiene Internet: el
 * archivo sale del móvil solo por la app que elijas.
 *
 * Los datos personales no se envían: la ubicación de las zonas, el nombre de tu Wi-Fi y tus
 * dispositivos Bluetooth. Quien lo importa elige los suyos.
 */
object Compartir {
    const val EXTENSION = "clicclac"
    const val TIPO = "application/octet-stream"
    private const val FORMATO = "clicclac"
    private const val VERSION = 1
    private const val MAX_BYTES = 1_000_000
    private const val AUTORIDAD = ".archivos"

    data class Paquete(val atajos: List<Mapeo>, val rutinas: List<Rutina>) {
        val vacio get() = atajos.isEmpty() && rutinas.isEmpty()
        val total get() = atajos.size + rutinas.size
    }

    data class Resultado(
        val atajos: Int,
        val rutinas: Int,
        /** Atajos importados desactivados y por qué. */
        val atajosDesactivados: List<String>,
        /** Rutinas a las que les falta algo (ubicación, Wi-Fi, Bluetooth). */
        val porCompletar: List<String>,
    )

    // ----- Enviar -----

    /**
     * Lo elegido más los atajos y rutinas a los que llaman sus pasos («Ejecutar uno de tus
     * atajos / rutinas»), para que funcionen también en el otro móvil.
     */
    suspend fun reunir(app: AtajosApp, atajos: Set<Long>, rutinas: Set<Long>): Paquete {
        val m = linkedMapOf<Long, Mapeo>()
        val r = linkedMapOf<Long, Rutina>()
        val colaAtajos = ArrayDeque(atajos)
        val colaRutinas = ArrayDeque(rutinas)
        while (colaAtajos.isNotEmpty() || colaRutinas.isNotEmpty()) {
            val idAtajo = colaAtajos.removeFirstOrNull()
            if (idAtajo != null && idAtajo !in m) {
                val x = app.repo.obtener(idAtajo)
                if (x != null) {
                    m[idAtajo] = x
                    referencias(x.pasos, colaAtajos, colaRutinas)
                }
            }
            val idRutina = colaRutinas.removeFirstOrNull()
            if (idRutina != null && idRutina !in r) {
                val x = app.repo.obtenerRutina(idRutina)
                if (x != null) {
                    r[idRutina] = x
                    referencias(x.pasos, colaAtajos, colaRutinas)
                }
            }
        }
        return Paquete(m.values.toList(), r.values.toList())
    }

    private fun referencias(pasos: List<Paso>, atajos: ArrayDeque<Long>, rutinas: ArrayDeque<Long>) {
        pasos.todos().forEach {
            when (it) {
                is Paso.EjecutarAtajo -> atajos.add(it.mapeoId)
                is Paso.EjecutarRutina -> rutinas.add(it.rutinaId)
                else -> Unit
            }
        }
    }

    /** Escribe el archivo y abre el menú «Compartir» de Android. */
    fun enviar(contexto: Context, p: Paquete, titulo: String) {
        val nombre = titulo.replace(Regex("[^\\p{L}\\p{N} _-]"), "").trim().take(40).ifBlank { "Clic Clac" }
        val carpeta = File(contexto.cacheDir, "compartir").apply {
            deleteRecursively()
            mkdirs()
        }
        val archivo = File(carpeta, "$nombre.$EXTENSION")
        archivo.writeText(aJson(p))
        val uri = FileProvider.getUriForFile(contexto, contexto.packageName + AUTORIDAD, archivo)
        val envio = Intent(Intent.ACTION_SEND)
            .setType(TIPO)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, "Ábrelo con Clic Clac para importarlo.")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        envio.clipData = ClipData.newRawUri(archivo.name, uri)
        val selector = Intent.createChooser(envio, "Compartir «$nombre»")
        contexto.startActivity(selector)
    }

    fun aJson(p: Paquete): String {
        val atajos = JSONArray()
        p.atajos.forEach { m ->
            atajos.put(
                JSONObject()
                    .put("id", m.id)
                    .put("nombre", m.nombre)
                    .put("disparador", m.disparador?.clave ?: "")
                    .put("pasos", JSONArray(CodecPasos.aJson(sinDatosPersonales(m.pasos))))
                    .put("pedirDesbloqueo", m.pedirDesbloqueo)
                    .put("vibrar", m.vibrar),
            )
        }
        val rutinas = JSONArray()
        p.rutinas.forEach { r ->
            rutinas.put(
                JSONObject()
                    .put("id", r.id)
                    .put("nombre", r.nombre)
                    .put("disparador", CodecDisparadorRutina.aJson(sinDatosPersonales(r.disparador))?.let(::JSONObject) ?: JSONObject.NULL)
                    .put("pasos", JSONArray(CodecPasos.aJson(sinDatosPersonales(r.pasos))))
                    .put("preguntar", r.preguntar)
                    .put("notificar", r.notificar),
            )
        }
        return JSONObject()
            .put("formato", FORMATO)
            .put("version", VERSION)
            .put("atajos", atajos)
            .put("rutinas", rutinas)
            .toString(2)
    }

    private fun sinDatosPersonales(pasos: List<Paso>): List<Paso> = pasos.map { p ->
        p.transformar { q -> if (q is Paso.Si) q.copy(condicion = sinDatosPersonales(q.condicion)) else q }
    }

    private fun sinDatosPersonales(c: Condicion): Condicion = when {
        c is Condicion.Wifi && c.ssid != null -> Condicion.Wifi(PENDIENTE)
        c is Condicion.Bluetooth && c.direccion != null -> Condicion.Bluetooth(PENDIENTE, "tu dispositivo")
        else -> c
    }

    private fun sinDatosPersonales(d: DisparadorRutina?): DisparadorRutina? = when (d) {
        is DisparadorRutina.Zona -> d.copy(latitud = 0.0, longitud = 0.0)
        is DisparadorRutina.Wifi -> if (d.ssid != null) d.copy(ssid = PENDIENTE) else d
        is DisparadorRutina.Bluetooth -> if (d.direccion != null) d.copy(direccion = PENDIENTE, nombre = "tu dispositivo") else d
        else -> d
    }

    // ----- Recibir -----

    /** null si no es un archivo de Clic Clac, está dañado o es demasiado grande. */
    fun leer(contexto: Context, uri: Uri): Paquete? {
        return try {
            val texto = contexto.contentResolver.openInputStream(uri)?.use { entrada ->
                val salida = ByteArrayOutputStream()
                val trozo = ByteArray(8 * 1024)
                while (true) {
                    val n = entrada.read(trozo)
                    if (n < 0) break
                    salida.write(trozo, 0, n)
                    if (salida.size() > MAX_BYTES) return null
                }
                salida.toString(Charsets.UTF_8.name())
            } ?: return null
            deJson(texto)
        } catch (_: Exception) {
            null
        }
    }

    fun deJson(texto: String): Paquete? = try {
        val o = JSONObject(texto)
        if (o.optString("formato") != FORMATO) {
            null
        } else {
            val a = o.optJSONArray("atajos") ?: JSONArray()
            val r = o.optJSONArray("rutinas") ?: JSONArray()
            val atajos = (0 until a.length()).mapNotNull { i ->
                a.optJSONObject(i)?.let { x ->
                    Mapeo(
                        id = x.optLong("id"),
                        nombre = x.optString("nombre").take(80),
                        activo = false,
                        disparador = Disparador.desde(x.optString("disparador").ifBlank { null }),
                        pasos = CodecPasos.deJson(x.optJSONArray("pasos")?.toString() ?: "[]"),
                        pedirDesbloqueo = x.optBoolean("pedirDesbloqueo", true),
                        vibrar = x.optBoolean("vibrar", true),
                    )
                }
            }
            val rutinas = (0 until r.length()).mapNotNull { i ->
                r.optJSONObject(i)?.let { x ->
                    Rutina(
                        id = x.optLong("id"),
                        nombre = x.optString("nombre").take(80),
                        activa = false,
                        disparador = CodecDisparadorRutina.deJson(x.optJSONObject("disparador")?.toString()),
                        pasos = CodecPasos.deJson(x.optJSONArray("pasos")?.toString() ?: "[]"),
                        preguntar = x.optBoolean("preguntar"),
                        notificar = x.optBoolean("notificar"),
                    )
                }
            }
            // Ids repetidos (archivo manipulado) confundirían las referencias entre ellos.
            Paquete(atajos.distinctBy { it.id }, rutinas.distinctBy { it.id }).takeUnless { it.vacio }
        }
    } catch (_: Exception) {
        null
    }

    /** Apps que usan sus pasos o disparadores y no están instaladas en este móvil (sus nombres). */
    fun appsQueFaltan(contexto: Context, p: Paquete): List<String> {
        val pm = contexto.packageManager
        val apps = (p.atajos.flatMap { it.pasos.todos() } + p.rutinas.flatMap { it.pasos.todos() })
            .filterIsInstance<Paso.AbrirApp>().map { it.paquete to it.etiqueta } +
            p.rutinas.mapNotNull { r -> (r.disparador as? DisparadorRutina.App)?.let { it.paquete to it.etiqueta } }
        return apps.distinctBy { it.first }
            .filter { (paquete, _) -> pm.getLaunchIntentForPackage(paquete) == null }
            .map { it.second }
    }

    /**
     * Guarda todo como nuevo. Las rutinas se importan desactivadas (las revisas y las activas tú);
     * los atajos, activos salvo que su combinación ya la use otro atajo o les falte algo.
     */
    suspend fun importar(app: AtajosApp, p: Paquete): Resultado {
        val ahora = System.currentTimeMillis()
        // 1) Se guardan desactivados para conocer sus ids nuevos…
        val idsAtajos = p.atajos.associate { m -> m.id to app.repo.guardar(m.copy(id = 0, activo = false, creado = ahora)) }
        val idsRutinas = p.rutinas.associate { r -> r.id to app.repo.guardarRutina(r.copy(id = 0, activa = false, creado = ahora)) }

        // 2) …y se corrigen los pasos que llaman a otro atajo o rutina del archivo. Si no viene en
        // el archivo, se apunta a uno inexistente (avisará «ya no existe») y nunca a uno tuyo.
        fun corregir(pasos: List<Paso>) = pasos.map { paso ->
            paso.transformar { q ->
                when (q) {
                    is Paso.EjecutarAtajo -> q.copy(mapeoId = idsAtajos[q.mapeoId] ?: -1L)
                    is Paso.EjecutarRutina -> q.copy(rutinaId = idsRutinas[q.rutinaId] ?: -1L)
                    else -> q
                }
            }
        }

        val ocupadas = app.repo.mapeos.first()
            .filter { it.activo && it.id !in idsAtajos.values }
            .mapNotNull { it.disparador?.clave }
            .toMutableSet()
        val desactivados = mutableListOf<String>()
        p.atajos.forEach { m ->
            val clave = m.disparador?.clave
            val motivo = when {
                clave == null -> "sin combinación de botones"
                clave in ocupadas -> "su combinación ya la usa otro atajo"
                m.pasos.queFalta() != null -> "falta elegir tu Wi-Fi o Bluetooth"
                else -> null
            }
            if (motivo == null) ocupadas += clave!! else desactivados += "«${m.nombre}»: $motivo"
            app.repo.guardar(m.copy(id = idsAtajos.getValue(m.id), activo = motivo == null, pasos = corregir(m.pasos), creado = ahora))
        }
        val porCompletar = mutableListOf<String>()
        p.rutinas.forEach { r ->
            (r.disparador?.queFalta ?: r.pasos.queFalta())?.let { porCompletar += "«${r.nombre}»: $it" }
            app.repo.guardarRutina(r.copy(id = idsRutinas.getValue(r.id), activa = false, pasos = corregir(r.pasos), creado = ahora))
        }
        return Resultado(p.atajos.size, p.rutinas.size, desactivados, porCompletar)
    }
}
