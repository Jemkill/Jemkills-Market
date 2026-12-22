package com.atajosbotones.app.lanzadera

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import com.atajosbotones.app.profundidad.NotifBloqueo

/**
 * Los paneles de Catapult también bajan sobre la pantalla de bloqueo de Catapult. Ahí, abrir una app, una
 * notificación o un ajuste pide antes desbloquear (como en HyperOS) y el contenido de las notificaciones se
 * esconde según la opción de las notificaciones del bloqueo («Siempre», «Al reconocerte» o «Nunca»).
 */
object TrasDesbloquear {
    /** Se está esperando a que el usuario desbloquee: el panel no se cierra hasta saber cómo acaba. */
    @Volatile
    var esperando = false
        private set

    private val alAcabar = mutableListOf<() -> Unit>()

    fun bloqueado(c: Context) = c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /** ¿Hay que esconder el texto de las notificaciones ahora? */
    fun ocultarContenido(c: Context): Boolean {
        if (!bloqueado(c)) return false
        return when (NotifBloqueo.contenido(c)) {
            NotifBloqueo.SIEMPRE -> false
            NotifBloqueo.NUNCA -> true
            else -> c.getSystemService(KeyguardManager::class.java)?.isDeviceLocked != false
        }
    }

    /** Hace [accion] ya o, con el móvil bloqueado, después de que el usuario lo desbloquee. */
    fun hacer(act: Activity, accion: () -> Unit) {
        val km = act.getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isKeyguardLocked) {
            accion()
            return
        }
        esperando = true
        try {
            km.requestDismissKeyguard(act, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = acabar(accion)
                override fun onDismissCancelled() = acabar(null)
                override fun onDismissError() = acabar(null)
            })
        } catch (_: Exception) {
            acabar(null)
        }
    }

    private fun acabar(accion: (() -> Unit)?) {
        esperando = false
        try {
            accion?.invoke()
        } catch (_: Exception) {
        }
        val lista = alAcabar.toList()
        alAcabar.clear()
        lista.forEach { it() }
    }

    /** Hace [f] cuando no haya un desbloqueo pendiente. */
    fun cuandoAcabe(f: () -> Unit) {
        if (esperando) alAcabar += f else f()
    }
}
