package com.atajosbotones.app.datos

import android.accessibilityservice.AccessibilityService
import android.media.AudioManager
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

    /** Agitar el móvil con fuerza (solo con la pantalla encendida). */
    data object Agitar : Disparador {
        override val clave = "AGITAR"
        override val teclas = emptySet<Tecla>()
        override val descripcion = "Agitar el móvil"
    }

    /** Dos o tres golpecitos con el dedo en la parte de atrás (solo con la pantalla encendida). */
    data class ToqueTrasero(val veces: Int) : Disparador {
        override val clave get() = "TRASERA:$veces"
        override val teclas get() = emptySet<Tecla>()
        override val descripcion get() = if (veces == 3) "Triple toque en la trasera" else "Doble toque en la trasera"
    }

    /** Un gesto en la pantalla (golpes de nudillo, bajar dos o tres dedos). */
    data class Gesto(val tipo: TipoGesto) : Disparador {
        override val clave get() = "GESTO:${tipo.name}"
        override val teclas get() = emptySet<Tecla>()
        override val descripcion get() = tipo.texto
    }

    /** Se detecta con el acelerómetro, no con los botones. */
    val esMovimiento: Boolean get() = this is Agitar || this is ToqueTrasero

    companion object {
        const val MIN_SECUENCIA = 2
        const val MAX_SECUENCIA = 6

        fun desde(clave: String?): Disparador? = when {
            clave == null -> null
            clave == Ambas.clave -> Ambas
            clave == Agitar.clave -> Agitar
            clave.startsWith("TRASERA:") -> clave.removePrefix("TRASERA:").toIntOrNull()?.takeIf { it in 2..3 }?.let(::ToqueTrasero)
            clave.startsWith("GESTO:") -> TipoGesto.entries.firstOrNull { it.name == clave.removePrefix("GESTO:") }?.let(::Gesto)
            clave.startsWith("LARGA:") -> clave.getOrNull(6)?.let(Tecla::deCodigo)?.let(::Larga)
            clave.startsWith("SEC:") -> {
                val pasos = clave.removePrefix("SEC:").map { Tecla.deCodigo(it) }
                if (pasos.size >= MIN_SECUENCIA && pasos.none { it == null }) Secuencia(pasos.filterNotNull()) else null
            }
            else -> null
        }
    }
}

/** Gestos en la pantalla que activan atajos; [dedos] es 0 si no va de deslizar. */
enum class TipoGesto(val texto: String, val dedos: Int) {
    NUDILLO("Dos golpes de nudillo en la pantalla", 0),
    DOS_DEDOS("Bajar dos dedos", 2),
    TRES_DEDOS("Bajar tres dedos", 3),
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

    /** No es una acción global de Android: la abre `lanzadera/RodearActivity`. */
    RODEAR("Rodear para buscar (Google)", -1),
}

/** Conexiones que Android no deja tocar a las apps normales: se cambian con Shizuku. */
enum class TipoConexion(val texto: String) {
    DATOS("Datos móviles"),
    WIFI("Wi‑Fi"),
    AVION("Modo avión"),
    BLUETOOTH("Bluetooth"),
    UBICACION("Ubicación"),
}

/** Lo que se le puede hacer a otra app con Shizuku. */
enum class AccionApp(val texto: String) {
    CERRAR("Cerrar"),
    CONGELAR("Congelar"),
    DESCONGELAR("Descongelar"),
    ALTERNAR("Congelar / descongelar"),
}

enum class Flujo(val texto: String, val stream: Int) {
    MULTIMEDIA("Multimedia", AudioManager.STREAM_MUSIC),
    TONO("Tono de llamada", AudioManager.STREAM_RING),
    NOTIFICACIONES("Notificaciones", AudioManager.STREAM_NOTIFICATION),
    ALARMA("Alarma", AudioManager.STREAM_ALARM),
}

// ---------------------------------------------------------------------------------------------
// Condiciones (para el paso «Si»)
// ---------------------------------------------------------------------------------------------

/** 1 = lunes … 7 = domingo (igual que java.time.DayOfWeek). */
val DIAS_CORTOS = listOf("L", "M", "X", "J", "V", "S", "D")
val DIAS_LARGOS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
val TODOS_LOS_DIAS = (1..7).toSet()

fun hhmm(minutos: Int) = "%02d:%02d".format(minutos / 60, minutos % 60)

fun textoDias(dias: Set<Int>): String = when {
    dias.size == 7 -> "todos los días"
    dias == setOf(1, 2, 3, 4, 5) -> "de lunes a viernes"
    dias == setOf(6, 7) -> "el fin de semana"
    dias.isEmpty() -> "ningún día"
    else -> dias.sorted().joinToString(", ") { DIAS_LARGOS[it - 1] }
}

/**
 * Marca de un dato personal (red Wi-Fi, dispositivo Bluetooth) que se quitó al compartir: quien
 * importa el atajo o la rutina tiene que elegir el suyo. Mientras tanto nunca se cumple.
 */
const val PENDIENTE = "?pendiente"

sealed interface Condicion {
    val descripcion: String

    data class Wifi(val ssid: String?) : Condicion {
        override val descripcion get() = when (ssid) {
            null -> "hay un Wi-Fi conectado"
            PENDIENTE -> "estás conectado a tu Wi-Fi (falta elegirlo)"
            else -> "estás conectado al Wi-Fi «$ssid»"
        }
    }

    data class Bluetooth(val direccion: String?, val nombre: String) : Condicion {
        override val descripcion get() = when (direccion) {
            null -> "hay un Bluetooth conectado"
            PENDIENTE -> "tu dispositivo Bluetooth está conectado (falta elegirlo)"
            else -> "«$nombre» está conectado"
        }
    }

    data object Cargando : Condicion {
        override val descripcion = "el móvil está cargando"
    }

    data class BateriaMenor(val nivel: Int) : Condicion {
        override val descripcion get() = "la batería está por debajo del $nivel %"
    }

    data class Horas(val desde: Int, val hasta: Int) : Condicion {
        override val descripcion get() = "son entre las ${hhmm(desde)} y las ${hhmm(hasta)}"
    }

    data class Dias(val dias: Set<Int>) : Condicion {
        override val descripcion get() = "es ${textoDias(dias)}"
    }

    data object NoMolestarActivo : Condicion {
        override val descripcion = "No molestar está activado"
    }
}

// ---------------------------------------------------------------------------------------------
// Pasos
// ---------------------------------------------------------------------------------------------

data class OpcionMenu(val nombre: String, val pasos: List<Paso>)

/** Un paso de una rutina. Un atajo o una rutina es una lista de pasos que se ejecutan en orden. */
sealed interface Paso {
    val descripcion: String

    /** Abre una pantalla: si el móvil está bloqueado, conviene pedir el desbloqueo antes. */
    val abrePantalla: Boolean get() = false

    /** Pasos que contiene dentro (Si, Repetir, Menú). */
    val hijos: List<Paso> get() = emptyList()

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

    data class Volumen(val flujo: Flujo, val porcentaje: Int) : Paso {
        override val descripcion get() = "Volumen de ${flujo.texto.lowercase()} al $porcentaje %"
    }

    /** porcentaje < 0 = brillo automático. */
    data class Brillo(val porcentaje: Int) : Paso {
        override val descripcion get() = if (porcentaje < 0) "Brillo automático" else "Brillo al $porcentaje %"
    }

    /** Girar la pantalla automáticamente. Al apagarlo se queda fija en la orientación que tenga en ese momento. */
    data class Rotacion(val modo: Modo) : Paso {
        override val descripcion get() = "Girar la pantalla: ${modo.texto.lowercase()}"
    }

    data class Multimedia(val accion: AccionMultimedia) : Paso {
        override val descripcion get() = "Multimedia: ${accion.texto.lowercase()}"
    }

    data class Sistema(val accion: AccionSistema) : Paso {
        override val descripcion get() = accion.texto
    }

    /** Necesita Shizuku. */
    data class Conexion(val tipo: TipoConexion, val modo: Modo) : Paso {
        override val descripcion get() = "${tipo.texto}: ${modo.texto.lowercase()}"
    }

    /** Necesita Shizuku. Congelar = desactivar la app sin desinstalarla (desaparece hasta descongelarla). */
    data class ControlApp(val accion: AccionApp, val paquete: String, val etiqueta: String) : Paso {
        override val descripcion get() = "${accion.texto} $etiqueta"
    }

    /** Un modo de concentración de Shh; [perfilId] 0 = el que esté encendido (solo para apagar). */
    data class Concentracion(val modo: Modo, val perfilId: Long, val nombre: String) : Paso {
        override val descripcion get() = when {
            perfilId == 0L -> "Apagar el modo de concentración"
            modo == Modo.ENCENDER -> "Encender el modo «$nombre»"
            modo == Modo.APAGAR -> "Apagar el modo «$nombre»"
            else -> "Encender o apagar el modo «$nombre»"
        }
    }

    data class Notificacion(val titulo: String, val texto: String, val enlace: String?) : Paso {
        override val descripcion get() = "Mostrar aviso «$titulo»"
    }

    /** Pregunta Sí/No; si la respuesta es No, la rutina se detiene. */
    data class Confirmar(val pregunta: String) : Paso {
        override val descripcion get() = "Preguntar «$pregunta» (si dices que no, se detiene)"
    }

    data class Menu(val pregunta: String, val opciones: List<OpcionMenu>) : Paso {
        override val descripcion get() = "Elegir de un menú: " + opciones.joinToString(" / ") { it.nombre }
        override val abrePantalla get() = hijos.any { it.abrePantalla }
        override val hijos get() = opciones.flatMap { it.pasos }
    }

    data class Si(val condicion: Condicion, val negar: Boolean, val entonces: List<Paso>, val siNo: List<Paso>) : Paso {
        override val descripcion get() = (if (negar) "Si NO se cumple que " else "Si ") + condicion.descripcion
        override val abrePantalla get() = hijos.any { it.abrePantalla }
        override val hijos get() = entonces + siNo
    }

    data class Repetir(val veces: Int, val pasos: List<Paso>) : Paso {
        override val descripcion get() = "Repetir $veces veces"
        override val abrePantalla get() = pasos.any { it.abrePantalla }
        override val hijos get() = pasos
    }

    data class EjecutarAtajo(val mapeoId: Long, val nombre: String) : Paso {
        override val descripcion get() = "Ejecutar el atajo «$nombre»"
    }

    data class EjecutarRutina(val rutinaId: Long, val nombre: String) : Paso {
        override val descripcion get() = "Ejecutar la rutina «$nombre»"
    }

    data class Esperar(val ms: Long) : Paso {
        override val descripcion get() = "Esperar ${formatearSegundos(ms)}"
    }

    data class Vibrar(val ms: Long) : Paso {
        override val descripcion get() = if (ms <= 100) "Vibrar (corto)" else "Vibrar (largo)"
    }

    data object Detener : Paso {
        override val descripcion = "Detener aquí"
    }

    val esCompuesto: Boolean get() = this is Si || this is Repetir || this is Menu
}

/** Todos los pasos, incluidos los que hay dentro de Si / Repetir / Menú. */
fun List<Paso>.todos(): List<Paso> = flatMap { listOf(it) + it.hijos.todos() }

/** Aplica [f] a este paso y a todos los que lleva dentro (primero a los de dentro). */
fun Paso.transformar(f: (Paso) -> Paso): Paso = f(
    when (this) {
        is Paso.Si -> copy(entonces = entonces.map { it.transformar(f) }, siNo = siNo.map { it.transformar(f) })
        is Paso.Repetir -> copy(pasos = pasos.map { it.transformar(f) })
        is Paso.Menu -> copy(opciones = opciones.map { o -> o.copy(pasos = o.pasos.map { it.transformar(f) }) })
        else -> this
    },
)

val Condicion.pendiente: Boolean
    get() = (this is Condicion.Wifi && ssid == PENDIENTE) || (this is Condicion.Bluetooth && direccion == PENDIENTE)

/** Aviso si algún paso «Si» tiene un Wi-Fi o Bluetooth por elegir (atajo o rutina importados). */
fun List<Paso>.queFalta(): String? =
    if (todos().any { it is Paso.Si && it.condicion.pendiente }) "Falta elegir tu Wi-Fi o tu Bluetooth en un paso «Si»." else null

fun formatearSegundos(ms: Long): String {
    val s = ms / 1000.0
    return if (s == s.toLong().toDouble()) "${s.toLong()} s" else "${"%.1f".format(s).replace('.', ',')} s"
}

/** Un atajo de botones tal y como lo usa la app. */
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

// ---------------------------------------------------------------------------------------------
// Codificación JSON
// ---------------------------------------------------------------------------------------------

object CodecPasos {
    fun aJson(pasos: List<Paso>): String = aArray(pasos).toString()

    fun deJson(json: String): List<Paso> = try {
        deArray(JSONArray(json))
    } catch (_: Exception) {
        emptyList()
    }

    private fun aArray(pasos: List<Paso>): JSONArray = JSONArray().apply { pasos.forEach { put(aObjeto(it)) } }

    private fun deArray(array: JSONArray?): List<Paso> =
        if (array == null) emptyList() else (0 until array.length()).mapNotNull { i -> leer(array.optJSONObject(i)) }

    private fun aObjeto(p: Paso): JSONObject {
        val o = JSONObject()
        when (p) {
            is Paso.AbrirApp -> o.put("tipo", "app").put("paquete", p.paquete).put("etiqueta", p.etiqueta)
            is Paso.AbrirEnlace -> o.put("tipo", "enlace").put("uri", p.uri)
            is Paso.AccesoDirecto -> o.put("tipo", "acceso").put("intent", p.intentUri).put("etiqueta", p.etiqueta)
            is Paso.Linterna -> o.put("tipo", "linterna").put("modo", p.modo.name)
            is Paso.NoMolestar -> o.put("tipo", "dnd").put("modo", p.modo.name)
            is Paso.Sonido -> o.put("tipo", "sonido").put("modo", p.modo.name)
            is Paso.Volumen -> o.put("tipo", "volumen").put("flujo", p.flujo.name).put("porcentaje", p.porcentaje)
            is Paso.Brillo -> o.put("tipo", "brillo").put("porcentaje", p.porcentaje)
            is Paso.Rotacion -> o.put("tipo", "rotacion").put("modo", p.modo.name)
            is Paso.Multimedia -> o.put("tipo", "multimedia").put("accion", p.accion.name)
            is Paso.Sistema -> o.put("tipo", "sistema").put("accion", p.accion.name)
            is Paso.Conexion -> o.put("tipo", "conexion").put("conexion", p.tipo.name).put("modo", p.modo.name)
            is Paso.ControlApp -> o.put("tipo", "controlapp").put("accion", p.accion.name).put("paquete", p.paquete)
                .put("etiqueta", p.etiqueta)
            is Paso.Concentracion -> o.put("tipo", "concentracion").put("modo", p.modo.name).put("perfil", p.perfilId)
                .put("nombre", p.nombre)
            is Paso.Notificacion -> o.put("tipo", "aviso").put("titulo", p.titulo).put("texto", p.texto)
                .put("enlace", p.enlace ?: "")
            is Paso.Confirmar -> o.put("tipo", "confirmar").put("pregunta", p.pregunta)
            is Paso.Menu -> o.put("tipo", "menu").put("pregunta", p.pregunta).put(
                "opciones",
                JSONArray().apply {
                    p.opciones.forEach { put(JSONObject().put("nombre", it.nombre).put("pasos", aArray(it.pasos))) }
                },
            )
            is Paso.Si -> o.put("tipo", "si").put("condicion", CodecCondicion.aJson(p.condicion)).put("negar", p.negar)
                .put("entonces", aArray(p.entonces)).put("sino", aArray(p.siNo))
            is Paso.Repetir -> o.put("tipo", "repetir").put("veces", p.veces).put("pasos", aArray(p.pasos))
            is Paso.EjecutarAtajo -> o.put("tipo", "atajo").put("id", p.mapeoId).put("nombre", p.nombre)
            is Paso.EjecutarRutina -> o.put("tipo", "rutina").put("id", p.rutinaId).put("nombre", p.nombre)
            is Paso.Esperar -> o.put("tipo", "esperar").put("ms", p.ms)
            is Paso.Vibrar -> o.put("tipo", "vibrar").put("ms", p.ms)
            Paso.Detener -> o.put("tipo", "detener")
        }
        return o
    }

    private fun leer(o: JSONObject?): Paso? = try {
        if (o == null) {
            null
        } else {
            when (o.getString("tipo")) {
                "app" -> Paso.AbrirApp(o.getString("paquete"), o.optString("etiqueta", o.getString("paquete")))
                "enlace" -> Paso.AbrirEnlace(o.getString("uri"))
                "acceso" -> Paso.AccesoDirecto(o.getString("intent"), o.optString("etiqueta", "Acceso directo"))
                "linterna" -> Paso.Linterna(Modo.valueOf(o.getString("modo")))
                "dnd" -> Paso.NoMolestar(Modo.valueOf(o.getString("modo")))
                "sonido" -> Paso.Sonido(ModoSonido.valueOf(o.getString("modo")))
                "volumen" -> Paso.Volumen(Flujo.valueOf(o.getString("flujo")), o.getInt("porcentaje"))
                "brillo" -> Paso.Brillo(o.getInt("porcentaje"))
                "rotacion" -> Paso.Rotacion(Modo.valueOf(o.getString("modo")))
                "multimedia" -> Paso.Multimedia(AccionMultimedia.valueOf(o.getString("accion")))
                "sistema" -> Paso.Sistema(AccionSistema.valueOf(o.getString("accion")))
                "conexion" -> Paso.Conexion(TipoConexion.valueOf(o.getString("conexion")), Modo.valueOf(o.getString("modo")))
                "controlapp" -> Paso.ControlApp(
                    AccionApp.valueOf(o.getString("accion")),
                    o.getString("paquete"),
                    o.optString("etiqueta", o.getString("paquete")),
                )
                "concentracion" -> Paso.Concentracion(
                    Modo.valueOf(o.getString("modo")), o.getLong("perfil"), o.optString("nombre"),
                )
                "aviso" -> Paso.Notificacion(
                    o.getString("titulo"),
                    o.optString("texto"),
                    o.optString("enlace").takeIf { it.isNotBlank() },
                )
                "confirmar" -> Paso.Confirmar(o.getString("pregunta"))
                "menu" -> {
                    val opciones = o.optJSONArray("opciones")
                    Paso.Menu(
                        o.getString("pregunta"),
                        if (opciones == null) {
                            emptyList()
                        } else {
                            (0 until opciones.length()).map { i ->
                                val op = opciones.getJSONObject(i)
                                OpcionMenu(op.getString("nombre"), deArray(op.optJSONArray("pasos")))
                            }
                        },
                    )
                }
                "si" -> {
                    val c = CodecCondicion.deJson(o.optJSONObject("condicion")) ?: return null
                    Paso.Si(c, o.optBoolean("negar"), deArray(o.optJSONArray("entonces")), deArray(o.optJSONArray("sino")))
                }
                "repetir" -> Paso.Repetir(o.getInt("veces"), deArray(o.optJSONArray("pasos")))
                "atajo" -> Paso.EjecutarAtajo(o.getLong("id"), o.optString("nombre", "Atajo"))
                "rutina" -> Paso.EjecutarRutina(o.getLong("id"), o.optString("nombre", "Rutina"))
                "esperar" -> Paso.Esperar(o.getLong("ms"))
                "vibrar" -> Paso.Vibrar(o.getLong("ms"))
                "detener" -> Paso.Detener
                else -> null
            }
        }
    } catch (_: Exception) {
        null
    }
}

object CodecCondicion {
    fun aJson(c: Condicion): JSONObject = when (c) {
        is Condicion.Wifi -> JSONObject().put("tipo", "wifi").put("ssid", c.ssid ?: "")
        is Condicion.Bluetooth -> JSONObject().put("tipo", "bt").put("dir", c.direccion ?: "").put("nombre", c.nombre)
        Condicion.Cargando -> JSONObject().put("tipo", "cargando")
        is Condicion.BateriaMenor -> JSONObject().put("tipo", "bateria").put("nivel", c.nivel)
        is Condicion.Horas -> JSONObject().put("tipo", "horas").put("desde", c.desde).put("hasta", c.hasta)
        is Condicion.Dias -> JSONObject().put("tipo", "dias").put("dias", JSONArray(c.dias.sorted()))
        Condicion.NoMolestarActivo -> JSONObject().put("tipo", "dnd")
    }

    fun deJson(o: JSONObject?): Condicion? = if (o == null) null else try {
        when (o.getString("tipo")) {
            "wifi" -> Condicion.Wifi(o.optString("ssid").takeIf { it.isNotBlank() })
            "bt" -> Condicion.Bluetooth(o.optString("dir").takeIf { it.isNotBlank() }, o.optString("nombre", "Bluetooth"))
            "cargando" -> Condicion.Cargando
            "bateria" -> Condicion.BateriaMenor(o.getInt("nivel"))
            "horas" -> Condicion.Horas(o.getInt("desde"), o.getInt("hasta"))
            "dias" -> {
                val a = o.getJSONArray("dias")
                Condicion.Dias((0 until a.length()).map { a.getInt(it) }.toSet())
            }
            "dnd" -> Condicion.NoMolestarActivo
            else -> null
        }
    } catch (_: Exception) {
        null
    }
}
