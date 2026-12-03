package com.atajosbotones.app.logica

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.atajosbotones.app.R
import com.atajosbotones.app.datos.Rutina
import com.atajosbotones.app.servicio.ReceptorVigilante
import com.atajosbotones.app.servicio.ServicioAtajos
import com.atajosbotones.app.ui.EjecutarActivity
import com.atajosbotones.app.ui.MainActivity
import com.atajosbotones.app.ui.PreguntaActivity
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Notificaciones de las rutinas: avisos, preguntas («Elegir de un menú») y «Preguntar antes de ejecutar». */
object Avisos {
    private const val CANAL_PREGUNTAS = "preguntas"
    private const val CANAL_AVISOS = "avisos"
    private const val CANAL_RUTINAS = "rutinas"
    /** Canal de la notificación fija. «servicio» era el antiguo, de importancia mínima (HyperOS lo escondía). */
    private const val CANAL_SERVICIO = "servicio_fijo"
    private const val CANAL_SERVICIO_ANTIGUO = "servicio"
    private const val ESPERA_RESPUESTA_MS = 10 * 60 * 1000L

    private val siguienteId = AtomicInteger(1_000)
    private val pendientes = ConcurrentHashMap<Int, CompletableDeferred<Int?>>()

    fun crearCanales(contexto: Context) {
        val nm = contexto.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CANAL_SERVICIO_ANTIGUO) != null) nm.deleteNotificationChannel(CANAL_SERVICIO_ANTIGUO)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CANAL_PREGUNTAS, "Preguntas de las rutinas", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(CANAL_AVISOS, "Avisos de tus rutinas", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CANAL_RUTINAS, "Rutinas ejecutadas", NotificationManager.IMPORTANCE_LOW),
                // Importancia baja: silenciosa y sin sonido, pero visible (la mínima HyperOS la oculta).
                NotificationChannel(CANAL_SERVICIO, "Catapult activo", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Notificación fija que evita que el sistema cierre la app y pare la accesibilidad"
                    setShowBadge(false)
                },
            ),
        )
    }

    @SuppressLint("MissingPermission")
    private fun mostrar(contexto: Context, id: Int, builder: NotificationCompat.Builder) {
        if (!Permisos.notificaciones(contexto)) return
        try {
            NotificationManagerCompat.from(contexto).notify(id, builder.build())
        } catch (_: SecurityException) {
        }
    }

    @SuppressLint("MissingPermission")
    private fun publicar(contexto: Context, id: Int, n: android.app.Notification) {
        if (!Permisos.notificaciones(contexto)) return
        try {
            NotificationManagerCompat.from(contexto).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancelar(contexto: Context, id: Int) = NotificationManagerCompat.from(contexto).cancel(id)

    private fun base(contexto: Context, canal: String) =
        NotificationCompat.Builder(contexto, canal)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setAutoCancel(true)

    private fun abrirApp(contexto: Context, codigo: Int) = PendingIntent.getActivity(
        contexto,
        codigo,
        Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Paso «Mostrar aviso»: al tocarlo abre el enlace (por ejemplo, el panel del Wi-Fi). */
    fun notificar(contexto: Context, titulo: String, texto: String, enlace: String?) {
        val id = siguienteId.incrementAndGet()
        val alTocar = enlace?.let {
            try {
                PendingIntent.getActivity(
                    contexto,
                    id,
                    Enlaces.intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            } catch (_: Exception) {
                null
            }
        } ?: abrirApp(contexto, id)
        mostrar(
            contexto,
            id,
            base(contexto, CANAL_AVISOS)
                .setContentTitle(titulo)
                .setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
                .setContentIntent(alTocar),
        )
    }

    /**
     * Pregunta con opciones (Sí/No o un menú) y espera la respuesta hasta 10 minutos.
     * Si el móvil está en uso, abre directamente la pantalla de la pregunta; además deja una
     * notificación con las tres primeras opciones como botones.
     * Devuelve el índice elegido o null si no se responde.
     */
    suspend fun preguntar(contexto: Context, pregunta: String, opciones: List<String>): Int? {
        if (opciones.isEmpty()) return null
        val token = siguienteId.incrementAndGet()
        val respuesta = CompletableDeferred<Int?>()
        pendientes[token] = respuesta
        try {
            val pantalla = PreguntaActivity.intent(contexto, token, pregunta, opciones, -1)
            if (enUso(contexto) && ServicioAtajos.instancia != null) {
                try {
                    contexto.startActivity(pantalla)
                } catch (_: Exception) {
                }
            }
            val builder = base(contexto, CANAL_PREGUNTAS)
                .setContentTitle(pregunta)
                .setContentText(opciones.joinToString(" · "))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setContentIntent(
                    PendingIntent.getActivity(
                        contexto,
                        token,
                        pantalla,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            opciones.take(3).forEachIndexed { i, opcion ->
                builder.addAction(
                    0,
                    opcion,
                    PendingIntent.getActivity(
                        contexto,
                        token * 10 + i + 1,
                        PreguntaActivity.intent(contexto, token, pregunta, opciones, i),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
            }
            mostrar(contexto, token, builder)
            return withTimeoutOrNull(ESPERA_RESPUESTA_MS) { respuesta.await() }
        } finally {
            pendientes.remove(token)
            cancelar(contexto, token)
        }
    }

    /** Devuelve false si la pregunta ya no estaba esperando (caducada). */
    fun responder(token: Int, indice: Int?): Boolean = pendientes[token]?.complete(indice) ?: false

    fun estaPendiente(token: Int) = pendientes.containsKey(token)

    private fun idRutina(rutinaId: Long) = 500_000 + (rutinaId % 400_000).toInt()

    /** «Preguntar antes de ejecutar»: aviso con el botón «Ejecutar». */
    fun preguntarRutina(contexto: Context, r: Rutina) {
        val id = idRutina(r.id)
        val ejecutar = PendingIntent.getActivity(
            contexto,
            id,
            EjecutarActivity.intentRutina(contexto, r.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        mostrar(
            contexto,
            id,
            base(contexto, CANAL_PREGUNTAS)
                .setContentTitle("¿Ejecutar «${r.nombre}»?")
                .setContentText(r.disparador?.descripcion ?: "Rutina")
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(ejecutar)
                .addAction(0, "Ejecutar", ejecutar),
        )
    }

    fun quitarPreguntaRutina(contexto: Context, rutinaId: Long) = cancelar(contexto, idRutina(rutinaId))

    /** «Avisar al ejecutar»: aviso discreto que desaparece solo. */
    fun rutinaEjecutada(contexto: Context, r: Rutina) {
        val id = idRutina(r.id) + 1
        mostrar(
            contexto,
            id,
            base(contexto, CANAL_RUTINAS)
                .setContentTitle("Se ha ejecutado «${r.nombre}»")
                .setContentText(r.disparador?.descripcion ?: "")
                .setTimeoutAfter(15_000)
                .setContentIntent(abrirApp(contexto, id)),
        )
    }

    // ---------------------------------------------------------------------------------------
    // Estado del servicio de accesibilidad
    // ---------------------------------------------------------------------------------------

    const val ID_SERVICIO_ACTIVO = 900_001
    private const val ID_SERVICIO_DETENIDO = 900_002

    /**
     * Notificación fija mientras el servicio está en primer plano (evita que HyperOS lo cierre).
     * Si se quita deslizándola, [ReceptorVigilante] la vuelve a poner al momento; y el vigilante la
     * repone cada 10 minutos si el sistema la ha retirado.
     */
    fun notificacionServicio(contexto: Context): android.app.Notification =
        NotificationCompat.Builder(contexto, CANAL_SERVICIO)
            .setSmallIcon(R.drawable.ic_catapulta)
            .setContentTitle("Catapult está activo")
            .setContentText("Vigilando los botones, el Buscador y tus rutinas.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setContentIntent(abrirApp(contexto, ID_SERVICIO_ACTIVO))
            .setDeleteIntent(
                PendingIntent.getBroadcast(
                    contexto,
                    ID_SERVICIO_ACTIVO,
                    Intent(contexto, ReceptorVigilante::class.java).setAction(ReceptorVigilante.ACCION_NOTIFICACION_BORRADA),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
            .build()

    /** Vuelve a publicar la notificación fija (si sigue puesta, solo se actualiza sin molestar). */
    fun reponerNotificacionServicio(contexto: Context) =
        publicar(contexto, ID_SERVICIO_ACTIVO, notificacionServicio(contexto))

    /** El sistema ha parado el servicio: un toque lleva a Accesibilidad para volver a activarlo. */
    fun servicioDetenido(contexto: Context) {
        val intent = Permisos.intentsAccesibilidad(contexto).first().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        mostrar(
            contexto,
            ID_SERVICIO_DETENIDO,
            base(contexto, CANAL_PREGUNTAS)
                .setContentTitle("Catapult ha dejado de funcionar")
                .setContentText("El sistema ha parado su servicio de accesibilidad. Toca para volver a activarlo.")
                .setStyle(
                    NotificationCompat.BigTextStyle().bigText(
                        "El sistema ha parado su servicio de accesibilidad. Toca aquí, desactívalo y vuelve a " +
                            "activarlo. Para que no se repita, revisa en Catapult › Permisos los ajustes de Xiaomi.",
                    ),
                )
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOnlyAlertOnce(true)
                .addAction(
                    0,
                    "No avisar más",
                    PendingIntent.getBroadcast(
                        contexto,
                        ID_SERVICIO_DETENIDO + 1,
                        Intent(contexto, ReceptorVigilante::class.java).setAction(ReceptorVigilante.ACCION_NO_AVISAR),
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                )
                .setContentIntent(
                    PendingIntent.getActivity(
                        contexto,
                        ID_SERVICIO_DETENIDO,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                ),
        )
    }

    fun quitarServicioDetenido(contexto: Context) = cancelar(contexto, ID_SERVICIO_DETENIDO)

    private fun enUso(contexto: Context): Boolean =
        contexto.getSystemService(PowerManager::class.java).isInteractive &&
            !contexto.getSystemService(KeyguardManager::class.java).isKeyguardLocked
}

/** Convierte el texto de un enlace o deep link en un Intent. */
object Enlaces {
    fun intent(texto: String): Intent {
        val t = texto.trim()
        return if (t.startsWith("intent:") || t.startsWith("#Intent")) {
            Intent.parseUri(t, Intent.URI_INTENT_SCHEME)
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(t))
        }
    }

    /** Pantallas del sistema útiles para los avisos (las apps ya no pueden cambiar el Wi-Fi solas). */
    val paneles: List<Pair<String, String>> = listOf(
        "Panel de Wi-Fi" to "intent:#Intent;action=android.settings.panel.action.WIFI;end",
        "Panel de Internet" to "intent:#Intent;action=android.settings.panel.action.INTERNET_CONNECTIVITY;end",
        "Ajustes de Bluetooth" to "intent:#Intent;action=android.settings.BLUETOOTH_SETTINGS;end",
        "Panel de NFC" to "intent:#Intent;action=android.settings.panel.action.NFC;end",
        "Panel de volumen" to "intent:#Intent;action=android.settings.panel.action.VOLUME;end",
        "Ajustes de ubicación" to "intent:#Intent;action=android.settings.LOCATION_SOURCE_SETTINGS;end",
    )
}
