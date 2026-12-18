package com.atajosbotones.app.porapp

import android.app.UiModeManager
import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import com.atajosbotones.app.lanzadera.Consola
import com.atajosbotones.app.lanzadera.Sistema
import org.json.JSONObject

/**
 * Ajustes por app: al abrir una app cambian solos la rotación, el brillo o el modo oscuro, y al salir vuelven a como
 * estaban. Lo avisa el servicio de accesibilidad al cambiar de app (no hay nada vigilando aparte).
 *
 * La rotación y el brillo necesitan «Modificar ajustes del sistema»; el modo oscuro, Shizuku.
 */
object AjustesPorApp {
    const val NO_TOCAR = -1

    /** Rotación: 0 automática, 1 vertical, 2 horizontal. */
    val ROTACIONES = listOf("Automática", "Vertical", "Horizontal")

    /** Modo oscuro: 0 claro, 1 oscuro. */
    val OSCURO = listOf("Claro", "Oscuro")

    /** Brillo: [BRILLO_AUTO] automático o de 1 a 100 %. */
    const val BRILLO_AUTO = 0

    data class Ajuste(
        val paquete: String,
        val etiqueta: String,
        val rotacion: Int = NO_TOCAR,
        val brillo: Int = NO_TOCAR,
        val oscuro: Int = NO_TOCAR,
    ) {
        val vacio get() = rotacion == NO_TOCAR && brillo == NO_TOCAR && oscuro == NO_TOCAR
        fun resumen(): String = listOfNotNull(
            ROTACIONES.getOrNull(rotacion)?.let { "Rotación: ${it.lowercase()}" },
            when {
                brillo == BRILLO_AUTO -> "Brillo automático"
                brillo > 0 -> "Brillo $brillo %"
                else -> null
            },
            OSCURO.getOrNull(oscuro)?.let { "Modo ${it.lowercase()}" },
        ).joinToString(" · ").ifEmpty { "Sin cambios" }
    }

    /** Cómo estaba todo antes de cambiar nada (se guarda por si se reinicia el servicio). */
    private data class Original(val rotAuto: Int, val rotUsuario: Int, val brilloModo: Int, val brillo: Int, val oscuro: Int)

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("por_app", Context.MODE_PRIVATE)

    fun todos(c: Context): List<Ajuste> = sp(c).all.mapNotNull { (k, v) ->
        if (!k.startsWith("a:") || v !is String) return@mapNotNull null
        try {
            val o = JSONObject(v)
            Ajuste(k.removePrefix("a:"), o.optString("etiqueta"), o.optInt("rot", -1), o.optInt("brillo", -1), o.optInt("oscuro", -1))
        } catch (_: Exception) {
            null
        }
    }.sortedBy { it.etiqueta.lowercase() }

    fun de(c: Context, paquete: String): Ajuste? = todos(c).firstOrNull { it.paquete == paquete }

    fun guardar(c: Context, a: Ajuste) = sp(c).edit {
        putString(
            "a:" + a.paquete,
            JSONObject().put("etiqueta", a.etiqueta).put("rot", a.rotacion).put("brillo", a.brillo).put("oscuro", a.oscuro).toString(),
        )
    }

    fun quitar(c: Context, paquete: String) = sp(c).edit { remove("a:$paquete") }

    // ------------------------------------------------------------------ aplicar

    /** El servicio de accesibilidad avisa de la app que se ha puesto delante (null: la pantalla de inicio). */
    @Synchronized
    fun alCambiarApp(c: Context, paquete: String?) {
        val p = sp(c)
        val ajuste = paquete?.let { de(c, it) }?.takeUnless { it.vacio }
        val aplicado = p.getString("aplicado", null)
        if (ajuste == null) {
            if (aplicado != null) restaurar(c)
            return
        }
        if (aplicado == ajuste.paquete) return
        if (aplicado == null) guardarOriginal(c)
        val o = original(c) ?: return
        // Lo que esta app no cambia, como estaba antes (por si la anterior lo había cambiado).
        rotacion(c, if (ajuste.rotacion != NO_TOCAR) ajuste.rotacion else null, o)
        brillo(c, if (ajuste.brillo != NO_TOCAR) ajuste.brillo else null, o)
        oscuro(c, if (ajuste.oscuro != NO_TOCAR) ajuste.oscuro else null, o)
        p.edit { putString("aplicado", ajuste.paquete) }
    }

    private fun restaurar(c: Context) {
        val o = original(c)
        if (o != null) {
            rotacion(c, null, o)
            brillo(c, null, o)
            oscuro(c, null, o)
        }
        sp(c).edit { remove("aplicado"); remove("original") }
    }

    private fun guardarOriginal(c: Context) {
        val r = c.contentResolver
        fun s(k: String, d: Int) = try {
            Settings.System.getInt(r, k)
        } catch (_: Exception) {
            d
        }
        val noche = c.getSystemService(UiModeManager::class.java)?.nightMode ?: UiModeManager.MODE_NIGHT_NO
        val o = JSONObject()
            .put("rotAuto", s(Settings.System.ACCELEROMETER_ROTATION, 1))
            .put("rotUsuario", s(Settings.System.USER_ROTATION, 0))
            .put("brilloModo", s(Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC))
            .put("brillo", s(Settings.System.SCREEN_BRIGHTNESS, 128))
            .put("oscuro", if (noche == UiModeManager.MODE_NIGHT_YES) 1 else 0)
        sp(c).edit { putString("original", o.toString()) }
    }

    private fun original(c: Context): Original? = try {
        val o = JSONObject(sp(c).getString("original", null) ?: return null)
        Original(o.getInt("rotAuto"), o.getInt("rotUsuario"), o.getInt("brilloModo"), o.getInt("brillo"), o.getInt("oscuro"))
    } catch (_: Exception) {
        null
    }

    private fun puede(c: Context) = Settings.System.canWrite(c)

    /** [valor] null: como estaba. */
    private fun rotacion(c: Context, valor: Int?, o: Original) {
        if (!puede(c)) return
        val r = c.contentResolver
        try {
            when (valor) {
                null -> {
                    Settings.System.putInt(r, Settings.System.USER_ROTATION, o.rotUsuario)
                    Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, o.rotAuto)
                }
                0 -> Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, 1)
                else -> {
                    Settings.System.putInt(r, Settings.System.ACCELEROMETER_ROTATION, 0)
                    Settings.System.putInt(r, Settings.System.USER_ROTATION, if (valor == 2) android.view.Surface.ROTATION_90 else android.view.Surface.ROTATION_0)
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun brillo(c: Context, valor: Int?, o: Original) {
        if (!puede(c)) return
        val r = c.contentResolver
        try {
            when (valor) {
                null -> {
                    Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS_MODE, o.brilloModo)
                    if (o.brilloModo == Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL) {
                        Settings.System.putInt(r, Settings.System.SCREEN_BRIGHTNESS, o.brillo)
                    }
                }
                BRILLO_AUTO -> Sistema.ponerBrilloAuto(c, true)
                else -> Sistema.ponerBrillo(c, valor / 100f)
            }
        } catch (_: Exception) {
        }
    }

    private fun oscuro(c: Context, valor: Int?, o: Original) {
        val quiere = valor ?: o.oscuro
        val ahora = if (c.getSystemService(UiModeManager::class.java)?.nightMode == UiModeManager.MODE_NIGHT_YES) 1 else 0
        if (quiere == ahora || !Consola.listo(c)) return
        Consola.enCola("cmd uimode night " + if (quiere == 1) "yes" else "no")
    }
}
