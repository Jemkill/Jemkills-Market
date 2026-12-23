package com.atajosbotones.app.logica

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.KeyEvent
import android.widget.Toast
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.ModoSonido
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.shh.logica.ControlModo
import com.atajosbotones.app.ui.EjecutarActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ejecuta los pasos de un atajo o de una rutina. */
class Ejecutor(private val app: AtajosApp) {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val notificaciones = app.getSystemService(NotificationManager::class.java)
    private val bloqueo = app.getSystemService(KeyguardManager::class.java)
    private val camaras = app.getSystemService(CameraManager::class.java)

    /** Paso «Detener aquí» o respuesta «No» a una pregunta. */
    private class Detener : Exception()

    private val linterna: String? = try {
        camaras.cameraIdList.firstOrNull { id ->
            camaras.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
        }
    } catch (_: Exception) {
        null
    }
    private var linternaEncendida = false

    init {
        linterna?.let {
            try {
                camaras.registerTorchCallback(object : CameraManager.TorchCallback() {
                    override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                        if (cameraId == linterna) linternaEncendida = enabled
                    }
                }, Handler(Looper.getMainLooper()))
            } catch (_: Exception) {
            }
        }
    }

    fun necesitaDesbloqueo(m: Mapeo) = m.pedirDesbloqueo && m.abrePantalla && bloqueo.isKeyguardLocked

    /**
     * Punto de entrada desde los botones: si el móvil está bloqueado y el atajo abre algo,
     * primero se pide el desbloqueo (huella, PIN…) con una pantalla transparente.
     */
    fun lanzar(m: Mapeo) {
        if (necesitaDesbloqueo(m)) {
            try {
                app.startActivity(EjecutarActivity.intent(app, m.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
                aviso("No se pudo pedir el desbloqueo. Desbloquea el móvil y repite el atajo.")
            }
        } else {
            ejecutar(m)
        }
    }

    fun ejecutar(m: Mapeo): Job = ejecutarPasos(m.pasos, m.vibrar)

    fun ejecutarRutina(r: Rutina): Job = ejecutarPasos(r.pasos, vibrarAlEmpezar = false)

    /** Ejecuta los pasos en orden. Los pasos sin espera se ejecutan de inmediato. */
    private fun ejecutarPasos(pasos: List<Paso>, vibrarAlEmpezar: Boolean): Job = app.alcance.launch {
        if (vibrarAlEmpezar) Haptica.golpe(app, Haptica.Golpe.MEDIO)
        try {
            ejecutarLista(pasos, 0)
        } catch (_: Detener) {
        }
    }

    private suspend fun ejecutarLista(pasos: List<Paso>, nivel: Int) {
        if (nivel > MAX_NIVEL) {
            aviso("Hay demasiados pasos unos dentro de otros; se han saltado los más internos.")
            return
        }
        for (paso in pasos) {
            try {
                ejecutarPaso(paso, nivel)
            } catch (e: Detener) {
                throw e
            } catch (e: CancellationException) {
                throw e
            } catch (_: SecurityException) {
                aviso("«${paso.descripcion}»: falta un permiso. Revisa la guía de permisos.")
            } catch (_: ActivityNotFoundException) {
                aviso("«${paso.descripcion}»: no hay ninguna app que lo abra.")
            } catch (e: Exception) {
                aviso("«${paso.descripcion}» ha fallado: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun ejecutarPaso(paso: Paso, nivel: Int) {
        when (paso) {
            is Paso.AbrirApp -> {
                val intent = app.packageManager.getLaunchIntentForPackage(paso.paquete)
                    ?: throw ActivityNotFoundException(paso.paquete)
                abrir(intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            }

            is Paso.AbrirEnlace -> abrir(Enlaces.intent(paso.uri))

            is Paso.AccesoDirecto -> abrir(Intent.parseUri(paso.intentUri, Intent.URI_INTENT_SCHEME))

            is Paso.Linterna -> {
                val id = linterna ?: return aviso("Este móvil no tiene linterna accesible.")
                val encender = when (paso.modo) {
                    Modo.ALTERNAR -> !linternaEncendida
                    Modo.ENCENDER -> true
                    Modo.APAGAR -> false
                }
                camaras.setTorchMode(id, encender)
                linternaEncendida = encender
            }

            is Paso.NoMolestar -> {
                if (!notificaciones.isNotificationPolicyAccessGranted) {
                    return aviso("Falta el acceso a «No molestar». Concédelo en la guía de permisos.")
                }
                val activo = notificaciones.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                val encender = when (paso.modo) {
                    Modo.ALTERNAR -> !activo
                    Modo.ENCENDER -> true
                    Modo.APAGAR -> false
                }
                notificaciones.setInterruptionFilter(
                    if (encender) NotificationManager.INTERRUPTION_FILTER_PRIORITY else NotificationManager.INTERRUPTION_FILTER_ALL,
                )
            }

            is Paso.Sonido -> {
                val nuevo = when (paso.modo) {
                    ModoSonido.NORMAL -> AudioManager.RINGER_MODE_NORMAL
                    ModoSonido.VIBRACION -> AudioManager.RINGER_MODE_VIBRATE
                    ModoSonido.SILENCIO -> AudioManager.RINGER_MODE_SILENT
                    ModoSonido.CICLO -> when (audio.ringerMode) {
                        AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
                        AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
                        else -> AudioManager.RINGER_MODE_NORMAL
                    }
                }
                try {
                    audio.ringerMode = nuevo
                } catch (_: SecurityException) {
                    aviso("Para cambiar a silencio hace falta el acceso a «No molestar» (guía de permisos).")
                }
            }

            is Paso.Volumen -> {
                val stream = paso.flujo.stream
                val maximo = audio.getStreamMaxVolume(stream)
                val minimo = audio.getStreamMinVolume(stream)
                val valor = (minimo + (maximo - minimo) * paso.porcentaje.coerceIn(0, 100) / 100f).toInt()
                audio.setStreamVolume(stream, valor, 0)
            }

            is Paso.Rotacion -> {
                if (!Settings.System.canWrite(app)) {
                    return aviso("Para girar la pantalla, permite «Modificar ajustes del sistema» (guía de permisos).")
                }
                val resolver = app.contentResolver
                val activa = Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                val activar = when (paso.modo) {
                    Modo.ALTERNAR -> !activa
                    Modo.ENCENDER -> true
                    Modo.APAGAR -> false
                }
                if (!activar) {
                    // Como el botón del sistema: se bloquea en la orientación que tiene ahora la pantalla.
                    val giro = app.getSystemService(android.hardware.display.DisplayManager::class.java)
                        ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)?.rotation
                    if (giro != null) Settings.System.putInt(resolver, Settings.System.USER_ROTATION, giro)
                }
                Settings.System.putInt(resolver, Settings.System.ACCELEROMETER_ROTATION, if (activar) 1 else 0)
            }

            is Paso.Brillo -> {
                if (!Settings.System.canWrite(app)) {
                    return aviso("Para cambiar el brillo, permite «Modificar ajustes del sistema» (guía de permisos).")
                }
                val resolver = app.contentResolver
                if (paso.porcentaje < 0) {
                    Settings.System.putInt(
                        resolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC,
                    )
                } else {
                    Settings.System.putInt(
                        resolver,
                        Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
                    )
                    val valor = (paso.porcentaje.coerceIn(0, 100) * 255 / 100).coerceIn(1, 255)
                    Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, valor)
                }
            }

            is Paso.Multimedia -> {
                val ahora = SystemClock.uptimeMillis()
                audio.dispatchMediaKeyEvent(KeyEvent(ahora, ahora, KeyEvent.ACTION_DOWN, paso.accion.keyCode, 0))
                audio.dispatchMediaKeyEvent(KeyEvent(ahora, ahora, KeyEvent.ACTION_UP, paso.accion.keyCode, 0))
            }

            is Paso.Sistema -> {
                val servicio = ServicioAtajos.instancia
                    ?: return aviso("Activa el servicio de accesibilidad para «${paso.accion.texto}».")
                if (paso.accion == com.atajosbotones.app.datos.AccionSistema.RODEAR) {
                    com.atajosbotones.app.lanzadera.RodearActivity.abrir(servicio)
                    return
                }
                if (!servicio.performGlobalAction(paso.accion.global)) {
                    aviso("Tu móvil no permite «${paso.accion.texto}».")
                }
            }

            is Paso.Notificacion -> {
                if (!Permisos.notificaciones(app)) return aviso("${paso.titulo}: ${paso.texto}")
                Avisos.notificar(app, paso.titulo, paso.texto, paso.enlace)
            }

            is Paso.Confirmar -> {
                if (!Permisos.notificaciones(app) && ServicioAtajos.instancia == null) {
                    aviso("No se puede preguntar «${paso.pregunta}»: faltan las notificaciones.")
                    throw Detener()
                }
                if (Avisos.preguntar(app, paso.pregunta, listOf("Sí", "No")) != 0) throw Detener()
            }

            is Paso.Menu -> {
                val elegida = Avisos.preguntar(app, paso.pregunta, paso.opciones.map { it.nombre }) ?: throw Detener()
                ejecutarLista(paso.opciones[elegida].pasos, nivel + 1)
            }

            is Paso.Si -> {
                val cumple = Condiciones.evaluar(app, paso.condicion) != paso.negar
                ejecutarLista(if (cumple) paso.entonces else paso.siNo, nivel + 1)
            }

            is Paso.Repetir -> repeat(paso.veces.coerceIn(1, MAX_REPETICIONES)) { ejecutarLista(paso.pasos, nivel + 1) }

            is Paso.EjecutarAtajo -> {
                val m = app.repo.obtener(paso.mapeoId) ?: return aviso("El atajo «${paso.nombre}» ya no existe.")
                ejecutarLista(m.pasos, nivel + 1)
            }

            // Se ejecutan sus acciones aunque la rutina esté desactivada o su disparador no se cumpla:
            // así una rutina sirve también como atajo de botones, de Ajustes rápidos o del widget.
            is Paso.EjecutarRutina -> {
                val r = app.repo.obtenerRutina(paso.rutinaId) ?: return aviso("La rutina «${paso.nombre}» ya no existe.")
                ejecutarLista(r.pasos, nivel + 1)
            }

            is Paso.Esperar -> delay(paso.ms)

            is Paso.Vibrar -> vibrar(paso.ms)

            is Paso.Conexion -> withContext(Dispatchers.IO) { Poderes.conexion(app, paso.tipo, paso.modo) }
                ?.let { aviso("«${paso.descripcion}»: $it") }

            is Paso.Concentracion -> {
                if (!Funciones.extras) return aviso("«${paso.descripcion}»: esta versión de Catapult no lleva Shh.")
                val encender = when (paso.modo) {
                    Modo.ENCENDER -> true
                    Modo.APAGAR -> false
                    Modo.ALTERNAR -> null
                }
                ControlModo.aplicar(app, encender, paso.perfilId, paso.nombre)?.let { aviso("«${paso.descripcion}»: $it") }
            }

            is Paso.ControlApp -> withContext(Dispatchers.IO) { Poderes.controlApp(app, paso.accion, paso.paquete) }
                ?.let { aviso("«${paso.descripcion}»: $it") }

            Paso.Detener -> throw Detener()
        }
    }

    private fun abrir(intent: Intent) {
        app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    fun vibrar(ms: Long) {
        val vibrador: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            app.getSystemService(Vibrator::class.java)
        }
        vibrador?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
    }

    fun aviso(texto: String) {
        Handler(Looper.getMainLooper()).post { Toast.makeText(app, texto, Toast.LENGTH_LONG).show() }
    }

    private companion object {
        const val MAX_NIVEL = 8
        const val MAX_REPETICIONES = 50
    }
}
