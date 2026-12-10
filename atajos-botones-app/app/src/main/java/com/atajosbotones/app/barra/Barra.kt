package com.atajosbotones.app.barra

import android.accessibilityservice.AccessibilityService
import android.content.Context
import androidx.core.content.edit

/**
 * Barra de navegación propia: una franja que el servicio de accesibilidad dibuja encima de la barra
 * del sistema, con botones y pictogramas a elegir. Los botones hacen las acciones globales que
 * Android deja hacer a un servicio de accesibilidad (Atrás, Inicio, Recientes…).
 */
enum class AccionBarra(val nombre: String, val global: Int?) {
    ATRAS("Atrás", AccessibilityService.GLOBAL_ACTION_BACK),
    INICIO("Inicio", AccessibilityService.GLOBAL_ACTION_HOME),
    RECIENTES("Recientes", AccessibilityService.GLOBAL_ACTION_RECENTS),
    NOTIFICACIONES("Notificaciones", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    AJUSTES_RAPIDOS("Ajustes rápidos", AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    CAPTURA("Captura de pantalla", AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    BLOQUEAR("Bloquear pantalla", AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    BUSCADOR("Buscador de Catapult", null),
    VACIO("Hueco (sin acción)", null),
}

/** Juegos de pictogramas dibujados en `Pictogramas`. */
enum class Juego(val nombre: String) {
    CLASICO("Clásico"),
    RELLENO("Relleno"),
    FINO("Líneas finas"),
    BURBUJA("Burbujas"),
    PUNTOS("Puntos"),
    PIXEL("Píxel"),
}

/** Un botón de la barra: qué hace y, si se quiere, un juego de pictogramas distinto al de la barra. */
data class BotonBarra(val accion: AccionBarra, val juego: Juego? = null) {
    fun serializar() = if (juego == null) accion.name else "${accion.name}:${juego.name}"

    companion object {
        fun leer(texto: String): BotonBarra? {
            val partes = texto.split(':')
            val accion = AccionBarra.entries.firstOrNull { it.name == partes[0] } ?: return null
            return BotonBarra(accion, partes.getOrNull(1)?.let { j -> Juego.entries.firstOrNull { it.name == j } })
        }
    }
}

data class AjustesBarra(
    val activa: Boolean = false,
    val juego: Juego = Juego.CLASICO,
    val botones: List<BotonBarra> = PREDETERMINADOS,
    val colorFondo: Int = 0xFF000000.toInt(),
    val colorIcono: Int = 0xFFFFFFFF.toInt(),
    /** 0–100 %. */
    val opacidad: Int = 100,
    /** Alto en dp; 0 = el mismo que la barra del sistema. */
    val altoDp: Int = 0,
    /** Tamaño del pictograma respecto al alto de la barra, en %. */
    val tamano: Int = 55,
    /** Botones juntos en el centro (como Android) en vez de repartidos por todo el ancho. */
    val juntos: Boolean = true,
    /** Con «juntos», parte del ancho que ocupan los botones, en %. */
    val separacion: Int = 70,
    /** Poner cada botón justo encima del botón de la barra del sistema (si se han encontrado). */
    val alinearSistema: Boolean = true,
    /**
     * Centros de los botones de la barra del sistema, en fracciones del ancho de la pantalla. Los mide el
     * servicio (ModuloBarra) y se guardan aparte: `guardar` no los toca.
     */
    val centrosSistema: List<Float> = emptyList(),
    val vibrar: Boolean = true,
    val ocultarHorizontal: Boolean = true,
    val ocultarPantallaCompleta: Boolean = true,
    val ocultarTeclado: Boolean = false,
    /** Como la barra del sistema: con el teclado abierto, la flecha de Atrás apunta hacia abajo. */
    val atrasConTeclado: Boolean = true,
) {
    /** Color de fondo con la opacidad aplicada. */
    val fondoFinal: Int
        get() = (colorFondo and 0x00FFFFFF) or ((opacidad.coerceIn(0, 100) * 255 / 100) shl 24)

    companion object {
        /** Orden de Xiaomi / HyperOS: Recientes a la izquierda y Atrás a la derecha. */
        val PREDETERMINADOS = listOf(AccionBarra.RECIENTES, AccionBarra.INICIO, AccionBarra.ATRAS).map { BotonBarra(it) }
        const val MAX_BOTONES = 7
    }
}

object PrefsBarra {
    const val ARCHIVO = "barra"
    private const val CENTROS = "centros_sistema"

    /** Guarda dónde están los botones de la barra del sistema (solo si ha cambiado). */
    fun guardarCentros(c: Context, centros: List<Float>) {
        val texto = centros.joinToString(",") { "%.4f".format(java.util.Locale.ROOT, it) }
        if (p(c).getString(CENTROS, null) != texto) p(c).edit { putString(CENTROS, texto) }
    }

    fun p(c: Context) = c.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    fun leer(c: Context): AjustesBarra {
        val p = p(c)
        val d = AjustesBarra()
        val botones = p.getString("botones", null)
            ?.split(',')
            ?.mapNotNull { BotonBarra.leer(it) }
            ?.takeIf { it.isNotEmpty() }
        return AjustesBarra(
            activa = p.getBoolean("activa", d.activa),
            juego = Juego.entries.firstOrNull { it.name == p.getString("juego", null) } ?: d.juego,
            botones = botones ?: d.botones,
            colorFondo = p.getInt("color_fondo", d.colorFondo),
            colorIcono = p.getInt("color_icono", d.colorIcono),
            opacidad = p.getInt("opacidad", d.opacidad),
            altoDp = p.getInt("alto", d.altoDp),
            tamano = p.getInt("tamano", d.tamano),
            juntos = p.getBoolean("juntos", d.juntos),
            separacion = p.getInt("separacion", d.separacion),
            alinearSistema = p.getBoolean("alinear_sistema", d.alinearSistema),
            centrosSistema = p.getString(CENTROS, null)
                ?.split(',')
                ?.mapNotNull { it.toFloatOrNull() }
                ?: emptyList(),
            vibrar = p.getBoolean("vibrar", d.vibrar),
            ocultarHorizontal = p.getBoolean("ocultar_horizontal", d.ocultarHorizontal),
            ocultarPantallaCompleta = p.getBoolean("ocultar_completa", d.ocultarPantallaCompleta),
            ocultarTeclado = p.getBoolean("ocultar_teclado", d.ocultarTeclado),
            atrasConTeclado = p.getBoolean("atras_teclado", d.atrasConTeclado),
        )
    }

    fun guardar(c: Context, a: AjustesBarra) = p(c).edit {
        putBoolean("activa", a.activa)
        putString("juego", a.juego.name)
        putString("botones", a.botones.joinToString(",") { it.serializar() })
        putInt("color_fondo", a.colorFondo)
        putInt("color_icono", a.colorIcono)
        putInt("opacidad", a.opacidad)
        putInt("alto", a.altoDp)
        putInt("tamano", a.tamano)
        putBoolean("juntos", a.juntos)
        putInt("separacion", a.separacion)
        putBoolean("alinear_sistema", a.alinearSistema)
        putBoolean("vibrar", a.vibrar)
        putBoolean("ocultar_horizontal", a.ocultarHorizontal)
        putBoolean("ocultar_completa", a.ocultarPantallaCompleta)
        putBoolean("ocultar_teclado", a.ocultarTeclado)
        putBoolean("atras_teclado", a.atrasConTeclado)
    }
}
