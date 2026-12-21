package com.example.centralitabridge

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

/** Pantalla de la app, en modo oscuro: estado del servicio, datos para el PC y configuración. */
class MainActivity : Activity() {

    private val fondo = Color.parseColor("#0F1115")
    private val tarjeta = Color.parseColor("#1A1D23")
    private val gris = Color.parseColor("#2A2F38")
    private val texto = Color.parseColor("#E8EAED")
    private val secundario = Color.parseColor("#8A93A0")
    private val verde = Color.parseColor("#2E9D4F")
    private val verdeClaro = Color.parseColor("#4CD07D")
    private val rojo = Color.parseColor("#D64545")
    private val azul = Color.parseColor("#3D7EEA")
    private val acento = Color.parseColor("#6FB1FF")
    private val ambar = Color.parseColor("#F0B429")

    private lateinit var punto: View
    private lateinit var estado: TextView
    private lateinit var estadoDetalle: TextView
    private lateinit var botonServicio: Button
    private lateinit var ips: TextView
    private lateinit var token: TextView
    private lateinit var permisosTxt: TextView
    private lateinit var permisosBtn: Button
    private lateinit var bateriaTxt: TextView
    private lateinit var bateriaBtn: Button

    private val handler = Handler(Looper.getMainLooper())
    private val refresco = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        @Suppress("DEPRECATION")
        window.statusBarColor = fondo
        @Suppress("DEPRECATION")
        window.navigationBarColor = fondo

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
        }
        root.addView(etiqueta("Centralita", 30f, texto, negrita = true))
        root.addView(etiqueta("Contesta y cuelga las llamadas desde el PC", 14f, secundario).apply {
            setPadding(0, dp(2), 0, dp(18))
        })

        // Estado del servicio
        val cEstado = nuevaTarjeta(root)
        val fila = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        punto = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(14), dp(14)).apply { marginEnd = dp(12) }
        }
        estado = etiqueta("", 24f, texto, negrita = true)
        fila.addView(punto)
        fila.addView(estado)
        cEstado.addView(fila)
        estadoDetalle = etiqueta("", 14f, secundario).apply { setPadding(dp(26), dp(2), 0, dp(14)) }
        cEstado.addView(estadoDetalle)
        botonServicio = boton("", verde) { alternarServicio() }
        cEstado.addView(botonServicio)

        // Datos para el PC
        val cDatos = nuevaTarjeta(root)
        cDatos.addView(titulo("Datos para el PC"))
        cDatos.addView(etiqueta("Token", 13f, secundario))
        token = etiqueta("", 34f, acento, negrita = true).apply {
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.12f
            setTextIsSelectable(true)
            setPadding(0, 0, 0, dp(10))
        }
        cDatos.addView(token)
        cDatos.addView(etiqueta("IP del móvil (solo para WiFi)", 13f, secundario))
        ips = etiqueta("", 18f, texto).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        }
        cDatos.addView(ips)
        cDatos.addView(etiqueta("Puerto ${BridgeService.PORT}. Por USB no hace falta la IP.", 13f, secundario).apply {
            setPadding(0, dp(6), 0, dp(8))
        })
        cDatos.addView(boton("Generar nuevo token", gris) {
            Prefs.regenerateToken(this)
            refresh()
        })

        // Configuración
        val cAjustes = nuevaTarjeta(root)
        cAjustes.addView(titulo("Configuración"))
        permisosTxt = etiqueta("", 16f, texto)
        permisosBtn = boton("Conceder", azul) { requestPermissions(requiredPermissions(), 1) }
        cAjustes.addView(filaAjuste(permisosTxt, permisosBtn))
        bateriaTxt = etiqueta("", 16f, texto)
        bateriaBtn = boton("Quitar límite", azul) { askBatteryExemption() }
        cAjustes.addView(filaAjuste(bateriaTxt, bateriaBtn))
        cAjustes.addView(Switch(this).apply {
            text = "Arrancar al encender el móvil"
            textSize = 16f
            setTextColor(texto)
            isChecked = Prefs.autoStart(this@MainActivity)
            thumbTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(verdeClaro, secundario)
            )
            trackTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(verde, gris)
            )
            setPadding(0, dp(10), 0, dp(10))
            setOnCheckedChangeListener { _, on -> Prefs.setAutoStart(this@MainActivity, on) }
        })
        cAjustes.addView(etiqueta("En Xiaomi activa también el «Inicio automático» en los ajustes de la app.", 13f, secundario).apply {
            setPadding(0, dp(4), 0, dp(4))
        })
        cAjustes.addView(boton("Abrir ajustes de la app", gris) {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
        })

        setContentView(ScrollView(this).apply {
            setBackgroundColor(fondo)
            isFillViewport = true
            // Sin esto, Android se desplaza hasta el token (texto seleccionable) y el título queda fuera.
            descendantFocusability = ViewGroup.FOCUS_BEFORE_DESCENDANTS
            isFocusableInTouchMode = true
            addView(root)
        })
    }

    override fun onResume() {
        super.onResume()
        handler.post(refresco)
    }

    override fun onPause() {
        handler.removeCallbacks(refresco)
        super.onPause()
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, results: IntArray) {
        super.onRequestPermissionsResult(code, perms, results)
        refresh()
    }

    private fun alternarServicio() {
        val intent = Intent(this, BridgeService::class.java)
        if (BridgeService.running) stopService(intent) else startForegroundService(intent)
        handler.postDelayed({ refresh() }, 400)
    }

    private fun refresh() {
        val activo = BridgeService.running
        val pcs = BridgeService.pcConectados
        punto.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (activo) verdeClaro else rojo)
        }
        estado.text = if (activo) "Activo" else "Detenido"
        estadoDetalle.text = when {
            !activo -> "El PC no puede conectarse"
            pcs == 0 -> "Esperando al PC…"
            pcs == 1 -> "PC conectado"
            else -> "$pcs PC conectados"
        }
        estadoDetalle.setTextColor(if (activo && pcs > 0) verdeClaro else secundario)
        botonServicio.text = if (activo) "Detener servicio" else "Iniciar servicio"
        botonServicio.background = fondoBoton(if (activo) rojo else verde)

        token.text = Prefs.token(this)
        ips.text = localIps().ifEmpty { listOf("sin red") }.joinToString("\n")

        val faltan = requiredPermissions().count { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        permisosTxt.text = if (faltan == 0) "✔  Permisos concedidos" else "✖  Faltan $faltan permisos"
        permisosTxt.setTextColor(if (faltan == 0) texto else ambar)
        permisosBtn.visibility = if (faltan == 0) View.GONE else View.VISIBLE

        val bateria = getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)
        bateriaTxt.text = if (bateria) "✔  Batería sin restricciones" else "✖  La batería puede cerrarla"
        bateriaTxt.setTextColor(if (bateria) texto else ambar)
        bateriaBtn.visibility = if (bateria) View.GONE else View.VISIBLE
    }

    // ---------- Piezas de la interfaz ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun redondeado(color: Int, radio: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radio).toFloat()
    }

    private fun fondoBoton(color: Int) =
        RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), redondeado(color, 12), null)

    private fun etiqueta(t: String, tam: Float, color: Int, negrita: Boolean = false) = TextView(this).apply {
        text = t
        textSize = tam
        setTextColor(color)
        if (negrita) typeface = Typeface.DEFAULT_BOLD
    }

    private fun titulo(t: String) = etiqueta(t, 17f, texto, negrita = true).apply { setPadding(0, 0, 0, dp(10)) }

    private fun nuevaTarjeta(padre: LinearLayout) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = redondeado(tarjeta, 18)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
        padre.addView(this)
    }

    private fun boton(t: String, color: Int, accion: () -> Unit) = Button(this).apply {
        text = t
        isAllCaps = false
        textSize = 15f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        background = fondoBoton(color)
        stateListAnimator = null
        setPadding(dp(16), dp(12), dp(16), dp(12))
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = dp(6) }
        setOnClickListener { accion() }
    }

    private fun filaAjuste(t: TextView, b: Button) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(4), 0, dp(4))
        t.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        b.layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply { marginStart = dp(8) }
        b.minHeight = 0
        b.setPadding(dp(14), dp(8), dp(14), dp(8))
        addView(t)
        addView(b)
    }

    // ---------- Utilidades ----------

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
