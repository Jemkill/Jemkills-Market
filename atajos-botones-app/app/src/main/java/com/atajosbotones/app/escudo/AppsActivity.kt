package com.atajosbotones.app.escudo

import android.content.pm.ApplicationInfo
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView

/** Elige qué apps no pasan por el filtro. Los cambios se aplican al salir de la pantalla. */
class AppsActivity : Pantalla() {

    private class App(val pkg: String, val nombre: String, val sistema: Boolean) {
        var icono: Drawable? = null
    }

    private var todas: List<App> = emptyList()
    private var visibles: List<App> = emptyList()
    private var verSistema = false
    private val excluidas = mutableSetOf<String>()
    private var cambiado = false
    private lateinit var lista: ListView
    private lateinit var adaptador: Adaptador
    private lateinit var cabeza: LinearLayout
    private lateinit var cargando: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        excluidas += Prefs.set(this, Prefs.APPS_EXCLUIDAS)
        val raiz = scroll.parent as FrameLayout
        raiz.removeView(scroll)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cabeza = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val viejo = contenido
        contenido = cabeza
        titulo("Apps excluidas", true)
        nota("Las apps marcadas no pasan por el filtro: ven anuncios, pero no se rompen si algo falla.")
        val t = tarjeta()
        interruptor(t, "Mostrar apps del sistema", null, false) { verSistema = it; filtrar() }
        contenido = viejo
        col.addView(cabeza)
        cargando = texto("Cargando apps…", 14f, p.secundario).apply { gravity = Gravity.CENTER; setPadding(0, dp(32), 0, 0) }
        col.addView(cargando)
        lista = ListView(this).apply { divider = null; clipToPadding = false }
        adaptador = Adaptador()
        lista.adapter = adaptador
        lista.setOnItemClickListener { _, v, pos, _ ->
            val a = visibles[pos]
            if (!excluidas.remove(a.pkg)) excluidas.add(a.pkg)
            cambiado = true
            ((v as LinearLayout).getChildAt(2) as CheckBox).isChecked = a.pkg in excluidas
        }
        col.addView(lista, LinearLayout.LayoutParams(-1, 0, 1f))
        raiz.addView(col, FrameLayout.LayoutParams(-1, -1))

        Thread {
            val pm = packageManager
            val apps = pm.getInstalledApplications(0)
                .filter { it.packageName != packageName }
                .map {
                    App(
                        it.packageName, pm.getApplicationLabel(it).toString(),
                        it.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0 &&
                            pm.getLaunchIntentForPackage(it.packageName) == null,
                    )
                }
                .sortedWith(compareBy<App>({ it.pkg !in excluidas }, { it.nombre.lowercase() }))
            runOnUiThread {
                todas = apps
                cargando.visibility = View.GONE
                filtrar()
            }
        }.start()
    }

    override fun alAjustarMargenes(arriba: Int, abajo: Int) {
        cabeza.setPadding(dp(16), arriba + dp(8), dp(16), dp(8))
        lista.setPadding(0, 0, 0, abajo + dp(16))
    }

    private fun filtrar() {
        visibles = todas.filter { verSistema || !it.sistema || it.pkg in excluidas }
        adaptador.notifyDataSetChanged()
    }

    override fun onPause() {
        super.onPause()
        if (cambiado) {
            cambiado = false
            Prefs.setSet(this, Prefs.APPS_EXCLUIDAS, excluidas)
            EscudoVpn.reconfigurar()
        }
    }

    private inner class Adaptador : BaseAdapter() {
        override fun getCount() = visibles.size
        override fun getItem(position: Int) = visibles[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val f = (convertView as? LinearLayout) ?: LinearLayout(this@AppsActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(8), dp(12), dp(8))
                addView(ImageView(context), LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(14) })
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(texto("", 16f, p.texto).apply { setSingleLine() })
                    addView(texto("", 12f, p.secundario).apply { setSingleLine() })
                }, LinearLayout.LayoutParams(0, -2, 1f))
                addView(CheckBox(context).apply { isClickable = false; isFocusable = false })
            }
            val a = visibles[position]
            if (a.icono == null) a.icono = try { packageManager.getApplicationIcon(a.pkg) } catch (_: Exception) { null }
            (f.getChildAt(0) as ImageView).setImageDrawable(a.icono)
            val textos = f.getChildAt(1) as LinearLayout
            (textos.getChildAt(0) as TextView).text = a.nombre
            (textos.getChildAt(1) as TextView).text = a.pkg
            (f.getChildAt(2) as CheckBox).isChecked = a.pkg in excluidas
            return f
        }
    }
}
