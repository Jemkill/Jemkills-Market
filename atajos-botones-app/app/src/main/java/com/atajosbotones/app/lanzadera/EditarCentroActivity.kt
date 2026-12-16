package com.atajosbotones.app.lanzadera

import android.widget.ImageView
import android.widget.LinearLayout
import com.atajosbotones.app.R

/** Elegir los mosaicos del centro de control y su orden. */
class EditarCentroActivity : Pantalla() {

    override val titulo = "Centro de control"

    override fun construir() {
        val activos = Mosaicos.activos(this).toMutableList()
        val externos = Mosaicos.externos(this)
        val resto = Mosaicos.fijos.filter { m -> activos.none { it.id == m.id } }
        val restoExternos = externos.filter { m -> activos.none { it.id == m.id } }

        /** Fila con el icono de verdad (los de otras apps traen el suyo). */
        fun filaMosaico(m: Mosaico, sub: String?, fin: android.view.View) {
            val f = fila(m.nombre, sub, m.icono, fin)
            if (m.externo != null) (f.getChildAt(0) as? ImageView)?.setImageDrawable(Mosaicos.dibujo(this, m))
        }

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
            filaMosaico(m, m.app, botones)
        }

        if (resto.isNotEmpty()) {
            seccion("Disponibles · de HyperOS y Catapult")
            resto.forEach { m ->
                filaMosaico(m, null, boton(R.drawable.ic_anadir, "Añadir") {
                    activos.add(m)
                    guardar()
                })
            }
        }
        if (restoExternos.isNotEmpty()) {
            seccion("Disponibles · de otras apps")
            restoExternos.forEach { m ->
                filaMosaico(m, m.app, boton(R.drawable.ic_anadir, "Añadir") {
                    activos.add(m)
                    guardar()
                })
            }
        }
        nota(
            "Sin Shizuku, Wi-Fi, Bluetooth, Internet, modo avión, ubicación, NFC y modo lectura abren su ajuste del " +
                "sistema: Android no deja a otras apps encenderlos. Los mosaicos de otras apps se pulsan con Shizuku " +
                "(si no están en el panel de HyperOS, se ponen un momento y se quitan solos). Captura, bloquear y " +
                "recientes usan la accesibilidad de Catapult.",
        )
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
