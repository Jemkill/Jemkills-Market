package com.atajosbotones.app.diablo

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.PowerManager
import android.provider.Settings
import android.provider.Telephony
import android.service.quicksettings.TileService
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.app
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que enseñan la pantalla y el mosaico. */
data class EstadoDiablo(
    val activo: Boolean = false,
    val juego: String? = null,
    val nombreJuego: String? = null,
    val frenadas: Int = 0,
    val trabajando: Boolean = false,
)

/**
 * **#ModoDiablo**: deja los recursos del móvil para la app que está en primer plano (el juego).
 *
 * Al encender, por Shizuku ([Consola]) y a todas las apps salvo las protegidas:
 * 1. `cmd appops set <app> RUN_ANY_IN_BACKGROUND ignore`: no pueden hacer nada en segundo plano (ni
 *    servicios, ni trabajos programados, ni alarmas) hasta que se apague el modo.
 * 2. `am force-stop <app>` (opcional): se cierran las que ya estaban abiertas.
 * 3. Se quita el ahorro de batería y, solo si el usuario lo activa, se pide para el juego el modo de
 *    juego «rendimiento» de Android (`cmd game mode performance`; apagado por defecto porque en HyperOS
 *    puede chocar con su propio gestor de juegos).
 *
 * Antes también ponía el «rendimiento fijo» (`cmd power set-fixed-performance-mode-enabled true`), pero
 * eso fija el procesador a una velocidad estable y moderada (es para benchmarks): el juego iba peor. Se
 * quitó en la build 42; al apagar se sigue desactivando por si quedó puesto de antes.
 *
 * Al apagar se devuelve a cada app el permiso de segundo plano que tenía antes (se guarda uno a uno)
 * y lo demás a como estaba. Las apps cerradas no se vuelven a abrir: arrancan cuando se usan.
 *
 * Protegidas siempre: el juego, Catapult, WhatsApp, el marcador y la app de SMS por defecto, el
 * launcher, el teclado, los servicios de Google (traen los avisos de WhatsApp), Shizuku, las apps
 * con un servicio de accesibilidad activo, las del sistema que no se abren desde el cajón y unas
 * cuantas imprescindibles ([SISTEMA]). Además, las que elija el usuario.
 */
object ModoDiablo {
    const val DESTINO = "diablo"
    private const val PREFS = "diablo"
    private const val CANAL = "diablo"
    // No 930_001: ese lo borra Auriculares al arrancar (era un aviso antiguo suyo).
    private const val ID_AVISO = 940_001
    const val ACCION_APAGAR = "com.atajosbotones.app.diablo.APAGAR"

    private const val K_ACTIVO = "activo"
    private const val K_JUEGO = "juego"
    private const val K_RESTAURAR = "restaurar"
    private const val K_AHORRO = "ahorro_previo"
    const val K_EXCEPCIONES = "excepciones"
    const val K_FORZAR = "forzar_cierre"
    /** Clave nueva (antes «rendimiento», encendida por defecto) para que empiece apagada en todos. */
    const val K_RENDIMIENTO = "modo_juego_android"
    /** El encendido puso el modo «rendimiento» al juego: al apagar hay que deshacerlo (y solo entonces). */
    private const val K_MODO_TOCADO = "modo_juego_tocado"
    const val K_QUITAR_AHORRO = "quitar_ahorro"
    const val K_TARJETAS = "borrar_tarjetas"
    /** Juegos con los que el modo se enciende solo (y se apaga solo al salir un rato). */
    const val K_JUEGOS_AUTO = "juegos_auto"
    private const val K_AUTO = "encendido_solo"
    private const val ESPERA_APAGADO_MS = 30_000L
    /**
     * En automático no se enciende hasta pasados estos segundos con el juego delante: mientras carga se
     * conecta a sus servidores e inicia sesión, y cerrar decenas de apps a la vez justo entonces le
     * cortaba la carga (Pokémon Champions se quedaba en la pantalla de título).
     */
    private const val ESPERA_ENCENDIDO_MS = 20_000L
    private const val K_REGISTRO = "registro"

    /** Del sistema y que se abren desde el cajón, pero no conviene tocar (llamadas, alarmas, SIM…). */
    private val SISTEMA = setOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.contacts",
        "com.android.mms",
        "com.android.stk",
        "com.android.cellbroadcastreceiver",
        "com.android.deskclock",
        "com.android.calendar",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.dialer",
        "com.google.android.contacts",
        "com.google.android.apps.messaging",
        "com.google.android.deskclock",
        "com.google.android.calendar",
        "com.google.android.permissioncontroller",
        "com.miui.home",
        "com.miui.securitycenter",
        "com.miui.powerkeeper",
        "com.lbe.security.miui",
        "com.xiaomi.xmsf",
        "com.xiaomi.account",
        "com.xiaomi.calendar",
        "com.xiaomi.wearable",
        Consola.PAQUETE_SHIZUKU,
        "com.whatsapp",
        "com.whatsapp.w4b",
        // Muchos juegos los usan por dentro: compras, licencia, descargas de datos, inicio de sesión y
        // partidas guardadas en la nube.
        "com.android.vending",
        "com.google.android.play.games",
        "com.google.android.webview",
        "com.android.webview",
        // Pokémon GO: realidad aumentada (AR+) y Sincroaventura (pasos de Google Fit / Health Connect).
        "com.google.ar.core",
        "com.google.android.apps.fitness",
        "com.google.android.apps.healthdata",
        "com.google.android.healthconnect.controller",
    )

    private val _estado = MutableStateFlow(EstadoDiablo())
    val estado: StateFlow<EstadoDiablo> = _estado

    fun prefs(contexto: Context): SharedPreferences =
        contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Lee el estado guardado (al arrancar la app, tras un reinicio…). */
    fun iniciar(contexto: Context) {
        val p = prefs(contexto)
        val juego = p.getString(K_JUEGO, null)
        _estado.value = EstadoDiablo(
            activo = p.getBoolean(K_ACTIVO, false),
            juego = juego,
            nombreJuego = juego?.let { nombreDe(contexto, it) },
            frenadas = p.getStringSet(K_RESTAURAR, emptySet())!!.size,
        )
        crearCanal(contexto)
        if (_estado.value.activo) mostrarAviso(contexto)
    }

    fun excepciones(contexto: Context): Set<String> =
        prefs(contexto).getStringSet(K_EXCEPCIONES, emptySet())!!.toSet()

    fun guardarExcepciones(contexto: Context, paquetes: Set<String>) =
        prefs(contexto).edit().putStringSet(K_EXCEPCIONES, paquetes).apply()

    fun opcion(contexto: Context, clave: String, porDefecto: Boolean = true) =
        prefs(contexto).getBoolean(clave, porDefecto)
    fun guardarOpcion(contexto: Context, clave: String, valor: Boolean) =
        prefs(contexto).edit().putBoolean(clave, valor).apply()

    /** Enciende o apaga en segundo plano y avisa con un mensaje corto al terminar. */
    fun alternar(contexto: Context) = alternar(contexto, juegoAuto = null)

    private fun alternar(contexto: Context, juegoAuto: String?) {
        val c = contexto.applicationContext
        if (_estado.value.trabajando) return
        val encender = !_estado.value.activo
        principal.removeCallbacks(apagarPorSalida)
        prefs(c).edit().putBoolean(K_AUTO, juegoAuto != null && encender).apply()
        _estado.value = _estado.value.copy(trabajando = true)
        refrescarMosaico(c)
        c.app.alcance.launch {
            val mensaje = withContext(Dispatchers.IO) {
                try {
                    if (encender) encender(c, juegoAuto) else apagar(c)
                } catch (e: Throwable) {
                    "No se pudo: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            _estado.value = _estado.value.copy(trabajando = false)
            refrescarMosaico(c)
            Toast.makeText(c, mensaje, Toast.LENGTH_LONG).show()
        }
    }

    fun apagarEnSegundoPlano(contexto: Context) {
        if (_estado.value.activo) alternar(contexto)
    }

    // --- Encender y apagar (bloquean: llamar desde Dispatchers.IO) ---

    private fun encender(contexto: Context, juegoAuto: String?): String {
        if (!Consola.listo(contexto)) return "#ModoDiablo necesita Shizuku: ábrelo desde Catapult › #ModoDiablo"
        val juego = juegoAuto ?: appEnPrimerPlano(contexto)
            ?: return "Abre primero el juego y luego toca 😈"
        val protegidas = protegidas(contexto) + juego
        val candidatas = candidatas(contexto).filter { it !in protegidas }.sorted()

        // 1. Qué permiso de segundo plano tiene cada una ahora, para devolvérselo al apagar.
        val lista = candidatas.joinToString(" ")
        val salida = if (candidatas.isEmpty()) "" else Consola.ejecutar(
            "for p in $lista; do echo \"@@\$p \$(cmd appops get \$p RUN_ANY_IN_BACKGROUND | head -n 1)\"; done",
        )
        val previos = salida.lineSequence().filter { it.startsWith("@@") }.mapNotNull { linea ->
            val paquete = linea.removePrefix("@@").substringBefore(' ')
            if (paquete !in candidatas) return@mapNotNull null
            val modo = Regex("RUN_ANY_IN_BACKGROUND: (\\w+)").find(linea)?.groupValues?.get(1) ?: "default"
            "$paquete=$modo"
        }.toSet()

        // Se guarda antes de tocar nada: si algo falla a medias, «Apagar» lo deja todo como estaba.
        val ahorroPrevio = contexto.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        val p = prefs(contexto)
        p.edit()
            .putBoolean(K_ACTIVO, true)
            .putString(K_JUEGO, juego)
            .putStringSet(K_RESTAURAR, previos)
            .putBoolean(K_AHORRO, ahorroPrevio && opcion(contexto, K_QUITAR_AHORRO))
            .commit()
        _estado.value = _estado.value.copy(
            activo = true,
            juego = juego,
            nombreJuego = nombreDe(contexto, juego),
            frenadas = previos.size,
        )

        // 2. Frenar y cerrar.
        val forzar = opcion(contexto, K_FORZAR)
        // Si el juego tiene sus «Ajustes por juego», mandan esos: el modo «rendimiento» no los pisa.
        val tocarModo = opcion(contexto, K_RENDIMIENTO, porDefecto = false) && AjustesJuegos.de(contexto, juego) == null
        prefs(contexto).edit().putBoolean(K_MODO_TOCADO, tocarModo).apply()
        val ordenes = buildList {
            if (candidatas.isNotEmpty()) {
                add("for p in $lista; do cmd appops set \$p RUN_ANY_IN_BACKGROUND ignore" + (if (forzar) "; am force-stop \$p" else "") + "; done")
            }
            if (tocarModo) add("cmd game mode performance $juego")
            if (ahorroPrevio && opcion(contexto, K_QUITAR_AHORRO)) add("cmd power set-mode 0")
        }
        if (ordenes.isNotEmpty()) Consola.ejecutar(ordenes.joinToString("; "))

        // 3. Fuera las tarjetas de la multitarea, menos la del juego.
        var quitadas: List<Pair<Int, String>> = emptyList()
        val tarjetas = if (opcion(contexto, K_TARJETAS)) {
            try {
                quitadas = tarjetasAQuitar(contexto, juego, protegidas)
                Consola.quitarTareas(quitadas.map { it.first })
            } catch (_: Throwable) {
                0
            }
        } else {
            0
        }

        // Registro para la pantalla: qué se ha tocado, por si un juego falla y hay que excluir algo.
        val registro = buildString {
            append("Juego: ${nombreDe(contexto, juego)} ($juego)\n")
            append("Frenadas (${candidatas.size}): ")
            append(candidatas.joinToString(", ") { nombreDe(contexto, it) })
            if (quitadas.isNotEmpty()) {
                append("\nTarjetas quitadas: ")
                append(quitadas.joinToString(", ") { nombreDe(contexto, it.second) })
            }
        }
        prefs(contexto).edit().putString(K_REGISTRO, registro).apply()

        mostrarAviso(contexto)
        val extra = if (tarjetas > 0) " y $tarjetas tarjetas fuera" else ""
        return "😈 #ModoDiablo para ${nombreDe(contexto, juego)}: ${previos.size} apps frenadas$extra"
    }

    private fun apagar(contexto: Context): String {
        if (!Consola.listo(contexto)) {
            return "Para apagarlo del todo hace falta Shizuku en marcha: arráncalo y vuelve a tocar 😈"
        }
        val p = prefs(contexto)
        val juego = p.getString(K_JUEGO, null)
        val restaurar = p.getStringSet(K_RESTAURAR, emptySet())!!
        val ordenes = buildList {
            restaurar.forEach { par ->
                val paquete = par.substringBefore('=')
                val modo = par.substringAfter('=', "default")
                if (paquete.matches(NOMBRE_PAQUETE) && modo.matches(Regex("\\w+"))) {
                    add("cmd appops set $paquete RUN_ANY_IN_BACKGROUND $modo")
                }
            }
            // Antes se ponía siempre «estándar», y eso borraba la resolución y los fps puestos a mano (o por
            // ADB). Ahora solo se deshace lo que hizo el encendido.
            if (juego != null && juego.matches(NOMBRE_PAQUETE) && p.getBoolean(K_MODO_TOCADO, false)) {
                add("cmd game mode standard $juego")
            }
            add("cmd power set-fixed-performance-mode-enabled false")
            if (p.getBoolean(K_AHORRO, false)) add("cmd power set-mode 1")
        }
        // Una sola orden muy larga puede pasarse del límite de la consola: por tandas.
        ordenes.chunked(40).forEach { Consola.ejecutar(it.joinToString("; ")) }
        if (juego != null) AjustesJuegos.reaplicar(contexto, juego)

        p.edit()
            .putBoolean(K_ACTIVO, false)
            .remove(K_MODO_TOCADO)
            .remove(K_JUEGO)
            .remove(K_RESTAURAR)
            .remove(K_AHORRO)
            .commit()
        _estado.value = _estado.value.copy(activo = false, juego = null, nombreJuego = null, frenadas = 0)
        NotificationManagerCompat.from(contexto).cancel(ID_AVISO)
        return "#ModoDiablo apagado: todo vuelve a la normalidad"
    }

    private val NOMBRE_PAQUETE = Regex("[A-Za-z0-9_.]+")

    /**
     * Tareas de la multitarea salvo la del juego, Catapult, Shizuku y la pantalla de inicio. Se leen de
     * `dumpsys activity recents`: «Recent #0: Task{3c1b1a4 #9832 type=standard A=10245:com.whatsapp}»
     * (A = afinidad, que suele ser el paquete; si no hay, I = la actividad).
     */
    private fun tarjetasAQuitar(contexto: Context, juego: String, protegidas: Set<String>): List<Pair<Int, String>> {
        val salida = Consola.ejecutar("dumpsys activity recents")
        val respetar = protegidas + setOf(juego, contexto.packageName, Consola.PAQUETE_SHIZUKU) + launchers(contexto)
        val cabecera = Regex("""Task\{\S+ #(\d+) type=(\w+) [AI]=(?:\d+:)?([^\s}/]+)""")
        val actividad = Regex("""(?:realActivity|origActivity|mActivityComponent)=\{?([A-Za-z0-9_.]+)/""")
        // Cada tarjeta es un bloque «* Recent #N: Task{…}» con más líneas debajo (realActivity, visible…).
        return salida.split("* Recent #").drop(1).mapNotNull { bloque ->
            val m = cabecera.find(bloque) ?: return@mapNotNull null
            if (m.groupValues[2] != "standard") return@mapNotNull null
            val paquetes = buildSet {
                add(m.groupValues[3].substringBefore(':'))
                actividad.findAll(bloque).forEach { add(it.groupValues[1]) }
            }
            // Nunca la que se está viendo, ni ninguna del juego (aunque tenga otra afinidad) o protegida.
            if ("visible=true" in bloque || paquetes.any { it in respetar }) return@mapNotNull null
            m.groupValues[1].toIntOrNull()?.let { it to paquetes.first() }
        }
    }

    // --- Automático: se enciende al abrir uno de los juegos elegidos ---

    private val principal = android.os.Handler(android.os.Looper.getMainLooper())
    private var contextoApp: Context? = null
    private val apagarPorSalida = Runnable {
        val c = contextoApp ?: return@Runnable
        if (_estado.value.activo && prefs(c).getBoolean(K_AUTO, false)) alternar(c, juegoAuto = null)
    }

    private var juegoPendiente: String? = null
    private val encenderPorJuego = Runnable {
        val c = contextoApp ?: return@Runnable
        val juego = juegoPendiente ?: return@Runnable
        juegoPendiente = null
        val e = _estado.value
        if (!e.activo && !e.trabajando && ServicioAtajos.instancia?.appEnPrimerPlano == juego) alternar(c, juegoAuto = juego)
    }

    /** Lo que tocó el último encendido (para la pantalla). */
    fun registro(contexto: Context): String? = prefs(contexto).getString(K_REGISTRO, null)

    fun juegosAuto(contexto: Context): Set<String> =
        prefs(contexto).getStringSet(K_JUEGOS_AUTO, emptySet())!!.toSet()

    fun guardarJuegosAuto(contexto: Context, paquetes: Set<String>) =
        prefs(contexto).edit().putStringSet(K_JUEGOS_AUTO, paquetes).apply()

    /**
     * Lo llama el servicio de accesibilidad cada vez que se pone delante otra app (no cuenta SystemUI
     * ni el teclado, así que bajar el centro de control no lo apaga).
     */
    fun alCambiarApp(contexto: Context, paquete: String) {
        val c = contexto.applicationContext
        contextoApp = c
        val juegos = juegosAuto(c)
        if (juegos.isEmpty()) return
        val e = _estado.value
        if (paquete in juegos) {
            principal.removeCallbacks(apagarPorSalida)
            if (!e.activo && !e.trabajando && Consola.listo(c)) {
                principal.removeCallbacks(encenderPorJuego)
                juegoPendiente = paquete
                principal.postDelayed(encenderPorJuego, ESPERA_ENCENDIDO_MS)
            }
        } else if (paquete != c.packageName && juegoPendiente != null) {
            // Se ha salido del juego antes de que dé tiempo a encender: no se enciende.
            principal.removeCallbacks(encenderPorJuego)
            juegoPendiente = null
        }
        if (paquete !in juegos && e.activo && prefs(c).getBoolean(K_AUTO, false) && paquete != c.packageName) {
            // Fuera del juego: se apaga si no se vuelve en 30 s (da tiempo a contestar un mensaje).
            principal.removeCallbacks(apagarPorSalida)
            principal.postDelayed(apagarPorSalida, ESPERA_APAGADO_MS)
        }
    }

    // --- Qué app está delante y a quién se toca ---

    /**
     * El paquete de la actividad en primer plano. Con el centro de control desplegado sigue siendo el
     * juego (el panel es SystemUI, no una actividad). Si sale el launcher, Catapult o SystemUI, null.
     */
    private fun appEnPrimerPlano(contexto: Context): String? {
        val descartar = setOf(contexto.packageName, "com.android.systemui", "android") + launchers(contexto)
        val salida = try {
            Consola.ejecutar("dumpsys activity activities | grep -E 'topResumedActivity|ResumedActivity' | head -n 4")
        } catch (_: Throwable) {
            ""
        }
        val porConsola = Regex("u\\d+ ([A-Za-z0-9_.]+)/").findAll(salida)
            .map { it.groupValues[1] }
            .firstOrNull()
        val candidato = porConsola ?: ServicioAtajos.instancia?.appEnPrimerPlano
        return candidato?.takeIf { it !in descartar && it.matches(NOMBRE_PAQUETE) }
    }

    private fun launchers(contexto: Context): Set<String> =
        contexto.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            0,
        ).map { it.activityInfo.packageName }.toSet()

    /** Las que se abren desde el cajón y las instaladas por el usuario (aunque no tengan icono). */
    private fun candidatas(contexto: Context): Set<String> {
        val pm = contexto.packageManager
        val lanzables = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            0,
        ).map { it.activityInfo.packageName }
        val deUsuario = pm.getInstalledApplications(0)
            .filter { it.flags and ApplicationInfo.FLAG_SYSTEM == 0 }
            .map { it.packageName }
        return (lanzables + deUsuario).filter { it.matches(NOMBRE_PAQUETE) }.toSet()
    }

    /** Las que nunca se tocan, sin contar las que añade el usuario. */
    fun protegidasFijas(contexto: Context): Set<String> {
        val s = SISTEMA.toMutableSet()
        s += contexto.packageName
        // El proveedor de WebView (en muchos móviles es Chrome): pinta los anuncios y menús web de los juegos.
        try {
            android.webkit.WebView.getCurrentWebViewPackage()?.packageName?.let { s += it }
        } catch (_: Throwable) {
        }
        s += launchers(contexto)
        // Apps de VPN o DNS (bloqueadores, WARP…): cerrarlas deja al juego sin red mientras se conecta.
        try {
            contexto.packageManager.queryIntentServices(Intent("android.net.VpnService"), 0)
                .forEach { s += it.serviceInfo.packageName }
        } catch (_: Exception) {
        }
        // El navegador por defecto: muchos juegos inician sesión (cuenta de Nintendo, de Pokémon…) con él.
        try {
            contexto.packageManager.resolveActivity(
                Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://example.com")),
                PackageManager.MATCH_DEFAULT_ONLY,
            )?.activityInfo?.packageName?.takeIf { it != "android" }?.let { s += it }
        } catch (_: Exception) {
        }
        try {
            contexto.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let { s += it }
        } catch (_: Exception) {
        }
        try {
            Telephony.Sms.getDefaultSmsPackage(contexto)?.let { s += it }
        } catch (_: Exception) {
        }
        try {
            contexto.getSystemService(InputMethodManager::class.java)
                ?.enabledInputMethodList?.forEach { s += it.packageName }
        } catch (_: Exception) {
        }
        try {
            Settings.Secure.getString(contexto.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?.split(':')
                ?.mapNotNull { ComponentName.unflattenFromString(it)?.packageName }
                ?.forEach { s += it }
        } catch (_: Exception) {
        }
        return s
    }

    private fun protegidas(contexto: Context) = protegidasFijas(contexto) + excepciones(contexto)

    fun nombreDe(contexto: Context, paquete: String): String = try {
        val pm = contexto.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(paquete, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        paquete
    }

    // --- Aviso fijo y mosaico ---

    private fun crearCanal(contexto: Context) {
        contexto.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL, "#ModoDiablo", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Aviso fijo mientras el #ModoDiablo está encendido"
                setShowBadge(false)
            },
        )
    }

    @SuppressLint("MissingPermission")
    private fun mostrarAviso(contexto: Context) {
        val e = _estado.value
        val abrir = PendingIntent.getActivity(
            contexto,
            ID_AVISO,
            Intent(contexto, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_ABRIR, DESTINO)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val apagar = PendingIntent.getBroadcast(
            contexto,
            ID_AVISO,
            Intent(contexto, ReceptorDiablo::class.java).setAction(ACCION_APAGAR),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(contexto, CANAL)
            .setSmallIcon(R.drawable.ic_diablo)
            .setContentTitle("#ModoDiablo · ${e.nombreJuego ?: "activo"}")
            .setContentText("${e.frenadas} apps frenadas. WhatsApp, llamadas y SMS siguen llegando.")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(abrir)
            .addAction(0, "Apagar", apagar)
            .build()
        try {
            NotificationManagerCompat.from(contexto).notify(ID_AVISO, n)
        } catch (_: SecurityException) {
        }
    }

    private fun refrescarMosaico(contexto: Context) {
        try {
            TileService.requestListeningState(contexto, ComponentName(contexto, MosaicoDiablo::class.java))
        } catch (_: Exception) {
        }
    }
}

/** Botón «Apagar» del aviso fijo. */
class ReceptorDiablo : BroadcastReceiver() {
    override fun onReceive(contexto: Context, intent: Intent) {
        if (intent.action == ModoDiablo.ACCION_APAGAR) ModoDiablo.apagarEnSegundoPlano(contexto)
    }
}
