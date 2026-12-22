package com.atajosbotones.app.logica

import android.content.Context
import com.atajosbotones.app.buscador.AppEntry
import com.atajosbotones.app.lanzadera.Ajustes
import com.atajosbotones.app.profundidad.Galeria

/**
 * Modos de concentración, como en iOS: cada perfil de Shh puede cambiar, mientras está encendido, qué páginas se ven en la
 * pantalla de inicio, qué apps salen en el cajón y qué pantalla de bloqueo se pone. Al apagarlo todo vuelve solo: aquí se
 * guarda únicamente lo que quiere cada modo (SharedPreferences `shh_modos`), nunca se toca lo de siempre.
 */
object Modos {
    enum class Cajon(val texto: String) {
        TODAS("Sin cambios"),
        SOLO("Solo las apps que elija"),
        MENOS("Todas menos las que elija"),
    }

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences("shh_modos", Context.MODE_PRIVATE)

    /** El modo encendido ahora, o null. */
    private val ahora: Long? get() = if (Momentos.shhActivo) Momentos.shhPerfil else null

    // --- Lo que quiere cada modo ---

    /** Páginas de la pantalla de inicio que se ven (desde 0); null = no cambia nada. */
    fun paginas(c: Context, modo: Long): Set<Int>? =
        sp(c).getString("paginas_$modo", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.toSet()?.takeIf { it.isNotEmpty() }

    fun ponerPaginas(c: Context, modo: Long, paginas: Set<Int>?) {
        val e = sp(c).edit()
        if (paginas.isNullOrEmpty()) e.remove("paginas_$modo") else e.putString("paginas_$modo", paginas.sorted().joinToString(","))
        e.apply()
        Ajustes.cambios++
    }

    fun cajon(c: Context, modo: Long): Cajon =
        Cajon.entries.firstOrNull { it.name == sp(c).getString("cajon_$modo", null) } ?: Cajon.TODAS

    fun ponerCajon(c: Context, modo: Long, como: Cajon) {
        sp(c).edit().putString("cajon_$modo", como.name).apply()
        Ajustes.cambios++
    }

    /** Las apps elegidas para el cajón («a:» y el componente, como las ocultas). */
    fun apps(c: Context, modo: Long): Set<String> = sp(c).getStringSet("apps_$modo", null).orEmpty()

    fun ponerApps(c: Context, modo: Long, apps: Set<String>) {
        sp(c).edit().putStringSet("apps_$modo", apps.toSet()).apply()
        Ajustes.cambios++
    }

    /** La pantalla de bloqueo de la [Galeria] que se pone; null = no cambia nada. */
    fun bloqueo(c: Context, modo: Long): String? = sp(c).getString("bloqueo_$modo", null)?.takeIf { it in Galeria.lista(c) }

    fun ponerBloqueo(c: Context, modo: Long, id: String?) {
        sp(c).edit().apply { if (id == null) remove("bloqueo_$modo") else putString("bloqueo_$modo", id) }.apply()
        if (Funciones.extras) Galeria.revisar(c)
    }

    fun borrar(c: Context, modo: Long) {
        sp(c).edit().remove("paginas_$modo").remove("cajon_$modo").remove("apps_$modo").remove("bloqueo_$modo").apply()
    }

    // --- Lo que toca ahora ---

    fun paginasAhora(c: Context): Set<Int>? = ahora?.let { paginas(c, it) }

    fun bloqueoAhora(c: Context): String? = ahora?.let { bloqueo(c, it) }

    /** Cambia cuando el cajón tiene que volver a montarse. */
    fun firmaCajon(c: Context): String {
        val m = ahora ?: return ""
        val como = cajon(c, m)
        return if (como == Cajon.TODAS) "" else "$como ${apps(c, m).hashCode()}"
    }

    /** Las apps del cajón con el modo encendido. Si no se ha elegido ninguna, todas: nunca un cajón vacío. */
    fun filtrar(c: Context, lista: List<AppEntry>): List<AppEntry> {
        val m = ahora ?: return lista
        val como = cajon(c, m)
        if (como == Cajon.TODAS) return lista
        val elegidas = apps(c, m)
        if (elegidas.isEmpty()) return lista
        return lista.filter { ("a:" + it.cn.flattenToString() in elegidas) == (como == Cajon.SOLO) }.ifEmpty { lista }
    }

    // --- Las páginas se guardan por su número: al quitar o mover una, hay que seguirla ---

    private fun renumerar(c: Context, nuevo: (Int) -> Int?) {
        val e = sp(c).edit()
        for ((k, v) in sp(c).all) {
            if (!k.startsWith("paginas_") || v !is String) continue
            val l = v.split(',').mapNotNull { it.toIntOrNull() }.mapNotNull(nuevo).sorted()
            if (l.isEmpty()) e.remove(k) else e.putString(k, l.joinToString(","))
        }
        e.apply()
    }

    fun alBorrarPagina(c: Context, p: Int) = renumerar(c) { if (it == p) null else if (it > p) it - 1 else it }

    fun alMoverPagina(c: Context, de: Int, a: Int) = renumerar(c) {
        when {
            it == de -> a
            de < a && it in de + 1..a -> it - 1
            a < de && it in a until de -> it + 1
            else -> it
        }
    }
}
