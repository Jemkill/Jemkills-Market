package com.atajosbotones.app.lanzadera

import android.app.Activity
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Context

/**
 * Lo que hacen los gestos de la pantalla de inicio (doble toque y deslizar con dos dedos), elegido en
 * Ajustes › Gestos. Se guarda como texto: un id fijo («bloquear», «centro»…) o «app:paquete/clase».
 */
object AccionesInicio {

    val fijas = listOf(
        "nada" to "Nada",
        "bloquear" to "Bloquear la pantalla",
        "notificaciones" to "Notificaciones",
        "centro" to "Centro de control",
        "cajon" to "Cajón de apps",
        "buscador" to "Buscador",
        "recientes" to "Apps recientes",
        "rodear" to "Rodear para buscar",
    )

    /** Valor guardado (o el de serie del gesto). */
    fun valor(c: Context, clave: String): String =
        Ajustes.s(c, clave).ifEmpty { porDefecto[clave] ?: if (clave.startsWith(DOCK)) "atajos" else "nada" }

    /** Prefijo de la acción al deslizar hacia arriba sobre un icono del dock (+ la clave del icono). */
    const val DOCK = "dock_arriba:"

    /** Solo para el dock: los atajos de la app del icono (lo que sale al mantenerlo pulsado). */
    private val soloDock = listOf("atajos" to "Atajos de la app")

    private val porDefecto = mapOf(
        Ajustes.GESTO_DOBLE to "bloquear",
        Ajustes.GESTO_DOS_ABAJO to "notificaciones",
        Ajustes.GESTO_DOS_ARRIBA to "buscador",
    )

    fun nombre(c: Context, valor: String): String {
        (soloDock + fijas).firstOrNull { it.first == valor }?.let { return it.second }
        if (valor.startsWith("app:")) {
            val cn = ComponentName.unflattenFromString(valor.removePrefix("app:")) ?: return "Nada"
            return "Abrir " + Apps.etiqueta(cn)
        }
        return "Nada"
    }

    /** Diálogo para elegir: las fijas y, al final, «Abrir una app…» (otra lista con todas). */
    fun elegir(a: Activity, titulo: String, clave: String, alCambiar: () -> Unit) {
        val actual = valor(a, clave)
        val fijas = if (clave.startsWith(DOCK)) soloDock + fijas else fijas
        val nombres = fijas.map { it.second } + "Abrir una app…"
        val marcado = fijas.indexOfFirst { it.first == actual }.let { if (it < 0) nombres.size - 1 else it }
        AlertDialog.Builder(a)
            .setTitle(titulo)
            .setSingleChoiceItems(nombres.toTypedArray(), marcado) { d, i ->
                d.dismiss()
                if (i < fijas.size) {
                    Ajustes.poner(a, clave, fijas[i].first)
                    alCambiar()
                } else {
                    val apps = Apps.visibles(a)
                    AlertDialog.Builder(a)
                        .setTitle(titulo)
                        .setItems(apps.map { it.etiqueta }.toTypedArray()) { _, j ->
                            Ajustes.poner(a, clave, "app:" + apps[j].cn.flattenToString())
                            alCambiar()
                        }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    fun ejecutar(act: InicioActivity, clave: String) {
        when (val v = valor(act, clave)) {
            "bloquear" -> Mosaicos.tocar(act, "bloquear")
            "recientes" -> Mosaicos.tocar(act, "recientes")
            "notificaciones" -> act.abrirPanel(izquierda = true)
            "centro" -> act.abrirPanel(izquierda = false)
            "rodear" -> RodearActivity.abrir(act)
            "cajon" -> act.desCajon.abrir()
            "buscador" -> act.abrirBuscador()
            else -> if (v.startsWith("app:")) {
                ComponentName.unflattenFromString(v.removePrefix("app:"))?.let { Apps.abrir(act, it, null) }
            }
        }
    }
}
