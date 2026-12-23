package com.atajosbotones.app.lanzadera

import android.content.ComponentName
import android.content.Context
import com.atajosbotones.app.logica.Modos
import com.atajosbotones.app.logica.Momento
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.provider.MediaStore
import android.util.TypedValue

fun Context.dp(v: Int): Int = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
fun Context.dpf(v: Float): Float = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

/** Preferencias de Lanzadera (SharedPreferences «lanzadera»). */
object Ajustes {
    // Cada zona con su propia cuadrícula.
    const val COLUMNAS = "columnas" // pantalla de inicio
    const val FILAS = "filas"
    const val NOMBRES_INICIO = "nombres_inicio"
    const val ICONO_INICIO = "icono_inicio" // tamaño en % (100 = normal)
    const val COLUMNAS_DOCK = "columnas_dock"
    const val COLUMNAS_CAJON = "columnas_cajon"
    const val NOMBRES_CAJON = "nombres_cajon"
    const val ICONO_CAJON = "icono_cajon"
    const val TEMATICOS = "tematicos"
    const val CATAPULT_YOU = "catapult_you"
    const val DOCK_DESLIZAR = "dock_deslizar" // deslizar hacia arriba sobre un icono del dock: su acción
    const val MENOS_UNO = "menos_uno" // pantalla −1 a la izquierda de la primera página
    const val PAQUETE_ICONOS = "paquete_iconos"
    const val DESLIZAR_ABAJO = "deslizar_abajo" // 0 centro de control · 1 buscador · 2 notificaciones
    const val VISTAZO_ALARMA = "vistazo_alarma"
    const val VISTAZO_CARGA = "vistazo_carga"
    const val VISTAZO_TIEMPO = "vistazo_tiempo"
    const val SUGERENCIAS = "sugerencias"
    const val INICIO = "inicio" // página 0; las demás, «inicio:1», «inicio:2»…
    const val MOMENTOS = "momentos" // cuándo se ve cada página (una por línea, ver Momento)
    const val PAGINAS = "paginas" // cuántas páginas tiene la pantalla de inicio
    const val DOCK = "dock"
    const val OCULTAS = "ocultas"
    /** Notificaciones escondidas en el panel de Catapult: «paquete» (toda la app) o «paquete|canal». */
    const val NOTIF_OCULTAS = "notif_ocultas"
    const val MOSAICOS = "mosaicos"
    const val CONFIGURADO = "configurado"
    const val VISTAZO = "vistazo" // «De un vistazo» (fecha) encima de la rejilla
    const val BLOQUEAR_PANEL = "bloquear_panel" // con Shizuku: el panel de HyperOS no baja en la pantalla de inicio
    const val SIN_ISLA = "sin_isla" // con Shizuku: las apps no pueden mandar nada a la isla de HyperOS
    const val GESTOS_NAVEGACION = "gestos_navegacion" // gestos de Catapult: arriba = inicio, mantener = recientes, bordes = atrás
    const val RECIENTES_CATAPULT = "recientes_catapult" // las recientes con el estilo de Catapult (con Shizuku)
    const val SALTO_APPS = "salto_apps" // deslizar de lado abajo: pasar de una app reciente a otra (con Shizuku)
    const val RODEAR = "rodear" // mantener el dedo en la barra de abajo: «Rodear para buscar» de Google
    const val NUDILLO = "nudillo" // dos golpes con el nudillo en la pantalla: lo mismo
    const val INICIO_BLOQUEADO = "inicio_bloqueado" // no se puede mover, añadir ni quitar nada de la pantalla de inicio
    const val OCULTAR_BOTONES = "ocultar_botones" // quitar la barra de botones del sistema (con los gestos de Catapult)
    const val PANELES_EN_APPS = "paneles_en_apps" // las notificaciones y el centro de control de Catapult en cualquier app
    const val MANTENER_INICIO = "mantener_inicio" // con Shizuku: si el sistema cambia de launcher, se vuelve a Lanzadera
    const val ERA_INICIO = "era_inicio"
    const val ULTIMA_COPIA = "ultima_copia_hyperos" // resultado de la última copia de la pantalla de HyperOS
    const val BARRA = "barra" // barra de abajo: 0 la de Google (como en HyperOS) · 1 la del Buscador · 2 ninguna
    const val BARRA_WIDGET = "barra_widget" // id del widget de la barra de Google
    const val GESTO_BUSCADOR = "gesto_buscador" // deslizar hacia abajo por el centro abre el Buscador
    const val INSIGNIAS = "insignias" // globos con el número de notificaciones en los iconos
    const val GESTO_DOBLE = "gesto_doble" // doble toque en un hueco (ver AccionesInicio)
    const val GESTO_DOS_ABAJO = "gesto_dos_abajo" // deslizar con dos dedos hacia abajo
    const val GESTO_DOS_ARRIBA = "gesto_dos_arriba" // deslizar con dos dedos hacia arriba
    /** Prefijo de cada carpeta: «carpeta:id» → nombre y, debajo, una clave por línea. */
    const val CARPETA = "carpeta:"
    /** Prefijo de los iconos cambiados a mano: «icono:a:paquete/clase» → «paquete_de_iconos|drawable». */
    const val ICONO = "icono:"

    /** Sube con cada cambio de aspecto: la pantalla de inicio se reconstruye al volver. */
    @Volatile
    var cambios = 0

    fun sp(c: Context): SharedPreferences = c.getSharedPreferences("lanzadera", Context.MODE_PRIVATE)

    private val booleanos = mapOf(
        NOMBRES_INICIO to true,
        NOMBRES_CAJON to true,
        TEMATICOS to false,
        CATAPULT_YOU to true,
        DOCK_DESLIZAR to true,
        MENOS_UNO to true,
        VISTAZO_ALARMA to true,
        VISTAZO_CARGA to true,
        VISTAZO_TIEMPO to true,
        SUGERENCIAS to true,
        VISTAZO to true,
        BLOQUEAR_PANEL to true,
        PANELES_EN_APPS to true,
        RECIENTES_CATAPULT to true,
        SALTO_APPS to true,
        RODEAR to true,
        MANTENER_INICIO to true,
        GESTO_BUSCADOR to true,
        INSIGNIAS to true,
    )
    private val enteros = mapOf(
        COLUMNAS to 5,
        FILAS to 5,
        ICONO_INICIO to 100,
        COLUMNAS_DOCK to 5,
        COLUMNAS_CAJON to 5,
        ICONO_CAJON to 100,
        DESLIZAR_ABAJO to 0,
        PAGINAS to 1,
    )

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

    fun notifOcultas(c: Context): Set<String> = sp(c).getStringSet(NOTIF_OCULTAS, emptySet()) ?: emptySet()

    fun ocultarNotif(c: Context, clave: String, si: Boolean) {
        val nuevo = notifOcultas(c).toMutableSet()
        if (si) nuevo.add(clave) else nuevo.remove(clave)
        sp(c).edit().putStringSet(NOTIF_OCULTAS, nuevo).apply()
    }

    fun ocultas(c: Context): Set<String> = sp(c).getStringSet(OCULTAS, emptySet()) ?: emptySet()

    fun ocultar(c: Context, clave: String, si: Boolean) {
        val nuevo = ocultas(c).toMutableSet()
        if (si) nuevo.add(clave) else nuevo.remove(clave)
        sp(c).edit().putStringSet(OCULTAS, nuevo).apply()
        cambios++
    }
}

/** Lo que puede haber en la pantalla de inicio o en el dock. */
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

    /** Una carpeta (su nombre y sus apps se guardan aparte, ver [Carpetas]). */
    data class Carpeta(val id: String) : Elemento() {
        override val clave = "c:$id"
    }

    /** Un widget de otra app (su id del sistema). */
    data class Widget(val id: Int) : Elemento() {
        override val clave = "w:$id"
    }

    /** Varios widgets en el mismo hueco (ver [PilaWidgets]); siempre dos o más. */
    data class Pila(val ids: List<Int>) : Elemento() {
        override val clave = "p:" + ids.joinToString(",")
    }

    /** Apps y accesos: lo único que puede ir dentro de una carpeta. */
    val esIcono get() = this is App || this is Atajo
    val esWidget get() = this is Widget || this is Pila

    /** Los widgets del sistema que lleva (uno, varios si es una pila o ninguno). */
    val widgets: List<Int>
        get() = when (this) {
            is Widget -> listOf(id)
            is Pila -> ids
            else -> emptyList()
        }

    companion object {
        /** Un widget suelto o una pila, según cuántos sean. */
        fun deWidgets(ids: List<Int>): Elemento? = when (ids.size) {
            0 -> null
            1 -> Widget(ids[0])
            else -> Pila(ids)
        }

        fun de(s: String): Elemento? = when {
            s.startsWith("p:") -> deWidgets(s.substring(2).split(',').mapNotNull { it.toIntOrNull() })
            s.startsWith("a:") -> ComponentName.unflattenFromString(s.substring(2))?.let { App(it) }
            s.startsWith("s:") -> {
                val r = s.substring(2)
                val i = r.indexOf('/')
                if (i > 0) Atajo(r.substring(0, i), r.substring(i + 1)) else null
            }
            s.startsWith("c:") && s.length > 2 -> Carpeta(s.substring(2))
            s.startsWith("w:") -> s.substring(2).toIntOrNull()?.let { Widget(it) }
            else -> null
        }
    }
}

/**
 * Un elemento colocado en la pantalla de inicio: casilla de arriba a la izquierda ([x], [y]) y cuántas
 * ocupa ([w] × [h]). Las apps ocupan una; las carpetas y los widgets, las que se quiera.
 */
class Pieza(var e: Elemento, var x: Int, var y: Int, var w: Int = 1, var h: Int = 1) {
    /** Fuera de la rejilla (no cabe con las columnas y filas actuales): se guarda, pero no se ve. */
    val fuera get() = x < 0

    fun ocupa(cx: Int, cy: Int) = !fuera && cx >= x && cx < x + w && cy >= y && cy < y + h

    fun choca(ox: Int, oy: Int, ow: Int, oh: Int) = !fuera && ox < x + w && x < ox + ow && oy < y + h && y < oy + oh

    override fun toString() = "$x,$y,$w,$h|${e.clave}"
}

/** Las carpetas: nombre y apps («carpeta:id» en las preferencias). */
object Carpetas {

    fun nombre(c: Context, id: String): String = Ajustes.s(c, Ajustes.CARPETA + id).substringBefore('\n')

    fun apps(c: Context, id: String): MutableList<Elemento> =
        Ajustes.s(c, Ajustes.CARPETA + id).split('\n').drop(1).mapNotNull { Elemento.de(it) }.filter { it.esIcono }.toMutableList()

    fun guardar(c: Context, id: String, nombre: String, apps: List<Elemento>) {
        val texto = (listOf(nombre.replace('\n', ' ')) + apps.map { it.clave }).joinToString("\n")
        Ajustes.sp(c).edit().putString(Ajustes.CARPETA + id, texto).apply()
    }

    fun nueva(c: Context, nombre: String, apps: List<Elemento>): Elemento.Carpeta {
        val id = System.currentTimeMillis().toString(36) + (0..999).random()
        guardar(c, id, nombre, apps)
        return Elemento.Carpeta(id)
    }

    fun borrar(c: Context, id: String) = Ajustes.sp(c).edit().remove(Ajustes.CARPETA + id).apply()
}

/** La pantalla de inicio (piezas) y el dock (una lista de casillas con huecos). */
object Escritorio {

    fun columnas(c: Context) = Ajustes.i(c, Ajustes.COLUMNAS)
    fun filas(c: Context) = Ajustes.i(c, Ajustes.FILAS)

    /** Cuántas páginas tiene la pantalla de inicio (al menos una). */
    fun paginas(c: Context) = Ajustes.i(c, Ajustes.PAGINAS).coerceIn(1, MAX_PAGINAS)

    const val MAX_PAGINAS = 12

    private fun clave(pagina: Int) = if (pagina <= 0) Ajustes.INICIO else Ajustes.INICIO + ":" + pagina

    /** Todas las páginas, cada una con sus piezas. */
    fun todas(c: Context): MutableList<MutableList<Pieza>> = MutableList(paginas(c)) { inicio(c, it) }

    /** Cuándo se ve cada página (como las páginas de los modos de concentración de iOS). */
    fun momentos(c: Context): List<Momento> {
        val l = Ajustes.s(c, Ajustes.MOMENTOS).split('\n')
        return (0 until paginas(c)).map { Momento.de(l.getOrNull(it)) }
    }

    fun guardarMomentos(c: Context, l: List<Momento>) {
        Ajustes.sp(c).edit().putString(Ajustes.MOMENTOS, l.joinToString("\n") { it.texto }).apply()
    }

    /** Las páginas que ahora no toca ver. Nunca todas: si ninguna tocara, se ven las que haya. */
    fun escondidas(c: Context): Set<Int> {
        val m = momentos(c)
        // Con un modo de concentración que elige páginas, manda él; si no, el momento de cada una.
        val delModo = Modos.paginasAhora(c)
        val fuera = m.indices.filter { if (delModo != null) it !in delModo else !m[it].activo() }.toSet()
        return if (fuera.size == m.size) emptySet() else fuera
    }

    /** Añade una página vacía al final y devuelve su número (o -1 si ya hay demasiadas). */
    fun nuevaPagina(c: Context): Int {
        val n = paginas(c)
        if (n >= MAX_PAGINAS) return -1
        Ajustes.sp(c).edit().putString(clave(n), "").putInt(Ajustes.PAGINAS, n + 1).apply()
        return n
    }

    /** Quita una página (lo que tenía se pierde: el que llama libera antes sus widgets y carpetas). */
    fun borrarPagina(c: Context, pagina: Int) {
        val n = paginas(c)
        if (n <= 1 || pagina !in 0 until n) return
        guardarMomentos(c, momentos(c).filterIndexed { i, _ -> i != pagina })
        Modos.alBorrarPagina(c, pagina)
        val sp = Ajustes.sp(c)
        val e = sp.edit()
        for (i in pagina until n - 1) e.putString(clave(i), sp.getString(clave(i + 1), "") ?: "")
        e.remove(clave(n - 1)).putInt(Ajustes.PAGINAS, n - 1).apply()
    }

    /** Cambia una página de sitio (para ordenarlas). */
    fun moverPagina(c: Context, de: Int, a: Int) {
        val n = paginas(c)
        if (de !in 0 until n || a !in 0 until n || de == a) return
        guardarMomentos(c, momentos(c).toMutableList().apply { add(a, removeAt(de)) })
        Modos.alMoverPagina(c, de, a)
        val sp = Ajustes.sp(c)
        val textos = (0 until n).map { sp.getString(clave(it), "") ?: "" }.toMutableList()
        textos.add(a, textos.removeAt(de))
        val e = sp.edit()
        textos.forEachIndexed { i, t -> e.putString(clave(i), t) }
        e.apply()
    }

    /** Lo que hay en una página de la pantalla de inicio, ya acomodado a la rejilla actual. */
    fun inicio(c: Context, pagina: Int = 0): MutableList<Pieza> {
        val texto = Ajustes.s(c, clave(pagina))
        val cols = columnas(c)
        val piezas = mutableListOf<Pieza>()
        val lineas = texto.split('\n')
        if (lineas.any { '|' in it }) {
            for (l in lineas) {
                val i = l.indexOf('|')
                if (i < 0) continue
                val n = l.substring(0, i).split(',').mapNotNull { it.toIntOrNull() }
                val e = Elemento.de(l.substring(i + 1)) ?: continue
                if (n.size == 4) piezas.add(Pieza(e, n[0], n[1], n[2].coerceAtLeast(1), n[3].coerceAtLeast(1)))
            }
        } else {
            // Formato de la build 1: una casilla por línea, de izquierda a derecha y de arriba abajo.
            lineas.forEachIndexed { i, l -> Elemento.de(l)?.let { piezas.add(Pieza(it, i % cols, i / cols)) } }
        }
        acomodar(piezas, cols, filas(c))
        return piezas
    }

    /**
     * Lo que no cabe con la rejilla actual (o se pisa con otra cosa) se mueve a un hueco libre; si no hay,
     * se queda guardado fuera de la vista y vuelve en cuanto haya sitio.
     */
    fun acomodar(piezas: List<Pieza>, cols: Int, filas: Int) {
        val puestas = mutableListOf<Pieza>()
        val pendientes = mutableListOf<Pieza>()
        for (p in piezas) {
            p.w = p.w.coerceIn(1, cols)
            p.h = p.h.coerceIn(1, filas)
            if (!p.fuera && cabe(puestas, p.x, p.y, p.w, p.h, cols, filas, null)) puestas.add(p) else pendientes.add(p)
        }
        for (p in pendientes) {
            val sitio = libre(puestas, cols, filas, p.w, p.h)
            if (sitio != null) {
                p.x = sitio.first
                p.y = sitio.second
                puestas.add(p)
            } else {
                p.x = -1
                p.y = -1
            }
        }
    }

    fun cabe(piezas: List<Pieza>, x: Int, y: Int, w: Int, h: Int, cols: Int, filas: Int, excepto: Pieza?): Boolean {
        if (x < 0 || y < 0 || x + w > cols || y + h > filas) return false
        return piezas.none { it !== excepto && it.choca(x, y, w, h) }
    }

    /** El primer hueco (de arriba abajo y de izquierda a derecha) donde cabe algo de [w] × [h]. */
    fun libre(piezas: List<Pieza>, cols: Int, filas: Int, w: Int, h: Int, excepto: Pieza? = null): Pair<Int, Int>? {
        for (y in 0..filas - h) for (x in 0..cols - w) {
            if (cabe(piezas, x, y, w, h, cols, filas, excepto)) return x to y
        }
        return null
    }

    fun dock(c: Context): MutableList<Elemento?> {
        val tam = Ajustes.i(c, Ajustes.COLUMNAS_DOCK)
        val lista = MutableList<Elemento?>(tam) { null }
        val sobran = mutableListOf<Elemento>()
        Ajustes.s(c, Ajustes.DOCK).split('\n').forEachIndexed { i, p ->
            val e = Elemento.de(p)?.takeIf { !it.esWidget } ?: return@forEachIndexed
            if (i < tam) lista[i] = e else sobran.add(e)
        }
        for (e in sobran) {
            val hueco = lista.indexOf(null)
            if (hueco < 0) break
            lista[hueco] = e
        }
        return lista
    }

    fun guardarInicio(c: Context, piezas: List<Pieza>, pagina: Int = 0) {
        Ajustes.sp(c).edit().putString(clave(pagina), piezas.joinToString("\n")).apply()
    }

    fun guardarDock(c: Context, l: List<Elemento?>) {
        Ajustes.sp(c).edit().putString(Ajustes.DOCK, l.joinToString("\n") { it?.clave ?: "" }).apply()
    }

    /** Todo lo que hay puesto, también dentro de las carpetas. */
    fun todo(c: Context): List<Elemento> {
        val arriba = sueltos(c)
        return arriba + arriba.filterIsInstance<Elemento.Carpeta>().flatMap { Carpetas.apps(c, it.id) }
    }

    /** Lo que está suelto en alguna página o en el dock (sin mirar dentro de las carpetas). */
    fun sueltos(c: Context): List<Elemento> = (0 until paginas(c)).flatMap { p -> inicio(c, p).map { it.e } } + dock(c).filterNotNull()

    /**
     * Pone el elemento en el primer hueco, empezando por la página [desde]; si todas están llenas, en una
     * página nueva. Devuelve la página donde ha quedado, o -1 si ya estaba suelta en alguna página o en el
     * dock (dentro de una carpeta no cuenta: se puede tener también fuera, como en HyperOS).
     */
    fun anadir(c: Context, e: Elemento, desde: Int = 0): Int {
        if (sueltos(c).any { it.clave == e.clave }) return -1
        return colocar(c, e, desde)
    }

    /** Como [anadir], pero sin mirar si ya estaba. -1 solo si no cabe ni en una página nueva. */
    fun colocar(c: Context, e: Elemento, desde: Int = 0, w: Int = 1, h: Int = 1): Int {
        val n = paginas(c)
        val fuera = escondidas(c)
        val orden = (0 until n).filter { it !in fuera || it == desde }.sortedBy { (it - desde + n) % n }
        for (p in orden + listOf(-1)) {
            val pagina = if (p >= 0) p else nuevaPagina(c).takeIf { it >= 0 } ?: return -1
            val piezas = inicio(c, pagina)
            val sitio = libre(piezas, columnas(c), filas(c), w, h) ?: continue
            piezas.add(Pieza(e, sitio.first, sitio.second, w, h))
            guardarInicio(c, piezas, pagina)
            return pagina
        }
        return -1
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
        val dock = MutableList<Elemento?>(Ajustes.i(c, Ajustes.COLUMNAS_DOCK)) { null }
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
