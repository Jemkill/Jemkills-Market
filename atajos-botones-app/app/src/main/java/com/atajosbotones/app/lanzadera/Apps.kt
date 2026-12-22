package com.atajosbotones.app.lanzadera

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.graphics.Rect
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import com.atajosbotones.app.buscador.AppEntry
import com.atajosbotones.app.buscador.Motor

/**
 * Lista de apps instaladas, siempre en memoria (es un launcher: el proceso vive todo el rato).
 * Usa la misma clase que el Buscador (AppEntry) para no tener dos copias.
 */
object Apps {
    @Volatile
    var lista: List<AppEntry> = emptyList()
        private set

    @Volatile
    var cargadas = false
        private set

    private val infos = HashMap<ComponentName, LauncherActivityInfo>()
    private val principal = Handler(Looper.getMainLooper())
    private val oyentes = mutableListOf<() -> Unit>()
    private var cargando = false
    private var repetir = false
    private lateinit var app: Context

    fun la(c: Context): LauncherApps = c.getSystemService(LauncherApps::class.java)

    fun iniciar(c: Context) {
        app = c.applicationContext
        la(app).registerCallback(object : LauncherApps.Callback() {
            override fun onPackageRemoved(p: String, u: UserHandle) = cargar()
            override fun onPackageAdded(p: String, u: UserHandle) = cargar()
            override fun onPackageChanged(p: String, u: UserHandle) {
                Iconos.olvidarPaquete(p)
                cargar()
            }
            override fun onPackagesAvailable(p: Array<out String>, u: UserHandle, r: Boolean) = cargar()
            override fun onPackagesUnavailable(p: Array<out String>, u: UserHandle, r: Boolean) = cargar()
            // Congelar/descongelar (`pm suspend`, autocongelación) cambia el icono (gris mientras está
            // suspendida): sin esto se quedaba gris en el inicio y el Buscador aun descongelada.
            override fun onPackagesSuspended(p: Array<out String>, u: UserHandle) {
                p.forEach { Iconos.olvidarPaquete(it) }
                cargar()
            }
            override fun onPackagesUnsuspended(p: Array<out String>, u: UserHandle) {
                p.forEach { Iconos.olvidarPaquete(it) }
                cargar()
            }
            override fun onShortcutsChanged(p: String, s: MutableList<ShortcutInfo>, u: UserHandle) {
                Iconos.olvidarAtajos(p)
                avisar()
            }
        }, principal)
        cargar()
    }

    fun escuchar(f: () -> Unit) { oyentes.add(f) }
    fun dejarDeEscuchar(f: () -> Unit) { oyentes.remove(f) }

    /** Avisa a la pantalla de inicio de que algo ha cambiado (en el hilo principal). */
    fun avisar() {
        principal.post { oyentes.toList().forEach { it() } }
    }

    /** Lee las apps en segundo plano y luego prepara sus iconos. */
    fun cargar() {
        synchronized(this) {
            if (cargando) {
                repetir = true
                return
            }
            cargando = true
        }
        Thread {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
            try {
                val actividades = la(app).getActivityList(null, Process.myUserHandle())
                val mapa = HashMap<ComponentName, LauncherActivityInfo>()
                // También las de Catapult (su pantalla principal y el Buscador): si no, siendo la pantalla de
                // inicio, no habría forma de llegar a Atajos, Shh, Escudo…
                val nueva = actividades
                    .map {
                        mapa[it.componentName] = it
                        AppEntry(it.label.toString(), it.componentName)
                    }
                    .sortedBy { it.norm }
                synchronized(infos) {
                    infos.clear()
                    infos.putAll(mapa)
                }
                lista = nueva
                cargadas = true
                avisar()
                Iconos.precargar(app, nueva.map { it.cn })
            } catch (_: Exception) {
            } finally {
                val otraVez: Boolean
                synchronized(this) {
                    cargando = false
                    otraVez = repetir
                    repetir = false
                }
                if (otraVez) cargar()
            }
        }.start()
    }

    fun info(cn: ComponentName): LauncherActivityInfo? = synchronized(infos) { infos[cn] }

    fun instalada(cn: ComponentName) = synchronized(infos) { infos.containsKey(cn) }

    fun etiqueta(cn: ComponentName): String = info(cn)?.label?.toString() ?: cn.packageName

    /** Las del cajón: todas menos las ocultas. */
    fun visibles(c: Context): List<AppEntry> {
        val ocultas = Ajustes.ocultas(c)
        return if (ocultas.isEmpty()) lista else lista.filter { "a:" + it.cn.flattenToString() !in ocultas }
    }

    /** Las que se ven en el cajón ahora: con un modo de concentración encendido pueden ser menos ([Modos]). */
    fun delCajon(c: Context): List<AppEntry> = com.atajosbotones.app.logica.Modos.filtrar(c, visibles(c))

    /** Las más abiertas (el mismo contador que usa el Buscador). */
    fun frecuentes(c: Context, n: Int): List<AppEntry> {
        val usos = Motor.usos(c)
        return delCajon(c)
            .map { it to usos.getInt(it.clave, 0) }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(n)
            .map { it.first }
    }

    // ------------------------------------------------------------------ abrir

    private fun opciones(v: View?) = v?.let {
        ActivityOptions.makeClipRevealAnimation(it, 0, 0, it.width, it.height).toBundle()
    }

    private fun limites(v: View?): Rect? = v?.let {
        val p = IntArray(2)
        it.getLocationOnScreen(p)
        Rect(p[0], p[1], p[0] + it.width, p[1] + it.height)
    }

    fun abrir(c: Context, cn: ComponentName, v: View?) {
        // Autocongelada: primero se descongela (con Shizuku) y luego se abre.
        if (com.atajosbotones.app.buscador.Autocongelar.congelada(c, cn.packageName)) {
            com.atajosbotones.app.buscador.Autocongelar.antesDeAbrir(c, cn.packageName) { abrirYa(c, cn, null) }
            return
        }
        abrirYa(c, cn, v)
    }

    private fun abrirYa(c: Context, cn: ComponentName, v: View?) {
        val usos = Motor.usos(c)
        val clave = "app:" + cn.flattenToString()
        usos.edit().putInt(clave, usos.getInt(clave, 0) + 1).apply()
        try {
            la(c).startMainActivity(cn, Process.myUserHandle(), limites(v), opciones(v))
        } catch (_: Exception) {
            try {
                c.startActivity(Motor.intentApp(cn), opciones(v))
            } catch (_: Exception) {
                Toast.makeText(c, "No se puede abrir", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun abrirElemento(c: Context, e: Elemento, v: View?) {
        when (e) {
            is Elemento.App -> abrir(c, e.cn, v)
            is Elemento.Atajo -> {
                val si = atajoFijado(c, e)
                if (si == null) {
                    Toast.makeText(c, "Este acceso directo ya no existe", Toast.LENGTH_SHORT).show()
                    return
                }
                abrirAtajo(c, si, v)
            }
            is Elemento.Carpeta, is Elemento.Widget, is Elemento.Pila -> Unit // los abre la pantalla de inicio
        }
    }

    fun abrirAtajo(c: Context, si: ShortcutInfo, v: View?) {
        try {
            la(c).startShortcut(si, limites(v), opciones(v))
        } catch (_: Exception) {
            Toast.makeText(c, "No se puede abrir", Toast.LENGTH_SHORT).show()
        }
    }

    fun infoApp(c: Context, paquete: String) {
        try {
            c.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$paquete")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }

    // ------------------------------------------------------------------ accesos directos

    /** Solo el launcher predeterminado puede leer los accesos directos de otras apps. */
    fun puedeAtajos(c: Context) = try {
        la(c).hasShortcutHostPermission()
    } catch (_: Exception) {
        false
    }

    /** Los accesos de una app (los de mantener pulsado), como mucho [n]. */
    fun atajos(c: Context, cn: ComponentName, n: Int = 4): List<ShortcutInfo> {
        if (!puedeAtajos(c)) return emptyList()
        return try {
            val q = LauncherApps.ShortcutQuery()
                .setPackage(cn.packageName)
                .setActivity(cn)
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST)
            (la(c).getShortcuts(q, Process.myUserHandle()) ?: emptyList())
                .filter { it.isEnabled }
                .sortedWith(compareBy<ShortcutInfo> { if (it.isDynamic) 1 else 0 }.thenBy { it.rank })
                .take(n)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun atajoFijado(c: Context, e: Elemento.Atajo): ShortcutInfo? {
        if (!puedeAtajos(c)) return null
        return try {
            val q = LauncherApps.ShortcutQuery()
                .setPackage(e.paquete)
                .setShortcutIds(listOf(e.id))
                .setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            la(c).getShortcuts(q, Process.myUserHandle())?.firstOrNull()
        } catch (_: Exception) {
            null
        }
    }

    /** Tras quitar un acceso fijado, se le dice al sistema cuáles quedan de esa app. */
    fun soltarAtajo(c: Context, e: Elemento.Atajo) {
        if (!puedeAtajos(c)) return
        val quedan = Escritorio.todo(c)
            .filterIsInstance<Elemento.Atajo>()
            .filter { it.paquete == e.paquete && it.id != e.id }
            .map { it.id }
        try {
            la(c).pinShortcuts(e.paquete, quedan, Process.myUserHandle())
        } catch (_: Exception) {
        }
    }
}
