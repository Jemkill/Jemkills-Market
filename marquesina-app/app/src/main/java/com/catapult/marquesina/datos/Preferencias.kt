package com.catapult.marquesina.datos

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.almacen: DataStore<Preferences> by preferencesDataStore(name = "marquesina")

data class Favorito(
    val numero: Int,
    val alias: String = "",
    /** Líneas que interesan en esta parada; vacío = todas. */
    val lineas: Set<String> = emptySet(),
    val enWidget: Boolean = true,
)

enum class ModoTema { SISTEMA, CLARO, OSCURO }

/** Aspecto del mapa. Los de CARTO se piden a doble resolución, así que se ven nítidos en pantallas densas. */
enum class EstiloMapa(val nombre: String) {
    VOYAGER("Moderno"),
    CLARO("Claro sencillo"),
    OSCURO("Oscuro"),
    AUTOMATICO("Según el tema"),
    OSM("OpenStreetMap clásico"),
}

data class Ajustes(
    val tema: ModoTema = ModoTema.SISTEMA,
    val colorDinamico: Boolean = true,
    val negroPuro: Boolean = false,
    /** Color principal propio (ARGB) cuando no se usa Material You. */
    val colorPropio: Long = 0xFF00796B,
    /** Cada cuántos minutos se actualiza el widget mientras la pantalla está encendida. */
    val intervaloWidget: Int = 1,
    /** Cada cuántos segundos se refrescan los tiempos dentro de la app. */
    val refrescoApp: Int = 20,
    val lineasPorParadaWidget: Int = 4,
    val segundaLlegada: Boolean = true,
    /** Enseñar la hora de llegada (14:32) además de los minutos. */
    val horaLlegada: Boolean = false,
    /** Distancia máxima para cambiar de parada a pie en un transbordo. */
    val metrosTransbordo: Int = 250,
    val minutosTransbordo: Int = 60,
    val estiloMapa: EstiloMapa = EstiloMapa.VOYAGER,
)

enum class TipoMovimiento { PAGO, TRANSBORDO, RECARGA, AJUSTE }

data class Movimiento(val fecha: Long, val tipo: TipoMovimiento, val centimos: Int, val saldo: Int)

data class Tarjeta(
    val saldo: Int = 0,
    val precio: Int = 40,
    val configurada: Boolean = false,
    val movimientos: List<Movimiento> = emptyList(),
    /** Momento del último billete pagado: desde ahí corren los minutos de transbordo gratis. 0 = ninguno. */
    val transbordoDesde: Long = 0,
)

object Preferencias {

    private val FAVORITOS = stringPreferencesKey("favoritos")
    private val TEMA = stringPreferencesKey("tema")
    private val DINAMICO = booleanPreferencesKey("color_dinamico")
    private val NEGRO = booleanPreferencesKey("negro_puro")
    private val COLOR = longPreferencesKey("color_propio")
    private val INTERVALO = intPreferencesKey("intervalo_widget")
    private val REFRESCO = intPreferencesKey("refresco_app")
    private val LINEAS_WIDGET = intPreferencesKey("lineas_widget")
    private val SEGUNDA = booleanPreferencesKey("segunda_llegada")
    private val HORA = booleanPreferencesKey("hora_llegada")
    private val METROS_TRANSBORDO = intPreferencesKey("metros_transbordo")
    private val MINUTOS_TRANSBORDO = intPreferencesKey("minutos_transbordo")
    private val ESTILO_MAPA = stringPreferencesKey("estilo_mapa")
    private val SALDO = intPreferencesKey("saldo")
    private val PRECIO = intPreferencesKey("precio")
    private val TARJETA_LISTA = booleanPreferencesKey("tarjeta_configurada")
    private val MOVIMIENTOS = stringPreferencesKey("movimientos")
    private val TRANSBORDO = longPreferencesKey("transbordo_desde")

    // ---- Favoritos ----

    fun favoritos(context: Context): Flow<List<Favorito>> =
        context.almacen.data.map { leerFavoritos(it[FAVORITOS]) }

    suspend fun favoritosAhora(context: Context): List<Favorito> = favoritos(context).first()

    private fun leerFavoritos(json: String?): List<Favorito> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val l = o.optJSONArray("lineas") ?: JSONArray()
            Favorito(
                numero = o.getInt("numero"),
                alias = o.optString("alias"),
                lineas = (0 until l.length()).map { l.getString(it) }.toSet(),
                enWidget = o.optBoolean("widget", true),
            )
        }
    }.getOrDefault(emptyList())

    private fun escribirFavoritos(lista: List<Favorito>): String = JSONArray().apply {
        lista.forEach { f ->
            put(JSONObject().apply {
                put("numero", f.numero)
                put("alias", f.alias)
                put("lineas", JSONArray(f.lineas.toList()))
                put("widget", f.enWidget)
            })
        }
    }.toString()

    suspend fun cambiarFavoritos(context: Context, cambio: (List<Favorito>) -> List<Favorito>) {
        context.almacen.edit { it[FAVORITOS] = escribirFavoritos(cambio(leerFavoritos(it[FAVORITOS]))) }
    }

    suspend fun alternarFavorito(context: Context, numero: Int) = cambiarFavoritos(context) { lista ->
        if (lista.any { it.numero == numero }) lista.filterNot { it.numero == numero } else lista + Favorito(numero)
    }

    suspend fun guardarFavorito(context: Context, favorito: Favorito) = cambiarFavoritos(context) { lista ->
        lista.map { if (it.numero == favorito.numero) favorito else it }
    }

    suspend fun moverFavorito(context: Context, numero: Int, desplazamiento: Int) = cambiarFavoritos(context) { lista ->
        val i = lista.indexOfFirst { it.numero == numero }
        val j = (i + desplazamiento).coerceIn(0, lista.lastIndex)
        if (i < 0 || i == j) lista else lista.toMutableList().apply { add(j, removeAt(i)) }
    }

    // ---- Ajustes ----

    fun ajustes(context: Context): Flow<Ajustes> = context.almacen.data.map { p ->
        val d = Ajustes()
        Ajustes(
            tema = p[TEMA]?.let { runCatching { ModoTema.valueOf(it) }.getOrNull() } ?: d.tema,
            colorDinamico = p[DINAMICO] ?: d.colorDinamico,
            negroPuro = p[NEGRO] ?: d.negroPuro,
            colorPropio = p[COLOR] ?: d.colorPropio,
            intervaloWidget = p[INTERVALO] ?: d.intervaloWidget,
            refrescoApp = p[REFRESCO] ?: d.refrescoApp,
            lineasPorParadaWidget = p[LINEAS_WIDGET] ?: d.lineasPorParadaWidget,
            segundaLlegada = p[SEGUNDA] ?: d.segundaLlegada,
            horaLlegada = p[HORA] ?: d.horaLlegada,
            metrosTransbordo = p[METROS_TRANSBORDO] ?: d.metrosTransbordo,
            minutosTransbordo = p[MINUTOS_TRANSBORDO] ?: d.minutosTransbordo,
            estiloMapa = p[ESTILO_MAPA]?.let { runCatching { EstiloMapa.valueOf(it) }.getOrNull() } ?: d.estiloMapa,
        )
    }

    suspend fun guardarAjustes(context: Context, a: Ajustes) {
        context.almacen.edit { p ->
            p[TEMA] = a.tema.name
            p[DINAMICO] = a.colorDinamico
            p[NEGRO] = a.negroPuro
            p[COLOR] = a.colorPropio
            p[INTERVALO] = a.intervaloWidget
            p[REFRESCO] = a.refrescoApp
            p[LINEAS_WIDGET] = a.lineasPorParadaWidget
            p[SEGUNDA] = a.segundaLlegada
            p[HORA] = a.horaLlegada
            p[METROS_TRANSBORDO] = a.metrosTransbordo
            p[MINUTOS_TRANSBORDO] = a.minutosTransbordo
            p[ESTILO_MAPA] = a.estiloMapa.name
        }
    }

    // ---- Tarjeta y transbordo ----

    fun tarjeta(context: Context): Flow<Tarjeta> = context.almacen.data.map { p ->
        Tarjeta(
            saldo = p[SALDO] ?: 0,
            precio = p[PRECIO] ?: 40,
            configurada = p[TARJETA_LISTA] ?: false,
            movimientos = leerMovimientos(p[MOVIMIENTOS]),
            transbordoDesde = p[TRANSBORDO] ?: 0,
        )
    }

    private fun leerMovimientos(json: String?): List<Movimiento> = runCatching {
        val a = JSONArray(json ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Movimiento(o.getLong("f"), TipoMovimiento.valueOf(o.getString("t")), o.getInt("c"), o.getInt("s"))
        }
    }.getOrDefault(emptyList())

    private fun escribirMovimientos(lista: List<Movimiento>): String = JSONArray().apply {
        lista.take(200).forEach { m ->
            put(JSONObject().put("f", m.fecha).put("t", m.tipo.name).put("c", m.centimos).put("s", m.saldo))
        }
    }.toString()

    private suspend fun apuntar(context: Context, tipo: TipoMovimiento, centimos: Int, nuevoSaldo: (Int) -> Int,
                                extra: (androidx.datastore.preferences.core.MutablePreferences) -> Unit = {}) {
        context.almacen.edit { p ->
            val saldo = nuevoSaldo(p[SALDO] ?: 0)
            p[SALDO] = saldo
            p[TARJETA_LISTA] = true
            p[MOVIMIENTOS] = escribirMovimientos(
                listOf(Movimiento(System.currentTimeMillis(), tipo, centimos, saldo)) + leerMovimientos(p[MOVIMIENTOS])
            )
            extra(p)
        }
    }

    /** Fija el saldo a mano (saldo inicial o corrección después de mirarlo en una máquina). */
    suspend fun fijarSaldo(context: Context, centimos: Int) =
        apuntar(context, TipoMovimiento.AJUSTE, centimos, { centimos })

    suspend fun recargar(context: Context, centimos: Int) =
        apuntar(context, TipoMovimiento.RECARGA, centimos, { it + centimos })

    /** Paga un billete: resta el precio y empieza a contar el tiempo de transbordo gratis. */
    suspend fun pagarBillete(context: Context) {
        val precio = tarjeta(context).first().precio
        apuntar(context, TipoMovimiento.PAGO, -precio, { it - precio }) { it[TRANSBORDO] = System.currentTimeMillis() }
    }

    /** Sube a otro autobús dentro del tiempo de transbordo: no cuesta nada, pero queda apuntado. */
    suspend fun usarTransbordo(context: Context) =
        apuntar(context, TipoMovimiento.TRANSBORDO, 0, { it })

    suspend fun fijarPrecio(context: Context, centimos: Int) {
        context.almacen.edit { it[PRECIO] = centimos }
    }

    suspend fun deshacerUltimo(context: Context) {
        context.almacen.edit { p ->
            val lista = leerMovimientos(p[MOVIMIENTOS])
            val ultimo = lista.firstOrNull() ?: return@edit
            val resto = lista.drop(1)
            p[MOVIMIENTOS] = escribirMovimientos(resto)
            p[SALDO] = resto.firstOrNull()?.saldo ?: ((p[SALDO] ?: 0) - ultimo.centimos)
            if (ultimo.tipo == TipoMovimiento.PAGO) {
                p[TRANSBORDO] = resto.firstOrNull { it.tipo == TipoMovimiento.PAGO }?.fecha ?: 0L
            }
        }
    }

    /** Empieza la cuenta atrás de transbordo sin tocar el saldo (por ejemplo, si pagaste de otra forma). */
    suspend fun empezarTransbordo(context: Context) {
        context.almacen.edit { it[TRANSBORDO] = System.currentTimeMillis() }
    }

    suspend fun cancelarTransbordo(context: Context) {
        context.almacen.edit { it[TRANSBORDO] = 0L }
    }
}

/** Dinero en céntimos → «12,40 €». */
fun euros(centimos: Int): String {
    val signo = if (centimos < 0) "−" else ""
    val a = kotlin.math.abs(centimos)
    return "$signo${a / 100},${(a % 100).toString().padStart(2, '0')} €"
}
