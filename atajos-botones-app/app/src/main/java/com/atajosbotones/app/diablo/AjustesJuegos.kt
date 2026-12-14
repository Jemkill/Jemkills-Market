package com.atajosbotones.app.diablo

import android.content.Context
import android.os.Build
import org.json.JSONObject

/**
 * #ModoDiablo › «Ajustes por juego»: el modo de juego de Android para cada juego o app, a mano. Son las
 * mismas órdenes que antes se daban por ADB desde el PC, ahora con Shizuku:
 *  - `cmd game mode <standard|performance|battery|custom> <app>`
 *  - `cmd game set --mode <modo> --downscale <0.3–1.0> --fps <n> <app>` (resolución y límite de fps)
 *  - `cmd game reset <app>` para quitarlo todo.
 * Android los guarda por su cuenta (siguen aunque se pare Shizuku o se reinicie); Catapult se queda una
 * copia para poder volver a ponerlos con un toque, al arrancar Shizuku y al apagar el #ModoDiablo.
 */
object AjustesJuegos {
    /**
     * [numero]: `cmd game set --mode` solo acepta el número del modo (GameManager.GAME_MODE_*); con el nombre
     * da NumberFormatException. `cmd game mode` acepta los dos.
     */
    enum class ModoJuego(val orden: String, val numero: Int, val texto: String, val explicacion: String) {
        ESTANDAR("standard", 1, "Estándar", "Como viene: sin cambios."),
        RENDIMIENTO("performance", 2, "Rendimiento", "Lo que el sistema entienda por «a tope» (HyperOS puede ignorarlo)."),
        BATERIA("battery", 3, "Batería", "Ahorra batería; suele bajar fps."),
        PERSONALIZADO("custom", 4, "Personalizado", "Tú eliges la resolución y los fps."),
    }

    /** [resolucion] en % (30–100); [fps] 0 = sin límite. */
    data class Ajuste(val paquete: String, val modo: ModoJuego, val resolucion: Int, val fps: Int)

    /** Los que acepta Android (40 no está en su lista). */
    val FPS = listOf(0, 30, 45, 60, 90, 120)

    /** El modo de juego de Android con estas órdenes existe desde Android 13. */
    val disponible get() = Build.VERSION.SDK_INT >= 33

    private val NOMBRE_PAQUETE = Regex("[A-Za-z0-9_.]+")

    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences("diablo_juegos", Context.MODE_PRIVATE)

    fun todos(c: Context): Map<String, Ajuste> = prefs(c).all.mapNotNull { (k, v) ->
        try {
            val o = JSONObject(v as String)
            k to Ajuste(k, ModoJuego.valueOf(o.getString("modo")), o.getInt("resolucion"), o.getInt("fps"))
        } catch (_: Exception) {
            null
        }
    }.toMap()

    fun de(c: Context, paquete: String): Ajuste? = todos(c)[paquete]

    private fun guardar(c: Context, a: Ajuste) = prefs(c).edit()
        .putString(a.paquete, JSONObject().put("modo", a.modo.name).put("resolucion", a.resolucion).put("fps", a.fps).toString())
        .apply()

    private fun ordenes(a: Ajuste): String {
        val p = a.paquete
        if (a.modo == ModoJuego.ESTANDAR) return "cmd game reset $p; cmd game mode standard $p"
        // «0.6», «0.35», «1.0»: como los escribe Android en su ayuda.
        val r = a.resolucion.coerceIn(30, 100) / 5 * 5
        val escala = when {
            r == 100 -> "1.0"
            r % 10 == 0 -> "0.${r / 10}"
            else -> "0.$r"
        }
        val fps = if (a.fps > 0) " --fps ${a.fps}" else ""
        // Antes de poner los nuevos se quitan los anteriores (así «sin límite» de fps de verdad quita el límite).
        return "cmd game reset $p; cmd game set --mode ${a.modo.numero} --downscale $escala$fps $p; " +
            "cmd game mode ${a.modo.orden} $p"
    }

    private fun sinShizuku(c: Context): String? = when {
        !disponible -> "Necesita Android 13 o superior"
        !Consola.listo(c) -> "Hace falta Shizuku en marcha"
        else -> null
    }

    /** Guarda y aplica. Bloquea (fuera del hilo principal). Devuelve un error o null. */
    fun aplicar(c: Context, a: Ajuste): String? {
        sinShizuku(c)?.let { return it }
        if (!a.paquete.matches(NOMBRE_PAQUETE)) return "App no válida"
        val salida = Consola.ejecutar(ordenes(a))
        guardar(c, a)
        return errorDe(salida)
    }

    /** Lo deja como viene y lo olvida. Bloquea. */
    fun quitar(c: Context, paquete: String): String? {
        sinShizuku(c)?.let { return it }
        if (!paquete.matches(NOMBRE_PAQUETE)) return "App no válida"
        prefs(c).edit().remove(paquete).apply()
        return errorDe(Consola.ejecutar("cmd game reset $paquete; cmd game mode standard $paquete"))
    }

    /** Vuelve a poner el guardado de [paquete], si lo hay. Bloquea. Devuelve true si había ajuste. */
    fun reaplicar(c: Context, paquete: String): Boolean {
        val a = de(c, paquete) ?: return false
        if (sinShizuku(c) == null) runCatching { Consola.ejecutar(ordenes(a)) }
        return true
    }

    /** Vuelve a poner todos (al arrancar Shizuku, o desde la pantalla). Bloquea. */
    fun reaplicarTodos(c: Context) {
        val lista = todos(c).values
        if (lista.isEmpty() || sinShizuku(c) != null) return
        runCatching { Consola.ejecutar(lista.joinToString("; ") { ordenes(it) }) }
    }

    /** Lo que Android tiene puesto ahora para [paquete], tal cual lo cuenta (para enseñarlo). Bloquea. */
    fun leerActual(c: Context, paquete: String): String {
        sinShizuku(c)?.let { return it }
        if (!paquete.matches(NOMBRE_PAQUETE)) return "App no válida"
        return Consola.ejecutar("cmd game list-modes $paquete; cmd game list-configs $paquete").trim()
            .ifBlank { "El sistema no ha devuelto nada." }
    }

    /**
     * Intenta sacar de [leerActual] el modo, la resolución y los fps que tiene puestos, para rellenar el
     * editor con los valores que se pusieron por ADB. Lo que no se entienda se deja como venga.
     */
    fun interpretar(paquete: String, texto: String): Ajuste? {
        val modo = Regex("""[Cc]urrent[^:\n]*:\s*(\w+)""").find(texto)?.groupValues?.get(1)?.lowercase()
            ?.let { m -> ModoJuego.entries.firstOrNull { it.orden == m } }
        val escala = Regex("""(?:[Ss]caling|[Dd]ownscale)\w*\s*[=:]\s*([0-9.]+)""").find(texto)?.groupValues?.get(1)?.toFloatOrNull()
        val fps = Regex("""[Ff]ps\w*\s*[=:]\s*(\d+)""").find(texto)?.groupValues?.get(1)?.toIntOrNull()
        if (modo == null && escala == null && fps == null) return null
        return Ajuste(
            paquete,
            modo ?: ModoJuego.PERSONALIZADO,
            ((escala ?: 1f) * 100).toInt().coerceIn(30, 100),
            fps?.let { f -> FPS.filter { it > 0 }.minByOrNull { kotlin.math.abs(it - f) } } ?: 0,
        )
    }

    /** El mensaje entero del sistema (unas pocas líneas), para enseñarlo en el editor. */
    private fun errorDe(salida: String): String? =
        if (salida.contains("Exception", true) || salida.contains("Unknown", true) ||
            salida.contains("Error", true) || salida.contains("Invalid", true)
        ) {
            salida.lineSequence().filter { it.isNotBlank() }.take(6).joinToString("\n").ifBlank { "Error" }
        } else {
            null
        }
}
