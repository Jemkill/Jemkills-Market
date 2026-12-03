package com.atajosbotones.app.shh

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import com.atajosbotones.app.shh.datos.Repositorio
import com.atajosbotones.app.shh.logica.Notificaciones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Shh (antes la app «Modo silencio»): silencia los mensajes y llamadas de contactos concretos.
 * Lo que antes estaba en su Application vive aquí y lo arranca AtajosApp.
 */
object Shh {
    @Volatile
    private var repositorio: Repositorio? = null

    /** Ámbito de corrutinas que vive mientras viva el proceso. */
    val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun repo(contexto: Context): Repositorio =
        repositorio ?: synchronized(this) {
            repositorio ?: Repositorio(contexto.applicationContext).also { repositorio = it }
        }

    fun iniciar(app: Application) {
        Notificaciones.crearCanales(app)
        ambito.launch { repo(app).asegurarPerfil() }
    }
}

val Context.repo: Repositorio get() = Shh.repo(this)

/** Ejecuta trabajo asíncrono desde un BroadcastReceiver sin que el sistema lo mate a medias. */
fun BroadcastReceiver.enSegundoPlano(contexto: Context, bloque: suspend () -> Unit) {
    val pendiente = goAsync()
    Shh.ambito.launch {
        try {
            bloque()
        } finally {
            pendiente.finish()
        }
    }
}
