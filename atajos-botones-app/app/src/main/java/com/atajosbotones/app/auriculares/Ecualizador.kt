package com.atajosbotones.app.auriculares

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.audiofx.AudioEffect
import android.media.audiofx.DynamicsProcessing
import androidx.core.content.ContextCompat
import kotlin.math.sqrt

/**
 * Ecualizador de 10 bandas con DynamicsProcessing (Android 9+), solo mientras están conectados los AirPods.
 *
 * Se engancha a la sesión global (0), que en muchos móviles afecta a todo lo que suena, y además a las
 * sesiones que anuncian los reproductores (Spotify, YouTube Music… emiten OPEN_AUDIO_EFFECT_CONTROL_SESSION).
 * Si HyperOS no deja usar la sesión global, solo funcionará en esas apps.
 */
object Ecualizador {
    val FRECUENCIAS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f)
    val ETIQUETAS = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    const val MAX_DB = 12f

    val PLANO = List(10) { 0f }

    val PREAJUSTES: List<Pair<String, List<Float>>> = listOf(
        "Plano" to PLANO,
        "Graves" to listOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Menos graves" to listOf(-5f, -4f, -3f, -1f, 0f, 0f, 0f, 0f, 0f, 0f),
        "Agudos" to listOf(0f, 0f, 0f, 0f, 0f, 1f, 2f, 4f, 5f, 6f),
        "Voz" to listOf(-3f, -2f, -1f, 0f, 2f, 4f, 4f, 2f, 0f, -1f),
        "Sonoridad" to listOf(5f, 4f, 2f, 0f, -1f, -1f, 0f, 2f, 4f, 5f),
        "Rock" to listOf(4f, 3f, 1f, -1f, -2f, 0f, 2f, 3f, 4f, 4f),
        "Electrónica" to listOf(5f, 4f, 1f, 0f, -2f, 1f, 0f, 1f, 4f, 5f),
        "Acústica" to listOf(3f, 2f, 1f, 1f, 2f, 2f, 3f, 3f, 2f, 1f),
        "Noche" to listOf(-2f, -1f, 0f, 1f, 2f, 2f, 1f, 0f, -2f, -4f),
    )

    private val efectos = mutableMapOf<Int, DynamicsProcessing>()
    private val sesionesAbiertas = mutableSetOf<Int>()
    private var receptor: BroadcastReceiver? = null

    @Volatile
    var globalFunciona: Boolean? = null
        private set

    fun iniciar(contexto: Context) {
        if (receptor != null) return
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val sesion = i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR)
                if (sesion <= 0) return
                synchronized(this@Ecualizador) {
                    when (i.action) {
                        AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> sesionesAbiertas += sesion
                        AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                            sesionesAbiertas -= sesion
                            efectos.remove(sesion)?.let { runCatching { it.release() } }
                        }
                    }
                }
                aplicar(c)
            }
        }
        val filtro = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        // Lo envían otras apps (los reproductores): tiene que ser exportado.
        ContextCompat.registerReceiver(contexto.applicationContext, r, filtro, ContextCompat.RECEIVER_EXPORTED)
        receptor = r
    }

    /** Pone o quita el ecualizador según las opciones y si los AirPods están conectados. */
    @Synchronized
    fun aplicar(contexto: Context) {
        val a = PrefsAuriculares.leer(contexto)
        if (!a.ecualizador || !Auriculares.conectados(contexto)) {
            liberarTodo()
            return
        }
        val sesiones = sesionesAbiertas + 0
        // Fuera las que ya no hacen falta.
        (efectos.keys - sesiones).toList().forEach { efectos.remove(it)?.let { e -> runCatching { e.release() } } }
        sesiones.forEach { s ->
            val e = efectos[s] ?: crear(s)?.also { efectos[s] = it }
            if (s == 0) globalFunciona = e != null
            e?.let { ponerGanancias(it, a.ganancias) }
        }
    }

    @Synchronized
    fun liberarTodo() {
        efectos.values.forEach { runCatching { it.release() } }
        efectos.clear()
    }

    private fun crear(sesion: Int): DynamicsProcessing? = try {
        val cfg = DynamicsProcessing.Config.Builder(
            DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
            2,
            true, FRECUENCIAS.size,
            false, 0,
            false, 0,
            false,
        ).build()
        DynamicsProcessing(1000, sesion, cfg).also { it.enabled = true }
    } catch (_: Throwable) {
        null
    }

    private fun ponerGanancias(e: DynamicsProcessing, ganancias: List<Float>) {
        try {
            FRECUENCIAS.forEachIndexed { i, f ->
                // Cada banda llega hasta la media geométrica con la siguiente.
                val corte = if (i < FRECUENCIAS.size - 1) sqrt(f * FRECUENCIAS[i + 1]) else 20_000f
                val g = ganancias.getOrElse(i) { 0f }.coerceIn(-MAX_DB, MAX_DB)
                e.setPreEqBandAllChannelsTo(i, DynamicsProcessing.EqBand(true, corte, g))
            }
            // Se baja la entrada lo que más sube una banda, para que no sature.
            e.setInputGainAllChannelsTo(-(ganancias.maxOrNull() ?: 0f).coerceAtLeast(0f))
        } catch (_: Throwable) {
        }
    }
}
