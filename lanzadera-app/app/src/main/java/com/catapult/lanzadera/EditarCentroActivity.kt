package com.catapult.lanzadera

import android.widget.ImageView
import android.widget.LinearLayout
import com.atajosbotones.app.R

/** Elegir los mosaicos del centro de control y su orden. */
class EditarCentroActivity : Pantalla() {

    override val titulo = "Centro de control"

    override fun construir() {
        val activos = Mosaicos.activos(this).toMutableList()
        val resto = Mosaicos.todos.filter { m -> activos.none { it.id == m.id } }

        fun guardar() {
            Mosaicos.guardar(this, activos)
            pintar()
        }

        seccion("Activos · se ven en este orden")
        if (activos.isEmpty()) nota("Ninguno. Añade alguno de abajo.")
        activos.forEachIndexed { i, m ->
            val botones = LinearLayout(this)
            if (i > 0) botones.addView(boton(R.drawable.ic_arriba, "Subir") {
                activos.add(i - 1, activos.removeAt(i))
                guardar()
            })
            if (i < activos.size - 1) botones.addView(boton(R.drawable.ic_abajo, "Bajar") {
                activos.add(i + 1, activos.removeAt(i))
                guardar()
            })
            botones.addView(boton(R.drawable.ic_quitar, "Quitar") {
                activos.removeAt(i)
                guardar()
            })
            fila(m.nombre, null, m.icono, botones)
        }

        if (resto.isNotEmpty()) {
            seccion("Disponibles")
            resto.forEach { m ->
                fila(m.nombre, null, m.icono, boton(R.drawable.ic_anadir, "Añadir") {
                    activos.add(m)
                    guardar()
                })
            }
        }
        nota("Wi-Fi, Bluetooth, Internet, modo avión y ubicación abren su panel del sistema: Android no deja a otras apps encenderlos.")
    }

    private fun boton(icono: Int, descripcion: String, accion: () -> Unit) = ImageView(this).apply {
        setImageResource(icono)
        setColorFilter(col.texto)
        contentDescription = descripcion
        setPadding(dp(10), dp(10), dp(10), dp(10))
        layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
        setOnClickListener { accion() }
    }
}
