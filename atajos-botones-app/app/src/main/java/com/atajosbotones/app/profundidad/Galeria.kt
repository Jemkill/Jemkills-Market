package com.atajosbotones.app.profundidad

import android.content.Context
import android.content.SharedPreferences
import com.atajosbotones.app.logica.Modos
import com.atajosbotones.app.logica.Momento
import java.io.File

/**
 * Varias pantallas de bloqueo, como en iOS: cada una con su foto, recorte, reloj, widgets y botones, y con un
 * [Momento] (un horario o Shh) en el que sale sola. La primera («0») usa los archivos y preferencias de siempre
 * (`files/profundidad/`, `profundidad`); las demás, `files/profundidad/<id>/` y `profundidad_<id>`.
 * Cambiar de una a otra solo cambia cuál está [puesta]: no se copia nada.
 */
object Galeria {
    const val PRIMERA = "0"
    const val MAX = 10
    private fun sp(c: Context) = c.getSharedPreferences("profundidad_galeria", Context.MODE_PRIVATE)

    fun lista(c: Context): List<String> =
        (sp(c).getString("orden", PRIMERA) ?: PRIMERA).split(',').filter { it.isNotEmpty() }.ifEmpty { listOf(PRIMERA) }

    /** La que se usa ahora (la que ven la pantalla de bloqueo y el editor). */
    fun puesta(c: Context): String = sp(c).getString("puesta", PRIMERA) ?: PRIMERA

    /** La que ha elegido el usuario a mano (sale cuando no toca ninguna otra). */
    fun elegida(c: Context): String = sp(c).getString("elegida", PRIMERA) ?: PRIMERA

    fun carpeta(c: Context, id: String): File {
        val base = File(c.filesDir, "profundidad")
        return (if (id == PRIMERA) base else File(base, id)).apply { mkdirs() }
    }

    fun prefs(c: Context, id: String = puesta(c)): SharedPreferences =
        c.getSharedPreferences(if (id == PRIMERA) "profundidad" else "profundidad_$id", Context.MODE_PRIVATE)

    fun momento(c: Context, id: String): Momento = Momento.de(sp(c).getString("momento_$id", ""))

    fun ponerMomento(c: Context, id: String, m: Momento) {
        sp(c).edit().putString("momento_$id", m.texto).apply()
        revisar(c)
    }

    /** Pone una sin más (mientras se edita). */
    fun fijar(c: Context, id: String) = sp(c).edit().putString("puesta", id).apply()

    /** El usuario la elige: pasa a ser la de siempre. */
    fun elegir(c: Context, id: String) {
        sp(c).edit().putString("elegida", id).apply()
        revisar(c)
    }

    fun nueva(c: Context): String? {
        val l = lista(c)
        if (l.size >= MAX) return null
        val id = System.currentTimeMillis().toString(36)
        // Los botones de abajo y los widgets, como en la actual; la foto y el reloj se eligen ahora.
        val deAntes = prefs(c)
        prefs(c, id).edit().apply {
            for (k in listOf("boton_0", "boton_1", "widgets")) deAntes.getString(k, null)?.let { putString(k, it) }
        }.apply()
        sp(c).edit().putString("orden", (l + id).joinToString(",")).putString("puesta", id).apply()
        return id
    }

    fun borrar(c: Context, id: String) {
        val quedan = lista(c) - id
        if (quedan.isEmpty()) return
        val e = sp(c).edit().putString("orden", quedan.joinToString(",")).remove("momento_$id")
        if (elegida(c) == id) e.putString("elegida", quedan.first())
        if (puesta(c) == id) e.putString("puesta", quedan.first())
        e.apply()
        if (id == PRIMERA) {
            // Su carpeta contiene las demás y sus preferencias, las opciones comunes: solo fuera la foto.
            Profundidad.fondo(c, id).delete()
            Profundidad.sujeto(c, id).delete()
        } else {
            carpeta(c, id).deleteRecursively()
            c.deleteSharedPreferences("profundidad_$id")
        }
        revisar(c)
    }

    /** Pone la que toca ahora: la del modo de concentración encendido, la de un momento activo o la elegida. Devuelve si ha cambiado. */
    fun revisar(c: Context): Boolean {
        val conFoto = lista(c).filter { Profundidad.fondo(c, it).exists() }
        if (conFoto.isEmpty()) return false
        val elegida = elegida(c)
        val delModo = Modos.bloqueoAhora(c)
        val toca = conFoto.firstOrNull { it == delModo }
            ?: conFoto.firstOrNull { momento(c, it).let { m -> m !is Momento.Siempre && m.activo() } }
            ?: conFoto.firstOrNull { it == elegida && momento(c, it) is Momento.Siempre }
            ?: conFoto.firstOrNull { momento(c, it) is Momento.Siempre }
            ?: conFoto.firstOrNull { it == elegida }
            ?: conFoto.first()
        if (toca == puesta(c)) return false
        fijar(c, toca)
        return true
    }
}
