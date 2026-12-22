package com.atajosbotones.app

import android.app.Application
import android.content.Context
import com.atajosbotones.app.datos.BaseDatos
import com.atajosbotones.app.datos.Preferencias
import com.atajosbotones.app.datos.Repositorio
import com.atajosbotones.app.logica.Avisos
import com.atajosbotones.app.logica.Ejecutor
import com.atajosbotones.app.logica.Funciones
import com.atajosbotones.app.logica.RegistroErrores
import com.atajosbotones.app.logica.Vigilante
import com.atajosbotones.app.buscador.ErroresBuscador
import com.atajosbotones.app.escudo.Enlaces
import com.atajosbotones.app.auriculares.Auriculares
import com.atajosbotones.app.led.Led
import com.atajosbotones.app.diablo.AjustesJuegos
import com.atajosbotones.app.diablo.ModoDiablo
import com.atajosbotones.app.reposo.Reposo
import com.atajosbotones.app.shh.Shh
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import android.content.Intent
import com.atajosbotones.app.escudomas.EscudoMas
import com.atajosbotones.app.shh.logica.BloqueoApps
import com.atajosbotones.app.escudomas.HerramientasEscudoActivity
import rikka.shizuku.Shizuku
import com.atajosbotones.app.lanzadera.Lanzadera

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
        // Si Android cerró Catapult con los botones ocultos y el servicio no vuelve en unos segundos, los botones sí.
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            try {
                com.atajosbotones.app.lanzadera.GestosNavegacion.revisarSinServicio(this)
                // Y el Escudo, si Android falló al encenderlo mientras se actualizaba la app.
                com.atajosbotones.app.escudo.EscudoVpn.recuperar(this)
            } catch (_: Throwable) {
            }
        }, 8000)
        // En la build del POCO solo van Atajos, Rutinas, Iconos y Escudo: el resto ni se arranca.
        if (Funciones.extras) {
            ErroresBuscador.instalar(this)
            Shh.iniciar(this)
            // Páginas del inicio y pantallas de bloqueo que salen con Shh.
            com.atajosbotones.app.logica.Momentos.iniciar(this)
            Led.iniciar(this)
            Auriculares.iniciar(this)
            ModoDiablo.iniciar(this)
            Reposo.iniciar(this)
            // Buscador: comandos (funciones, rutinas y atajos) y autocongelación al apagar la pantalla.
            com.atajosbotones.app.logica.ComandosBuscador.conectar(this)
            com.atajosbotones.app.buscador.Autocongelar.iniciar(this)
            // Widgets de Tesela con Material You: repintarlos al cambiar el fondo o el modo oscuro.
            com.atajosbotones.app.tesela.widgets.MaterialYou.seguir(this)
            // Y al añadir o cambiar un evento en el calendario, los widgets con eventos se redibujan solos.
            com.atajosbotones.app.tesela.widgets.SeguirCalendario.iniciar(this)
        }
        // La Barra de navegación propia se quitó (2026-12-11): fuera sus opciones guardadas.
        deleteSharedPreferences("barra")
        Avisos.crearCanales(this)
        Vigilante.programar(this)
        // Escudo › Herramientas avanzadas (solo en Catapult) y, tras reiniciar, volver a cortar internet a
        // las apps del cortafuegos en cuanto Shizuku esté en marcha.
        Enlaces.abrirHerramientas = { c ->
            c.startActivity(Intent(c, HerramientasEscudoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        try {
            Shizuku.addBinderReceivedListenerSticky {
                alcance.launch(Dispatchers.IO) {
                    EscudoMas.reaplicar(this@AtajosApp)
                    if (Funciones.extras) {
                        BloqueoApps.revisar(this@AtajosApp)
                        AjustesJuegos.reaplicarTodos(this@AtajosApp)
                    }
                    // Si a Catapult le falta el permiso de ADB, se lo da él mismo y repasa la accesibilidad.
                    if (!Vigilante.puedeReactivarSola(this@AtajosApp) && Vigilante.concederPermisoConShizuku(this@AtajosApp)) {
                        Vigilante.comprobar(this@AtajosApp)
                    }
                }
            }
        } catch (_: Throwable) {
        }
        // Con Escudo encendido, su VPN revisa cada 30 s que la accesibilidad siga funcionando.
        Enlaces.alRefrescar = { c -> if (Vigilante.estado(c) != Vigilante.Estado.FUNCIONANDO) Vigilante.comprobar(c) }
        // La pantalla de inicio (antes la app Lanzadera).
        Lanzadera.iniciar(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Lanzadera.recortar(level)
    }
}

val Context.app: AtajosApp get() = applicationContext as AtajosApp
