package com.catapult.cucharon.importar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.catapult.cucharon.R
import com.catapult.cucharon.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano mientras hay importaciones: así la cola sigue con el móvil bloqueado o con otra
 * app delante. Lleva una notificación con el progreso y «Cancelar», y mantiene despiertos el procesador y
 * el wifi (sin eso, con la pantalla apagada Android los duerme y las descargas se quedan paradas).
 * Lo arranca [vigilar] en cuanto empieza una importación y se para solo al acabar la cola.
 */
class ServicioImportacion : Service() {

    companion object {
        private const val TAG = "ServicioImportacion"
        private const val CANAL = "importando"
        private const val CANAL_LISTO = "importadas"
        private const val ID = 930_001
        private const val ID_LISTO = 930_002
        private const val CANCELAR = "com.catapult.cucharon.CANCELAR_IMPORTACION"

        /** Lo pone [MainActivity]: con la app delante no hace falta avisar al terminar. */
        @Volatile var appVisible = false

        /** Arranca el servicio cada vez que empieza una tanda de importaciones. */
        fun vigilar(app: Context) {
            CoroutineScope(SupervisorJob() + Dispatchers.Main).launch {
                var antes = false
                Importador.estado.collect { e ->
                    if (e.activa && !antes) {
                        runCatching {
                            ContextCompat.startForegroundService(app, Intent(app, ServicioImportacion::class.java))
                        }.onFailure { Log.w(TAG, "No se pudo arrancar el servicio", it) }
                    }
                    antes = e.activa
                }
            }
        }

        private fun canales(ctx: Context) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CANAL, "Importando recetas", NotificationManager.IMPORTANCE_LOW)
                    .apply { description = "Progreso mientras se sacan las recetas" },
            )
            nm.createNotificationChannel(
                NotificationChannel(CANAL_LISTO, "Recetas listas", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Aviso al terminar de importar con la app cerrada" },
            )
        }
    }

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var despierto: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        canales(this)
        ServiceCompat.startForeground(
            this, ID, notificacion(Importador.estado.value), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        despierto = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ChupChup:importar")
            .apply { setReferenceCounted(false); acquire(3 * 60 * 60 * 1000L) }
        @Suppress("DEPRECATION")
        wifi = runCatching {
            applicationContext.getSystemService(WifiManager::class.java)
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "ChupChup:importar")
                .apply { setReferenceCounted(false); acquire() }
        }.getOrNull()

        ambito.launch {
            var vista = false
            Importador.estado.collect { e ->
                if (e.activa) {
                    vista = true
                    getSystemService(NotificationManager::class.java).notify(ID, notificacion(e))
                } else {
                    if (vista) avisarListo(e)
                    ServiceCompat.stopForeground(this@ServicioImportacion, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CANCELAR) Importador.cancelar()
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ambito.cancel()
        runCatching { despierto?.takeIf { it.isHeld }?.release() }
        runCatching { wifi?.takeIf { it.isHeld }?.release() }
        super.onDestroy()
    }

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notificacion(e: EstadoImportacion): Notification {
        val hechas = e.terminadas.size + e.fallidas.size
        val total = hechas + 1 + e.enCola.size
        val titulo = if (total > 1) "Importando receta ${hechas + 1} de $total" else "Sacando la receta"
        val cancelar = PendingIntent.getService(
            this, 1, Intent(this, ServicioImportacion::class.java).setAction(CANCELAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(e.etapa.ifBlank { "Encendiendo los fogones…" })
            .setSubText(if (e.terminadas.isNotEmpty()) "${e.terminadas.size} lista${if (e.terminadas.size == 1) "" else "s"}" else null)
            .setProgress(100, ((e.progreso ?: 0f) * 100).toInt(), e.progreso == null)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(abrirApp())
            .addAction(0, "Cancelar", cancelar)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    /** Al terminar con la app cerrada: cuántas recetas hay nuevas y cuáles. */
    private fun avisarListo(e: EstadoImportacion) {
        if (appVisible || (e.terminadas.isEmpty() && e.fallidas.isEmpty())) return
        val n = e.terminadas.size
        val titulo = when {
            n == 0 -> "No se pudo sacar ninguna receta"
            n == 1 -> "¡Receta lista!"
            else -> "¡$n recetas listas!"
        }
        val texto = buildString {
            append(e.terminadas.joinToString(" · ") { it.second })
            if (e.fallidas.isNotEmpty()) {
                if (isNotEmpty()) append("\n")
                append("${e.fallidas.size} no se ${if (e.fallidas.size == 1) "pudo" else "pudieron"} importar")
            }
        }
        val n2 = NotificationCompat.Builder(this, CANAL_LISTO)
            .setSmallIcon(R.drawable.ic_notificacion)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setAutoCancel(true)
            .setContentIntent(abrirApp())
            .build()
        runCatching { getSystemService(NotificationManager::class.java).notify(ID_LISTO, n2) }
    }
}
