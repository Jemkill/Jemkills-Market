package com.atajosbotones.app.escudo

import android.app.AlertDialog
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/** Últimas consultas DNS. Tocar una permite permitir o bloquear ese dominio para siempre. */
class RegistroActivity : Pantalla() {

    private val handler = Handler(Looper.getMainLooper())
    private var datos: List<Registro.Entrada> = emptyList()
    private var soloBloqueadas = false
    private lateinit var lista: ListView
    private lateinit var adaptador: Adaptador
    private lateinit var vacio: TextView
    private lateinit var cabeza: LinearLayout

    private val refresco = object : Runnable {
        override fun run() {
            cargar()
            handler.postDelayed(this, 2000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Aquí no se usa el ScrollView de Pantalla: una ListView con cientos de filas va mejor.
        val raiz = scroll.parent as FrameLayout
        raiz.removeView(scroll)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        cabeza = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val viejo = contenido
        contenido = cabeza
        titulo("Registro", true)
        val t = tarjeta()
        interruptor(t, "Solo bloqueados", null, false) { soloBloqueadas = it; cargar() }
        contenido = viejo
        col.addView(cabeza)
        vacio = texto("Todavía no hay consultas. Enciende el escudo y usa el móvil.", 14f, p.secundario).apply {
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(32), dp(24), 0)
        }
        col.addView(vacio)
        lista = ListView(this).apply {
            divider = null
            clipToPadding = false
            selector = android.graphics.drawable.ColorDrawable(p.pulsado)
        }
        adaptador = Adaptador()
        lista.adapter = adaptador
        lista.setOnItemClickListener { _, _, pos, _ -> elegir(datos[pos]) }
        col.addView(lista, LinearLayout.LayoutParams(-1, 0, 1f))
        raiz.addView(col, FrameLayout.LayoutParams(-1, -1))
    }

    override fun alAjustarMargenes(arriba: Int, abajo: Int) {
        cabeza.setPadding(dp(16), arriba + dp(8), dp(16), dp(8))
        lista.setPadding(0, 0, 0, abajo + dp(16))
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresco)
    }

    override fun onPause() {
        handler.removeCallbacks(refresco)
        super.onPause()
    }

    private fun cargar() {
        val todo = Registro.recientes()
        datos = if (soloBloqueadas) todo.filter { it.bloqueado } else todo
        vacio.visibility = if (datos.isEmpty()) View.VISIBLE else View.GONE
        adaptador.notifyDataSetChanged()
    }

    private fun elegir(e: Registro.Entrada) {
        val permitidos = Prefs.set(this, Prefs.PERMITIDOS)
        val bloqueados = Prefs.set(this, Prefs.BLOQUEADOS)
        val opciones = mutableListOf<Pair<String, () -> Unit>>()
        fun op(texto: String, accion: () -> Unit) { opciones.add(texto to accion) }
        val d = e.dominio
        if (d in permitidos) {
            op("Quitar de permitidos") { permitidos.remove(d) }
        } else {
            op("Permitir siempre") { permitidos.add(d); bloqueados.remove(d) }
        }
        if (d in bloqueados) {
            op("Quitar de bloqueados") { bloqueados.remove(d) }
        } else {
            op("Bloquear siempre") { bloqueados.add(d); permitidos.remove(d) }
        }
        // Permitir el dominio principal suele ser lo que se quiere (cdn.ejemplo.com → ejemplo.com).
        val partes = d.split('.')
        if (partes.size > 2) {
            val principal = partes.takeLast(2).joinToString(".")
            if (principal !in permitidos) op("Permitir todo $principal") { permitidos.add(principal) }
        }
        AlertDialog.Builder(this)
            .setTitle(d)
            .setMessage(if (e.bloqueado) "Bloqueado por las listas o por ti." else "Permitido.")
            .setItems(opciones.map { it.first }.toTypedArray()) { _, i ->
                opciones[i].second()
                Prefs.setSet(this, Prefs.PERMITIDOS, permitidos)
                Prefs.setSet(this, Prefs.BLOQUEADOS, bloqueados)
                Filtro.cargarUsuario(this)
                Toast.makeText(this, "Hecho. Puede tardar hasta un minuto en notarse (caché DNS).", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private inner class Adaptador : BaseAdapter() {
        override fun getCount() = datos.size
        override fun getItem(position: Int) = datos[position]
        override fun getItemId(position: Int) = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val f = (convertView as? LinearLayout) ?: LinearLayout(this@RegistroActivity).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(16), dp(10), dp(16), dp(10))
                addView(View(context), LinearLayout.LayoutParams(dp(8), dp(8)).apply { marginEnd = dp(12) })
                addView(texto("", 15f, p.texto).apply { setSingleLine(); ellipsize = android.text.TextUtils.TruncateAt.MIDDLE },
                    LinearLayout.LayoutParams(0, -2, 1f))
                addView(texto("", 12f, p.secundario).apply { setPadding(dp(8), 0, 0, 0) })
            }
            val e = datos[position]
            f.getChildAt(0).background = redondeado(if (e.bloqueado) p.rojo else p.verde, dp(4).toFloat())
            (f.getChildAt(1) as TextView).apply {
                text = e.dominio
                setTextColor(if (e.bloqueado) p.rojo else p.texto)
            }
            (f.getChildAt(2) as TextView).text = DateFormat.format("HH:mm:ss", e.hora)
            return f
        }
    }
}
