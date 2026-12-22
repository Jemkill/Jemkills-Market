package com.atajosbotones.app.lanzadera

import android.app.AlertDialog
import android.widget.ImageView
import android.widget.LinearLayout
import com.atajosbotones.app.R

/** Elegir los mosaicos del centro de control: orden, tamaño y página. */
class EditarCentroActivity : Pantalla() {

    override val titulo = "Centro de control"

    override fun construir() {
        val paginas = Mosaicos.paginas(this)
        val puestos = paginas.flatten().map { it.m.id }.toSet()
        val resto = Mosaicos.fijos.filter { it.id !in puestos }
        val restoExternos = Mosaicos.externos(this).filter { it.id !in puestos }

        /** Fila con el icono de verdad (los de otras apps traen el suyo). */
        fun filaMosaico(m: Mosaico, sub: String?, fin: android.view.View, accion: (() -> Unit)? = null) {
            val f = fila(m.nombre, sub, m.icono, fin, accion)
            if (m.externo != null) (f.getChildAt(0) as? ImageView)?.setImageDrawable(Mosaicos.dibujo(this, m))
        }

        fun guardar() {
            Mosaicos.guardar(this, paginas)
            pintar()
        }

        fun anadir(m: Mosaico) {
            paginas.last().add(Puesto(m))
            guardar()
        }

        nota("Toca un botón para cambiarle el tamaño, llevarlo a otra página o quitarlo.")
        paginas.forEachIndexed { n, pagina ->
            seccion(if (paginas.size == 1) "Botones · se ven en este orden" else "Página ${n + 1}")
            if (pagina.isEmpty()) fila("Vacía", "No se ve hasta que tenga algún botón")
            pagina.forEachIndexed { i, p ->
                val botones = LinearLayout(this)
                // En los extremos de una página se pasa a la de al lado.
                if (i > 0 || n > 0) botones.addView(boton(R.drawable.ic_arriba, "Subir") {
                    pagina.removeAt(i)
                    if (i > 0) pagina.add(i - 1, p) else paginas[n - 1].add(p)
                    guardar()
                })
                if (i < pagina.size - 1 || n < paginas.size - 1) botones.addView(boton(R.drawable.ic_abajo, "Bajar") {
                    pagina.removeAt(i)
                    if (i < pagina.size) pagina.add(i + 1, p) else paginas[n + 1].add(0, p)
                    guardar()
                })
                filaMosaico(p.m, listOfNotNull(p.tam.nombre, p.m.app).joinToString(" · "), botones) {
                    val opciones = mutableListOf<Pair<String, () -> Unit>>()
                    for (t in TamanoMosaico.entries) {
                        opciones.add((if (t == p.tam) "✓ " else "") + when (t) {
                            TamanoMosaico.PEQUENO -> "Pequeño (solo el icono)"
                            TamanoMosaico.MEDIANO -> "Mediano (icono y nombre)"
                            TamanoMosaico.GRANDE -> "Grande (cuadrado)"
                        } to { p.tam = t })
                    }
                    paginas.indices.filter { it != n }.forEach { k ->
                        opciones.add("Llevar a la página ${k + 1}" to { pagina.removeAt(i); paginas[k].add(p); Unit })
                    }
                    opciones.add("Llevar a una página nueva" to { pagina.removeAt(i); paginas.add(mutableListOf(p)); Unit })
                    opciones.add("Quitar" to { pagina.removeAt(i); Unit })
                    AlertDialog.Builder(this)
                        .setTitle(p.m.nombre)
                        .setItems(opciones.map { it.first }.toTypedArray()) { _, k ->
                            opciones[k].second()
                            guardar()
                        }
                        .show()
                }
            }
            if (paginas.size > 1) fila("Quitar esta página", if (pagina.isEmpty()) null else "Sus botones se quitan también", R.drawable.ic_quitar) {
                paginas.removeAt(n)
                guardar()
            }
        }
        seccion(null)
        fila("Añadir página", "En el centro de control se pasa de una a otra deslizando a los lados", R.drawable.ic_anadir) {
            paginas.add(mutableListOf())
            guardar()
        }

        if (resto.isNotEmpty()) {
            seccion("Disponibles · de HyperOS y Catapult")
            resto.forEach { m -> filaMosaico(m, null, boton(R.drawable.ic_anadir, "Añadir") { anadir(m) }) }
        }
        if (restoExternos.isNotEmpty()) {
            seccion("Disponibles · de otras apps")
            restoExternos.forEach { m -> filaMosaico(m, m.app, boton(R.drawable.ic_anadir, "Añadir") { anadir(m) }) }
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
