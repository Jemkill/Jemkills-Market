package com.atajosbotones.app.reposo

import android.content.Context
import androidx.core.content.edit

/** Cómo se reparte la pantalla de reposo. */
enum class Diseno(val nombre: String, val explicacion: String) {
    CLASICO("Clásico", "Reloj grande a la izquierda y, a la derecha, alarma, agenda y notificaciones."),
    CENTRADO("Centrado", "Reloj en el centro y una línea con lo demás debajo."),
    MINIMO("Mínimo", "Solo el reloj, enorme."),
    PIXEL("Píxel", "Reloj de cuadraditos, como una consola antigua."),
}

/** Personajes pixel art (originales) que pasean por abajo. */
enum class Mascota(val nombre: String) {
    NINGUNA("Ninguna"),
    GATO("Gato"),
    FANTASMA("Fantasmita"),
    SLIME("Slime"),
    PAJARO("Pajarito"),
    LLAMITA("Llamita"),
    TODAS("Todas"),
}

/** Colores para elegir (sobre fondo negro, que en una pantalla OLED no gasta). */
val COLORES_REPOSO: List<Pair<String, Int>> = listOf(
    "Naranja" to 0xFFF57C00.toInt(),
    "Blanco" to 0xFFFFFFFF.toInt(),
    "Ámbar" to 0xFFFFC107.toInt(),
    "Verde" to 0xFF66BB6A.toInt(),
    "Cian" to 0xFF26C6DA.toInt(),
    "Azul" to 0xFF42A5F5.toInt(),
    "Rosa" to 0xFFEC407A.toInt(),
    "Lila" to 0xFFAB47BC.toInt(),
    "Rojo" to 0xFFE53935.toInt(),
    "Gris" to 0xFF9E9E9E.toInt(),
)

data class AjustesReposo(
    val activo: Boolean = false,
    val diseno: Diseno = Diseno.CLASICO,
    val colorReloj: Int = 0xFFF57C00.toInt(),
    val colorAcento: Int = 0xFFFFFFFF.toInt(),
    val mascota: Mascota = Mascota.GATO,
    val alarma: Boolean = true,
    val calendario: Boolean = true,
    val notificaciones: Boolean = true,
    val ocultarContenido: Boolean = true,
    val modoNoche: Boolean = true,
    val segundos: Boolean = false,
)

/** Opciones en SharedPreferences `reposo` (se leen al instante desde el receptor de la carga). */
object PrefsReposo {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("reposo", Context.MODE_PRIVATE)

    fun leer(c: Context): AjustesReposo {
        val p = p(c)
        val d = AjustesReposo()
        return AjustesReposo(
            activo = p.getBoolean("activo", d.activo),
            diseno = Diseno.entries.firstOrNull { it.name == p.getString("diseno", null) } ?: d.diseno,
            colorReloj = p.getInt("color_reloj", d.colorReloj),
            colorAcento = p.getInt("color_acento", d.colorAcento),
            mascota = Mascota.entries.firstOrNull { it.name == p.getString("mascota", null) } ?: d.mascota,
            alarma = p.getBoolean("alarma", d.alarma),
            calendario = p.getBoolean("calendario", d.calendario),
            notificaciones = p.getBoolean("notificaciones", d.notificaciones),
            ocultarContenido = p.getBoolean("ocultar_contenido", d.ocultarContenido),
            modoNoche = p.getBoolean("modo_noche", d.modoNoche),
            segundos = p.getBoolean("segundos", d.segundos),
        )
    }

    fun guardar(c: Context, a: AjustesReposo) = p(c).edit {
        putBoolean("activo", a.activo)
        putString("diseno", a.diseno.name)
        putInt("color_reloj", a.colorReloj)
        putInt("color_acento", a.colorAcento)
        putString("mascota", a.mascota.name)
        putBoolean("alarma", a.alarma)
        putBoolean("calendario", a.calendario)
        putBoolean("notificaciones", a.notificaciones)
        putBoolean("ocultar_contenido", a.ocultarContenido)
        putBoolean("modo_noche", a.modoNoche)
        putBoolean("segundos", a.segundos)
    }
}
