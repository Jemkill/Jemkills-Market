package com.atajosbotones.app.escudo

import com.atajosbotones.app.R

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.VpnService
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import java.io.FileDescriptor
import java.io.FileOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * VPN local que solo captura el DNS.
 *
 * El sistema manda todas las consultas DNS a [DNS_VPN], que únicamente existe dentro de la VPN. Las
 * consultas a dominios de publicidad se contestan aquí mismo con 0.0.0.0; las demás se reenvían al DNS
 * de salida por un socket «protegido» (sale por la red real, sea WiFi o datos) y la respuesta se
 * devuelve por la VPN. El resto del tráfico no pasa por la app, así que no frena la conexión.
 */
class EscudoVpn : VpnService() {

    companion object {
        const val ACCION_INICIAR = "com.atajosbotones.app.escudo.INICIAR"
        const val ACCION_PARAR = "com.atajosbotones.app.escudo.PARAR"

        private const val IP_VPN = "10.111.222.1"
        private const val DNS_VPN = "10.111.222.2"
        private const val CANAL = "escudo"
        private const val NOTIFICACION = 1

        /**
         * DNS públicos conocidos. Con «bloquear DNS cifrado» activo se meten en la VPN: las apps que les
         * preguntan directamente (saltándose el DNS del sistema) reciben igualmente la respuesta filtrada.
         */
        private val DNS_PUBLICOS = listOf(
            "8.8.8.8", "8.8.4.4", "1.1.1.1", "1.0.0.1", "9.9.9.9", "149.112.112.112",
            "208.67.222.222", "208.67.220.220", "94.140.14.14", "94.140.15.15",
        )

        val SALIDAS = linkedMapOf(
            "cloudflare" to ("Cloudflare (1.1.1.1)" to listOf("1.1.1.1", "1.0.0.1")),
            "quad9" to ("Quad9 (9.9.9.9) · bloquea malware" to listOf("9.9.9.9", "149.112.112.112")),
            "google" to ("Google (8.8.8.8)" to listOf("8.8.8.8", "8.8.4.4")),
            "adguard" to ("AdGuard (94.140.14.14) · doble filtro" to listOf("94.140.14.14", "94.140.15.15")),
            "red" to ("El de la red (WiFi u operador)" to emptyList()),
        )

        @Volatile var instancia: EscudoVpn? = null
            private set

        val activo get() = instancia?.bucle != null

        /** Último problema al arrancar, para enseñarlo en la app. */
        @Volatile var error: String? = null

        fun iniciar(c: Context) {
            c.startForegroundService(Intent(c, EscudoVpn::class.java).setAction(ACCION_INICIAR))
        }

        /**
         * Si el usuario lo dejó encendido pero no está en marcha (por ejemplo, Android ha fallado al arrancarlo
         * mientras se actualizaba la app), lo vuelve a encender. No hace nada si otra VPN ocupa el sitio.
         */
        fun recuperar(c: Context) {
            try {
                if (activo || !Prefs.b(c, Prefs.ACTIVADO) || VpnService.prepare(c) != null) return
                android.util.Log.w("Catapult", "escudo: estaba apagado sin querer, se vuelve a encender")
                iniciar(c)
            } catch (e: Exception) {
                error = "No se pudo volver a encender: ${e.message}"
            }
        }

        /** Apaga el escudo porque lo pide el usuario (no se vuelve a encender solo). */
        fun parar(c: Context) {
            Prefs.setB(c, Prefs.ACTIVADO, false)
            instancia?.detener()
        }

        /** Vuelve a crear la VPN para aplicar cambios de apps excluidas o rutas. */
        fun reconfigurar() {
            instancia?.let { if (activo) it.arrancar(forzar = true) }
        }
    }

    @Volatile private var bucle: Bucle? = null
    private val principal = Handler(Looper.getMainLooper())
    private val reenvios = ThreadPoolExecutor(
        0, 64, 30, TimeUnit.SECONDS, SynchronousQueue(), ThreadPoolExecutor.DiscardPolicy(),
    )

    override fun onCreate() {
        super.onCreate()
        instancia = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        enPrimerPlano()
        when {
            intent?.action == ACCION_PARAR -> {
                parar(this)
                return START_NOT_STICKY
            }
            // Reinicio tras ser matado por el sistema: solo si el usuario lo dejó encendido.
            intent == null && !Prefs.b(this, Prefs.ACTIVADO) -> {
                detener()
                return START_NOT_STICKY
            }
            // ACCION_INICIAR, arranque del móvil o «VPN siempre activa» (acción android.net.VpnService).
            else -> arrancar(forzar = false)
        }
        return START_STICKY
    }

    @Synchronized
    fun arrancar(forzar: Boolean) {
        if (bucle != null && !forzar) {
            actualizarNotificacion()
            return
        }
        bucle?.parar()
        bucle = null
        if (!Filtro.cargado) Filtro.cargar(this)

        val b = Builder()
            .setSession(getString(R.string.escudo_nombre))
            .addAddress(IP_VPN, 24)
            .addDnsServer(DNS_VPN)
            .addRoute(DNS_VPN, 32)
            .setMtu(1500)
            .setBlocking(false)
            .setMetered(false) // que la VPN no haga que el sistema crea que todo es «datos móviles»
            .setConfigureIntent(abrirApp())
        if (Prefs.bloquearDoh(this)) DNS_PUBLICOS.forEach { b.addRoute(it, 32) }
        // La propia app sale directa: así puede descargar listas aunque la VPN falle.
        b.addDisallowedApplication(packageName)
        for (pkg in Prefs.set(this, Prefs.APPS_EXCLUIDAS)) {
            try {
                b.addDisallowedApplication(pkg)
            } catch (_: Exception) { /* app desinstalada */ }
        }

        var fallo = "Falta el permiso de VPN. Abre la app y enciende el escudo."
        val tun = try {
            b.establish()
        } catch (e: Exception) {
            fallo = "No se pudo crear la VPN: ${e.message}"
            null
        }
        if (tun == null) {
            error = fallo
            detener()
            return
        }
        error = null
        Prefs.setB(this, Prefs.ACTIVADO, true)
        if (!forzar) Registro.reiniciarSesion()
        bucle = Bucle(tun).also { it.start() }
        actualizarNotificacion()
        programarRefresco()

        repararAccesibilidad()

        if (Filtro.dominiosEnListas == 0 && !Listas.actualizando) {
            Thread { Listas.actualizar(applicationContext) }.start()
        }
        Actualizador.programar(this)
    }

    /** Apaga la VPN y el servicio sin tocar la preferencia de «encendido». */
    @Synchronized
    fun detener() {
        bucle?.parar()
        bucle = null
        principal.removeCallbacksAndMessages(null)
        Registro.guardar(this)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        // Otra VPN ha ocupado el sitio, o el usuario la ha desconectado desde Ajustes.
        error = "Otra VPN ha tomado el control o se desconectó desde Ajustes."
        parar(this)
    }

    override fun onDestroy() {
        bucle?.parar()
        bucle = null
        principal.removeCallbacksAndMessages(null)
        Registro.guardar(this)
        reenvios.shutdownNow()
        if (instancia === this) instancia = null
        super.onDestroy()
    }

    // ---------------------------------------------------------------- DNS

    private inner class Bucle(private val tun: ParcelFileDescriptor) : Thread("escudo-tun") {
        private val tubo: Array<FileDescriptor> = Os.pipe()
        private val salida = FileOutputStream(tun.fileDescriptor)

        fun parar() {
            try {
                Os.write(tubo[1], byteArrayOf(1), 0, 1)
            } catch (_: Exception) {
                interrupt()
            }
        }

        private fun escribir(p: ByteArray) {
            synchronized(salida) {
                try {
                    salida.write(p)
                } catch (_: IOException) { /* VPN cerrándose o cola llena: el sistema reintentará */ }
            }
        }

        override fun run() {
            val fdTun = tun.fileDescriptor
            val buf = ByteArray(32767)
            val enTun = StructPollfd().apply { fd = fdTun; events = OsConstants.POLLIN.toShort() }
            val enTubo = StructPollfd().apply { this.fd = tubo[0]; events = OsConstants.POLLIN.toShort() }
            val sondeo = arrayOf(enTun, enTubo)
            try {
                while (!isInterrupted) {
                    enTun.revents = 0
                    enTubo.revents = 0
                    try {
                        Os.poll(sondeo, -1)
                    } catch (e: ErrnoException) {
                        if (e.errno == OsConstants.EINTR) continue else throw e
                    }
                    if (enTubo.revents.toInt() != 0) break
                    val ev = enTun.revents.toInt()
                    if (ev and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL) != 0) break
                    if (ev and OsConstants.POLLIN == 0) continue
                    while (true) {
                        val n = try {
                            Os.read(fdTun, buf, 0, buf.size)
                        } catch (e: ErrnoException) {
                            if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) break else throw e
                        }
                        if (n <= 0) break
                        procesar(buf, n)
                    }
                }
            } catch (e: Exception) {
                error = "La VPN se detuvo: ${e.message}"
            } finally {
                try { Os.close(tubo[0]) } catch (_: Exception) {}
                try { Os.close(tubo[1]) } catch (_: Exception) {}
                try { tun.close() } catch (_: Exception) {}
            }
        }

        private fun procesar(buf: ByteArray, n: Int) {
            val c = Paquetes.leer(buf, n) ?: return
            val bloqueado = Filtro.bloqueado(c.dominio)
            Registro.anotar(c.dominio, bloqueado)
            if (bloqueado) {
                escribir(Paquetes.envolver(c, Paquetes.respuestaBloqueo(c)))
            } else {
                reenvios.execute { reenviar(c) }
            }
        }

        private fun reenviar(c: Paquetes.Consulta) {
            val respuesta = ByteArray(4096)
            for (servidor in servidoresSalida()) {
                try {
                    DatagramSocket().use { s ->
                        protect(s)
                        s.soTimeout = 3000
                        s.send(DatagramPacket(c.dns, c.dns.size, servidor, 53))
                        val dp = DatagramPacket(respuesta, respuesta.size)
                        while (true) {
                            s.receive(dp)
                            // Mismo identificador que la pregunta (descarta respuestas sueltas).
                            if (dp.length >= 12 && respuesta[0] == c.dns[0] && respuesta[1] == c.dns[1]) break
                        }
                        escribir(Paquetes.envolver(c, respuesta, dp.length))
                        return
                    }
                } catch (_: IOException) { /* probar el siguiente servidor */ }
            }
            escribir(Paquetes.envolver(c, Paquetes.respuestaFallo(c)))
        }
    }

    private var cacheRed: List<InetAddress> = emptyList()
    private var cacheRedHora = 0L

    private fun servidoresSalida(): List<InetAddress> {
        val id = Prefs.s(this, Prefs.DNS_SALIDA, "cloudflare")
        if (id == "red") {
            dnsDeLaRed().takeIf { it.isNotEmpty() }?.let { return it }
        }
        val ips = SALIDAS[id]?.second?.takeIf { it.isNotEmpty() } ?: SALIDAS.getValue("cloudflare").second
        return ips.map { InetAddress.getByName(it) } // son IPs literales: no hay consulta DNS
    }

    /** DNS de la red real. Esta app está fuera de la VPN, así que su red activa es la WiFi o los datos. */
    private fun dnsDeLaRed(): List<InetAddress> {
        val ahora = System.currentTimeMillis()
        if (ahora - cacheRedHora < 10_000) return cacheRed
        val cm = getSystemService(ConnectivityManager::class.java)
        val red = cm.activeNetwork
        val caps = red?.let { cm.getNetworkCapabilities(it) }
        val lista = if (red == null || caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) {
            emptyList()
        } else {
            cm.getLinkProperties(red)?.dnsServers.orEmpty().filter { !it.hostAddress.orEmpty().startsWith("10.111.222.") }
        }
        cacheRed = lista
        cacheRedHora = ahora
        return lista
    }

    // ---------------------------------------------------------------- Notificación

    private fun abrirApp(): PendingIntent = PendingIntent.getActivity(
        this, 0, Intent(this, EscudoActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun notificacion(): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CANAL, "${getString(R.string.escudo_nombre)} activo", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Aviso fijo mientras el bloqueo de anuncios está encendido"
                    setShowBadge(false)
                },
            )
        }
        val pausar = PendingIntent.getBroadcast(
            this, 1, Intent(this, Pausa::class.java).setAction(ACCION_PARAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val bloq = Registro.bloqueadas.get()
        val texto = if (bucle == null) "Arrancando…" else "$bloq bloqueados desde que se activó"
        return Notification.Builder(this, CANAL)
            .setSmallIcon(iconoAviso())
            .setContentTitle("Bloqueando anuncios")
            .setContentText(texto)
            .setContentIntent(abrirApp())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .addAction(Notification.Action.Builder(null, "Pausar", pausar).build())
            .build()
    }

    /**
     * `ic_escudo_aviso` es un alias (en Catapult apunta a `ic_catapulta`, en Calladito a `ic_escudo`), pero
     * tiene su propio identificador. Android 16 agrupa solas las notificaciones de una app y, si los iconos
     * de las agrupadas tienen identificadores distintos, pone uno genérico en la barra de estado. Por eso se
     * usa el identificador del dibujo al que apunta el alias, el mismo que el resto de avisos.
     */
    private fun iconoAviso(): Int {
        val v = android.util.TypedValue()
        return runCatching {
            resources.getValue(R.drawable.ic_escudo_aviso, v, true)
            v.resourceId.takeIf { it != 0 }
        }.getOrNull() ?: R.drawable.ic_escudo_aviso
    }

    private fun enPrimerPlano() {
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICACION, notificacion(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICACION, notificacion())
        }
    }

    private var ultimoContado = -1L

    private fun actualizarNotificacion() {
        val n = Registro.bloqueadas.get()
        if (n == ultimoContado) return
        ultimoContado = n
        try {
            getSystemService(NotificationManager::class.java).notify(NOTIFICACION, notificacion())
        } catch (_: SecurityException) { /* sin permiso de notificaciones */ }
    }

    /**
     * La VPN casi nunca la cierra el sistema (y con «VPN siempre activa» Android la vuelve a arrancar),
     * así que Catapult la aprovecha para vigilar su servicio de accesibilidad (ver [Enlaces.alRefrescar]):
     * si se ha parado, se reactiva al momento en lugar de esperar a la comprobación de cada 10 minutos.
     */
    private fun repararAccesibilidad() {
        try {
            Enlaces.alRefrescar?.invoke(this)
        } catch (_: Exception) {
        }
    }

    /** Cada 30 s: guarda los contadores, actualiza la notificación y revisa la accesibilidad. */
    private fun programarRefresco() {
        principal.removeCallbacksAndMessages(null)
        principal.postDelayed(object : Runnable {
            override fun run() {
                if (bucle == null) return
                Registro.guardar(this@EscudoVpn)
                actualizarNotificacion()
                repararAccesibilidad()
                principal.postDelayed(this, 30_000)
            }
        }, 30_000)
    }
}
