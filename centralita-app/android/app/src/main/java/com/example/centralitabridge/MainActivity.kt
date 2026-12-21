package com.example.centralitabridge

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

/** Pantalla de configuración: permisos, batería, IP, token y arranque del servicio. */
class MainActivity : Activity() {

    private lateinit var info: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (16 * resources.displayMetrics.density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        info = TextView(this).apply {
            textSize = 18f
            setTextIsSelectable(true)
        }
        root.addView(info)

        fun button(label: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { action() }
            })
        }
        button("1. Conceder permisos") { requestPermissions(requiredPermissions(), 1) }
        button("2. Quitar optimización de batería") { askBatteryExemption() }
        button("3. Iniciar servicio") {
            startForegroundService(Intent(this, BridgeService::class.java))
            info.postDelayed({ refresh() }, 500)
        }
        button("Detener servicio") {
            stopService(Intent(this, BridgeService::class.java))
            info.postDelayed({ refresh() }, 500)
        }
        button("Generar nuevo token") {
            Prefs.regenerateToken(this)
            refresh()
        }

        setContentView(ScrollView(this).apply { addView(root) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refresh()
    }

    private fun refresh() {
        val missing = requiredPermissions().count {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        val battery = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        info.text = buildString {
            appendLine("Servicio: " + if (BridgeService.running) "ACTIVO" else "detenido")
            appendLine("IP del móvil: " + localIps().ifEmpty { listOf("sin red") }.joinToString(", "))
            appendLine("Puerto: ${BridgeService.PORT}")
            appendLine("Token: ${Prefs.token(this@MainActivity)}")
            appendLine()
            appendLine(if (missing == 0) "Permisos: OK" else "Faltan $missing permisos")
            appendLine("Batería sin restricciones: " + if (battery) "sí" else "no")
        }
    }

    @SuppressLint("BatteryLife")
    private fun askBatteryExemption() {
        startActivity(
            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        )
    }

    private fun requiredPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_CONTACTS,
        )
        if (Build.VERSION.SDK_INT >= 33) list += Manifest.permission.POST_NOTIFICATIONS
        return list.toTypedArray()
    }

    private fun localIps(): List<String> = try {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .mapNotNull { it.hostAddress }
    } catch (e: Exception) {
        emptyList()
    }
}
