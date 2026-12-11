package com.atajosbotones.app

import android.app.Application
import android.content.Context
import com.atajosbotones.app.datos.BaseDatos
import com.atajosbotones.app.datos.Preferencias
import com.atajosbotones.app.datos.Repositorio
import com.atajosbotones.app.logica.Avisos
import com.atajosbotones.app.logica.Ejecutor
import com.atajosbotones.app.logica.RegistroErrores
import com.atajosbotones.app.logica.Vigilante
import com.atajosbotones.app.buscador.ErroresBuscador
import com.atajosbotones.app.escudo.Enlaces
import com.atajosbotones.app.auriculares.Auriculares
import com.atajosbotones.app.led.Led
import com.atajosbotones.app.diablo.ModoDiablo
import com.atajosbotones.app.reposo.Reposo
import com.atajosbotones.app.shh.Shh
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class AtajosApp : Application() {
    /** Corrutinas que deben seguir aunque se cierre una pantalla (rutinas con esperas, widgets…). */
    val alcance = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate +
            // Un error en una corrutina no debe cerrar la app (y con ella el servicio de accesibilidad).
            CoroutineExceptionHandler { _, error -> RegistroErrores.guardar(this, error, fatal = false) },
    )

    val bd by lazy { BaseDatos.crear(this) }
    val repo by lazy { Repositorio(bd.mapeos(), bd.rutinas()) }
    val preferencias by lazy { Preferencias(this) }
    val ejecutor by lazy { Ejecutor(this) }

    override fun onCreate() {
        super.onCreate()
        RegistroErrores.instalar(this)
        ErroresBuscador.instalar(this)
        Shh.iniciar(this)
        Led.iniciar(this)
        Auriculares.iniciar(this)
        ModoDiablo.iniciar(this)
        Reposo.iniciar(this)
        // La Barra de navegación propia se quitó (2026-12-11): fuera sus opciones guardadas.
        deleteSharedPreferences("barra")
        Avisos.crearCanales(this)
        Vigilante.programar(this)
        // Con Escudo encendido, su VPN revisa cada 30 s que la accesibilidad siga funcionando.
        Enlaces.alRefrescar = { c -> if (Vigilante.estado(c) != Vigilante.Estado.FUNCIONANDO) Vigilante.comprobar(c) }
    }
}

val Context.app: AtajosApp get() = applicationContext as AtajosApp
