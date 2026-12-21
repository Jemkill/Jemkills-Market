package com.catapult.seeker.datos

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Opciones de la app (SharedPreferences `ajustes`). */
object Ajustes {

    /** Palabras que suelen ser accesorios o productos que no son el que se busca. */
    val EXCLUIR_DE_SERIE = listOf(
        "funda", "protector", "carcasa", "cable", "soporte", "estuche", "mochila", "skin", "pegatina",
        "reacondicionado", "segunda mano", "usado", "compatible con", "mando", "controller", "amiibo",
        "game key card", "tarjeta regalo",
    )

    /** Cada cuántas horas se revisan los precios. */
    val INTERVALOS = listOf(1, 3, 6, 12, 24, 48)

    data class Valores(
        val intervaloHoras: Int = 6,
        val bajadaMinima: Int = 3,
        /** Tiendas del catálogo ([com.catapult.seeker.buscar.Tiendas]) que el usuario no quiere usar. */
        val tiendasApagadas: Set<String> = emptySet(),
        /** Webs que el usuario añade a mano (se buscan por Bing en todas las categorías). */
        val tiendasExtra: List<String> = emptyList(),
        val excluir: List<String> = EXCLUIR_DE_SERIE,
        val claveGemini: String = "",
        /** Claves de las demás IAs ([com.catapult.seeker.buscar.ServicioIA], por su nombre). */
        val clavesIA: Map<String, String> = emptyMap(),
        /** Tavily: buscador para IAs (1.000 búsquedas gratis al mes). */
        val claveTavily: String = "",
        val tokenTravelpayouts: String = "",
        val usarRyanair: Boolean = true,
        val soloConWifi: Boolean = false,
    )

    private lateinit var prefs: SharedPreferences
    private val _valores = MutableStateFlow(Valores())
    val valores: StateFlow<Valores> = _valores.asStateFlow()
    val actual: Valores get() = _valores.value

    fun iniciar(contexto: Context) {
        if (::prefs.isInitialized) return
        prefs = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        _valores.value = leer()
    }

    private fun leer() = Valores(
        intervaloHoras = prefs.getInt("intervalo", 6),
        bajadaMinima = prefs.getInt("bajada", 3),
        tiendasApagadas = prefs.getString("tiendas_apagadas", "").orEmpty().lineas().toSet(),
        tiendasExtra = prefs.getString("tiendas_extra", "").orEmpty().lineas(),
        excluir = prefs.getString("excluir", null)?.lineas() ?: EXCLUIR_DE_SERIE,
        claveGemini = prefs.getString("gemini", "").orEmpty(),
        clavesIA = prefs.all.filterKeys { it.startsWith("ia_") }
            .mapNotNull { (k, v) -> (v as? String)?.takeIf { it.isNotBlank() }?.let { k.removePrefix("ia_") to it } }.toMap(),
        claveTavily = prefs.getString("tavily", "").orEmpty(),
        tokenTravelpayouts = prefs.getString("travelpayouts", "").orEmpty(),
        usarRyanair = prefs.getBoolean("ryanair", true),
        soloConWifi = prefs.getBoolean("wifi", false),
    )

    fun guardar(v: Valores) {
        prefs.edit()
            .putInt("intervalo", v.intervaloHoras)
            .putInt("bajada", v.bajadaMinima)
            .putString("tiendas_apagadas", v.tiendasApagadas.joinToString("\n"))
            .putString("tiendas_extra", v.tiendasExtra.joinToString("\n"))
            .putString("excluir", v.excluir.joinToString("\n"))
            .putString("gemini", v.claveGemini.trim())
            .putString("tavily", v.claveTavily.trim())
            .apply {
                prefs.all.keys.filter { it.startsWith("ia_") }.forEach { remove(it) }
                v.clavesIA.forEach { (k, c) -> if (c.isNotBlank()) putString("ia_$k", c.trim()) }
            }
            .putString("travelpayouts", v.tokenTravelpayouts.trim())
            .putBoolean("ryanair", v.usarRyanair)
            .putBoolean("wifi", v.soloConWifi)
            .apply()
        _valores.value = leer()
    }

    private fun String.lineas() = split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
}
