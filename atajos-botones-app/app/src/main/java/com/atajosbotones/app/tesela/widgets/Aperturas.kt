package com.atajosbotones.app.tesela.widgets

import android.app.PendingIntent
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.atajosbotones.app.tesela.datos.Actividad
import com.atajosbotones.app.tesela.ui.MainActivity

/** Qué app se abre al tocar cada zona de un widget. */
object Aperturas {
    private val APPS_CALENDARIO = listOf("com.google.android.calendar")

    private val APPS_RELOJ = listOf(
        "com.android.deskclock", // Xiaomi / HyperOS y AOSP
        "com.google.android.deskclock",
        "com.sec.android.app.clockpackage",
    )

    private const val APP_GOOGLE = "com.google.android.googlequicksearchbox"

    private val APPS_TIEMPO = listOf(
        "com.google.android.apps.weather", // Pixel
        "com.miui.weather2", // Xiaomi / HyperOS
        "com.sec.android.daemonapp", // Samsung
        "com.huawei.android.totemweather",
        "com.oneplus.weather",
        "net.oneplus.weather",
        "com.coloros.weather2",
        "com.motorola.timeweatherwidget",
    )

    fun calendario(contexto: Context): Intent {
        lanzador(contexto, APPS_CALENDARIO)?.let { return it }
        val ver = Intent(
            Intent.ACTION_VIEW,
            CalendarContract.CONTENT_URI.buildUpon()
                .appendPath("time")
                .appendPath(System.currentTimeMillis().toString())
                .build(),
        )
        if (seResuelve(contexto, ver)) return ver
        return Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)
    }

    /** Google Fit; si no está, los ajustes de los widgets. */
    fun fit(contexto: Context): Intent =
        lanzador(contexto, listOf(Actividad.FIT)) ?: app(contexto, MainActivity.SECCION_AJUSTES)

    fun reloj(contexto: Context): Intent {
        val alarmas = Intent(AlarmClock.ACTION_SHOW_ALARMS)
        if (seResuelve(contexto, alarmas)) return alarmas
        return lanzador(contexto, APPS_RELOJ) ?: alarmas
    }

    /**
     * El tiempo de Google, como el widget nativo de Android: la app de Google abre su ficha del tiempo
     * a pantalla completa. Si no está, la app del tiempo del fabricante, y si no, una búsqueda web.
     */
    fun tiempo(contexto: Context): Intent {
        val google = Intent(Intent.ACTION_WEB_SEARCH)
            .setPackage(APP_GOOGLE)
            .putExtra(SearchManager.QUERY, "tiempo")
        if (seResuelve(contexto, google)) return google
        lanzador(contexto, APPS_TIEMPO)?.let { return it }
        val busqueda = Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, "tiempo")
        if (seResuelve(contexto, busqueda)) return busqueda
        return app(contexto, MainActivity.SECCION_TIEMPO)
    }

    fun app(contexto: Context, seccion: String? = null): Intent =
        Intent(contexto, MainActivity::class.java).apply {
            if (seccion != null) putExtra(MainActivity.EXTRA_SECCION, seccion)
        }

    fun pendiente(contexto: Context, codigo: Int, intent: Intent): PendingIntent = PendingIntent.getActivity(
        contexto,
        codigo,
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun lanzador(contexto: Context, paquetes: List<String>): Intent? =
        paquetes.firstNotNullOfOrNull { contexto.packageManager.getLaunchIntentForPackage(it) }

    private fun seResuelve(contexto: Context, intent: Intent): Boolean =
        intent.resolveActivity(contexto.packageManager) != null
}
