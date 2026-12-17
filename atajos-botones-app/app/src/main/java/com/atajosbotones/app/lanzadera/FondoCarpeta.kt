package com.atajosbotones.app.lanzadera

import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.core.graphics.ColorUtils

/**
 * El fondo de las carpetas de la pantalla de inicio. Hay uno para todas («carpeta_fondo») y cada carpeta puede
 * tener el suyo («carpetafondo:id»). Se guarda como «estilo;color;opacidad».
 */
data class FondoCarpeta(val estilo: Int, val color: Int = 0xFFF57C00.toInt(), val opacidad: Int = 80) {

    fun texto() = "$estilo;$color;$opacidad"

    /**
     * Color con el que se pinta el cuadrado o el panel de la carpeta (null: sin fondo). [fondoClaro]: el fondo
     * de pantalla es claro (con «Automático» el cristal se oscurece, como en HyperOS).
     */
    fun pintura(c: Context, fondoClaro: Boolean): Int? = when (estilo) {
        CRISTAL_CLARO -> 0x4DFFFFFF
        CRISTAL_OSCURO -> 0x59000000
        COLOR -> ColorUtils.setAlphaComponent(color, opacidad * 255 / 100)
        MATERIAL_YOU -> materialYou(c)?.let { ColorUtils.setAlphaComponent(it, 0xD9) } ?: auto(fondoClaro)
        SIN_FONDO -> null
        else -> auto(fondoClaro)
    }

    /** Color opaco para la carpeta abierta (null: el del tema de Catapult, como siempre). */
    fun tarjeta(c: Context): Int? = when (estilo) {
        COLOR -> ColorUtils.setAlphaComponent(color, 255)
        MATERIAL_YOU -> materialYou(c)
        else -> null
    }

    private fun auto(fondoClaro: Boolean) = if (fondoClaro) 0x24000000 else 0x4DFFFFFF

    companion object {
        const val AUTOMATICO = 0
        const val CRISTAL_CLARO = 1
        const val CRISTAL_OSCURO = 2
        const val COLOR = 3
        const val MATERIAL_YOU = 4
        const val SIN_FONDO = 5

        /** Nombres en el orden de los estilos. */
        val NOMBRES = listOf("Automático (según el fondo)", "Cristal claro", "Cristal oscuro", "Un color…", "Material You", "Sin fondo")

        private const val GLOBAL = "carpeta_fondo"
        private const val PROPIO = "carpetafondo:"

        private fun leer(s: String?): FondoCarpeta? {
            val p = s?.split(';') ?: return null
            if (p.size != 3) return null
            return runCatching { FondoCarpeta(p[0].toInt(), p[1].toInt(), p[2].toInt().coerceIn(0, 100)) }.getOrNull()
        }

        fun global(c: Context) = leer(Ajustes.sp(c).getString(GLOBAL, null)) ?: FondoCarpeta(AUTOMATICO)

        /** El de esta carpeta, o null si va como las demás. */
        fun propio(c: Context, id: String) = leer(Ajustes.sp(c).getString(PROPIO + id, null))

        fun de(c: Context, id: String) = propio(c, id) ?: global(c)

        fun guardarPropio(c: Context, id: String, f: FondoCarpeta?) {
            val e = Ajustes.sp(c).edit()
            if (f == null) e.remove(PROPIO + id) else e.putString(PROPIO + id, f.texto())
            e.apply()
            Ajustes.cambios++
        }

        /** Para todas: también se quitan los fondos propios, para que se vea en todas a la vez. */
        fun guardarGlobal(c: Context, f: FondoCarpeta) {
            val sp = Ajustes.sp(c)
            val e = sp.edit().putString(GLOBAL, f.texto())
            sp.all.keys.filter { it.startsWith(PROPIO) }.forEach { e.remove(it) }
            e.apply()
            Ajustes.cambios++
        }

        /** El color de Material You que va con el modo claro u oscuro (Android 12+). */
        private fun materialYou(c: Context): Int? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
            val oscuro = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            return c.getColor(if (oscuro) android.R.color.system_accent2_800 else android.R.color.system_accent1_100)
        }
    }
}
