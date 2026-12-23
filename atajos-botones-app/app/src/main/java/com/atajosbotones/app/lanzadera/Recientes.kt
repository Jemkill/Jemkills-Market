package com.atajosbotones.app.lanzadera

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ColorSpace
import android.hardware.HardwareBuffer
import android.os.IBinder
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/**
 * Las apps recientes del sistema para [RecientesActivity], con Shizuku: el usuario shell tiene `REAL_GET_TASKS`,
 * `READ_FRAME_BUFFER` (las capturas de cada tarjeta), `START_TASKS_FROM_RECENTS` y `REMOVE_TASKS`. Todo es API
 * oculta de `IActivityTaskManager`, llamada por reflexión (cambia de una versión de Android a otra), como en
 * `diablo/Consola.quitarTareas`. Llamar fuera del hilo principal.
 */
object Recientes {

    class Tarea(val id: Int, val componente: ComponentName?, val intent: Intent?, val etiqueta: String?)

    private fun atm(): Any? {
        HiddenApiBypass.addHiddenApiExemptions("L")
        val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity_task"))
        return Class.forName("android.app.IActivityTaskManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder)
    }

    /** Las tareas recientes, la más reciente primero, sin la pantalla de inicio ni las propias recientes. */
    fun lista(c: Context, max: Int = 20): List<Tarea> {
        val a = atm() ?: return emptyList()
        val m = a.javaClass.methods.first { it.name == "getRecentTasks" && it.parameterTypes.size == 3 }
        val usuario = android.os.Process.myUid() / 100_000
        // 0x0002 = RECENT_IGNORE_UNAVAILABLE: sin las tareas cuya app ya no está.
        val res = m.invoke(a, max + 4, 0x0002, usuario) ?: return emptyList()
        @Suppress("UNCHECKED_CAST")
        val infos = res.javaClass.getMethod("getList").invoke(res) as List<ActivityManager.RecentTaskInfo>
        return infos.mapNotNull { t ->
            val base = t.baseIntent
            val comp = base?.component ?: t.baseActivity ?: t.topActivity
            val pkg = comp?.packageName ?: return@mapNotNull null
            if (base?.hasCategory(Intent.CATEGORY_HOME) == true) return@mapNotNull null
            if (pkg == "com.miui.home") return@mapNotNull null
            if (pkg == c.packageName && comp.className.let { it.endsWith(".InicioActivity") || it.endsWith(".RecientesActivity") || it.endsWith(".PanelesActivity") }) {
                return@mapNotNull null
            }
            val etiqueta = try {
                t.taskDescription?.label?.toString()?.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
            Tarea(t.taskId, comp, base, etiqueta)
        }.take(max)
    }

    /** La captura de la tarea tal como se vio por última vez (la que guarda el sistema), o null. */
    fun captura(id: Int): Bitmap? {
        val a = atm() ?: return null
        // Hasta Android 16 las capturas están en IActivityTaskManager; desde Android 17, en ITaskSnapshotManager
        // (se pide a IActivityTaskManager.getTaskSnapshotManager y se envuelve también con Shizuku).
        val dueños = mutableListOf(a)
        gestorCapturas(a)?.let { dueños.add(0, it) }
        val metodos = dueños.flatMap { d ->
            d.javaClass.methods.filter {
                (it.name == "getTaskSnapshot" || it.name == "takeTaskSnapshot") && it.parameterTypes.firstOrNull() == Int::class.javaPrimitiveType
            }.sortedBy { if (it.name == "getTaskSnapshot") 0 else 1 }.map { d to it }
        }
        if (metodos.isEmpty()) android.util.Log.w("Recientes", "sin getTaskSnapshot")
        // Primero la guardada de baja resolución (menos memoria), luego la normal y, si no hay, se hace una ahora.
        for ((dueño, m) in metodos) {
            val tipos = m.parameterTypes
            val conLong = tipos.any { it == Long::class.javaPrimitiveType }
            // Android 17: getTaskSnapshot(taskId, long banderas, int resolución). Se prueban las combinaciones que
            // tienen sentido (resolución baja, alta o cualquiera; sin banderas o con REFERENCE_WRITE_TO_PARCEL = 8)
            // y se recuerda la que da imagen.
            val pruebas = combinacion?.let { listOf(it) } ?: if (conLong) {
                listOf(2 to 0L, 1 to 0L)
            } else {
                listOf(1 to 0L, 0 to 0L)
            }
            for ((res, banderas) in pruebas) {
                if (m.name == "takeTaskSnapshot" && res == 2) continue
                var bools = 0
                val args = tipos.mapIndexed { i, t ->
                    when {
                        i == 0 -> id
                        t == Boolean::class.javaPrimitiveType -> {
                            bools++
                            // getTaskSnapshot(id, isLowResolution, …) hasta Android 16; takeTaskSnapshot(id, updateCache).
                            if (m.name == "getTaskSnapshot" && bools == 1) res == 1 else m.name == "takeTaskSnapshot"
                        }
                        t == Long::class.javaPrimitiveType -> banderas
                        t == Int::class.javaPrimitiveType -> res
                        else -> null
                    }
                }.toTypedArray()
                val snap = try {
                    m.invoke(dueño, *args)
                } catch (e: Throwable) {
                    android.util.Log.w("Recientes", "${m.name}${tipos.map { it.simpleName }} ($res, $banderas) falla: ${(e.cause ?: e)}")
                    null
                } ?: continue
                val bmp = aBitmap(snap)
                if (bmp != null) {
                    if (combinacion == null && conLong) android.util.Log.i("Recientes", "${m.name} con resolución $res y banderas $banderas")
                    if (conLong) combinacion = res to banderas
                    return bmp
                }
                android.util.Log.w("Recientes", "${m.name} ($res, $banderas): captura sin imagen")
            }
        }
        return null
    }

    /** La combinación de [captura] que funcionó en este móvil. */
    private var combinacion: Pair<Int, Long>? = null

    private var gestor: Any? = null

    /** El ITaskSnapshotManager de Android 17 por el binder de Shizuku, o null si no existe. */
    private fun gestorCapturas(atm: Any): Any? {
        gestor?.let { return it }
        return try {
            val m = atm.javaClass.methods.firstOrNull { it.name == "getTaskSnapshotManager" && it.parameterTypes.isEmpty() } ?: return null
            val crudo = m.invoke(atm) ?: return null
            val binder = crudo.javaClass.getMethod("asBinder").invoke(crudo) as IBinder
            Class.forName("android.window.ITaskSnapshotManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, ShizukuBinderWrapper(binder))
                .also { gestor = it }
        } catch (e: Throwable) {
            android.util.Log.w("Recientes", "getTaskSnapshotManager: ${(e.cause ?: e)}")
            null
        }
    }

    private fun aBitmap(snap: Any): Bitmap? {
        // En Android 17 getHardwareBuffer() devuelve null fuera del sistema aunque la imagen venga dentro
        // (campo mSnapshot): se lee el campo si hace falta.
        val hb = try {
            snap.javaClass.getMethod("getHardwareBuffer").invoke(snap) as? HardwareBuffer
        } catch (_: Throwable) {
            null
        } ?: try {
            snap.javaClass.getDeclaredField("mSnapshot").apply { isAccessible = true }.get(snap) as? HardwareBuffer
        } catch (e: Throwable) {
            android.util.Log.w("Recientes", "mSnapshot: ${(e.cause ?: e)}")
            null
        } ?: return null
        val cs = try {
            snap.javaClass.getMethod("getColorSpace").invoke(snap) as? ColorSpace
        } catch (_: Throwable) {
            null
        } ?: ColorSpace.get(ColorSpace.Named.SRGB)
        return try {
            Bitmap.wrapHardwareBuffer(hb, cs)
        } catch (e: Throwable) {
            android.util.Log.w("Recientes", "wrapHardwareBuffer: $e")
            null
        }
    }

    /** Vuelve a la tarea tal como estaba. [opciones]: la animación (si el sistema no la acepta, se abre sin ella). */
    fun abrir(c: Context, t: Tarea, opciones: android.os.Bundle? = null): Boolean {
        val ok = try {
            val a = atm()
            val m = a?.javaClass?.methods?.firstOrNull { it.name == "startActivityFromRecents" && it.parameterTypes.size == 2 }
            val r = try {
                m?.invoke(a, t.id, opciones) as? Int
            } catch (e: Throwable) {
                if (opciones == null) throw e
                android.util.Log.w("Catapult", "recientes: sin animación: ${e.cause ?: e}")
                m?.invoke(a, t.id, null) as? Int
            }
            r != null && r >= 0
        } catch (_: Throwable) {
            false
        }
        if (ok) return true
        // Si no, se abre la app desde su intent de inicio.
        val i = t.intent?.let { Intent(it) } ?: t.componente?.let { c.packageManager.getLaunchIntentForPackage(it.packageName) }
        return try {
            c.startActivity(i!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: Exception) {
            false
        }
    }

    /** Quita tarjetas (como deslizarlas fuera en las recientes del sistema). */
    fun quitar(ids: List<Int>) = try {
        com.atajosbotones.app.diablo.Consola.quitarTareas(ids)
    } catch (_: Throwable) {
        0
    }
}
