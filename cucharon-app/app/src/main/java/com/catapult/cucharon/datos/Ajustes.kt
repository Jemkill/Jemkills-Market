package com.catapult.cucharon.datos

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Cuándo usar las fuentes lentas (audio y texto en pantalla). */
enum class Modo(val texto: String) {
    AUTO("Solo si falta la receta"),
    SIEMPRE("Siempre"),
    NUNCA("Nunca"),
}

/** Con qué se transcribe el audio. */
enum class MotorVoz(val texto: String) {
    GOOGLE("Voz de Google del móvil (más precisa; si no está, Vosk)"),
    VOSK("Vosk (siempre igual, sin depender de Google)"),
}

/** Tamaño de las tarjetas del recetario. Las de cuadrícula van de menor a mayor. */
enum class Tamano(val texto: String, val anchoMinimo: Int) {
    PEQUENA("Pequeñas", 84),
    MEDIANA("Medianas", 116),
    GRANDE("Grandes", 160),
    LISTA("Lista", 0),
}

data class Preferencias(
    val audio: Modo = Modo.AUTO,
    val pantalla: Modo = Modo.AUTO,
    val subtitulos: Boolean = true,
    val comentarios: Boolean = true,
    val web: Boolean = true,
    val traducir: Boolean = true,
    val motorVoz: MotorVoz = MotorVoz.GOOGLE,
    /** Si falta la receta, buscar la misma en internet por su título. */
    val buscarInternet: Boolean = true,
    val tamano: Tamano = Tamano.GRANDE,
)

object Ajustes {
    private lateinit var prefs: SharedPreferences
    private val _valor = MutableStateFlow(Preferencias())
    val valor: StateFlow<Preferencias> = _valor.asStateFlow()

    fun iniciar(contexto: Context) {
        prefs = contexto.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
        _valor.value = Preferencias(
            audio = modo(prefs.getString("audio", null)),
            pantalla = modo(prefs.getString("pantalla", null)),
            subtitulos = prefs.getBoolean("subtitulos", true),
            comentarios = prefs.getBoolean("comentarios", true),
            web = prefs.getBoolean("web", true),
            traducir = prefs.getBoolean("traducir", true),
            motorVoz = MotorVoz.entries.firstOrNull { it.name == prefs.getString("motorVoz", null) } ?: MotorVoz.GOOGLE,
            buscarInternet = prefs.getBoolean("buscarInternet", true),
            tamano = Tamano.entries.firstOrNull { it.name == prefs.getString("tamano", null) } ?: Tamano.GRANDE,
        )
    }

    fun cambiar(nuevo: Preferencias) {
        prefs.edit()
            .putString("audio", nuevo.audio.name)
            .putString("pantalla", nuevo.pantalla.name)
            .putBoolean("subtitulos", nuevo.subtitulos)
            .putBoolean("comentarios", nuevo.comentarios)
            .putBoolean("web", nuevo.web)
            .putBoolean("traducir", nuevo.traducir)
            .putString("motorVoz", nuevo.motorVoz.name)
            .putBoolean("buscarInternet", nuevo.buscarInternet)
            .putString("tamano", nuevo.tamano.name)
            .apply()
        _valor.value = nuevo
    }

    private fun modo(s: String?) = Modo.entries.firstOrNull { it.name == s } ?: Modo.AUTO
}
