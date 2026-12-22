package com.atajosbotones.app.lanzadera

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.os.Build
import android.os.Process
import android.widget.ImageView
import android.widget.Toast

/**
 * Elegir un widget para la pantalla de inicio: lista de todos, agrupados por app. Al tocar uno se vincula
 * (sin preguntar si Lanzadera tiene el permiso; si no, con el diálogo del sistema), se abre su
 * configuración si la tiene y se coloca donde se mantuvo pulsado (o en el primer hueco donde quepa).
 */
class ElegirWidgetActivity : Pantalla() {

    companion object {
        const val ANCHO = "ancho"
        const val ALTO = "alto"
        const val X = "x"
        const val Y = "y"
        const val PAGINA = "pagina"

        /** Para la pantalla −1 (va a su lista en vez de a una página). */
        const val MENOS_UNO = "menos_uno"

        /** El id de un widget ya puesto: el nuevo se apila con él ([PilaWidgets]). */
        const val PILA = "pila"
        private const val VINCULAR = 1
        private const val CONFIGURAR = 2
    }

    override val titulo = "Widgets"

    private var pendiente = -1
    private var pendienteInfo: AppWidgetProviderInfo? = null

    override fun construir() {
        val todos = try {
            Widgets.gestor(this).getInstalledProvidersForProfile(Process.myUserHandle())
        } catch (_: Exception) {
            emptyList()
        }
        if (todos.isEmpty()) {
            nota("No hay widgets instalados.")
            return
        }
        val pm = packageManager
        val porApp = todos.groupBy { it.provider.packageName }.map { (paquete, lista) ->
            val nombre = try {
                pm.getApplicationLabel(pm.getApplicationInfo(paquete, 0)).toString()
            } catch (_: Exception) {
                paquete
            }
            nombre to lista
        }.sortedBy { it.first.lowercase() }

        val cw = intent.getIntExtra(ANCHO, dp(72))
        val ch = intent.getIntExtra(ALTO, dp(90))
        val cols = Ajustes.i(this, Ajustes.COLUMNAS)
        val filas = Ajustes.i(this, Ajustes.FILAS)
        val densidad = resources.displayMetrics.densityDpi
        for ((app, lista) in porApp) {
            seccion(app)
            for (info in lista) {
                val (w, h) = Widgets.casillas(info, cw, ch, cols, filas)
                val icono = ImageView(this).apply {
                    try {
                        setImageDrawable(info.loadIcon(this@ElegirWidgetActivity, densidad))
                    } catch (_: Exception) {
                    }
                }
                val descripcion = if (Build.VERSION.SDK_INT >= 31) info.loadDescription(this)?.toString() else null
                val sub = listOfNotNull("$w × $h", descripcion).joinToString(" · ")
                val f = fila(info.loadLabel(pm) ?: app, sub, fin = icono) { elegir(info) }
                icono.layoutParams = icono.layoutParams.apply {
                    width = dp(40)
                    height = dp(40)
                }
                f.requestLayout()
            }
        }
    }

    private fun elegir(info: AppWidgetProviderInfo) {
        val id = try {
            Widgets.reservar(this)
        } catch (_: Exception) {
            Toast.makeText(this, "No se ha podido crear el widget", Toast.LENGTH_SHORT).show()
            return
        }
        pendiente = id
        pendienteInfo = info
        if (Widgets.vincular(this, id, info)) {
            configurar()
            return
        }
        // Sin permiso: lo pide el sistema (una vez; con Shizuku Lanzadera ya se lo da sola).
        val i = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, VINCULAR)
        } catch (_: Exception) {
            cancelar()
        }
    }

    private fun configurar() {
        val info = pendienteInfo ?: return
        if (info.configure != null) {
            try {
                Widgets.host(this).startAppWidgetConfigureActivityForResult(this, pendiente, 0, CONFIGURAR, null)
                return
            } catch (_: Exception) {
                // Su configuración no se deja abrir: se pone tal cual.
            }
        }
        colocar()
    }

    @Deprecated("startActivityForResult de siempre: no hace falta AndroidX para esto")
    @Suppress("DEPRECATION")
    override fun onActivityResult(peticion: Int, resultado: Int, datos: Intent?) {
        super.onActivityResult(peticion, resultado, datos)
        when (peticion) {
            VINCULAR -> if (resultado == RESULT_OK) configurar() else cancelar()
            CONFIGURAR -> if (resultado == RESULT_OK) colocar() else cancelar()
        }
    }

    private fun cancelar() {
        if (pendiente != -1) Widgets.borrar(this, pendiente)
        pendiente = -1
        pendienteInfo = null
    }

    private fun colocar() {
        val info = pendienteInfo ?: return
        if (intent.getBooleanExtra(MENOS_UNO, false)) {
            MenosUno.anadirWidget(this, pendiente)
            pendiente = -1
            finish()
            return
        }
        val con = intent.getIntExtra(PILA, -1)
        if (con >= 0) {
            for (n in 0 until Escritorio.paginas(this)) {
                val piezas = Escritorio.inicio(this, n)
                val p = piezas.firstOrNull { con in it.e.widgets } ?: continue
                val ids = p.e.widgets + pendiente
                p.e = Elemento.Pila(ids)
                Escritorio.guardarInicio(this, piezas, n)
                PilaWidgets.ver(this, ids, pendiente)
                Ajustes.cambios++
                pendiente = -1
                finish()
                return
            }
        }
        val cols = Ajustes.i(this, Ajustes.COLUMNAS)
        val filas = Ajustes.i(this, Ajustes.FILAS)
        val (w, h) = Widgets.casillas(info, intent.getIntExtra(ANCHO, dp(72)), intent.getIntExtra(ALTO, dp(90)), cols, filas)
        val pagina = intent.getIntExtra(PAGINA, 0).coerceIn(0, Escritorio.paginas(this) - 1)
        val piezas = Escritorio.inicio(this, pagina)
        val x = intent.getIntExtra(X, -1)
        val y = intent.getIntExtra(Y, -1)
        val sitio = (x to y).takeIf { x >= 0 && Escritorio.cabe(piezas, x, y, w, h, cols, filas, null) }
            ?: Escritorio.libre(piezas, cols, filas, w, h)
        if (sitio != null) {
            piezas.add(Pieza(Elemento.Widget(pendiente), sitio.first, sitio.second, w, h))
            Escritorio.guardarInicio(this, piezas, pagina)
        } else {
            // En esta página no cabe: a la siguiente con sitio (o a una nueva).
            val otra = Escritorio.colocar(this, Elemento.Widget(pendiente), pagina, w, h)
            if (otra < 0) {
                Toast.makeText(this, "No hay sitio para un widget de $w × $h", Toast.LENGTH_LONG).show()
                cancelar()
                return
            }
            Toast.makeText(this, "No cabía en esta página: está en la página ${otra + 1}", Toast.LENGTH_LONG).show()
        }
        Ajustes.cambios++
        pendiente = -1
        finish()
    }
}
