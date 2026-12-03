package com.atajosbotones.app.escudo

import android.app.AlertDialog
import android.os.Bundle
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast

/** Lista editable de dominios permitidos o bloqueados por el usuario. */
class DominiosActivity : Pantalla() {

    companion object {
        const val TIPO = "tipo"
    }

    private lateinit var clave: String

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clave = intent.getStringExtra(TIPO) ?: Prefs.PERMITIDOS
        construir()
    }

    private fun construir() {
        contenido.removeAllViews()
        val permitidos = clave == Prefs.PERMITIDOS
        titulo(if (permitidos) "Permitidos" else "Bloqueados", true)
        nota(
            if (permitidos) "Estos dominios y sus subdominios nunca se bloquean. Útil si una app o web deja de funcionar."
            else "Estos dominios y sus subdominios se bloquean siempre, aunque no estén en ninguna lista.",
        )
        val t = tarjeta()
        fila(t, "Añadir dominio", null, p.acento, flecha = false) { anadir() }
        for (d in Prefs.set(this, clave).sorted()) {
            fila(t, d, "Toca para quitarlo", flecha = false) {
                AlertDialog.Builder(this).setTitle("¿Quitar $d?")
                    .setPositiveButton("Quitar") { _, _ ->
                        Prefs.setSet(this, clave, Prefs.set(this, clave) - d)
                        Filtro.cargarUsuario(this)
                        construir()
                    }
                    .setNegativeButton("Cancelar", null)
                    .show()
            }
        }
    }

    private fun anadir() {
        val campo = EditText(this).apply {
            hint = "ejemplo.com"
            setSingleLine()
        }
        val caja = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(campo) }
        AlertDialog.Builder(this)
            .setTitle("Añadir dominio")
            .setView(caja)
            .setPositiveButton("Añadir") { _, _ ->
                val d = campo.text.toString().trim().lowercase()
                    .removePrefix("https://").removePrefix("http://").substringBefore('/').removePrefix("*.").trimEnd('.')
                if ('.' !in d || d.any { !(it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' || it == '_') }) {
                    Toast.makeText(this, "Eso no parece un dominio", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                Prefs.setSet(this, clave, Prefs.set(this, clave) + d)
                Filtro.cargarUsuario(this)
                construir()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
