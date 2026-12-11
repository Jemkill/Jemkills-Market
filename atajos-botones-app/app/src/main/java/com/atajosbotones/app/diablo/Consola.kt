package com.atajosbotones.app.diablo

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

/**
 * Órdenes de consola con permisos de ADB a través de **Shizuku**.
 *
 * Sin root, desde Android 14 una app no puede cerrar otras (`killBackgroundProcesses` solo cierra las
 * suyas) ni prohibirles el segundo plano. El usuario «shell» de ADB sí puede (`am force-stop`,
 * `cmd appops`), y Shizuku presta ese usuario a las apps que él autoriza. Hay que arrancar Shizuku
 * después de cada reinicio (depuración inalámbrica, sin PC).
 */
object Consola {
    const val PAQUETE_SHIZUKU = "moe.shizuku.privileged.api"
    private const val CODIGO_PERMISO = 6_660

    enum class Estado { NO_INSTALADO, PARADO, SIN_PERMISO, LISTO }

    fun estado(contexto: Context): Estado {
        val vivo = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!vivo) return if (instalado(contexto)) Estado.PARADO else Estado.NO_INSTALADO
        return try {
            if (!Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                Estado.LISTO
            } else {
                Estado.SIN_PERMISO
            }
        } catch (_: Throwable) {
            Estado.SIN_PERMISO
        }
    }

    fun listo(contexto: Context) = estado(contexto) == Estado.LISTO

    private fun instalado(contexto: Context) = try {
        contexto.packageManager.getPackageInfo(PAQUETE_SHIZUKU, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Muestra el diálogo de Shizuku «¿Permitir a Catapult…?». */
    fun pedirPermiso() {
        try {
            Shizuku.requestPermission(CODIGO_PERMISO)
        } catch (_: Throwable) {
        }
    }

    fun abrirShizuku(contexto: Context) {
        val abrir = contexto.packageManager.getLaunchIntentForPackage(PAQUETE_SHIZUKU)
        val intent = abrir ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PAQUETE_SHIZUKU"))
        try {
            contexto.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            contexto.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PAQUETE_SHIZUKU"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /**
     * Quita tarjetas de la multitarea (y cierra lo que quede de su app), como deslizarlas fuera a mano.
     * No hay orden de consola para esto: se llama a `IActivityTaskManager.removeTask` con el binder de
     * Shizuku (permiso REMOVE_TASKS del usuario shell). Es API oculta: hace falta HiddenApiBypass.
     * Devuelve cuántas se quitaron.
     */
    fun quitarTareas(ids: List<Int>): Int {
        if (ids.isEmpty()) return 0
        HiddenApiBypass.addHiddenApiExemptions("L")
        val binder = ShizukuBinderWrapper(SystemServiceHelper.getSystemService("activity_task"))
        val atm = Class.forName("android.app.IActivityTaskManager\$Stub")
            .getMethod("asInterface", IBinder::class.java)
            .invoke(null, binder) ?: return 0
        val quitar = atm.javaClass.getMethod("removeTask", Int::class.javaPrimitiveType)
        return ids.count { id ->
            try {
                quitar.invoke(atm, id) != false
            } catch (_: Throwable) {
                false
            }
        }
    }

    /**
     * Ejecuta [orden] con `sh -c` como usuario shell y devuelve lo que escribe (salida y errores juntos).
     * Bloquea: llamar fuera del hilo principal. Lanza excepción si Shizuku no está listo.
     *
     * `Shizuku.newProcess` dejó de ser público en la versión 13 de la API, pero sigue existiendo; se
     * llama por reflexión, como hacen casi todas las apps que usan Shizuku para órdenes sueltas.
     */
    fun ejecutar(orden: String): String {
        val metodo = Shizuku::class.java.getDeclaredMethod(
            "newProcess",
            Array<String>::class.java,
            Array<String>::class.java,
            String::class.java,
        )
        metodo.isAccessible = true
        val proceso = metodo.invoke(null, arrayOf("sh", "-c", "($orden) 2>&1"), null, null) as Process
        val salida = proceso.inputStream.bufferedReader().use { it.readText() }
        proceso.waitFor()
        return salida
    }
}
