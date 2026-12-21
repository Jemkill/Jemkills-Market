package com.example.centralitabridge

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Servicio en primer plano que:
 *  - escucha en el puerto TCP 8765 (JSON por líneas),
 *  - avisa al PC de cada cambio de estado de llamada,
 *  - ejecuta las órdenes del PC: contestar, colgar y llamar.
 */
class BridgeService : Service() {

    companion object {
        const val PORT = 8765
        private const val TAG = "CentralitaBridge"
        private const val CHANNEL_ID = "bridge"
        @Volatile var running = false
        /** Número de PC conectados ahora mismo (lo enseña la pantalla de la app). */
        @Volatile var pcConectados = 0
    }

    private class Client(val socket: Socket) {
        private val writer = OutputStreamWriter(socket.getOutputStream(), Charsets.UTF_8)

        fun send(json: JSONObject) {
            try {
                synchronized(this) {
                    writer.write(json.toString())
                    writer.write("\n")
                    writer.flush()
                }
            } catch (e: IOException) {
                try { socket.close() } catch (_: IOException) {}
            }
        }
    }

    private val clients = CopyOnWriteArrayList<Client>()
    private val ioPool = Executors.newCachedThreadPool()
    private val sender = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var server: ServerSocket? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private lateinit var telecom: TelecomManager

    @Volatile private var callState = "IDLE"
    @Volatile private var callNumber = ""
    @Volatile private var callName = ""
    @Volatile private var pendingDial = ""

    private val phoneReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val raw = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
            @Suppress("DEPRECATION")
            val number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER)
            val state = when (raw) {
                TelephonyManager.EXTRA_STATE_RINGING -> "RINGING"
                TelephonyManager.EXTRA_STATE_OFFHOOK -> "OFFHOOK"
                else -> "IDLE"
            }
            // Android envía cada cambio dos veces (con y sin número): ignoramos duplicados.
            if (state == callState &&
                (state == "IDLE" || number.isNullOrEmpty() || number == callNumber)) return

            if (callState == "IDLE") {
                if (state == "OFFHOOK" && pendingDial.isNotEmpty()) {
                    callNumber = pendingDial
                    callName = lookupName(pendingDial) ?: ""
                } else {
                    callNumber = ""
                    callName = ""
                }
                pendingDial = ""
            }
            if (!number.isNullOrEmpty() && number != callNumber) {
                callNumber = number
                callName = lookupName(number) ?: ""
            }
            callState = state
            broadcastState()
            if (state == "IDLE") {
                callNumber = ""
                callName = ""
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        telecom = getSystemService(TelecomManager::class.java)
        startInForeground()
        acquireLocks()
        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(phoneReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(phoneReceiver, filter)
        }
        startServer()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        try { unregisterReceiver(phoneReceiver) } catch (_: IllegalArgumentException) {}
        try { server?.close() } catch (_: IOException) {}
        clients.forEach { try { it.socket.close() } catch (_: IOException) {} }
        clients.clear()
        pcConectados = 0
        ioPool.shutdownNow()
        sender.shutdownNow()
        wakeLock?.let { if (it.isHeld) it.release() }
        wifiLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    // ---------- Primer plano y bloqueos para mantener la latencia baja ----------

    private fun startInForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Centralita Bridge", NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Centralita Bridge activo")
            .setContentText("Esperando al PC en el puerto $PORT")
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(1, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(1, notification)
        }
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireLocks() {
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "CentralitaBridge::cpu")
            .apply { setReferenceCounted(false); acquire() }
        wifiLock = applicationContext.getSystemService(WifiManager::class.java)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "CentralitaBridge::wifi")
            .apply { setReferenceCounted(false); acquire() }
    }

    // ---------- Servidor TCP ----------

    private fun startServer() {
        ioPool.execute {
            try {
                val ss = ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(PORT))
                }
                server = ss
                while (!ss.isClosed) {
                    val socket = ss.accept()
                    socket.tcpNoDelay = true
                    ioPool.execute { handleClient(socket) }
                }
            } catch (e: IOException) {
                Log.w(TAG, "Servidor detenido: ${e.message}")
            } catch (_: RejectedExecutionException) {
            }
        }
    }

    private fun handleClient(socket: Socket) {
        val client = try { Client(socket) } catch (e: IOException) { socket.close(); return }
        try {
            val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
            socket.soTimeout = 10_000
            val hello = JSONObject(reader.readLine() ?: return)
            if (hello.optString("type") != "auth" || hello.optString("token") != Prefs.token(this)) {
                Thread.sleep(1000) // frena ataques de fuerza bruta
                client.send(JSONObject().put("type", "auth_fail"))
                return
            }
            socket.soTimeout = 30_000 // el PC manda ping cada 5 s
            clients.add(client)
            pcConectados = clients.size
            client.send(JSONObject().put("type", "auth_ok"))
            client.send(stateJson())
            while (true) {
                val line = reader.readLine() ?: break
                try {
                    handleCommand(client, JSONObject(line))
                } catch (e: JSONException) {
                    client.send(error("Mensaje no válido"))
                }
            }
        } catch (e: Exception) {
            Log.d(TAG, "Cliente desconectado: ${e.message}")
        } finally {
            clients.remove(client)
            pcConectados = clients.size
            try { socket.close() } catch (_: IOException) {}
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun handleCommand(client: Client, cmd: JSONObject) {
        when (cmd.optString("type")) {
            "ping" -> client.send(JSONObject().put("type", "pong"))
            "answer" -> onMain(client) { telecom.acceptRingingCall() }
            "hangup", "reject" -> onMain(client) {
                if (!telecom.endCall()) sendAsync(client, error("No hay ninguna llamada que colgar"))
            }
            "dial" -> {
                val number = cmd.optString("number").filter { it.isDigit() || it in "+*#" }
                if (number.isEmpty()) {
                    client.send(error("Número vacío"))
                    return
                }
                onMain(client) {
                    pendingDial = number
                    telecom.placeCall(Uri.fromParts("tel", number, null), Bundle())
                }
            }
            else -> client.send(error("Orden desconocida"))
        }
    }

    private fun onMain(client: Client, action: () -> Unit) {
        main.post {
            try {
                action()
            } catch (e: SecurityException) {
                sendAsync(client, error("Falta un permiso: ${e.message}"))
            } catch (e: Exception) {
                sendAsync(client, error(e.message ?: "Error desconocido"))
            }
        }
    }

    // ---------- Utilidades ----------

    private fun sendAsync(client: Client, json: JSONObject) {
        try { sender.execute { client.send(json) } } catch (_: RejectedExecutionException) {}
    }

    private fun broadcastState() {
        val json = stateJson()
        try { sender.execute { clients.forEach { it.send(json) } } } catch (_: RejectedExecutionException) {}
    }

    private fun stateJson() = JSONObject()
        .put("type", "state")
        .put("state", callState)
        .put("number", callNumber)
        .put("name", callName)

    private fun error(message: String) = JSONObject().put("type", "error").put("message", message)

    private fun lookupName(number: String): String? {
        if (checkSelfPermission(android.Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return try {
            contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) {
            null
        }
    }
}
