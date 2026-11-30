package com.atajosbotones.app.datos

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import org.json.JSONArray
import org.json.JSONObject

/** Botones físicos que la app puede leer. El de encendido no lo entrega Android a ninguna app. */
enum class Tecla(val codigo: Char, val simbolo: String, val nombre: String, val keyCode: Int) {
    ARRIBA('U', "▲", "Volumen +", KeyEvent.KEYCODE_VOLUME_UP),
    ABAJO('D', "▼", "Volumen −", KeyEvent.KEYCODE_VOLUME_DOWN);

    companion object {
        fun deCodigo(c: Char) = entries.firstOrNull { it.codigo == c }
        fun deKeyCode(k: Int) = entries.firstOrNull { it.keyCode == k }
    }
}

/** Combinación de botones que dispara un atajo. */
sealed interface Disparador {
    val clave: String
    val descripcion: String
    val teclas: Set<Tecla>

    /** Pulsaciones cortas seguidas: doble, triple o una secuencia como ▲ ▼ ▲. */
    data class Secuencia(val pasos: List<Tecla>) : Disparador {
        override val clave get() = "SEC:" + pasos.joinToString("") { it.codigo.toString() }
        override val teclas get() = pasos.toSet()
        override val descripcion: String
            get() {
                val iguales = pasos.isNotEmpty() && pasos.all { it == pasos[0] }
                return when {
                    iguales && pasos.size == 2 -> "Doble pulsación de ${pasos[0].nombre}"
                    iguales && pasos.size == 3 -> "Triple pulsación de ${pasos[0].nombre}"
                    else -> "Secuencia " + pasos.joinToString(" ") { it.simbolo }
                }
            }
    }

    /** Mantener pulsado un botón. */
    data class Larga(val tecla: Tecla) : Disparador {
        override val clave get() = "LARGA:${tecla.codigo}"
        override val teclas get() = setOf(tecla)
        override val descripcion get() = "Mantener ${tecla.nombre}"
    }

    /** Volumen + y volumen − pulsados a la vez. */
    data object Ambas : Disparador {
        override val clave = "AMBAS"
        override val teclas = setOf(Tecla.ARRIBA, Tecla.ABAJO)
        override val descripcion = "Volumen + y − a la vez"
    }

    companion object {
        const val MIN_SECUENCIA = 2
        const val MAX_SECUENCIA = 6

        fun desde(clave: String?): Disparador? = when {
            clave == null -> null
            clave == Ambas.clave -> Ambas
            clave.startsWith("LARGA:") -> clave.getOrNull(6)?.let(Tecla::deCodigo)?.let(::Larga)
            clave.startsWith("SEC:") -> {
                val pasos = clave.removePrefix("SEC:").map { Tecla.deCodigo(it) }
                if (pasos.size >= MIN_SECUENCIA && pasos.none { it == null }) Secuencia(pasos.filterNotNull()) else null
            }
            else -> null
        }
    }
}

enum class Modo(val texto: String) {
    ALTERNAR("Alternar"),
    ENCENDER("Encender"),
    APAGAR("Apagar"),
}

enum class ModoSonido(val texto: String) {
    NORMAL("Sonido"),
    VIBRACION("Vibración"),
    SILENCIO("Silencio"),
    CICLO("Cambiar: sonido → vibración → silencio"),
}

enum class AccionMultimedia(val texto: String, val keyCode: Int) {
    PLAY_PAUSA("Reproducir / pausar", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE),
    SIGUIENTE("Siguiente pista", KeyEvent.KEYCODE_MEDIA_NEXT),
    ANTERIOR("Pista anterior", KeyEvent.KEYCODE_MEDIA_PREVIOUS),
}

enum class AccionSistema(val texto: String, val global: Int) {
    BLOQUEAR("Bloquear la pantalla", AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN),
    CAPTURA("Captura de pantalla", AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT),
    NOTIFICACIONES("Abrir notificaciones", AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS),
    AJUSTES_RAPIDOS("Abrir Ajustes rápidos", AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS),
    RECIENTES("Apps recientes", AccessibilityService.GLOBAL_ACTION_RECENTS),
    INICIO("Ir a la pantalla de inicio", AccessibilityService.GLOBAL_ACTION_HOME),
    ATRAS("Atrás", AccessibilityService.GLOBAL_ACTION_BACK),
}

/** Un paso de una rutina. Un atajo es una lista de pasos que se ejecutan en orden. */
sealed interface Paso {
    val descripcion: String

    /** Abre una pantalla: si el móvil está bloqueado, conviene pedir el desbloqueo antes. */
    val abrePantalla: Boolean get() = false

    data class AbrirApp(val paquete: String, val etiqueta: String) : Paso {
        override val descripcion get() = "Abrir $etiqueta"
        override val abrePantalla get() = true
    }

    data class AbrirEnlace(val uri: String) : Paso {
        override val descripcion get() = "Abrir enlace $uri"
        override val abrePantalla get() = true
    }

    data class AccesoDirecto(val intentUri: String, val etiqueta: String) : Paso {
        override val descripcion get() = "Acceso directo: $etiqueta"
        override val abrePantalla get() = true
    }

    data class Linterna(val modo: Modo) : Paso {
        override val descripcion get() = "Linterna: ${modo.texto.lowercase()}"
    }

    data class NoMolestar(val modo: Modo) : Paso {
        override val descripcion get() = "No molestar: ${modo.texto.lowercase()}"
    }

    data class Sonido(val modo: ModoSonido) : Paso {
        override val descripcion get() = "Modo de sonido: ${modo.texto.lowercase()}"
    }

    data class Multimedia(val accion: AccionMultimedia) : Paso {
        override val descripcion get() = "Multimedia: ${accion.texto.lowercase()}"
    }

    data class Sistema(val accion: AccionSistema) : Paso {
        override val descripcion get() = accion.texto
    }

    data class Esperar(val ms: Long) : Paso {
        override val descripcion get() = "Esperar ${formatearSegundos(ms)}"
    }

    data class Vibrar(val ms: Long) : Paso {
        override val descripcion get() = if (ms <= 100) "Vibrar (corto)" else "Vibrar (largo)"
    }
}

fun formatearSegundos(ms: Long): String {
    val s = ms / 1000.0
    return if (s == s.toLong().toDouble()) "${s.toLong()} s" else "${"%.1f".format(s).replace('.', ',')} s"
}

/** Un atajo completo tal y como lo usa la app. */
data class Mapeo(
    val id: Long = 0,
    val nombre: String = "",
    val activo: Boolean = true,
    val disparador: Disparador? = null,
    val pasos: List<Paso> = emptyList(),
    val pedirDesbloqueo: Boolean = true,
    val vibrar: Boolean = true,
    val creado: Long = System.currentTimeMillis(),
) {
    val abrePantalla get() = pasos.any { it.abrePantalla }
}

/** Guarda los pasos como JSON dentro de la base de datos. */
object CodecPasos {
    fun aJson(pasos: List<Paso>): String {
        val array = JSONArray()
        pasos.forEach { p ->
            val o = JSONObject()
            when (p) {
                is Paso.AbrirApp -> o.put("tipo", "app").put("paquete", p.paquete).put("etiqueta", p.etiqueta)
                is Paso.AbrirEnlace -> o.put("tipo", "enlace").put("uri", p.uri)
                is Paso.AccesoDirecto -> o.put("tipo", "acceso").put("intent", p.intentUri).put("etiqueta", p.etiqueta)
                is Paso.Linterna -> o.put("tipo", "linterna").put("modo", p.modo.name)
                is Paso.NoMolestar -> o.put("tipo", "dnd").put("modo", p.modo.name)
                is Paso.Sonido -> o.put("tipo", "sonido").put("modo", p.modo.name)
                is Paso.Multimedia -> o.put("tipo", "multimedia").put("accion", p.accion.name)
                is Paso.Sistema -> o.put("tipo", "sistema").put("accion", p.accion.name)
                is Paso.Esperar -> o.put("tipo", "esperar").put("ms", p.ms)
                is Paso.Vibrar -> o.put("tipo", "vibrar").put("ms", p.ms)
            }
            array.put(o)
        }
        return array.toString()
    }

    fun deJson(json: String): List<Paso> = try {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { i -> leer(array.getJSONObject(i)) }
    } catch (_: Exception) {
        emptyList()
    }

    private fun leer(o: JSONObject): Paso? = try {
        when (o.getString("tipo")) {
            "app" -> Paso.AbrirApp(o.getString("paquete"), o.optString("etiqueta", o.getString("paquete")))
            "enlace" -> Paso.AbrirEnlace(o.getString("uri"))
            "acceso" -> Paso.AccesoDirecto(o.getString("intent"), o.optString("etiqueta", "Acceso directo"))
            "linterna" -> Paso.Linterna(Modo.valueOf(o.getString("modo")))
            "dnd" -> Paso.NoMolestar(Modo.valueOf(o.getString("modo")))
            "sonido" -> Paso.Sonido(ModoSonido.valueOf(o.getString("modo")))
            "multimedia" -> Paso.Multimedia(AccionMultimedia.valueOf(o.getString("accion")))
            "sistema" -> Paso.Sistema(AccionSistema.valueOf(o.getString("accion")))
            "esperar" -> Paso.Esperar(o.getLong("ms"))
            "vibrar" -> Paso.Vibrar(o.getLong("ms"))
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}
