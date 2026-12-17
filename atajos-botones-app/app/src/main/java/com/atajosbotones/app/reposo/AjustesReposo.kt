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

/**
 * Cada cosa que se pinta y su color. [principal]: si no se ha cambiado, sigue al color principal; si no, usa
 * [defecto].
 */
enum class ColorReposo(val nombre: String, val grupo: String, val defecto: Int, val principal: Boolean = false) {
    FONDO("Fondo", "General", 0xFF000000.toInt()),
    TEXTO("Textos", "General", 0xFFFFFFFF.toInt()),
    SECUNDARIO("Textos secundarios", "General", 0xFF8E8E93.toInt()),
    TITULOS("Títulos", "General", 0, principal = true),
    PUNTOS("Puntos de las páginas", "General", 0xFFFFFFFF.toInt()),

    DIGITAL("Cifras del digital", "Reloj", 0, principal = true),
    DIGITAL_ARRIBA("Fecha y alarma del digital", "Reloj", 0, principal = true),
    FLOTANTE("Cifras flotantes (base)", "Reloj", 0, principal = true),
    FLOTANTE_PUNTOS("Dos puntos del flotante", "Reloj", 0xFFFFFFFF.toInt()),
    SOLAR("Hora del solar", "Reloj", 0xFFFFFFFF.toInt()),
    SOL("Sol", "Reloj", 0xFFFFF4D6.toInt()),
    LUNA("Luna", "Reloj", 0xFFE8ECF5.toInt()),
    MUNDIAL("Hora del mundial", "Reloj", 0xFFFFFFFF.toInt()),

    ESFERA("Esfera", "Relojes de agujas", 0xFF1C1C1E.toInt()),
    NUMEROS("Números y marcas", "Relojes de agujas", 0xFFFFFFFF.toInt()),
    MARCAS_FINAS("Marcas de los minutos", "Relojes de agujas", 0xFF8E8E93.toInt()),
    AGUJAS("Horario y minutero", "Relojes de agujas", 0xFFFFFFFF.toInt()),
    SEGUNDERO("Segundero", "Relojes de agujas", 0, principal = true),

    HOY("Círculo de hoy", "Widgets", 0, principal = true),
    NUMERO_HOY("Número de hoy", "Widgets", 0xFFFFFFFF.toInt()),
    FINDE("Fines de semana", "Widgets", 0xFF8E8E93.toInt()),
    FECHA_GRANDE("Número grande de la fecha", "Widgets", 0xFFFFFFFF.toInt()),
    TEMPERATURA("Temperatura", "Widgets", 0xFFFFFFFF.toInt()),
    ALARMA("Hora de la alarma", "Widgets", 0xFFFFFFFF.toInt()),
    BATERIA("Anillo de la batería", "Widgets", 0xFF30D158.toInt()),
    BATERIA_BAJA("Batería baja", "Widgets", 0xFFFF453A.toInt()),
    RAYO("Rayo de carga", "Widgets", 0, principal = false),
    PISTA("Fondo del anillo y la carátula", "Widgets", 0xFF2C2C2E.toInt()),
    CONTROLES("Botones de la música", "Widgets", 0xFFFFFFFF.toInt()),

    FOTOS_HORA("Hora sobre las fotos", "Fotos", 0xFFFFFFFF.toInt()),
    AVISO_FONDO("Fondo de las notificaciones", "Notificaciones", 0xF0000000.toInt()),
    AVISO_APP("Nombre de la app", "Notificaciones", 0xFFFFFFFF.toInt()),
}

data class AjustesReposo(
    val activo: Boolean = false,
    val color: Int = COLORES_REPOSO[0].second,
    /** Colores del fondo de pantalla, como el resto de Catapult (Android 12+). */
    val materialYou: Boolean = android.os.Build.VERSION.SDK_INT >= 31,
    /** Los de Material You ya leídos del sistema (no se guardan). */
    val you: Map<ColorReposo, Int> = emptyMap(),
    /** Los colores cambiados a mano; lo demás sigue al principal o a su color de serie. */
    val colores: Map<ColorReposo, Int> = emptyMap(),
    val noche: ModoNoche = ModoNoche.AUTO,
    val notificaciones: Boolean = true,
    val mascota: Mascota = Mascota.GATO,
    val pilaIzq: List<WidgetReposo> = listOf(WidgetReposo.RELOJ, WidgetReposo.TIEMPO, WidgetReposo.MUSICA, WidgetReposo.BATERIA),
    val pilaDer: List<WidgetReposo> = listOf(WidgetReposo.CALENDARIO, WidgetReposo.AGENDA, WidgetReposo.FECHA, WidgetReposo.ALARMA),
    /** Cada cuánto cambia la foto, en segundos. */
    val cadaFoto: Int = 60,
) {
    fun col(k: ColorReposo): Int = colores[k] ?: you[k] ?: when {
        k.principal -> you[ColorReposo.TITULOS] ?: color
        // El rayo, del color del anillo de la batería.
        k == ColorReposo.RAYO -> col(ColorReposo.BATERIA)
        else -> k.defecto
    }
}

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
        return conYou(c, AjustesReposo(
            activo = p.getBoolean("activo", d.activo),
            color = p.getInt("color", d.color),
            noche = ModoNoche.entries.firstOrNull { it.name == p.getString("noche", null) } ?: d.noche,
            materialYou = p.getBoolean("material_you", d.materialYou),
            colores = ColorReposo.entries.mapNotNull { k -> if (p.contains("c_" + k.name)) k to p.getInt("c_" + k.name, 0) else null }.toMap(),
            notificaciones = p.getBoolean("notificaciones", d.notificaciones),
            mascota = Mascota.entries.firstOrNull { it.name == p.getString("mascota", null) } ?: d.mascota,
            pilaIzq = lista(p.getString("pila_izq", null), d.pilaIzq),
            pilaDer = lista(p.getString("pila_der", null), d.pilaDer),
            cadaFoto = p.getInt("cada_foto", d.cadaFoto),
        ))
    }

    /** Con Material You, el principal (cifras, segundero, títulos, hoy), la esfera y los fondos salen del sistema. */
    private fun conYou(c: Context, a: AjustesReposo): AjustesReposo {
        if (!a.materialYou || android.os.Build.VERSION.SDK_INT < 31) return a
        fun s(id: Int) = c.getColor(id)
        return a.copy(
            you = mapOf(
                ColorReposo.TITULOS to s(android.R.color.system_accent1_200),
                ColorReposo.ESFERA to s(android.R.color.system_neutral2_900),
                ColorReposo.PISTA to s(android.R.color.system_neutral2_800),
                ColorReposo.MARCAS_FINAS to s(android.R.color.system_neutral2_400),
                ColorReposo.SECUNDARIO to s(android.R.color.system_neutral2_300),
                ColorReposo.BATERIA to s(android.R.color.system_accent2_200),
                ColorReposo.FLOTANTE_PUNTOS to s(android.R.color.system_accent1_50),
            ),
        )
    }

    fun guardar(c: Context, a: AjustesReposo) = p(c).edit {
        putBoolean("activo", a.activo)
        putInt("color", a.color)
        putBoolean("material_you", a.materialYou)
        putString("noche", a.noche.name)
        ColorReposo.entries.forEach { k -> a.colores[k]?.let { putInt("c_" + k.name, it) } ?: remove("c_" + k.name) }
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
