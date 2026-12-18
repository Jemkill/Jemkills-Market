package com.atajosbotones.app.datos

import org.json.JSONArray
import org.json.JSONObject

/** «Cuándo» se ejecuta una rutina automática (como las Automatizaciones de Atajos de iOS). */
sealed interface DisparadorRutina {
    val descripcion: String

    data class Zona(
        val nombre: String,
        val latitud: Double,
        val longitud: Double,
        val radio: Int,
        val entrar: Boolean,
    ) : DisparadorRutina {
        override val descripcion get() = if (entrar) "Al llegar a $nombre" else "Al salir de $nombre"
        val tieneUbicacion get() = !(latitud == 0.0 && longitud == 0.0)
    }

    /** ssid null = cualquier red. */
    data class Wifi(val ssid: String?, val conectar: Boolean) : DisparadorRutina {
        override val descripcion: String
            get() {
                val red = when (ssid) {
                    null -> "cualquier Wi-Fi"
                    PENDIENTE -> "tu Wi-Fi (falta elegirlo)"
                    else -> "el Wi-Fi «$ssid»"
                }
                return if (conectar) "Al conectarse a $red" else "Al desconectarse de $red"
            }
    }

    /** direccion null = cualquier dispositivo. */
    data class Bluetooth(val direccion: String?, val nombre: String, val conectar: Boolean) : DisparadorRutina {
        override val descripcion: String
            get() {
                val disp = when (direccion) {
                    null -> "cualquier Bluetooth"
                    PENDIENTE -> "tu dispositivo Bluetooth (falta elegirlo)"
                    else -> "«$nombre»"
                }
                return if (conectar) "Al conectar $disp" else "Al desconectar $disp"
            }
    }

    /** minuto = minutos desde las 00:00. */
    data class Horario(val minuto: Int, val dias: Set<Int>) : DisparadorRutina {
        override val descripcion get() = "A las ${hhmm(minuto)}, ${textoDias(dias)}"
    }

    data class Cargador(val conectar: Boolean) : DisparadorRutina {
        override val descripcion get() = if (conectar) "Al enchufar el cargador" else "Al desenchufar el cargador"
    }

    data class BateriaBaja(val nivel: Int) : DisparadorRutina {
        override val descripcion get() = "Cuando la batería baje del $nivel %"
    }

    /** [bateriaMax] > 0: solo si la batería está por debajo de ese %. */
    data class App(val paquete: String, val etiqueta: String, val abrir: Boolean, val bateriaMax: Int = 0) : DisparadorRutina {
        override val descripcion get() = (if (abrir) "Al abrir $etiqueta" else "Al salir de $etiqueta") +
            if (bateriaMax > 0) " con la batería por debajo del $bateriaMax %" else ""
    }

    /** Auriculares con cable, USB o Bluetooth. */
    data class Auriculares(val conectar: Boolean) : DisparadorRutina {
        override val descripcion get() = if (conectar) "Al ponerte los auriculares" else "Al quitarte los auriculares"
    }

    /** Al llegar una notificación de una app; con [contiene], solo si el título o el texto lo dicen. */
    data class Notificacion(val paquete: String, val etiqueta: String, val contiene: String = "") : DisparadorRutina {
        override val descripcion get() = "Al llegar una notificación de $etiqueta" +
            if (contiene.isNotBlank()) " que diga «$contiene»" else ""
    }
}

/** Qué le falta para poder ejecutarse (p. ej. una rutina importada sin la ubicación de «Casa»). */
val DisparadorRutina.queFalta: String?
    get() = when (this) {
        is DisparadorRutina.Zona -> if (!tieneUbicacion) "Elige dónde está «$nombre»." else null
        is DisparadorRutina.Wifi -> if (ssid == PENDIENTE) "Elige tu Wi-Fi." else null
        is DisparadorRutina.Bluetooth -> if (direccion == PENDIENTE) "Elige tu dispositivo Bluetooth." else null
        else -> null
    }

data class Rutina(
    val id: Long = 0,
    val nombre: String = "",
    val activa: Boolean = true,
    val disparador: DisparadorRutina? = null,
    val pasos: List<Paso> = emptyList(),
    /** Como «Preguntar antes de ejecutar» de iOS: muestra un aviso con el botón «Ejecutar». */
    val preguntar: Boolean = false,
    /** Muestra un aviso discreto cuando se ejecuta. */
    val notificar: Boolean = false,
    val creado: Long = System.currentTimeMillis(),
)

object CodecDisparadorRutina {
    fun aJson(d: DisparadorRutina?): String? {
        val o = when (d) {
            null -> return null
            is DisparadorRutina.Zona -> JSONObject().put("tipo", "zona").put("nombre", d.nombre)
                .put("lat", d.latitud).put("lon", d.longitud).put("radio", d.radio).put("entrar", d.entrar)
            is DisparadorRutina.Wifi -> JSONObject().put("tipo", "wifi").put("ssid", d.ssid ?: "").put("conectar", d.conectar)
            is DisparadorRutina.Bluetooth -> JSONObject().put("tipo", "bt").put("dir", d.direccion ?: "")
                .put("nombre", d.nombre).put("conectar", d.conectar)
            is DisparadorRutina.Horario -> JSONObject().put("tipo", "hora").put("minuto", d.minuto)
                .put("dias", JSONArray(d.dias.sorted()))
            is DisparadorRutina.Cargador -> JSONObject().put("tipo", "cargador").put("conectar", d.conectar)
            is DisparadorRutina.BateriaBaja -> JSONObject().put("tipo", "bateria").put("nivel", d.nivel)
            is DisparadorRutina.Auriculares -> JSONObject().put("tipo", "auriculares").put("conectar", d.conectar)
            is DisparadorRutina.Notificacion -> JSONObject().put("tipo", "notif").put("paquete", d.paquete)
                .put("etiqueta", d.etiqueta).put("contiene", d.contiene)
            is DisparadorRutina.App -> JSONObject().put("tipo", "app").put("bateria", d.bateriaMax).put("paquete", d.paquete)
                .put("etiqueta", d.etiqueta).put("abrir", d.abrir)
        }
        return o.toString()
    }

    fun deJson(texto: String?): DisparadorRutina? {
        if (texto.isNullOrBlank()) return null
        return try {
            val o = JSONObject(texto)
            when (o.getString("tipo")) {
                "zona" -> DisparadorRutina.Zona(
                    o.getString("nombre"),
                    o.getDouble("lat"),
                    o.getDouble("lon"),
                    o.getInt("radio"),
                    o.getBoolean("entrar"),
                )
                "wifi" -> DisparadorRutina.Wifi(o.optString("ssid").takeIf { it.isNotBlank() }, o.getBoolean("conectar"))
                "bt" -> DisparadorRutina.Bluetooth(
                    o.optString("dir").takeIf { it.isNotBlank() },
                    o.optString("nombre", "Bluetooth"),
                    o.getBoolean("conectar"),
                )
                "hora" -> {
                    val a = o.getJSONArray("dias")
                    DisparadorRutina.Horario(o.getInt("minuto"), (0 until a.length()).map { a.getInt(it) }.toSet())
                }
                "cargador" -> DisparadorRutina.Cargador(o.getBoolean("conectar"))
                "bateria" -> DisparadorRutina.BateriaBaja(o.getInt("nivel"))
                "app" -> DisparadorRutina.App(o.getString("paquete"), o.optString("etiqueta"), o.getBoolean("abrir"), o.optInt("bateria", 0))
                "auriculares" -> DisparadorRutina.Auriculares(o.getBoolean("conectar"))
                "notif" -> DisparadorRutina.Notificacion(o.getString("paquete"), o.optString("etiqueta"), o.optString("contiene"))
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }
}

/** Ideas para empezar, como la galería de Atajos de iOS. */
object Plantillas {
    private const val PANEL_WIFI = "intent:#Intent;action=android.settings.panel.action.WIFI;end"

    val rutinas: List<Rutina> = listOf(
        Rutina(
            nombre = "Llego a casa",
            disparador = DisparadorRutina.Zona("Casa", 0.0, 0.0, 150, entrar = true),
            pasos = listOf(
                Paso.NoMolestar(Modo.APAGAR),
                Paso.Sonido(ModoSonido.NORMAL),
                Paso.Notificacion("Ya estás en casa", "Toca para activar el Wi-Fi", PANEL_WIFI),
            ),
        ),
        Rutina(
            nombre = "Salgo de casa",
            disparador = DisparadorRutina.Zona("Casa", 0.0, 0.0, 150, entrar = false),
            pasos = listOf(
                Paso.Volumen(Flujo.TONO, 80),
                Paso.Notificacion("Has salido de casa", "Toca para desactivar el Wi-Fi", PANEL_WIFI),
            ),
        ),
        Rutina(
            nombre = "En el coche",
            disparador = DisparadorRutina.Bluetooth(null, "Cualquier dispositivo", conectar = true),
            pasos = listOf(
                Paso.Menu(
                    "¿A dónde vamos?",
                    listOf(
                        OpcionMenu("A casa", listOf(Paso.AbrirEnlace("google.navigation:q=Casa&mode=d"))),
                        OpcionMenu("Al trabajo", listOf(Paso.AbrirEnlace("google.navigation:q=Trabajo&mode=d"))),
                        OpcionMenu("Solo música", emptyList()),
                    ),
                ),
                Paso.Esperar(2_000),
                Paso.Multimedia(AccionMultimedia.PLAY_PAUSA),
            ),
        ),
        Rutina(
            nombre = "Hora de dormir",
            disparador = DisparadorRutina.Horario(23 * 60 + 30, TODOS_LOS_DIAS),
            pasos = listOf(
                Paso.Confirmar("¿Activo el modo noche?"),
                Paso.NoMolestar(Modo.ENCENDER),
                Paso.Brillo(10),
                Paso.Volumen(Flujo.MULTIMEDIA, 20),
            ),
        ),
        Rutina(
            nombre = "Cargando de noche",
            disparador = DisparadorRutina.Cargador(conectar = true),
            pasos = listOf(
                Paso.Si(
                    Condicion.Horas(22 * 60, 7 * 60),
                    negar = false,
                    entonces = listOf(Paso.NoMolestar(Modo.ENCENDER), Paso.Brillo(5)),
                    siNo = emptyList(),
                ),
            ),
        ),
        Rutina(
            nombre = "Batería baja",
            disparador = DisparadorRutina.BateriaBaja(20),
            pasos = listOf(
                Paso.Brillo(30),
                Paso.Notificacion("Batería baja", "He bajado el brillo para ahorrar batería.", null),
            ),
        ),
    )
}
