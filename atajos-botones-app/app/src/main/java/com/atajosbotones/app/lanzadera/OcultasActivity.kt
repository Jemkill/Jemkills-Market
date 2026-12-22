package com.atajosbotones.app.lanzadera

import android.content.Context
import android.content.Intent
import android.view.Gravity
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import android.util.TypedValue
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.atajosbotones.app.buscador.AppEntry
import com.atajosbotones.app.logica.Modos

/** Elegir qué apps no salen en el cajón (siguen saliendo en el Buscador), o las del cajón de un modo de concentración. */
class OcultasActivity : Pantalla() {

    private val modo get() = intent.getLongExtra(MODO, 0L)

    override val titulo get() = if (modo == 0L) "Apps ocultas" else intent.getStringExtra(NOMBRE) ?: "Apps"

    override fun usaScroll() = false

    override fun construir() {}

    override fun onStart() {
        super.onStart()
        if (contenido.childCount > 0) return
        contenido.addView(TextView(this).apply {
            text = titulo
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            setPadding(dp(24), dp(48), dp(24), dp(8))
        })
        contenido.addView(TextView(this).apply {
            text = when {
                modo == 0L -> "Las apps marcadas no salen en el cajón. Puedes seguir abriéndolas desde el Buscador."
                Modos.cajon(this@OcultasActivity, modo) == Modos.Cajon.SOLO -> "Con este modo encendido, en el cajón solo salen las apps marcadas."
                else -> "Con este modo encendido, las apps marcadas no salen en el cajón."
            }
            setTextColor(col.textoSec)
            setPadding(dp(24), 0, dp(24), dp(12))
        })
        val apps = Apps.lista
        val ocultas = (if (modo == 0L) Ajustes.ocultas(this) else Modos.apps(this, modo)).toMutableSet()
        val lista = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@OcultasActivity)
            setHasFixedSize(true)
            adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
                override fun getItemCount() = apps.size
                override fun onCreateViewHolder(p: ViewGroup, t: Int) = object : RecyclerView.ViewHolder(fila()) {}
                override fun onBindViewHolder(h: RecyclerView.ViewHolder, pos: Int) = enlazar(h.itemView as LinearLayout, apps[pos], ocultas)
            }
        }
        contenido.addView(lista, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    private fun fila(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(16), dp(4), dp(16), dp(4))
        layoutParams = RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(60))
        addView(IconoVista(this@OcultasActivity).apply {
            conEtiqueta = false
            tamIcono = dp(40)
        }, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(TextView(this@OcultasActivity).apply {
            setTextColor(col.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(16), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        addView(CheckBox(this@OcultasActivity).apply { isClickable = false })
    }

    private fun enlazar(f: LinearLayout, e: AppEntry, ocultas: MutableSet<String>) {
        val clave = "a:" + e.cn.flattenToString()
        (f.getChildAt(0) as IconoVista).mostrar(Elemento.App(e.cn), e.etiqueta)
        (f.getChildAt(1) as TextView).text = e.etiqueta
        val cb = f.getChildAt(2) as CheckBox
        cb.isChecked = clave in ocultas
        f.setOnClickListener {
            val si = clave !in ocultas
            if (si) ocultas.add(clave) else ocultas.remove(clave)
            cb.isChecked = si
            if (modo == 0L) Ajustes.ocultar(this, clave, si) else Modos.ponerApps(this, modo, ocultas)
        }
    }

    companion object {
        private const val MODO = "modo"
        private const val NOMBRE = "nombre"

        fun paraModo(c: Context, modo: Long, nombre: String): Intent =
            Intent(c, OcultasActivity::class.java).putExtra(MODO, modo).putExtra(NOMBRE, "Cajón de «$nombre»")
    }
}
