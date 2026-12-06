package com.atajosbotones.app.led

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.almacenLed by preferencesDataStore(name = "led_ajustes")

enum class TipoRegla { CONTACTO, APP }

/** «Las notificaciones de Ana se ven en rosa», «las de Telegram en azul»… */
data class ReglaLed(
    val id: Long,
    val tipo: TipoRegla,
    /** Nombre del contacto o de la app, tal y como se muestra. */
    val nombre: String,
    /** Solo contactos: números normalizados (solo cifras). */
    val numeros: List<String> = emptyList(),
    /** Solo apps: paquete. */
    val paquete: String? = null,
    /** Color ARGB (el alfa se ignora). */
    val color: Int,
)

/** Tabla de Ajustes de Android donde vive el interruptor del LED. */
enum class TablaAjuste(val etiqueta: String) { SYSTEM("system"), SECURE("secure"), GLOBAL("global") }

/**
 * Ajuste del sistema que enciende el LED (su nombre depende del fabricante; se averigua con la detección
 * de la pantalla LED o por ADB). Para apagarlo al cargar se escribe [valorApagado] y al desenchufar
 * [valorEncendido]. Hace falta WRITE_SECURE_SETTINGS (se concede por ADB).
 */
data class AjusteSistema(
    val tabla: TablaAjuste,
    val clave: String,
    val valorEncendido: String,
    val valorApagado: String,
)

/**
 * Modos del LED trasero del Redmi 17 5G (HyperOS 3). Se guardan en `global settings_strip_light_enable`;
 * averiguado por ADB comparando los ajustes con la luz apagada y encendida. El interruptor de Ajustes solo
 * pone 0 o 2. El 1 solo enciende la tira con el móvil boca abajo (HyperLightsService.isLedStripEnable) y
 * también saca la luz de carga, así que «Solo notificaciones» lo hace Catapult: escribe 2, o 0 mientras carga
 * sin avisos con color propio ([Led.reponerTrasero]). [valor] solo sirve para reconocer lo que hay escrito.
 */
enum class ModoTrasero(val valor: String, val etiqueta: String, val descripcion: String) {
    APAGADO("0", "Apagado", "El LED no se enciende nunca."),
    NOTIFICACIONES(
        "1",
        "Solo notificaciones",
        "No se enciende al cargar: mientras carga, Catapult lo apaga y solo lo enciende para los avisos con color propio.",
    ),
    TODO("2", "Notificaciones y carga", "Como el interruptor de Ajustes: también se enciende mientras carga."),
    ;

    companion object {
        fun deValor(valor: String?) = entries.firstOrNull { it.valor == valor?.trim() }
    }
}

data class AjustesLed(
    val activo: Boolean = false,
    val reglas: List<ReglaLed> = emptyList(),
    val apagarAlCargar: Boolean = false,
    val ajuste: AjusteSistema? = null,
    /** Modo elegido para el LED trasero; null si Catapult no lo ha tocado nunca. */
    val modoTrasero: ModoTrasero? = null,
    /** Si alguien (el interruptor de Ajustes, HyperOS) cambia el modo, Catapult lo vuelve a poner. */
    val mantenerTrasero: Boolean = false,
    /** Color del LED trasero para los avisos sin regla (HyperOS usa uno solo para todas las apps); null = no tocarlo. */
    val colorBase: Int? = null,
)

class LedPrefs(contexto: Context) {
    private val almacen = contexto.applicationContext.almacenLed

    private object Claves {
        val ACTIVO = booleanPreferencesKey("activo")
        val REGLAS = stringPreferencesKey("reglas")
        val CARGA = booleanPreferencesKey("apagar_al_cargar")
        val AJUSTE = stringPreferencesKey("ajuste_sistema")
        val MODO_TRASERO = stringPreferencesKey("modo_trasero")
        val MANTENER_TRASERO = booleanPreferencesKey("mantener_trasero")
        val COLOR_BASE = intPreferencesKey("color_base")
    }

    val datos: Flow<AjustesLed> = almacen.data.map { p ->
        AjustesLed(
            activo = p[Claves.ACTIVO] ?: false,
            reglas = p[Claves.REGLAS]?.let(::leerReglas).orEmpty(),
            apagarAlCargar = p[Claves.CARGA] ?: false,
            ajuste = p[Claves.AJUSTE]?.let(::leerAjuste),
            modoTrasero = ModoTrasero.entries.firstOrNull { it.name == p[Claves.MODO_TRASERO] },
            mantenerTrasero = p[Claves.MANTENER_TRASERO] ?: false,
            colorBase = p[Claves.COLOR_BASE],
        )
    }

    suspend fun guardarColorBase(color: Int) = almacen.edit { it[Claves.COLOR_BASE] = color }

    suspend fun guardarModoTrasero(modo: ModoTrasero) = almacen.edit { it[Claves.MODO_TRASERO] = modo.name }

    suspend fun mantenerTrasero(si: Boolean) = almacen.edit { it[Claves.MANTENER_TRASERO] = si }

    suspend fun activar(si: Boolean) = almacen.edit { it[Claves.ACTIVO] = si }

    suspend fun apagarAlCargar(si: Boolean) = almacen.edit { it[Claves.CARGA] = si }

    suspend fun guardarReglas(reglas: List<ReglaLed>) = almacen.edit { it[Claves.REGLAS] = escribirReglas(reglas) }

    suspend fun guardarAjuste(ajuste: AjusteSistema?) = almacen.edit { p ->
        if (ajuste == null) p.remove(Claves.AJUSTE) else p[Claves.AJUSTE] = escribirAjuste(ajuste)
    }

    private fun escribirReglas(reglas: List<ReglaLed>): String = JSONArray().apply {
        reglas.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("tipo", r.tipo.name)
                put("nombre", r.nombre)
                put("numeros", JSONArray(r.numeros))
                r.paquete?.let { put("paquete", it) }
                put("color", r.color)
            })
        }
    }.toString()

    private fun leerReglas(texto: String): List<ReglaLed> = try {
        val a = JSONArray(texto)
        (0 until a.length()).mapNotNull { i ->
            val o = a.getJSONObject(i)
            val tipo = TipoRegla.entries.firstOrNull { it.name == o.optString("tipo") } ?: return@mapNotNull null
            val nums = o.optJSONArray("numeros")
            ReglaLed(
                id = o.optLong("id"),
                tipo = tipo,
                nombre = o.optString("nombre"),
                numeros = if (nums == null) emptyList() else (0 until nums.length()).map { nums.getString(it) },
                paquete = o.optString("paquete").takeIf { it.isNotEmpty() },
                color = o.optInt("color"),
            )
        }
    } catch (_: Exception) {
        emptyList()
    }

    private fun escribirAjuste(a: AjusteSistema) = JSONObject().apply {
        put("tabla", a.tabla.name)
        put("clave", a.clave)
        put("encendido", a.valorEncendido)
        put("apagado", a.valorApagado)
    }.toString()

    private fun leerAjuste(texto: String): AjusteSistema? = try {
        val o = JSONObject(texto)
        AjusteSistema(
            tabla = TablaAjuste.valueOf(o.getString("tabla")),
            clave = o.getString("clave"),
            valorEncendido = o.getString("encendido"),
            valorApagado = o.getString("apagado"),
        )
    } catch (_: Exception) {
        null
    }
}
