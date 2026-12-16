package com.atajosbotones.app.lanzadera

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.Executors

/**
 * Órdenes de consola con los permisos de ADB (usuario «shell») a través de **Shizuku**, como en
 * #ModoDiablo de Catapult. Con eso Lanzadera puede encender el wifi o los datos de verdad, bloquear el
 * panel del sistema mientras se ve la pantalla de inicio y volver a darse los permisos que le quiten.
 *
 * Shizuku hay que arrancarlo tras cada reinicio (depuración inalámbrica o por cable).
 */
object Consola {
    const val PAQUETE_SHIZUKU = "moe.shizuku.privileged.api"
    private const val CODIGO_PERMISO = 7_710

    enum class Estado { NO_INSTALADO, PARADO, SIN_PERMISO, LISTO }

    /** Las órdenes van de una en una y en orden (bloquear/desbloquear el panel no se pueden adelantar). */
    private val cola = Executors.newSingleThreadExecutor { r -> Thread(r, "consola").apply { priority = Thread.NORM_PRIORITY - 1 } }
    private val principal = Handler(Looper.getMainLooper())

    fun estado(c: Context): Estado {
        val vivo = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        if (!vivo) return if (instalado(c)) Estado.PARADO else Estado.NO_INSTALADO
        return try {
            if (!Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) Estado.LISTO else Estado.SIN_PERMISO
        } catch (_: Throwable) {
            Estado.SIN_PERMISO
        }
    }

    fun listo(c: Context) = estado(c) == Estado.LISTO

    private fun instalado(c: Context) = try {
        c.packageManager.getPackageInfo(PAQUETE_SHIZUKU, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    /** Muestra el diálogo de Shizuku «¿Permitir a Lanzadera…?». */
    fun pedirPermiso(alResponder: (Boolean) -> Unit) {
        try {
            val oyente = object : Shizuku.OnRequestPermissionResultListener {
                override fun onRequestPermissionResult(codigo: Int, resultado: Int) {
                    if (codigo != CODIGO_PERMISO) return
                    Shizuku.removeRequestPermissionResultListener(this)
                    alResponder(resultado == PackageManager.PERMISSION_GRANTED)
                }
            }
            Shizuku.addRequestPermissionResultListener(oyente)
            Shizuku.requestPermission(CODIGO_PERMISO)
        } catch (_: Throwable) {
            alResponder(false)
        }
    }

    /** Cuando Shizuku conecta (al arrancar la app o al ponerse en marcha después). */
    fun alConectar(f: () -> Unit) {
        try {
            Shizuku.addBinderReceivedListenerSticky { f() }
        } catch (_: Throwable) {
        }
    }

    fun abrirShizuku(c: Context) {
        val abrir = c.packageManager.getLaunchIntentForPackage(PAQUETE_SHIZUKU)
        val intent = abrir ?: Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PAQUETE_SHIZUKU"))
        try {
            c.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            try {
                c.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$PAQUETE_SHIZUKU"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            } catch (_: Exception) {
            }
        }
    }

    /**
     * Ejecuta [orden] con `sh -c` como usuario shell y devuelve lo que escribe (salida y errores juntos).
     * Bloquea: llamar fuera del hilo principal. Lanza excepción si Shizuku no está listo.
     *
     * `Shizuku.newProcess` dejó de ser público en la versión 13 de la API, pero sigue existiendo; se llama
     * por reflexión, como en Catapult (proguard-rules.pro lo protege de R8).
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

    /** Ejecuta en segundo plano, en orden; [despues] (si hay) se llama en el hilo principal con la salida. */
    fun enCola(orden: String, despues: ((String?) -> Unit)? = null) {
        cola.execute {
            val salida = try {
                ejecutar(orden)
            } catch (_: Throwable) {
                null
            }
            if (despues != null) principal.post { despues(salida) }
        }
    }

    fun enPrincipal(f: () -> Unit) = principal.post(f)
}
