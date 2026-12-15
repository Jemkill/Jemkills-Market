package com.catapult.lanzadera

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Process
import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader
import java.text.Normalizer
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Copia la pantalla de inicio de HyperOS en Lanzadera: misma rejilla, mismas apps en el mismo sitio, las
 * carpetas (con su nombre, sus apps y su tamaño), el dock y los widgets.
 *
 * El launcher de HyperOS guarda todo en una base de datos que solo él puede leer (pide un permiso de
 * sistema). Así que se hace como lo haría una persona, con Shizuku: se abre la pantalla de HyperOS, se
 * «lee» lo que hay en ella (`uiautomator dump`, lo que usan los lectores de pantalla), se abre cada carpeta
 * para ver qué tiene y, de `dumpsys appwidget`, se sacan qué widgets exactos tiene puestos.
 * Comprobado con ADB en un POCO con HyperOS 4 (rejilla 5 × 8).
 */
object ImportarHyperOS {

    private const val LAUNCHER = "com.miui.home/.launcher.Launcher"
    private const val VOLCADO = "/data/local/tmp/lanzadera-inicio.xml"
    private const val MIUI = "com.miui.home"
    private const val ROL = "android.app.role.HOME"

    /** Si se le ha prestado a HyperOS el papel de pantalla de inicio durante la copia. */
    @Volatile
    private var prestado = false

    class Resultado(
        val apps: Int,
        val carpetas: Int,
        val widgets: Int,
        val sinEncontrar: List<String>,
        val error: String? = null,
    ) {
        fun resumen(): String = error ?: buildString {
            append("$apps apps, $carpetas carpetas y $widgets widgets copiados.")
            if (sinEncontrar.isNotEmpty()) append(" No encontradas: ${sinEncontrar.distinct().joinToString(", ")}.")
        }
    }

    // ------------------------------------------------------------------ lo que se lee de la pantalla

    private class Nodo(val atributos: Map<String, String>) {
        val hijos = mutableListOf<Nodo>()
        val id get() = atributos["resource-id"].orEmpty().substringAfter(":id/", "")
        val desc get() = atributos["content-desc"].orEmpty().trim()
        val clase get() = atributos["class"].orEmpty()
        val limites: Rect by lazy {
            val n = Regex("-?\\d+").findAll(atributos["bounds"].orEmpty()).map { it.value.toInt() }.toList()
            if (n.size == 4) Rect(n[0], n[1], n[2], n[3]) else Rect()
        }

        fun todos(): Sequence<Nodo> = sequence {
            yield(this@Nodo)
            for (h in hijos) yieldAll(h.todos())
        }

        fun buscar(id: String): Nodo? = todos().firstOrNull { it.id == id }
    }

    private fun leer(xml: String): Nodo? {
        val p = Xml.newPullParser()
        p.setInput(StringReader(xml))
        val pila = ArrayDeque<Nodo>()
        var raiz: Nodo? = null
        while (true) {
            when (p.next()) {
                XmlPullParser.START_TAG -> if (p.name == "node" || p.name == "hierarchy") {
                    val a = HashMap<String, String>()
                    for (i in 0 until p.attributeCount) a[p.getAttributeName(i)] = p.getAttributeValue(i)
                    val n = Nodo(a)
                    pila.lastOrNull()?.hijos?.add(n) ?: run { raiz = n }
                    pila.addLast(n)
                }
                XmlPullParser.END_TAG -> if (p.name == "node" || p.name == "hierarchy") pila.removeLastOrNull()
                XmlPullParser.END_DOCUMENT -> return raiz
            }
        }
    }

    /** Lo que hay ahora en pantalla (con reintentos: uiautomator falla si algo se está animando). */
    private fun volcar(): Nodo? {
        repeat(3) {
            val s = try {
                Consola.ejecutar("uiautomator dump $VOLCADO >/dev/null 2>&1; cat $VOLCADO; rm -f $VOLCADO")
            } catch (_: Throwable) {
                ""
            }
            val i = s.indexOf("<?xml")
            if (i >= 0) {
                try {
                    return leer(s.substring(i))
                } catch (_: Exception) {
                }
            }
            Thread.sleep(700)
        }
        return null
    }

    private fun sh(orden: String) {
        try {
            Consola.ejecutar(orden)
        } catch (_: Throwable) {
        }
    }

    // ------------------------------------------------------------------ apps por su nombre

    private fun normal(s: String) = Normalizer.normalize(s.trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    private class Buscador {
        private val exactas = HashMap<String, ComponentName>()

        init {
            for (a in Apps.lista) exactas.putIfAbsent(normal(a.etiqueta), a.cn)
        }

        fun app(nombre: String): Elemento.App? {
            val n = normal(nombre)
            if (n.isEmpty()) return null
            exactas[n]?.let { return Elemento.App(it) }
            // Por si HyperOS acorta o cambia un poco el nombre.
            return exactas.entries.firstOrNull { it.key.startsWith(n) || n.startsWith(it.key) }?.let { Elemento.App(it.value) }
        }
    }

    // ------------------------------------------------------------------ copiar

    /** Bloquea (llamar en segundo plano). Necesita Shizuku listo. */
    fun copiar(c: Context): Resultado = try {
        copiarYa(c)
    } catch (e: Throwable) {
        if (prestado) volver(c) // que no se quede HyperOS como pantalla de inicio
        throw e
    }

    private fun copiarYa(c: Context): Resultado {
        if (!Apps.cargadas) return Resultado(0, 0, 0, emptyList(), "La lista de apps aún se está cargando; prueba en unos segundos.")
        val buscador = Buscador()
        val sinEncontrar = mutableListOf<String>()
        // Los widgets se ponen sin preguntar, con el mismo permiso que les dará Shizuku.
        sh("appwidget grantbind --package ${c.packageName} --user current")

        // Si Lanzadera es la pantalla de inicio, HyperOS no deja ver la suya (se abre y se esconde al momento):
        // se le devuelve un momento el papel de pantalla de inicio y al terminar se recupera.
        prestado = Guardian.esInicio(c)
        if (prestado) sh("cmd role add-role-holder --user 0 $ROL $MIUI; sleep 1; input keyevent 3; sleep 2")
        else sh("am start -W -n $LAUNCHER >/dev/null 2>&1; sleep 2")
        val pantalla = volcar()
        val contenido = pantalla?.buscar("screen_content")
        if (pantalla == null || contenido == null) {
            volver(c)
            return Resultado(0, 0, 0, emptyList(), "No se ha podido leer la pantalla de inicio de HyperOS.")
        }

        // Rejilla: columnas de los ajustes de HyperOS; el tamaño de casilla, de lo que hay puesto.
        val cols = try {
            Consola.ejecutar("settings get system miui_home_screen_columns_size").trim().toInt()
        } catch (_: Exception) {
            0
        }
        val hijos = contenido.hijos.filter { it.limites.width() > 0 && it.limites.height() > 0 }
        if (hijos.isEmpty()) {
            volver(c)
            return Resultado(0, 0, 0, emptyList(), "La pantalla de inicio de HyperOS está vacía.")
        }
        val izq = hijos.minOf { it.limites.left }
        val der = hijos.maxOf { it.limites.right }
        val minAncho = hijos.minOf { it.limites.width() }.toFloat()
        val celdaW = (der - izq) / ((der - izq) / minAncho).roundToInt().coerceAtLeast(1).toFloat()
        val columnas = if (cols in 3..8) cols else ((contenido.limites.width()) / celdaW).toInt().coerceIn(3, 7)
        val origenX = contenido.limites.centerX() - columnas * celdaW / 2f
        val celdaH = hijos.minOf { it.limites.height() }.toFloat()
        val origenY = contenido.limites.top.toFloat()
        val paginador = pantalla.todos().firstOrNull { it.clase.endsWith("SeekBar") || it.desc.startsWith("Página") }
        val dock = pantalla.buscar("hotseat")
        val limiteAbajo = listOfNotNull(paginador?.limites?.top, dock?.limites?.top, contenido.limites.bottom).minOrNull()!!
        val filas = ((limiteAbajo - origenY) / celdaH).roundToInt().coerceIn(3, 8)

        val piezas = mutableListOf<Pieza>()
        val widgetsPendientes = mutableListOf<Pair<String, Pieza>>()
        var apps = 0
        var carpetas = 0

        fun carpeta(nodo: Nodo, marco: Rect): Elemento.Carpeta? {
            // Se abre tocándola, se lee y se cierra con «atrás».
            sh("input tap ${marco.centerX()} ${marco.centerY()}; sleep 1.2")
            val abierta = volcar()
            sh("input keyevent 4; sleep 0.8")
            val nombres = abierta?.buscar("folder_grid_view")?.todos()?.filter { it.id == "icon_icon" }?.map { it.desc }?.toList()
                ?: nodo.todos().drop(1).map { it.desc }.filter { it.isNotEmpty() }.toList() // lo que se ve desde fuera
            val dentro = nombres.mapNotNull { n -> buscador.app(n).also { if (it == null) sinEncontrar.add(n) } }.distinctBy { it.clave }
            if (dentro.isEmpty()) return null
            carpetas++
            apps += dentro.size
            return Carpetas.nueva(c, nodo.desc.ifEmpty { "Carpeta" }, dentro)
        }

        for (h in hijos) {
            val r = h.limites
            val x = ((r.left - origenX) / celdaW).roundToInt()
            val y = ((r.top - origenY) / celdaH).roundToInt()
            val w = (r.width() / celdaW).roundToInt().coerceAtLeast(1)
            val alto = (r.height() / celdaH).roundToInt().coerceAtLeast(1)
            val nodoCarpeta = h.todos().firstOrNull { it.id == "folder" }
            val nodoWidget = h.todos().firstOrNull { it.id == "widget_container" }
            when {
                nodoCarpeta != null -> carpeta(nodoCarpeta, r)?.let { piezas.add(Pieza(it, x, y, w, alto)) }
                nodoWidget != null -> widgetsPendientes.add(h.desc.ifEmpty { nodoWidget.desc } to Pieza(Elemento.Widget(-1), x, y, w, alto))
                else -> {
                    val nombre = h.todos().map { it.desc }.firstOrNull { it.isNotEmpty() } ?: continue
                    val app = buscador.app(nombre)
                    if (app == null) sinEncontrar.add(nombre) else {
                        piezas.add(Pieza(app, x, y))
                        apps++
                    }
                }
            }
        }

        // El dock, de izquierda a derecha.
        val enDock = mutableListOf<Elemento>()
        dock?.hijos?.sortedBy { it.limites.left }?.forEach { h ->
            val nodoCarpeta = h.todos().firstOrNull { it.id == "folder" }
            if (nodoCarpeta != null) {
                carpeta(nodoCarpeta, h.limites)?.let { enDock.add(it) }
            } else {
                val nombre = h.todos().map { it.desc }.firstOrNull { it.isNotEmpty() } ?: return@forEach
                val app = buscador.app(nombre)
                if (app == null) sinEncontrar.add(nombre) else {
                    enDock.add(app)
                    apps++
                }
            }
        }

        // Los widgets: de los que tiene puestos HyperOS, el de la misma app y tamaño parecido.
        var widgets = 0
        val disponibles = widgetsDeHyperOS(c).toMutableList()
        for ((nombre, p) in widgetsPendientes) {
            val info = elegirWidget(c, disponibles, nombre, p.w * celdaW, p.h * celdaH)
            if (info == null) {
                sinEncontrar.add("widget $nombre")
                continue
            }
            disponibles.remove(info)
            val id = try {
                Widgets.reservar(c)
            } catch (_: Exception) {
                continue
            }
            if (Widgets.vincular(c, id, info)) {
                p.e = Elemento.Widget(id)
                piezas.add(p)
                widgets++
            } else {
                Widgets.borrar(c, id)
                sinEncontrar.add("widget $nombre (sin permiso)")
            }
        }

        volver(c)
        guardar(c, piezas, enDock, columnas, filas)
        return Resultado(apps, carpetas, widgets, sinEncontrar)
    }

    private fun volver(c: Context) {
        if (prestado) {
            sh("cmd role add-role-holder --user 0 $ROL ${c.packageName}; sleep 1")
            prestado = false
        }
        sh("am start -n ${c.packageName}/${InicioActivity::class.java.name} >/dev/null 2>&1")
    }

    /** Los widgets que tiene puestos el launcher de HyperOS (salvo la barra de Google del dock, que Lanzadera ya tiene). */
    private fun widgetsDeHyperOS(c: Context): List<AppWidgetProviderInfo> {
        val texto = try {
            Consola.ejecutar("dumpsys appwidget")
        } catch (_: Throwable) {
            return emptyList()
        }
        val instalados = try {
            Widgets.gestor(c).getInstalledProvidersForProfile(Process.myUserHandle()).associateBy { it.provider }
        } catch (_: Exception) {
            return emptyList()
        }
        val lista = mutableListOf<AppWidgetProviderInfo>()
        val bloques = texto.substringAfter("Widgets:", "").substringBefore("Hosts:").split(Regex("\\n\\s+\\[\\d+] id="))
        for (b in bloques) {
            if (!b.contains("pkg:com.miui.home}")) continue
            val cmp = Regex("cmp:ComponentInfo\\{([^}]+)}").find(b)?.groupValues?.get(1) ?: continue
            val cn = ComponentName.unflattenFromString(cmp) ?: continue
            if (cn.className.endsWith("SearchWidgetProvider")) continue
            instalados[cn]?.let { lista.add(it) }
        }
        return lista
    }

    private fun elegirWidget(c: Context, lista: List<AppWidgetProviderInfo>, nombre: String, ancho: Float, alto: Float): AppWidgetProviderInfo? {
        val pm = c.packageManager
        val n = normal(nombre)
        val candidatos = lista.filter { info ->
            val app = try {
                normal(pm.getApplicationLabel(pm.getApplicationInfo(info.provider.packageName, 0)).toString())
            } catch (_: Exception) {
                ""
            }
            val propio = try {
                normal(info.loadLabel(pm) ?: "")
            } catch (_: Exception) {
                ""
            }
            n.isNotEmpty() && (app == n || propio == n || app.startsWith(n) || n.startsWith(app.ifEmpty { "\u0000" }))
        }
        // Si la misma app tiene varios (Tesela: reloj y calendario), el de tamaño más parecido.
        return candidatos.minByOrNull { abs(it.minWidth - ancho) / ancho + abs(it.minHeight - alto) / alto }
    }

    private fun guardar(c: Context, piezas: MutableList<Pieza>, enDock: List<Elemento>, columnas: Int, filas: Int) {
        // Fuera lo que había: sus widgets y carpetas (las apps siguen en el cajón).
        for (p in Escritorio.inicio(c)) {
            when (val e = p.e) {
                is Elemento.Widget -> Widgets.borrar(c, e.id)
                is Elemento.Carpeta -> Carpetas.borrar(c, e.id)
                else -> Unit
            }
        }
        Escritorio.dock(c).filterIsInstance<Elemento.Carpeta>().forEach { Carpetas.borrar(c, it.id) }

        val cols = columnas.coerceIn(3, 7)
        val e = Ajustes.sp(c).edit()
            .putInt(Ajustes.COLUMNAS, cols)
            .putInt(Ajustes.FILAS, filas)
            .putBoolean(Ajustes.VISTAZO, false) // HyperOS no tiene «De un vistazo»: arriba van sus widgets
        if (enDock.size in 3..7) e.putInt(Ajustes.COLUMNAS_DOCK, enDock.size)
        e.apply()
        Escritorio.acomodar(piezas, cols, filas)
        Escritorio.guardarInicio(c, piezas)
        val dock = MutableList<Elemento?>(Ajustes.i(c, Ajustes.COLUMNAS_DOCK)) { null }
        enDock.take(dock.size).forEachIndexed { i, el -> dock[i] = el }
        Escritorio.guardarDock(c, dock)
        Ajustes.cambios++
    }
}
