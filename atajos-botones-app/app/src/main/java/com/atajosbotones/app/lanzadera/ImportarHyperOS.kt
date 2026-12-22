package com.atajosbotones.app.lanzadera

import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.graphics.Rect
import android.os.Process
import android.util.Base64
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
    private const val DIR = "/data/local/tmp/lanzadera-copia"
    const val EXTRA = "copiar_hyperos"
    private const val MIUI = "com.miui.home"
    private const val ROL = "android.app.role.HOME"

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

    /** Un volcado de pantalla que dejó el guion (se lee con Shizuku: las apps no pueden leer /data/local/tmp). */
    private fun archivo(ruta: String): Nodo? {
        val s = sh("cat $ruta")
        val i = s.indexOf("<?xml")
        if (i < 0) return null
        return try {
            leer(s.substring(i))
        } catch (_: Exception) {
            null
        }
    }

    private fun sh(orden: String): String = try {
        Consola.ejecutar(orden)
    } catch (_: Throwable) {
        ""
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

    /**
     * Primera parte: un guion de shell que corre por su cuenta con Shizuku (fuera del proceso de Lanzadera).
     * Hace falta así porque, si Lanzadera es la pantalla de inicio, para ver la de HyperOS hay que devolverle
     * ese papel un momento, y HyperOS mata entonces al launcher anterior («switched back to MIUI Home,
     * killing process»). El guion lee la pantalla y cada carpeta, deja Lanzadera otra vez como pantalla de
     * inicio y la abre con [EXTRA]; entonces [terminar] lo junta todo. null: empezado; si no, el error.
     */
    fun empezar(c: Context): String? {
        if (!Consola.listo(c)) return "Hace falta Shizuku en marcha y con permiso."
        val yo = c.packageName
        val prestar = Guardian.esInicio(c)
        // «¤» hace de «$» del shell (en Kotlin «$» es una plantilla).
        val guion = buildString {
            appendLine("D=$DIR")
            appendLine("appwidget grantbind --package $yo --user 0 >/dev/null 2>&1")
            if (prestar) appendLine("cmd role add-role-holder --user 0 $ROL $MIUI; sleep 1.5; input keyevent 3")
            else appendLine("am start -W -n $LAUNCHER >/dev/null 2>&1")
            appendLine("sleep 2.5")
            appendLine("for i in 1 2 3 4; do uiautomator dump ¤D/inicio.xml >/dev/null 2>&1; grep -q screen_content ¤D/inicio.xml && break; sleep 1; done")
            // Cada carpeta: tocarla, leerla y cerrarla. El archivo lleva la esquina de la carpeta para reconocerla.
            appendLine(
                "for t in ¤(grep -o 'id/folder\"[^>]*bounds=\"[^\"]*\"' ¤D/inicio.xml | " +
                    "sed 's/.*bounds=\"\\[\\([0-9]*\\),\\([0-9]*\\)\\]\\[\\([0-9]*\\),\\([0-9]*\\)\\]\"/\\1,\\2,\\3,\\4/'); do",
            )
            appendLine("  set -- ¤(echo ¤t | tr , ' ')")
            appendLine("  input tap ¤(( (¤1 + ¤3) / 2 )) ¤(( (¤2 + ¤4) / 2 )); sleep 1.3")
            appendLine("  uiautomator dump ¤D/carpeta_¤{1}_¤{2}.xml >/dev/null 2>&1")
            appendLine("  input keyevent 4; sleep 0.9")
            appendLine("done")
            appendLine("dumpsys appwidget > ¤D/widgets.txt")
            appendLine("settings get system miui_home_screen_columns_size > ¤D/columnas.txt")
            appendLine("echo ok > ¤D/listo")
            if (prestar) appendLine("cmd role add-role-holder --user 0 $ROL $yo; sleep 1.5")
            appendLine("am start -n $yo/${InicioActivity::class.java.name} --ez $EXTRA true >/dev/null 2>&1")
        }.replace("¤", "$")
        val b64 = Base64.encodeToString(guion.toByteArray(), Base64.NO_WRAP)
        val r = sh(
            "rm -rf $DIR; mkdir -p $DIR; echo $b64 | base64 -d > $DIR.sh && " +
                "(setsid sh $DIR.sh >/dev/null 2>&1 </dev/null &); echo lanzado",
        )
        return if (r.contains("lanzado")) null else "No se ha podido empezar la copia. $r".trim()
    }

    /** Segunda parte, al volver Lanzadera: junta lo que leyó el guion. Bloquea (llamar en segundo plano). */
    fun terminar(c: Context): Resultado {
        // Recién arrancada, la lista de apps tarda un poco.
        repeat(50) { if (!Apps.cargadas) Thread.sleep(200) }
        if (!Apps.cargadas) return Resultado(0, 0, 0, emptyList(), "La lista de apps no se ha cargado a tiempo.")
        if (sh("cat $DIR/listo").trim() != "ok") return Resultado(0, 0, 0, emptyList(), "La copia no llegó a terminar.")
        val r = try {
            juntar(c)
        } finally {
            sh("rm -rf $DIR $DIR.sh")
        }
        return r
    }

    private fun juntar(c: Context): Resultado {
        val buscador = Buscador()
        val sinEncontrar = mutableListOf<String>()
        val pantalla = archivo("$DIR/inicio.xml")
        val contenido = pantalla?.buscar("screen_content")
        if (pantalla == null || contenido == null) {
            return Resultado(0, 0, 0, emptyList(), "No se ha podido leer la pantalla de inicio de HyperOS.")
        }

        // Rejilla: columnas de los ajustes de HyperOS; el tamaño de casilla, de lo que hay puesto.
        val cols = sh("cat $DIR/columnas.txt").trim().toIntOrNull() ?: 0
        val hijos = contenido.hijos.filter { it.limites.width() > 0 && it.limites.height() > 0 }
        if (hijos.isEmpty()) {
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

        fun carpeta(nodo: Nodo): Elemento.Carpeta? {
            // El guion la abrió y la guardó con su esquina en el nombre.
            val abierta = archivo("$DIR/carpeta_${nodo.limites.left}_${nodo.limites.top}.xml")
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
                nodoCarpeta != null -> carpeta(nodoCarpeta)?.let { piezas.add(Pieza(it, x, y, w, alto)) }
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
                carpeta(nodoCarpeta)?.let { enDock.add(it) }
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

        // Que quepa todo lo leído (en el POCO, HyperOS va en 5 × 8).
        val filasTotales = maxOf(filas, piezas.maxOfOrNull { it.y + it.h } ?: 0).coerceIn(3, 8)
        // El tamaño de los iconos, el de HyperOS (si no, en 8 filas el nombre pisa el icono de debajo).
        val lados = pantalla.todos().filter { it.id == "icon_icon" }.map { it.limites.width() }.filter { it > 0 }.sorted().toList()
        val tamIcono = if (lados.isEmpty()) 0 else {
            val pct = lados[lados.size / 2] * 100f / (52 * c.resources.displayMetrics.density)
            ((pct / 10f).roundToInt() * 10).coerceIn(70, 130) // de 10 en 10, como en los ajustes
        }
        guardar(c, piezas, enDock, columnas, filasTotales, tamIcono)
        return Resultado(apps, carpetas, widgets, sinEncontrar)
    }

    /** Los widgets que tiene puestos el launcher de HyperOS (salvo la barra de Google del dock, que Lanzadera ya tiene). */
    private fun widgetsDeHyperOS(c: Context): List<AppWidgetProviderInfo> {
        val texto = sh("cat $DIR/widgets.txt")
        val instalados = try {
            Widgets.gestor(c).getInstalledProvidersForProfile(Process.myUserHandle()).associateBy { it.provider }
        } catch (_: Exception) {
            return emptyList()
        }
        val lista = mutableListOf<AppWidgetProviderInfo>()
        val bloques = texto.substringAfter("Widgets:", "").substringBefore("Hosts:").split(Regex("\\n\\s+\\[\\d+\\] id="))
        for (b in bloques) {
            if (!b.contains("pkg:com.miui.home}")) continue
            val cmp = Regex("cmp:ComponentInfo\\{([^}]+)\\}").find(b)?.groupValues?.get(1) ?: continue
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

    private fun guardar(c: Context, piezas: MutableList<Pieza>, enDock: List<Elemento>, columnas: Int, filas: Int, tamIcono: Int) {
        // Fuera lo que había: sus widgets y carpetas (las apps siguen en el cajón).
        for (p in Escritorio.inicio(c)) {
            when (val e = p.e) {
                is Elemento.Widget, is Elemento.Pila -> e.widgets.forEach { Widgets.borrar(c, it) }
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
        if (tamIcono > 0) e.putInt(Ajustes.ICONO_INICIO, tamIcono)
        e.apply()
        if (tamIcono > 0) Iconos.revisarTamano(c)
        Escritorio.acomodar(piezas, cols, filas)
        Escritorio.guardarInicio(c, piezas)
        val dock = MutableList<Elemento?>(Ajustes.i(c, Ajustes.COLUMNAS_DOCK)) { null }
        enDock.take(dock.size).forEachIndexed { i, el -> dock[i] = el }
        Escritorio.guardarDock(c, dock)
        Ajustes.cambios++
    }
}
