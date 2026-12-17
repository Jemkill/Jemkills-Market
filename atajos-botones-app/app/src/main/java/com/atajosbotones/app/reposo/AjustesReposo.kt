package com.atajosbotones.app.reposo

import android.content.Context
import androidx.core.content.edit

/** Las tres pantallas, como las de StandBy en iOS, que se pasan deslizando a un lado. */
enum class PaginaReposo(val nombre: String) { WIDGETS("Widgets"), FOTOS("Fotos"), RELOJ("Reloj") }

/** Estilos de la pantalla del reloj; se cambian deslizando arriba y abajo. */
enum class EstiloReloj(val nombre: String) {
    DIGITAL("Digital"),
    ANALOGICO("Analógico"),
    MUNDIAL("Mundial"),
    SOLAR("Solar"),
    FLOTANTE("Flotante"),
}

/** Widgets de las dos pilas de la pantalla de widgets; cada pila se desliza arriba y abajo. */
enum class WidgetReposo(val nombre: String) {
    RELOJ("Reloj"),
    CALENDARIO("Calendario"),
    FECHA("Fecha"),
    AGENDA("Agenda"),
    TIEMPO("Tiempo"),
    MUSICA("Música"),
    BATERIA("Batería"),
    ALARMA("Alarma"),
}

/** Cuándo se pasa todo a rojo tenue para no deslumbrar, como el modo noche de StandBy. */
enum class ModoNoche(val nombre: String, val explicacion: String) {
    AUTO("Con poca luz", "Cuando la habitación se queda a oscuras (sensor de luz)."),
    HORARIO("De 23 a 7", "Por la noche, aunque haya luz."),
    NUNCA("Nunca", "Siempre con sus colores."),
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
    "Naranja" to 0xFFFF9F0A.toInt(),
    "Rojo" to 0xFFFF453A.toInt(),
    "Rosa" to 0xFFFF375F.toInt(),
    "Lila" to 0xFFBF5AF2.toInt(),
    "Azul" to 0xFF0A84FF.toInt(),
    "Cian" to 0xFF64D2FF.toInt(),
    "Verde" to 0xFF30D158.toInt(),
    "Amarillo" to 0xFFFFD60A.toInt(),
    "Blanco" to 0xFFFFFFFF.toInt(),
)

data class AjustesReposo(
    val activo: Boolean = false,
    val color: Int = COLORES_REPOSO[0].second,
    val noche: ModoNoche = ModoNoche.AUTO,
    val notificaciones: Boolean = true,
    val mascota: Mascota = Mascota.GATO,
    val pilaIzq: List<WidgetReposo> = listOf(WidgetReposo.RELOJ, WidgetReposo.TIEMPO, WidgetReposo.MUSICA, WidgetReposo.BATERIA),
    val pilaDer: List<WidgetReposo> = listOf(WidgetReposo.CALENDARIO, WidgetReposo.AGENDA, WidgetReposo.FECHA, WidgetReposo.ALARMA),
    /** Cada cuánto cambia la foto, en segundos. */
    val cadaFoto: Int = 60,
)

/** Dónde se quedó cada cosa: al volver, StandBy sale como se dejó. */
data class PosicionReposo(
    val pagina: PaginaReposo = PaginaReposo.WIDGETS,
    val izq: Int = 0,
    val der: Int = 0,
    val estilo: EstiloReloj = EstiloReloj.DIGITAL,
    val foto: Int = 0,
)

/** Opciones en SharedPreferences `reposo` (se leen al instante desde el receptor de la carga). */
object PrefsReposo {
    private fun p(c: Context) = c.applicationContext.getSharedPreferences("reposo", Context.MODE_PRIVATE)

    private fun lista(texto: String?, defecto: List<WidgetReposo>): List<WidgetReposo> =
        texto?.split(',')?.mapNotNull { n -> WidgetReposo.entries.firstOrNull { it.name == n } }?.takeIf { it.isNotEmpty() } ?: defecto

    fun leer(c: Context): AjustesReposo {
        val p = p(c)
        val d = AjustesReposo()
        return AjustesReposo(
            activo = p.getBoolean("activo", d.activo),
            color = p.getInt("color", d.color),
            noche = ModoNoche.entries.firstOrNull { it.name == p.getString("noche", null) } ?: d.noche,
            notificaciones = p.getBoolean("notificaciones", d.notificaciones),
            mascota = Mascota.entries.firstOrNull { it.name == p.getString("mascota", null) } ?: d.mascota,
            pilaIzq = lista(p.getString("pila_izq", null), d.pilaIzq),
            pilaDer = lista(p.getString("pila_der", null), d.pilaDer),
            cadaFoto = p.getInt("cada_foto", d.cadaFoto),
        )
    }

    fun guardar(c: Context, a: AjustesReposo) = p(c).edit {
        putBoolean("activo", a.activo)
        putInt("color", a.color)
        putString("noche", a.noche.name)
        putBoolean("notificaciones", a.notificaciones)
        putString("mascota", a.mascota.name)
        putString("pila_izq", a.pilaIzq.joinToString(",") { it.name })
        putString("pila_der", a.pilaDer.joinToString(",") { it.name })
        putInt("cada_foto", a.cadaFoto)
    }

    fun posicion(c: Context): PosicionReposo {
        val p = p(c)
        return PosicionReposo(
            pagina = PaginaReposo.entries.firstOrNull { it.name == p.getString("pagina", null) } ?: PaginaReposo.WIDGETS,
            izq = p.getInt("pos_izq", 0),
            der = p.getInt("pos_der", 0),
            estilo = EstiloReloj.entries.firstOrNull { it.name == p.getString("estilo", null) } ?: EstiloReloj.DIGITAL,
            foto = p.getInt("pos_foto", 0),
        )
    }

    fun guardarPosicion(c: Context, s: PosicionReposo) = p(c).edit {
        putString("pagina", s.pagina.name)
        putInt("pos_izq", s.izq)
        putInt("pos_der", s.der)
        putString("estilo", s.estilo.name)
        putInt("pos_foto", s.foto)
    }

    // --- Fotos: elegidas con el selector del sistema (permiso persistente, sin leer la galería) ---

    fun fotos(c: Context): List<String> = p(c).getString("fotos", null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList()

    fun guardarFotos(c: Context, uris: List<String>) = p(c).edit { putString("fotos", uris.joinToString("\n")) }
}
