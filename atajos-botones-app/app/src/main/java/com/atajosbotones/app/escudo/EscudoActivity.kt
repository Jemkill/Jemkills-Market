package com.atajosbotones.app.escudo

import com.atajosbotones.app.R

import android.Manifest
import android.app.AlertDialog
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateUtils
import android.view.Gravity
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class EscudoActivity : Pantalla() {

    companion object {
        private const val REQ_VPN = 1
        private const val REQ_NOTIF = 2
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var boton: FrameLayout
    private lateinit var icono: ImageView
    private lateinit var estado: TextView
    private lateinit var contador: TextView
    private lateinit var avisos: LinearLayout
    private var subListas: TextView? = null
    private var ultimoActivo: Boolean? = null

    private val refresco = object : Runnable {
        override fun run() {
            refrescar()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        construir()
    }

    override fun onResume() {
        super.onResume()
        ultimoActivo = null
        pintarAvisos()
        handler.post(refresco)
    }

    override fun onPause() {
        handler.removeCallbacks(refresco)
        super.onPause()
    }

    private fun construir() {
        contenido.removeAllViews()
        // Sin flecha de volver cuando es la pantalla principal (app suelta o abierta desde el aviso).
        titulo(getString(R.string.escudo_nombre), !isTaskRoot)

        // Botón grande de encendido.
        val tam = dp(168)
        boton = FrameLayout(this).apply {
            setOnClickListener { alternar() }
            elevation = dp(6).toFloat()
        }
        icono = ImageView(this).apply { setImageResource(R.drawable.ic_escudo) }
        boton.addView(icono, FrameLayout.LayoutParams(dp(84), dp(84), Gravity.CENTER))
        val cajaBoton = FrameLayout(this)
        cajaBoton.addView(boton, FrameLayout.LayoutParams(tam, tam, Gravity.CENTER))
        contenido.addView(cajaBoton, LinearLayout.LayoutParams(-1, tam + dp(24)))
        estado = texto("", 22f, p.texto, true).apply { gravity = Gravity.CENTER }
        contenido.addView(estado)
        contador = texto("", 14f, p.secundario).apply { gravity = Gravity.CENTER; setPadding(0, dp(4), 0, dp(8)) }
        contenido.addView(contador)

        avisos = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        contenido.addView(avisos)

        // ---- Listas
        cabecera("Listas de bloqueo")
        val tl = tarjeta()
        val activas = Listas.activas(this).toMutableSet()
        for (f in Listas.FUENTES) {
            interruptor(tl, f.nombre, f.descripcion, f.id in activas) { on ->
                if (on) activas.add(f.id) else activas.remove(f.id)
                Prefs.setSet(this, Prefs.LISTAS_ACTIVAS, activas)
                actualizarListas()
            }
        }
        for (u in Prefs.set(this, Prefs.LISTAS_PROPIAS).sorted()) {
            fila(tl, Uri.parse(u).host ?: u, "Lista propia · toca para quitarla", flecha = false) {
                confirmar("¿Quitar esta lista?", u) {
                    Prefs.setSet(this, Prefs.LISTAS_PROPIAS, Prefs.set(this, Prefs.LISTAS_PROPIAS) - u)
                    construir()
                    actualizarListas()
                }
            }
        }
        fila(tl, "Añadir lista por URL", "Formato hosts, dominios sueltos o Adblock (||dominio^)", p.acento) { anadirLista() }
        subListas = fila(tl, "Actualizar ahora", textoListas(), p.acento, flecha = false) { actualizarListas() }

        // ---- Ajustes del filtro
        cabecera("Filtro")
        val tf = tarjeta()
        fila(tf, "Registro de consultas", "Qué se ha bloqueado y qué no. Toca un dominio para permitirlo o bloquearlo.") {
            startActivity(Intent(this, RegistroActivity::class.java))
        }
        fila(tf, "Dominios permitidos", "Nunca se bloquean, aunque estén en una lista") {
            startActivity(Intent(this, DominiosActivity::class.java).putExtra(DominiosActivity.TIPO, Prefs.PERMITIDOS))
        }
        fila(tf, "Dominios bloqueados", "Se bloquean siempre, además de las listas") {
            startActivity(Intent(this, DominiosActivity::class.java).putExtra(DominiosActivity.TIPO, Prefs.BLOQUEADOS))
        }
        interruptor(
            tf, "Bloquear DNS cifrado de las apps",
            "Evita que Chrome, Firefox y otras apps se salten el filtro con su propio DNS (DoH).",
            Prefs.bloquearDoh(this),
        ) {
            Prefs.setB(this, Prefs.BLOQUEAR_DOH, it)
            Filtro.cargarUsuario(this)
            EscudoVpn.reconfigurar()
        }

        // ---- Conexión
        cabecera("Conexión")
        val tc = tarjeta()
        val subSalida = arrayOfNulls<TextView>(1)
        subSalida[0] = fila(tc, "DNS de salida", nombreSalida()) {
            val ids = EscudoVpn.SALIDAS.keys.toList()
            val actual = ids.indexOf(Prefs.s(this, Prefs.DNS_SALIDA, "cloudflare")).coerceAtLeast(0)
            AlertDialog.Builder(this)
                .setTitle("DNS de salida")
                .setSingleChoiceItems(EscudoVpn.SALIDAS.values.map { it.first }.toTypedArray(), actual) { d, i ->
                    Prefs.setS(this, Prefs.DNS_SALIDA, ids[i])
                    subSalida[0]?.text = nombreSalida()
                    d.dismiss()
                }
                .show()
        }
        fila(tc, "Apps excluidas", "Apps que no pasan por el filtro (por ejemplo, si alguna deja de funcionar)") {
            startActivity(Intent(this, AppsActivity::class.java))
        }
        Enlaces.abrirHerramientas?.let { abrir ->
            fila(tc, "Herramientas avanzadas", "Cortafuegos por app, DNS privado y servicios de anuncios de Xiaomi (con Shizuku)") {
                abrir(this)
            }
        }

        // ---- Que no se apague
        cabecera("Que no se apague")
        val ta = tarjeta()
        fila(ta, "VPN siempre activa", "En Ajustes › VPN, toca el engranaje de ${getString(R.string.app_name)} y activa «VPN siempre activa». Así Android la enciende solo al reiniciar.") {
            abrir(Intent(Settings.ACTION_VPN_SETTINGS))
        }
        fila(ta, "Batería sin restricciones", "Para que el sistema no cierre el escudo para ahorrar batería") {
            abrir(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")),
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
            )
        }
        if (Build.MANUFACTURER.equals("xiaomi", true) || Build.MANUFACTURER.equals("redmi", true) || Build.MANUFACTURER.equals("poco", true)) {
            fila(ta, "Inicio automático (Xiaomi)", "HyperOS no deja arrancar apps al encender el móvil sin este permiso") {
                abrir(
                    Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")),
                )
            }
        }
        fila(
            ta, "Añadir al Centro de control",
            "Un botón en los ajustes rápidos que enciende y apaga todo el bloqueo con un toque",
            p.acento, flecha = false,
        ) { anadirMosaico() }

        nota(
            "${getString(R.string.escudo_nombre)} filtra por DNS: bloquea los dominios de publicidad y rastreo en todas las apps y en cualquier red. " +
                "No puede quitar los anuncios que vienen del mismo servidor que el contenido (YouTube, Instagram, Twitch). " +
                "Android solo permite una VPN a la vez.",
        )
    }

    private fun nombreSalida() =
        EscudoVpn.SALIDAS[Prefs.s(this, Prefs.DNS_SALIDA, "cloudflare")]?.first ?: "Cloudflare"

    private fun textoListas(): String {
        if (Listas.actualizando) return "Descargando listas…"
        val n = Prefs.l(this, Prefs.DOMINIOS_EN_LISTAS)
        val hora = Prefs.l(this, Prefs.ULTIMA_ACTUALIZACION)
        val err = Prefs.s(this, Prefs.ERROR_LISTAS)
        val base = if (hora == 0L) "Todavía no se han descargado" else
            "%,d dominios · %s".format(n, DateUtils.getRelativeTimeSpanString(hora, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
        return if (err.isNotEmpty()) "$base\nError: $err" else base
    }

    private fun refrescar() {
        val on = EscudoVpn.activo
        if (on != ultimoActivo) {
            ultimoActivo = on
            boton.background = redondeado(if (on) p.verde else p.apagado, dp(84).toFloat())
            icono.setColorFilter(if (on) 0xFFFFFFFF.toInt() else p.secundario)
            estado.text = if (on) "Protegido" else "Desactivado"
            pintarAvisos()
        }
        val total = Registro.totalBloqueadas(this)
        contador.text = if (on) {
            "%,d bloqueados de %,d consultas desde que se activó\n%,d en total".format(
                Registro.bloqueadas.get(), Registro.consultas.get(), total,
            )
        } else {
            "Toca el escudo para bloquear anuncios\n%,d bloqueados en total".format(total)
        }
        subListas?.text = textoListas()
    }

    private fun pintarAvisos() {
        avisos.removeAllViews()
        fun aviso(t: String, color: Int, accion: (() -> Unit)? = null) {
            avisos.addView(texto(t, 14f, color).apply {
                background = redondeado(p.tarjeta, dp(12).toFloat())
                setPadding(dp(16), dp(12), dp(16), dp(12))
                accion?.let { a -> setOnClickListener { a() } }
            }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        }
        EscudoVpn.error?.let { if (!EscudoVpn.activo) aviso(it, p.rojo) }
        // Con «DNS privado» en un servidor concreto, Android ignora el DNS de la VPN.
        val modo = Settings.Global.getString(contentResolver, "private_dns_mode")
        if (modo == "hostname") {
            val srv = Settings.Global.getString(contentResolver, "private_dns_specifier").orEmpty()
            aviso(
                "Tienes «DNS privado» configurado ($srv). Android lo usará en lugar del filtro: " +
                    "ponlo en «Automático» o «Desactivado». Toca aquí para abrir los ajustes de red.",
                p.naranja,
            ) { abrir(Intent(Settings.ACTION_WIRELESS_SETTINGS)) }
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            Prefs.b(this, Prefs.ACTIVADO)
        ) {
            aviso("Sin permiso de notificaciones no verás el contador ni el botón de pausa. Toca para concederlo.", p.secundario) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
            }
        }
    }

    private fun alternar() {
        if (EscudoVpn.activo) {
            EscudoVpn.parar(this)
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
        }
        val permiso = VpnService.prepare(this)
        if (permiso != null) {
            try {
                startActivityForResult(permiso, REQ_VPN)
            } catch (e: Exception) {
                Toast.makeText(this, "Este móvil no permite VPN: ${e.message}", Toast.LENGTH_LONG).show()
            }
        } else {
            encender()
        }
    }

    private fun encender() {
        EscudoVpn.error = null
        Prefs.setB(this, Prefs.ACTIVADO, true)
        EscudoVpn.iniciar(this)
    }

    @Deprecated("API de Activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_VPN) {
            if (resultCode == RESULT_OK) encender()
            else Toast.makeText(this, "Sin el permiso de VPN no se puede filtrar", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        pintarAvisos()
    }

    private fun actualizarListas() {
        if (Listas.actualizando) return
        subListas?.text = "Descargando listas…"
        Thread {
            val err = Listas.actualizar(applicationContext)
            runOnUiThread {
                subListas?.text = textoListas()
                Toast.makeText(
                    this,
                    if (err == null) "Listas actualizadas" else "Algunas listas fallaron",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }.start()
    }

    private fun anadirLista() {
        val campo = EditText(this).apply {
            hint = "https://…"
            setSingleLine()
        }
        val caja = FrameLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0); addView(campo) }
        AlertDialog.Builder(this)
            .setTitle("Añadir lista")
            .setView(caja)
            .setPositiveButton("Añadir") { _, _ ->
                val u = campo.text.toString().trim()
                if (!u.startsWith("https://") && !u.startsWith("http://")) {
                    Toast.makeText(this, "Tiene que ser una dirección http(s)://", Toast.LENGTH_LONG).show()
                    return@setPositiveButton
                }
                Prefs.setSet(this, Prefs.LISTAS_PROPIAS, Prefs.set(this, Prefs.LISTAS_PROPIAS) + u)
                construir()
                actualizarListas()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun confirmar(titulo: String, msg: String, si: () -> Unit) {
        AlertDialog.Builder(this).setTitle(titulo).setMessage(msg)
            .setPositiveButton("Sí") { _, _ -> si() }
            .setNegativeButton("No", null)
            .show()
    }

    private fun anadirMosaico() {
        Enlaces.anadirMosaico(this) { r ->
            when (r) {
                Enlaces.Resultado.ANADIDO -> Toast.makeText(this, "Añadido al Centro de control", Toast.LENGTH_SHORT).show()
                Enlaces.Resultado.YA_ESTABA -> Toast.makeText(this, "Ya estaba en el Centro de control", Toast.LENGTH_SHORT).show()
                else -> AlertDialog.Builder(this)
                    .setTitle("Añadirlo a mano")
                    .setMessage(Enlaces.instruccionesMosaico(this))
                    .setPositiveButton("Entendido", null)
                    .show()
            }
        }
    }

    /** Abre la primera pantalla de ajustes que exista en este móvil. */
    private fun abrir(vararg intents: Intent) {
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (_: Exception) { }
        }
        Toast.makeText(this, "No se encontró esa pantalla en este móvil", Toast.LENGTH_LONG).show()
    }
}
