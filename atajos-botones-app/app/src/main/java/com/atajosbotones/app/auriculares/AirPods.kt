package com.atajosbotones.app.auriculares

import android.content.Context
import androidx.core.content.edit
import com.atajosbotones.app.tema.Paleta

/** Lo que dicen los AirPods de sí mismos en su anuncio Bluetooth. Niveles de 0 a 100 (null = sin dato). */
data class EstadoAirPods(
    val modelo: String,
    val izquierdo: Int?,
    val derecho: Int?,
    val estuche: Int?,
    val cargaIzquierdo: Boolean,
    val cargaDerecho: Boolean,
    val cargaEstuche: Boolean,
    val orejaIzquierdo: Boolean,
    val orejaDerecho: Boolean,
    val rssi: Int,
    /** Momento en que se recibió (System.currentTimeMillis). */
    val hora: Long,
) {
    val enOreja: Int get() = (if (orejaIzquierdo) 1 else 0) + (if (orejaDerecho) 1 else 0)

    /** Los dos auriculares están en el estuche (cargando). */
    val enEstuche: Boolean get() = cargaIzquierdo && cargaDerecho

    /** Mismos niveles y estados (para no redibujar por un simple cambio de cobertura). */
    fun mismosDatos(o: EstadoAirPods?) = o != null && copy(rssi = 0, hora = 0) == o.copy(rssi = 0, hora = 0)
}

/**
 * Lee el anuncio «proximity pairing» de Apple (fabricante 0x004C, tipo 0x07) que los AirPods emiten cada
 * pocos segundos, conectados o no. Formato descifrado por proyectos libres como OpenPods y CAPod:
 *
 * ```
 * [0] 0x07 tipo   [1] longitud   [2] 0x01   [3..4] modelo (little endian, 0x20xx)
 * [5] estado: bit 0x20 = el «principal» es el izquierdo; nibble bajo = sensores de oreja
 * [6] baterías de los auriculares (un nibble cada uno, 0–10 → ×10 %, 15 = sin dato)
 * [7] nibble alto = qué está cargando; nibble bajo = batería del estuche
 * ```
 */
object LectorAnuncio {
    private val MODELOS = mapOf(
        0x2002 to "AirPods",
        0x200F to "AirPods (2.ª gen.)",
        0x2013 to "AirPods (3.ª gen.)",
        0x2019 to "AirPods 4",
        0x201B to "AirPods 4 (ANC)",
        0x200E to "AirPods Pro",
        0x2014 to "AirPods Pro 2",
        0x2024 to "AirPods Pro 2 (USB‑C)",
        0x2027 to "AirPods Pro 3",
        0x200A to "AirPods Max",
        0x201F to "AirPods Max (USB‑C)",
    )

    /**
     * Los datos de Apple son una lista de mensajes [tipo][longitud][contenido]; los AirPods conectados pueden
     * mandar otro antes del de proximidad (0x07), así que se busca en cualquier posición.
     */
    fun leer(datos: ByteArray, rssi: Int, hora: Long): EstadoAirPods? {
        var i = 0
        while (i + 1 < datos.size) {
            val tipo = datos[i].toInt() and 0xFF
            val largo = datos[i + 1].toInt() and 0xFF
            if (tipo == 0x07) return leerProximidad(datos.copyOfRange(i, datos.size), rssi, hora)
            i += 2 + largo
        }
        return null
    }

    private fun leerProximidad(d: ByteArray, rssi: Int, hora: Long): EstadoAirPods? {
        if (d.size < 8 || d[0] != 0x07.toByte()) return null
        val id = ((d[4].toInt() and 0xFF) shl 8) or (d[3].toInt() and 0xFF)
        if (id shr 8 != 0x20) return null
        val estado = d[5].toInt() and 0xFF
        val invertido = estado and 0x20 == 0
        val pods = d[6].toInt() and 0xFF
        val alto = pods shr 4
        val bajo = pods and 0x0F
        val c = d[7].toInt() and 0xFF
        val carga = c shr 4
        val oreja = estado and 0x0F
        fun nivel(n: Int) = if (n in 0..10) n * 10 else null
        return EstadoAirPods(
            modelo = MODELOS[id] ?: "AirPods",
            izquierdo = nivel(if (invertido) alto else bajo),
            derecho = nivel(if (invertido) bajo else alto),
            estuche = nivel(c and 0x0F),
            cargaIzquierdo = carga and (if (invertido) 0b10 else 0b01) != 0,
            cargaDerecho = carga and (if (invertido) 0b01 else 0b10) != 0,
            cargaEstuche = carga and 0b100 != 0,
            // Bit 0x02 = el principal está en la oreja, 0x08 = el otro (como la batería: nibble bajo = principal).
            orejaIzquierdo = oreja and (if (invertido) 0b1000 else 0b0010) != 0,
            orejaDerecho = oreja and (if (invertido) 0b0010 else 0b1000) != 0,
            rssi = rssi,
            hora = hora,
        )
    }
}

/** Opciones del apartado Auriculares (SharedPreferences: se leen al instante desde los receptores). */
data class AjustesAuriculares(
    val activo: Boolean = true,
    val notificacionFija: Boolean = true,
    val avisoEstuche: Boolean = true,
    val pausaOreja: Boolean = true,
    val avisoBateriaBaja: Boolean = true,
    val ecualizador: Boolean = false,
    val ganancias: List<Float> = Ecualizador.PLANO,
    val preajuste: String = "Plano",
    val paletaWidget: Paleta = Paleta.PREDETERMINADA,
)

object PrefsAuriculares {
    private const val ARCHIVO = "auriculares"

    private fun p(c: Context) = c.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

    fun leer(c: Context): AjustesAuriculares {
        val p = p(c)
        val g = p.getString("ganancias", null)?.split(';')?.mapNotNull { it.toFloatOrNull() }
        return AjustesAuriculares(
            activo = p.getBoolean("activo", true),
            notificacionFija = p.getBoolean("notificacion_fija", true),
            avisoEstuche = p.getBoolean("aviso_estuche", true),
            pausaOreja = p.getBoolean("pausa_oreja", true),
            avisoBateriaBaja = p.getBoolean("aviso_bateria", true),
            ecualizador = p.getBoolean("ecualizador", false),
            ganancias = g?.takeIf { it.size == Ecualizador.FRECUENCIAS.size } ?: Ecualizador.PLANO,
            preajuste = p.getString("preajuste", "Plano") ?: "Plano",
            paletaWidget = Paleta.leer(p.getString("paleta_widget", null)) ?: Paleta.PREDETERMINADA,
        )
    }

    fun guardar(c: Context, a: AjustesAuriculares) = p(c).edit {
        putBoolean("activo", a.activo)
        putBoolean("notificacion_fija", a.notificacionFija)
        putBoolean("aviso_estuche", a.avisoEstuche)
        putBoolean("pausa_oreja", a.pausaOreja)
        putBoolean("aviso_bateria", a.avisoBateriaBaja)
        putBoolean("ecualizador", a.ecualizador)
        putString("ganancias", a.ganancias.joinToString(";"))
        putString("preajuste", a.preajuste)
        putString("paleta_widget", a.paletaWidget.serializar())
    }

    /** Último estado conocido, para que el widget tenga algo que enseñar aunque el proceso se reinicie. */
    fun guardarUltimo(c: Context, e: EstadoAirPods) = p(c).edit {
        putString("ultimo", listOf(
            e.modelo, e.izquierdo ?: -1, e.derecho ?: -1, e.estuche ?: -1,
            e.cargaIzquierdo, e.cargaDerecho, e.cargaEstuche, e.hora,
        ).joinToString("|"))
    }

    fun ultimo(c: Context): EstadoAirPods? {
        val t = p(c).getString("ultimo", null)?.split('|') ?: return null
        if (t.size != 8) return null
        fun n(i: Int) = t[i].toIntOrNull()?.takeIf { it >= 0 }
        return runCatching {
            EstadoAirPods(
                modelo = t[0], izquierdo = n(1), derecho = n(2), estuche = n(3),
                cargaIzquierdo = t[4].toBoolean(), cargaDerecho = t[5].toBoolean(), cargaEstuche = t[6].toBoolean(),
                orejaIzquierdo = false, orejaDerecho = false, rssi = -127, hora = t[7].toLong(),
            )
        }.getOrNull()
    }
}
