package com.catapult.seeker.buscar

import android.content.Context
import android.content.SharedPreferences
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Lo que le queda a cada IA. Exacto cuando el servicio lo dice (Groq y Cerebras en las cabeceras, OpenRouter
 * con su consulta de la clave); si no (Gemini, Mistral), Seeker cuenta sus propias peticiones del día y
 * aprende el límite la primera vez que se agota. Una IA agotada no se vuelve a llamar hasta que se renueva.
 */
object Cupo {
    /** Cupos que se miden; GEMINI es la búsqueda de Google, aparte de leer sin buscar. */
    enum class Clave(val nombre: String, val mensual: Boolean = false) {
        GEMINI("Gemini · búsquedas de Google"), MISTRAL("Mistral · búsquedas web"),
        GROQ("Groq"), CEREBRAS("Cerebras"), OPENROUTER("OpenRouter · modelos gratis"),
        TAVILY("Tavily · búsquedas del mes", mensual = true),
    }

    data class Estado(
        val usadas: Int,
        /** Lo que queda y el total, si se sabe. */
        val quedan: Int?,
        val limite: Int?,
        val exacto: Boolean,
        /** Agotada hasta esta hora (ms), o 0. */
        val agotadaHasta: Long,
    ) {
        val agotada get() = agotadaHasta > System.currentTimeMillis()
        /** De 0 a 1, o null si aún no se sabe el límite. */
        val fraccion: Float? get() = when {
            agotada -> 0f
            quedan != null && limite != null && limite > 0 -> quedan.toFloat() / limite
            else -> null
        }
    }

    private lateinit var prefs: SharedPreferences
    private val pacifico = ZoneId.of("America/Los_Angeles")

    fun iniciar(contexto: Context) {
        if (!::prefs.isInitialized) prefs = contexto.getSharedPreferences("cupo", Context.MODE_PRIVATE)
    }

    private val listo get() = ::prefs.isInitialized

    /** Día del cupo: Gemini se renueva a medianoche de California, el resto a medianoche UTC; Tavily por meses. */
    private fun periodo(c: Clave): String = when {
        c.mensual -> LocalDate.now().withDayOfMonth(1).toString()
        c == Clave.GEMINI -> ZonedDateTime.now(pacifico).toLocalDate().toString()
        else -> LocalDate.now(ZoneId.of("UTC")).toString()
    }

    private fun proximaRenovacion(c: Clave): Long = when {
        c.mensual -> LocalDate.now().withDayOfMonth(1).plusMonths(1).atStartOfDay(ZoneId.systemDefault())
        c == Clave.GEMINI -> ZonedDateTime.now(pacifico).toLocalDate().plusDays(1).atStartOfDay(pacifico)
        else -> LocalDate.now(ZoneId.of("UTC")).plusDays(1).atStartOfDay(ZoneId.of("UTC"))
    }.toInstant().toEpochMilli()

    /** Pone a cero el contador si ha cambiado el día (o el mes). */
    private fun alDia(c: Clave) {
        val p = periodo(c)
        if (prefs.getString("p_$c", null) != p) {
            prefs.edit().putString("p_$c", p).putInt("u_$c", 0).remove("q_$c").apply()
        }
    }

    fun estado(c: Clave): Estado {
        if (!listo) return Estado(0, null, null, false, 0)
        alDia(c)
        val usadas = prefs.getInt("u_$c", 0)
        val exacto = prefs.contains("q_$c")
        val limite = if (exacto) prefs.getInt("l_$c", 0) else prefs.getInt("aprendido_$c", 0).takeIf { it > 0 } ?: LIMITE_CONOCIDO[c]
        val quedan = if (exacto) prefs.getInt("q_$c", 0) else limite?.let { (it - usadas).coerceAtLeast(0) }
        return Estado(usadas, quedan, limite, exacto, prefs.getLong("a_$c", 0))
    }

    /** Límites gratis publicados, para cuando el servicio no dice lo que queda. */
    private val LIMITE_CONOCIDO = mapOf(Clave.TAVILY to 1000, Clave.OPENROUTER to 50)

    fun disponible(c: Clave): Boolean = !listo || !estado(c).agotada

    fun usada(c: Clave) {
        if (!listo) return
        alDia(c)
        prefs.edit().putInt("u_$c", prefs.getInt("u_$c", 0) + 1).remove("a_$c").apply()
    }

    /** Lo que dice el propio servicio. */
    fun exacto(c: Clave, quedan: Int, limite: Int) {
        if (!listo || limite <= 0) return
        alDia(c)
        prefs.edit().putInt("q_$c", quedan).putInt("l_$c", limite).apply()
    }

    /**
     * Se ha quedado sin cupo. [hasta] = cuándo vuelve, si se sabe; si no, a la renovación del día (o una hora,
     * para los límites por rato como las búsquedas web de Mistral). Se aprende el límite: lo usado hasta ahora.
     */
    fun agotada(c: Clave, hasta: Long? = null, porRato: Boolean = false) {
        if (!listo) return
        alDia(c)
        val cuando = hasta ?: if (porRato) System.currentTimeMillis() + 60 * 60_000L else proximaRenovacion(c)
        val e = prefs.edit().putLong("a_$c", cuando)
        val usadas = prefs.getInt("u_$c", 0)
        if (!porRato && usadas > 0) e.putInt("aprendido_$c", usadas)
        if (prefs.contains("q_$c")) e.putInt("q_$c", 0)
        e.apply()
    }

    /** Cabeceras «x-ratelimit-*» de Groq y Cerebras: peticiones del día que quedan. */
    fun deCabeceras(c: Clave, cabecera: (String) -> String?) {
        val quedan = (cabecera("x-ratelimit-remaining-requests-day") ?: cabecera("x-ratelimit-remaining-requests"))?.toIntOrNull()
        val limite = (cabecera("x-ratelimit-limit-requests-day") ?: cabecera("x-ratelimit-limit-requests"))?.toIntOrNull()
        if (quedan != null && limite != null) exacto(c, quedan, limite)
    }

    fun deServicio(s: ServicioIA): Clave = when (s) {
        ServicioIA.GEMINI -> Clave.GEMINI
        ServicioIA.MISTRAL -> Clave.MISTRAL
        ServicioIA.GROQ -> Clave.GROQ
        ServicioIA.CEREBRAS -> Clave.CEREBRAS
        ServicioIA.OPENROUTER -> Clave.OPENROUTER
    }
}
