package com.atajosbotones.app.led

import android.annotation.SuppressLint
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.logica.Vigilante
import com.atajosbotones.app.shh.logica.Coincidencia
import com.atajosbotones.app.shh.logica.ExtractorRemitente
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * LED de colores.
 *
 * Android no deja a las apps encender el LED directamente (sin root), pero sí elegir el color de la luz
 * de SUS notificaciones. Así que cuando llega una notificación de un contacto o app con regla, Catapult
 * publica una notificación «espejo» sin sonido ni vibración, en un canal con la luz del color elegido:
 * el sistema enciende el LED con el color de la última notificación que pide luz, que es la nuestra.
 * Cuando la original desaparece, se quita el espejo. Las notificaciones llegan por el lector de Shh
 * ([com.atajosbotones.app.shh.servicio.FiltroNotificacionesService]), así no hace falta otro permiso.
 *
 * Además, si se conoce el ajuste del sistema que enciende el LED, se puede apagar mientras el móvil carga.
 * En el Redmi 17 5G ya se conoce ([CLAVE_TRASERO]) y tiene un modo «solo notificaciones» que el menú del
 * móvil no ofrece: la tarjeta «LED trasero» lo pone (y lo mantiene) sin necesidad de vigilar la carga.
 */
object Led {
    private const val ID_ESPEJO = 920_001
    private const val ID_PRUEBA = 920_002
    private const val ETIQUETA_PRUEBA = "led_prueba"
    private const val GRUPO_CANALES = "led_colores"
    private const val PREFIJO_CANAL = "led_"

    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var ajustes = AjustesLed()
        private set

    /** Lector de notificaciones conectado (para repasar las que ya hay al cambiar las reglas). */
    @Volatile
    private var oyente: NotificationListenerService? = null

    private var receptorCarga: BroadcastReceiver? = null

    private var observadorTrasero: ContentObserver? = null

    /** Momento de la última escritura propia del LED trasero, para no reaccionar a nuestro propio cambio. */
    @Volatile
    private var ultimaEscrituraTrasero = 0L

    fun prefs(contexto: Context) = LedPrefs(contexto)

    fun iniciar(app: Application) {
        ambito.launch {
            prefs(app).datos.collect {
                ajustes = it
                // Al arrancar el proceso (o al cambiar la opción) se deja el LED trasero como se eligió.
                reponerTrasero(app)
            }
        }
        if (observadorTrasero == null) {
            val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = reponerTrasero(app)
            }
            runCatching {
                app.contentResolver.registerContentObserver(Settings.Global.getUriFor(CLAVE_TRASERO), false, o)
                observadorTrasero = o
            }
        }
        // ACTION_POWER_CONNECTED ya no llega a receptores del manifiesto desde Android 8: se escucha aquí,
        // mientras vive el proceso (lo mantiene vivo el servicio de accesibilidad).
        if (receptorCarga == null) {
            val r = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    alCargador(c, i.action == Intent.ACTION_POWER_CONNECTED)
                }
            }
            val filtro = IntentFilter().apply {
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            ContextCompat.registerReceiver(app, r, filtro, ContextCompat.RECEIVER_NOT_EXPORTED)
            receptorCarga = r
        }
    }

    // ---------------------------------------------------------------- Notificaciones

    /** Lo llama el lector de notificaciones con cada notificación nueva o actualizada (que Shh no haya quitado). */
    fun alPublicar(contexto: Context, sbn: StatusBarNotification) {
        if (sbn.packageName == contexto.packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        // Las fijas (música, descargas…) no; las llamadas entrantes sí.
        if (sbn.isOngoing && n.category != Notification.CATEGORY_CALL) return
        val a = ajustes
        val regla = if (a.activo) buscarRegla(sbn, a.reglas) else null
        if (regla == null) {
            quitarEspejo(contexto, sbn.key)
            return
        }
        publicarEspejo(contexto, sbn, regla)
    }

    fun alQuitar(contexto: Context, sbn: StatusBarNotification) {
        if (sbn.packageName == contexto.packageName) return
        quitarEspejo(contexto, sbn.key)
    }

    fun alConectar(servicio: NotificationListenerService) {
        oyente = servicio
        repasar(servicio)
    }

    fun alDesconectar(servicio: NotificationListenerService) {
        if (oyente === servicio) oyente = null
    }

    /**
     * Tras cambiar las reglas: quita los espejos que sobran y crea los que faltan. [nuevos] son los ajustes
     * recién guardados (DataStore tarda un instante en avisar).
     */
    fun refrescar(contexto: Context, nuevos: AjustesLed? = null) {
        if (nuevos != null) ajustes = nuevos
        oyente?.let { repasar(it) } ?: run {
            if (!ajustes.activo) quitarTodos(contexto)
        }
        limpiarCanales(contexto)
    }

    private fun repasar(servicio: NotificationListenerService) {
        val activas = try {
            servicio.activeNotifications
        } catch (_: Exception) {
            null
        } ?: return
        val claves = activas.map { it.key }.toSet()
        // Espejos cuya original ya no existe.
        nm(servicio)?.activeNotifications
            ?.filter { it.id == ID_ESPEJO && it.tag != null && it.tag !in claves }
            ?.forEach { quitarEspejo(servicio, it.tag) }
        activas.forEach { alPublicar(servicio, it) }
    }

    fun buscarRegla(sbn: StatusBarNotification, reglas: List<ReglaLed>): ReglaLed? {
        val contactos = reglas.filter { it.tipo == TipoRegla.CONTACTO }
        if (contactos.isNotEmpty()) {
            val datos = runCatching { ExtractorRemitente.extraer(sbn) }.getOrNull()
            if (datos != null) {
                val nombres = datos.nombres.map(Coincidencia::normalizarNombre).filter { it.isNotEmpty() }.toSet()
                val numeros = datos.numeros.map(Coincidencia::normalizarNumero).filter { it.length >= 7 }
                contactos.firstOrNull { r ->
                    Coincidencia.normalizarNombre(r.nombre) in nombres ||
                        r.numeros.any { propio -> numeros.any { Coincidencia.mismosNumeros(propio, it) } }
                }?.let { return it }
            }
        }
        return reglas.firstOrNull { it.tipo == TipoRegla.APP && it.paquete == sbn.packageName }
    }

    @SuppressLint("MissingPermission")
    private fun publicarEspejo(contexto: Context, sbn: StatusBarNotification, regla: ReglaLed) {
        if (!NotificationManagerCompat.from(contexto).areNotificationsEnabled()) return
        val pm = contexto.packageManager
        val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }
            .getOrDefault(sbn.packageName)
        val b = NotificationCompat.Builder(contexto, canal(contexto, regla.color))
            .setSmallIcon(R.drawable.ic_catapulta)
            .setColor(opaco(regla.color))
            .setContentTitle(regla.nombre)
            .setContentText("Luz LED · $app")
            .setWhen(sbn.postTime)
            .setAutoCancel(true)
        // Al tocarla se abre lo mismo que con la original (el chat, la llamada…).
        sbn.notification?.contentIntent?.let { b.setContentIntent(it) }
        // HyperOS ignora el color del canal: usa el suyo para todas las apps. Se pone el de la regla justo antes,
        // y el LED encendido (aunque esté cargando) para que el sistema no descarte la luz.
        ponerColorTrasero(contexto, regla.color)
        reponerTrasero(contexto, conEspejo = true)
        try {
            NotificationManagerCompat.from(contexto).notify(sbn.key, ID_ESPEJO, b.build())
        } catch (_: Exception) {
        }
        apagarTrasDestello(contexto)
    }

    private fun quitarEspejo(contexto: Context, clave: String) {
        val habia = nm(contexto)?.activeNotifications?.any { it.id == ID_ESPEJO && it.tag == clave } == true
        try {
            nm(contexto)?.cancel(clave, ID_ESPEJO)
        } catch (_: Exception) {
        }
        if (habia) alTerminarEspejo(contexto, excluir = clave)
    }

    /** Sin espejos: vuelve el color de siempre y, si está cargando en «Solo notificaciones», se apaga. */
    private fun alTerminarEspejo(contexto: Context, excluir: String? = null) {
        if (hayEspejos(contexto, excluir)) return
        ajustes.colorBase?.let { ponerColorTrasero(contexto, it) }
        reponerTrasero(contexto, excluir = excluir)
    }

    private fun hayEspejos(contexto: Context, excluir: String? = null): Boolean =
        nm(contexto)?.activeNotifications?.any {
            (it.id == ID_ESPEJO && it.tag != excluir) || (it.id == ID_PRUEBA && excluir != ETIQUETA_PRUEBA)
        } == true

    private fun quitarTodos(contexto: Context) {
        nm(contexto)?.activeNotifications?.filter { it.id == ID_ESPEJO }?.forEach { quitarEspejo(contexto, it.tag ?: return@forEach) }
    }

    /** Publica una notificación de prueba con ese color durante un minuto. */
    @SuppressLint("MissingPermission")
    fun probar(contexto: Context, color: Int): Boolean {
        if (!NotificationManagerCompat.from(contexto).areNotificationsEnabled()) return false
        val n = NotificationCompat.Builder(contexto, canal(contexto, color))
            .setSmallIcon(R.drawable.ic_catapulta)
            .setColor(opaco(color))
            .setContentTitle("Prueba del LED")
            .setContentText("Apaga la pantalla para ver el color ${hex(color)}")
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .build()
        ponerColorTrasero(contexto, color)
        reponerTrasero(contexto, conEspejo = true)
        return try {
            NotificationManagerCompat.from(contexto).notify(ETIQUETA_PRUEBA, ID_PRUEBA, n)
            apagarTrasDestello(contexto)
            // La prueba caduca sola (sin aviso): luego se deja todo como estaba.
            val app = contexto.applicationContext
            principal.removeCallbacksAndMessages(ETIQUETA_PRUEBA)
            principal.postAtTime({ alTerminarEspejo(app, excluir = ETIQUETA_PRUEBA) }, ETIQUETA_PRUEBA, SystemClock.uptimeMillis() + 61_000)
            true
        } catch (_: Exception) {
            false
        }
    }

    private val principal = Handler(Looper.getMainLooper())

    // ---------------------------------------------------------------- Canales (uno por color)

    /**
     * El color de la luz va en el canal y no se puede cambiar una vez creado, así que hay un canal por
     * color («LED #FF00AA»). Se agrupan en «LED de colores» en los ajustes de notificaciones de Catapult.
     */
    private fun canal(contexto: Context, color: Int): String {
        val rgb = color and 0xFFFFFF
        val id = PREFIJO_CANAL + "%06X".format(rgb)
        val nm = nm(contexto) ?: return id
        if (nm.getNotificationChannel(id) == null) {
            nm.createNotificationChannelGroup(NotificationChannelGroup(GRUPO_CANALES, "LED de colores"))
            nm.createNotificationChannel(
                NotificationChannel(id, "LED ${hex(color)}", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    group = GRUPO_CANALES
                    description = "Notificación sin sonido que enciende el LED con este color"
                    setSound(null, null)
                    enableVibration(false)
                    enableLights(true)
                    lightColor = opaco(color)
                    setShowBadge(false)
                },
            )
        }
        return id
    }

    /** Borra los canales de colores que ya no usa ninguna regla. */
    private fun limpiarCanales(contexto: Context) {
        val nm = nm(contexto) ?: return
        val usados = ajustes.reglas.map { PREFIJO_CANAL + "%06X".format(it.color and 0xFFFFFF) }.toSet()
        nm.notificationChannels
            .filter { it.id.startsWith(PREFIJO_CANAL) && it.id !in usados }
            .forEach { runCatching { nm.deleteNotificationChannel(it.id) } }
    }

    // ---------------------------------------------------------------- LED trasero (Redmi 17 5G)

    /** Ajuste global de HyperOS que controla la tira LED trasera (valores en [ModoTrasero]). */
    const val CLAVE_TRASERO = "settings_strip_light_enable"

    private val ajusteTrasero = AjusteSistema(TablaAjuste.GLOBAL, CLAVE_TRASERO, ModoTrasero.TODO.valor, ModoTrasero.APAGADO.valor)

    /** Modo actual; null si el ajuste no existe en este móvil o Android no deja leerlo. */
    fun leerTrasero(contexto: Context): ModoTrasero? =
        ModoTrasero.deValor(leer(contexto, TablaAjuste.GLOBAL, CLAVE_TRASERO))

    /** Escribe el modo elegido teniendo en cuenta la carga (ver [valorAhora]). */
    fun ponerTrasero(contexto: Context, modo: ModoTrasero): Boolean {
        ultimaEscrituraTrasero = SystemClock.elapsedRealtime()
        return escribir(contexto, ajusteTrasero, valorAhora(contexto, modo, conEspejo = false, excluir = null))
    }

    /**
     * Color que HyperOS usa para la luz de notificaciones de cualquier app (no hace caso del color del canal).
     * Formato «#RRGGBB»; averiguado en HyperLightsService (miui-services.jar).
     */
    const val CLAVE_COLOR_TRASERO = "back_strap_app_notification_color"

    fun ponerColorTrasero(contexto: Context, color: Int): Boolean =
        escribir(contexto, AjusteSistema(TablaAjuste.GLOBAL, CLAVE_COLOR_TRASERO, "", ""), hex(color))

    fun leerColorTrasero(contexto: Context): Int? =
        leer(contexto, TablaAjuste.GLOBAL, CLAVE_COLOR_TRASERO)?.let { runCatching { android.graphics.Color.parseColor(it.trim()) }.getOrNull() }

    /**
     * Valor que toca escribir ahora. El «1» de HyperOS solo enciende la tira con el móvil boca abajo, y con
     * «1» o «2» la luz de carga sale siempre que carga con la pantalla apagada (no hay ajuste para quitarla).
     * Así que «Solo notificaciones» es «2», salvo mientras carga sin ningún aviso con color propio: «0».
     */
    private fun valorAhora(contexto: Context, modo: ModoTrasero, conEspejo: Boolean, excluir: String?): String = when (modo) {
        ModoTrasero.APAGADO -> ModoTrasero.APAGADO.valor
        ModoTrasero.TODO -> ModoTrasero.TODO.valor
        // HyperOS enseña la luz de un aviso unos 3 s y luego vuelve a la de carga mientras la tira siga activa:
        // cargando, solo se activa al publicar el espejo y se apaga a los pocos segundos ([apagarTrasDestello]).
        ModoTrasero.NOTIFICACIONES ->
            if (conEspejo) {
                destelloHasta = SystemClock.elapsedRealtime() + DESTELLO_MS - 200
                ModoTrasero.TODO.valor
            } else if (cargando(contexto) && SystemClock.elapsedRealtime() >= destelloHasta) {
                ModoTrasero.APAGADO.valor
            } else {
                ModoTrasero.TODO.valor
            }
    }

    /** Hasta cuándo dura el destello de un aviso (el observador del ajuste no debe apagarlo antes). */
    @Volatile
    private var destelloHasta = 0L

    // El aviso se enciende ~0,3 s después de activar la tira y dura 3 s; después saldría la luz de carga.
    private const val DESTELLO_MS = 3_400L
    private const val TOKEN_DESTELLO = "led_destello"

    private fun apagarTrasDestello(contexto: Context) {
        val app = contexto.applicationContext
        principal.removeCallbacksAndMessages(TOKEN_DESTELLO)
        principal.postAtTime({ reponerTrasero(app) }, TOKEN_DESTELLO, SystemClock.uptimeMillis() + DESTELLO_MS)
    }

    /**
     * Pone el modo que toca: el elegido o, en «Solo notificaciones» y cargando, apagado (ver [modoAhora]).
     * Con «Mantener» también lo vuelve a poner cuando otro lo cambia (el interruptor de Ajustes solo sabe
     * poner 0 o 2). No hace nada si «Apagar el LED al cargar» usa este mismo ajuste, para que no se peleen.
     */
    fun reponerTrasero(
        contexto: Context,
        a: AjustesLed = ajustes,
        conEspejo: Boolean = false,
        excluir: String? = null,
    ) {
        val elegido = a.modoTrasero ?: return
        if (!a.mantenerTrasero && elegido != ModoTrasero.NOTIFICACIONES) return
        if (a.apagarAlCargar && a.ajuste?.clave == CLAVE_TRASERO) return
        if (!puedeEscribirAjustes(contexto)) return
        val valor = valorAhora(contexto, elegido, conEspejo, excluir)
        val actual = leer(contexto, TablaAjuste.GLOBAL, CLAVE_TRASERO)?.trim()
        if (actual == valor) return
        // Si no se puede leer, no se reescribe justo después de nuestra propia escritura (evita un bucle).
        if (actual == null && SystemClock.elapsedRealtime() - ultimaEscrituraTrasero < 3_000) return
        ultimaEscrituraTrasero = SystemClock.elapsedRealtime()
        escribir(contexto, ajusteTrasero, valor)
    }

    // ---------------------------------------------------------------- Carga y ajuste del sistema

    fun puedeEscribirAjustes(contexto: Context) = Vigilante.puedeReactivarSola(contexto)

    fun cargando(contexto: Context): Boolean {
        val i = contexto.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
        return i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }

    fun alCargador(contexto: Context, enchufado: Boolean) {
        val a = ajustes
        reponerTrasero(contexto, a)
        val ajuste = a.ajuste ?: return
        if (!a.apagarAlCargar) return
        escribir(contexto, ajuste, if (enchufado) ajuste.valorApagado else ajuste.valorEncendido)
    }

    /** Pone el LED como toca ahora mismo (al cambiar la opción con el móvil ya enchufado, por ejemplo). */
    fun aplicarCarga(contexto: Context, a: AjustesLed = ajustes) {
        val ajuste = a.ajuste ?: return
        val apagar = a.apagarAlCargar && cargando(contexto)
        escribir(contexto, ajuste, if (apagar) ajuste.valorApagado else ajuste.valorEncendido)
    }

    /**
     * Escribe el ajuste. Ojo: Android no deja a ninguna app (ni con WRITE_SECURE_SETTINGS) cambiar ajustes
     * ocultos de la tabla «system»; solo funciona si el ajuste está en «secure» o «global».
     */
    fun escribir(contexto: Context, ajuste: AjusteSistema, valor: String): Boolean = try {
        val cr = contexto.contentResolver
        when (ajuste.tabla) {
            TablaAjuste.SYSTEM -> Settings.System.putString(cr, ajuste.clave, valor)
            TablaAjuste.SECURE -> Settings.Secure.putString(cr, ajuste.clave, valor)
            TablaAjuste.GLOBAL -> Settings.Global.putString(cr, ajuste.clave, valor)
        }
    } catch (_: Exception) {
        false
    }

    /** Valor actual; null si no existe o Android no deja leerlo (desde Android 12 muchos ocultos no se leen). */
    fun leer(contexto: Context, tabla: TablaAjuste, clave: String): String? = try {
        val cr = contexto.contentResolver
        when (tabla) {
            TablaAjuste.SYSTEM -> Settings.System.getString(cr, clave)
            TablaAjuste.SECURE -> Settings.Secure.getString(cr, clave)
            TablaAjuste.GLOBAL -> Settings.Global.getString(cr, clave)
        }
    } catch (_: Exception) {
        null
    }

    // ---------------------------------------------------------------- Utilidades

    fun opaco(color: Int) = color or 0xFF000000.toInt()

    fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

    private fun nm(contexto: Context) = contexto.getSystemService(NotificationManager::class.java)
}
