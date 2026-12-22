package com.atajosbotones.app.lanzadera

import android.appwidget.AppWidgetManager
import android.content.Context
import org.json.JSONObject

/**
 * Copia de seguridad de la pantalla de inicio en un archivo (Ajustes › «Copia de seguridad»): páginas,
 * dock, carpetas, centro de control, gestos y todos los ajustes de la pantalla de inicio (SharedPreferences
 * `lanzadera`). Sirve para reinstalar o para pasarla a otro móvil. Los widgets son del sistema: al
 * restaurar, los que no existen en este móvil se quitan (hay que volver a ponerlos).
 */
object Copia {

    private const val FORMATO = "catapult-pantalla-de-inicio"

    /** Lo que no se copia: datos de este móvil o que se rehacen solos. */
    private fun fuera(k: String) = k == Ajustes.BARRA_WIDGET || k == Ajustes.ERA_INICIO || k.startsWith("tiempo_")

    fun exportar(c: Context): String {
        val datos = JSONObject()
        for ((k, v) in Ajustes.sp(c).all) {
            if (fuera(k) || v == null) continue
            val (tipo, valor) = when (v) {
                is Boolean -> "b" to v
                is Int -> "i" to v
                is Long -> "l" to v
                is Float -> "f" to v.toDouble()
                is String -> "s" to v
                is Set<*> -> "ss" to org.json.JSONArray(v.map { it.toString() })
                else -> continue
            }
            datos.put(k, JSONObject().put("t", tipo).put("v", valor))
        }
        return JSONObject()
            .put("formato", FORMATO)
            .put("version", 1)
            .put("fecha", System.currentTimeMillis())
            .put("datos", datos)
            .toString(1)
    }

    /** Sustituye la pantalla de inicio por la de [texto]. Devuelve cuántos widgets no se han podido poner. */
    fun importar(c: Context, texto: String): Int {
        val raiz = JSONObject(texto)
        require(raiz.optString("formato") == FORMATO) { "No es una copia de la pantalla de inicio de Catapult" }
        val datos = raiz.getJSONObject("datos")
        val awm = AppWidgetManager.getInstance(c)
        var perdidos = 0
        fun vale(clave: String): Boolean {
            val id = clave.toIntOrNull() ?: return false
            return (try { awm.getAppWidgetInfo(id) } catch (_: Exception) { null }) != null
        }
        val e = Ajustes.sp(c).edit()
        // Se borra lo que había (menos lo que no se copia) y se pone lo de la copia.
        for (k in Ajustes.sp(c).all.keys) if (!fuera(k)) e.remove(k)
        for (k in datos.keys()) {
            if (fuera(k)) continue
            val o = datos.getJSONObject(k)
            when (o.getString("t")) {
                "b" -> e.putBoolean(k, o.getBoolean("v"))
                "i" -> e.putInt(k, o.getInt("v"))
                "l" -> e.putLong(k, o.getLong("v"))
                "f" -> e.putFloat(k, o.getDouble("v").toFloat())
                "ss" -> {
                    val a = o.getJSONArray("v")
                    e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet())
                }
                else -> {
                    var v = o.getString("v")
                    // Páginas («inicio», «inicio:1»…): fuera los widgets que no existen aquí.
                    if (k == Ajustes.INICIO || k.startsWith(Ajustes.INICIO + ":")) {
                        val lineas = v.split('\n').mapNotNull { l ->
                            val sitio = l.substringBefore('|')
                            val el = Elemento.de(l.substringAfter('|', ""))
                            if (el == null || !el.esWidget) return@mapNotNull l
                            val quedan = el.widgets.filter { vale(it.toString()) }
                            perdidos += el.widgets.size - quedan.size
                            Elemento.deWidgets(quedan)?.let { "$sitio|${it.clave}" }
                        }
                        v = lineas.joinToString("\n")
                    }
                    e.putString(k, v)
                }
            }
        }
        e.commit()
        Ajustes.cambios++
        return perdidos
    }
}
