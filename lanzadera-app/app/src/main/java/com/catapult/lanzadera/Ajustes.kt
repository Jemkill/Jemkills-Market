package com.catapult.lanzadera

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.util.TypedValue

fun Context.dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
fun Context.dpf(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

/** Preferencias de Lanzadera (SharedPreferences «lanzadera»). */
object Ajustes {
    const val COLUMNAS = "columnas"
    const val FILAS = "filas"
    const val NOMBRES_INICIO = "nombres_inicio"
    const val TEMATICOS = "tematicos"
    const val PAQUETE_ICONOS = "paquete_iconos"
    const val DESLIZAR_ABAJO = "deslizar_abajo" // 0 centro de control · 1 buscador · 2 notificaciones
    const val VISTAZO_ALARMA = "vistazo_alarma"
    const val VISTAZO_CARGA = "vistazo_carga"
    const val SUGERENCIAS = "sugerencias"
    const val INICIO = "inicio"
    const val DOCK = "dock"
    const val OCULTAS = "ocultas"
    const val MOSAICOS = "mosaicos"
    const val CONFIGURADO = "configurado"
    /** Prefijo de los iconos cambiados a mano: «icono:a:paquete/clase» → «paquete_de_iconos|drawable». */
    const val ICONO = "icono:"

    /** Sube con cada cambio de aspecto: la pantalla de inicio se reconstruye al volver. */
    @Volatile
    var cambios = 0

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences("lanzadera", Context.MODE_PRIVATE)

    private val booleanos = mapOf(
        NOMBRES_INICIO to true,
        TEMATICOS to false,
        VISTAZO_ALARMA to true,
        VISTAZO_CARGA to true,
        SUGERENCIAS to true,
    )
    private val enteros = mapOf(COLUMNAS to 5, FILAS to 5, DESLIZAR_ABAJO to 0)

    fun b(c: Context, k: String) = sp(c).getBoolean(k, booleanos[k] ?: false)
    fun i(c: Context, k: String) = sp(c).getInt(k, enteros[k] ?: 0)
    fun s(c: Context, k: String) = sp(c).getString(k, "") ?: ""

    fun poner(c: Context, k: String, v: Any) {
        val e = sp(c).edit()
        when (v) {
            is Boolean -> e.putBoolean(k, v)
            is Int -> e.putInt(k, v)
            is String -> e.putString(k, v)
        }
        e.apply()
        cambios++
    }

    fun ocultas(c: Context): Set<String> = sp(c).getStringSet(OCULTAS, emptySet()) ?: emptySet()

    fun ocultar(c: Context, clave: String, si: Boolean) {
        val nuevo = ocultas(c).toMutableSet()
        if (si) nuevo.add(clave) else nuevo.remove(clave)
        sp(c).edit().putStringSet(OCULTAS, nuevo).apply()
        cambios++
    }
}

/** Lo que puede haber en una casilla de la pantalla de inicio o del dock. */
sealed class Elemento {
    abstract val clave: String

    /** Una app. Su clave coincide con la del Buscador («app:…» → aquí «a:…»). */
    data class App(val cn: ComponentName) : Elemento() {
        override val clave = "a:" + cn.flattenToString()
        val claveBuscador get() = "app:" + cn.flattenToString()
    }

    /** Un acceso directo fijado por otra app (Chrome, Iconos de Catapult…). */
    data class Atajo(val paquete: String, val id: String) : Elemento() {
        override val clave = "s:$paquete/$id"
    }

    companion object {
        fun de(s: String): Elemento? = when {
            s.startsWith("a:") -> ComponentName.unflattenFromString(s.substring(2))?.let { App(it) }
            s.startsWith("s:") -> {
                val r = s.substring(2)
                val i = r.indexOf('/')
                if (i > 0) Atajo(r.substring(0, i), r.substring(i + 1)) else null
            }
            else -> null
        }
    }
}

/** Casillas de la pantalla de inicio y del dock (una lista con huecos). */
object Escritorio {

    fun inicio(c: Context): MutableList<Elemento?> = leer(c, Ajustes.INICIO, tamInicio(c))
    fun dock(c: Context): MutableList<Elemento?> = leer(c, Ajustes.DOCK, Ajustes.i(c, Ajustes.COLUMNAS))

    fun tamInicio(c: Context) = Ajustes.i(c, Ajustes.COLUMNAS) * Ajustes.i(c, Ajustes.FILAS)

    private fun leer(c: Context, k: String, tam: Int): MutableList<Elemento?> {
        val partes = Ajustes.s(c, k).split('\n')
        val lista = MutableList<Elemento?>(tam) { null }
        // Si se reduce la rejilla, lo que no cabe se mueve a los huecos libres.
        val sobran = mutableListOf<Elemento>()
        partes.forEachIndexed { i, p ->
            val e = Elemento.de(p) ?: return@forEachIndexed
            if (i < tam) lista[i] = e else sobran.add(e)
        }
        for (e in sobran) {
            val hueco = lista.indexOf(null)
            if (hueco < 0) break
            lista[hueco] = e
        }
        return lista
    }

    fun guardarInicio(c: Context, l: List<Elemento?>) = guardar(c, Ajustes.INICIO, l)
    fun guardarDock(c: Context, l: List<Elemento?>) = guardar(c, Ajustes.DOCK, l)

    private fun guardar(c: Context, k: String, l: List<Elemento?>) {
        Ajustes.sp(c).edit().putString(k, l.joinToString("\n") { it?.clave ?: "" }).apply()
    }

    /** Pone el elemento en el primer hueco de la pantalla de inicio. false si no cabe o ya estaba. */
    fun anadir(c: Context, e: Elemento): Boolean {
        val l = inicio(c)
        if (l.any { it?.clave == e.clave } || dock(c).any { it?.clave == e.clave }) return false
        val hueco = l.indexOf(null)
        if (hueco < 0) return false
        l[hueco] = e
        guardarInicio(c, l)
        return true
    }

    /** Primera vez: el dock con teléfono, mensajes, navegador, tienda y cámara, como un Pixel recién estrenado. */
    fun prepararPrimeraVez(c: Context) {
        if (Ajustes.b(c, Ajustes.CONFIGURADO)) return
        val pm = c.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MARKET),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
        val dock = MutableList<Elemento?>(Ajustes.i(c, Ajustes.COLUMNAS)) { null }
        var n = 0
        for (it in intents) {
            if (n >= dock.size) break
            val paquete = try {
                pm.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
            } catch (_: Exception) {
                null
            } ?: continue
            if (paquete == "android") continue // «Elegir app»: no hay predeterminada
            val cn = pm.getLaunchIntentForPackage(paquete)?.component ?: continue
            if (dock.any { (it as? Elemento.App)?.cn == cn }) continue
            dock[n++] = Elemento.App(cn)
        }
        guardarDock(c, dock)
        Ajustes.sp(c).edit().putBoolean(Ajustes.CONFIGURADO, true).apply()
    }
}
