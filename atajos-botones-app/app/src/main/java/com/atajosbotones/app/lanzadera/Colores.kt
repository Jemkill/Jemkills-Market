package com.atajosbotones.app.lanzadera

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build

/**
 * Colores al estilo Pixel (Material You): en Android 12+ salen del fondo de pantalla, como en un Pixel;
 * en Android 10 y 11, una paleta fija parecida.
 */
class Colores(c: Context) {
    val oscuro = (c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
    private val dinamico = Build.VERSION.SDK_INT >= 31

    private val ctx = c

    private fun sys(id: Int, defecto: Long): Int = if (dinamico) ctx.getColor(id) else defecto.toInt()

    // Neutros (fondos) y acentos.
    val fondo = if (oscuro) sys(android.R.color.system_neutral1_900, 0xFF1B1B1F) else sys(android.R.color.system_neutral1_10, 0xFFFBF8FF)
    val texto = if (oscuro) sys(android.R.color.system_neutral1_50, 0xFFE4E1E6) else sys(android.R.color.system_neutral1_900, 0xFF1B1B1F)
    val textoSec = if (oscuro) sys(android.R.color.system_neutral2_200, 0xFFC6C5D0) else sys(android.R.color.system_neutral2_700, 0xFF46464F)
    val campo = if (oscuro) sys(android.R.color.system_neutral2_800, 0xFF303034) else sys(android.R.color.system_neutral2_100, 0xFFE4E1EC)
    val acento = if (oscuro) sys(android.R.color.system_accent1_200, 0xFFB9C3FF) else sys(android.R.color.system_accent1_600, 0xFF4355B9)

    // Centro de control (como los ajustes rápidos de un Pixel).
    val panel = if (oscuro) sys(android.R.color.system_neutral1_900, 0xFF1B1B1F) else sys(android.R.color.system_neutral1_50, 0xFFF2EFF4)
    val mosaicoOn = if (oscuro) sys(android.R.color.system_accent1_200, 0xFFB9C3FF) else sys(android.R.color.system_accent1_500, 0xFF5C6FD3)
    val textoOn = if (oscuro) sys(android.R.color.system_accent1_900, 0xFF00105C) else Color.WHITE
    val mosaicoOff = if (oscuro) sys(android.R.color.system_neutral2_800, 0xFF303034) else sys(android.R.color.system_neutral2_100, 0xFFE4E1EC)
    val textoOff = texto

    // Iconos temáticos (Android 13+): fondo suave y dibujo del color de acento.
    val tematicoFondo = if (oscuro) sys(android.R.color.system_neutral1_800, 0xFF303034) else sys(android.R.color.system_accent1_100, 0xFFDDE1FF)
    val tematicoDibujo = if (oscuro) sys(android.R.color.system_accent1_100, 0xFFDDE1FF) else sys(android.R.color.system_neutral2_700, 0xFF46464F)

    // Barra de búsqueda de la pantalla de inicio (la «píldora» de abajo).
    val pildora = if (oscuro) sys(android.R.color.system_neutral2_800, 0xFF303034) else sys(android.R.color.system_neutral1_10, 0xFFFBF8FF)

    companion object {
        /** true si el fondo de pantalla es claro (los textos de inicio van en oscuro, como en un Pixel). */
        fun fondoClaro(c: Context): Boolean = try {
            val col: WallpaperColors? = WallpaperManager.getInstance(c).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
            when {
                col == null -> false
                Build.VERSION.SDK_INT >= 31 -> (col.colorHints and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                else -> col.primaryColor.luminance() > 0.6f
            }
        } catch (_: Exception) {
            false
        }
    }
}
