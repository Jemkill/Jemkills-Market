package com.atajosbotones.app.logica

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.widget.Toast
import com.atajosbotones.app.AtajosApp
import com.atajosbotones.app.datos.Mapeo
import com.atajosbotones.app.datos.Modo
import com.atajosbotones.app.datos.ModoSonido
import com.atajosbotones.app.datos.Paso
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.ui.EjecutarActivity
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Ejecuta los pasos de un atajo. */
class Ejecutor(private val app: AtajosApp) {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val notificaciones = app.getSystemService(NotificationManager::class.java)
    private val bloqueo = app.getSystemService(KeyguardManager::class.java)
    private val camaras = app.getSystemService(CameraManager::class.java)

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

    /** Ejecuta los pasos en orden. Los pasos sin espera se ejecutan de inmediato. */
    fun ejecutar(m: Mapeo): Job = app.alcance.launch {
        if (m.vibrar) vibrar(35)
        for (paso in m.pasos) {
            try {
                ejecutarPaso(paso)
            } catch (e: SecurityException) {
                aviso("«${paso.descripcion}»: falta un permiso. Revisa la guía de permisos.")
            } catch (e: ActivityNotFoundException) {
                aviso("«${paso.descripcion}»: no hay ninguna app que lo abra.")
            } catch (e: Exception) {
                aviso("«${paso.descripcion}» ha fallado: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private suspend fun ejecutarPaso(paso: Paso) {
        when (paso) {
            is Paso.AbrirApp -> {
                val intent = app.packageManager.getLaunchIntentForPackage(paso.paquete)
                    ?: throw ActivityNotFoundException(paso.paquete)
                abrir(intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED))
            }

            is Paso.AbrirEnlace -> {
                val texto = paso.uri.trim()
                val intent = if (texto.startsWith("intent:") || texto.startsWith("#Intent")) {
                    Intent.parseUri(texto, Intent.URI_INTENT_SCHEME)
                } else {
                    Intent(Intent.ACTION_VIEW, Uri.parse(texto))
                }
                abrir(intent)
            }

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

            is Paso.Multimedia -> {
                val ahora = SystemClock.uptimeMillis()
                audio.dispatchMediaKeyEvent(KeyEvent(ahora, ahora, KeyEvent.ACTION_DOWN, paso.accion.keyCode, 0))
                audio.dispatchMediaKeyEvent(KeyEvent(ahora, ahora, KeyEvent.ACTION_UP, paso.accion.keyCode, 0))
            }

            is Paso.Sistema -> {
                val servicio = ServicioAtajos.instancia
                    ?: return aviso("Activa el servicio de accesibilidad para «${paso.accion.texto}».")
                if (!servicio.performGlobalAction(paso.accion.global)) {
                    aviso("Tu móvil no permite «${paso.accion.texto}».")
                }
            }

            is Paso.Esperar -> delay(paso.ms)

            is Paso.Vibrar -> vibrar(paso.ms)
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
}
