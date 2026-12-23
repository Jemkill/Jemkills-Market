package com.atajosbotones.app.lanzadera

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * «Rodear para buscar» de Google, el de verdad. HyperOS solo lo abre desde su propia pantalla de inicio, y abrirlo como hace
 * el sistema pide un permiso de firma (`ACCESS_CONTEXTUAL_SEARCH`), pero desde Android 16 cualquier app **que esté delante** puede
 * pedirlo (`startContextualSearchForApp`). Por eso hace falta esta actividad transparente: se pone delante un instante, lo pide y se
 * quita. Google recibe la pantalla con lo que había debajo.
 */
class RodearActivity : Activity() {

    private val principal = Handler(Looper.getMainLooper())
    private var pedido = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        principal.postDelayed({ cerrar() }, 3_000) // por si Google no llega a abrirse
    }

    override fun onWindowFocusChanged(conFoco: Boolean) {
        super.onWindowFocusChanged(conFoco)
        if (!conFoco || pedido) return
        pedido = true
        try {
            pedir(this)
            Log.i("Rodear", "pedido a Google")
        } catch (e: Throwable) {
            Log.w("Rodear", "no se ha podido abrir", e)
            Toast.makeText(this, "Este móvil no deja abrir «Rodear para buscar»", Toast.LENGTH_LONG).show()
            cerrar()
        }
    }

    override fun onStop() {
        super.onStop()
        cerrar()
    }

    override fun onDestroy() {
        principal.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun cerrar() {
        if (!isFinishing) finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private var ultima = 0L

        fun disponible(c: Context) = c.packageManager.hasSystemFeature("com.google.android.feature.CONTEXTUAL_SEARCH")

        fun abrir(c: Context) {
            val ahora = SystemClock.uptimeMillis()
            if (ahora - ultima < 1_000) return
            ultima = ahora
            if (!disponible(c)) {
                Toast.makeText(c, "Este móvil no tiene «Rodear para buscar»", Toast.LENGTH_LONG).show()
                return
            }
            try {
                c.startActivity(
                    Intent(c, RodearActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
                )
            } catch (e: Exception) {
                Log.w("Rodear", "no se ha podido abrir la actividad", e)
            }
        }

        @SuppressLint("PrivateApi", "BlockedPrivateApi")
        private fun pedir(a: Activity) {
            HiddenApiBypass.addHiddenApiExemptions("L")
            val binder = Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
                .invoke(null, "contextual_search") as? IBinder ?: error("sin servicio")
            val servicio = Class.forName("android.app.contextualsearch.IContextualSearchManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)!!
            val tipo = Class.forName("android.app.contextualsearch.ContextualSearchConfig")
            val config = tipo.getDeclaredField("DEFAULT_CONFIG").apply { isAccessible = true }.get(null)
            Class.forName("android.app.contextualsearch.IContextualSearchManager")
                .getMethod("startContextualSearchForApp", tipo).invoke(servicio, config)
        }
    }
}
