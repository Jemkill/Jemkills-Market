package com.atajosbotones.app.buscador

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build

/**
 * «Qué gasta la batería»: lo que cada app ha gastado desde la última carga (`dumpsys batterystats`) y cuántas
 * veces ha despertado el móvil (`dumpsys alarm`), con Shizuku. Se mide solo cuando se pide; nada por detrás.
 * El formato de estos `dumpsys` cambia entre versiones: lo que no se entienda, simplemente no sale.
 */
object Bateria {

    class App(val paquete: String, val mah: Double, var despertares: Int = 0)

    class Informe(
        val nivel: Int,
        val cargando: Boolean,
        val capacidad: Int?,
        val gastado: Double?,
        val ciclos: Int?,
        val salud: Int?,
        val apps: List<App>,
        val conShizuku: Boolean,
    )

    /** Bloquea: llamar fuera del hilo principal. */
    fun informe(c: Context): Informe {
        val pegajoso = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val nivel = pegajoso?.let {
            val n = it.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val e = it.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
            if (n >= 0 && e > 0) n * 100 / e else -1
        } ?: -1
        val estado = pegajoso?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val cargando = estado == BatteryManager.BATTERY_STATUS_CHARGING || estado == BatteryManager.BATTERY_STATUS_FULL
        var ciclos: Int? = if (Build.VERSION.SDK_INT >= 34) {
            pegajoso?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
        } else {
            null
        }

        if (!EnlacesBuscador.conShizuku()) return Informe(nivel, cargando, null, null, ciclos, null, emptyList(), false)

        // Ciclos y salud desde el kernel (si el fabricante los deja leer).
        var salud: Int? = null
        EnlacesBuscador.ejecutar(
            "cd /sys/class/power_supply/battery 2>/dev/null && echo C=\$(cat cycle_count) F=\$(cat charge_full) D=\$(cat charge_full_design)",
        )?.let { s ->
            fun valor(k: String) = Regex("$k=(\\d+)").find(s)?.groupValues?.get(1)?.toLongOrNull()
            if (ciclos == null) ciclos = valor("C")?.toInt()
            val f = valor("F")
            val d = valor("D")
            if (f != null && d != null && d > 0) salud = (f * 100 / d).toInt().coerceIn(1, 120)
        }

        val pm = c.packageManager
        val porPaquete = HashMap<String, App>()
        var capacidad: Int? = null
        var gastado: Double? = null
        EnlacesBuscador.ejecutar("dumpsys batterystats 2>/dev/null | grep -A 600 'Estimated power use'")?.let { s ->
            val ini = s.indexOf("Estimated power use")
            if (ini >= 0) {
                val bloque = s.substring(ini, minOf(s.length, ini + 60_000))
                Regex("Capacity: (\\d+)").find(bloque)?.let { capacidad = it.groupValues[1].toIntOrNull() }
                Regex("Computed drain: ([\\d.]+)").find(bloque)?.let { gastado = it.groupValues[1].toDoubleOrNull() }
                for (m in Regex("(?m)^\\s*UID (u\\d+a\\d+|\\d+): ([\\d.]+)").findAll(bloque)) {
                    val uid = uid(m.groupValues[1]) ?: continue
                    if (uid < 10_000) continue // sistema
                    val mah = m.groupValues[2].toDoubleOrNull() ?: continue
                    val paquete = pm.getPackagesForUid(uid)?.firstOrNull() ?: continue
                    porPaquete[paquete] = App(paquete, (porPaquete[paquete]?.mah ?: 0.0) + mah)
                }
            }
        }
        EnlacesBuscador.ejecutar("dumpsys alarm 2>/dev/null | grep -A 150 'Top Alarms:'")?.let { s ->
            val ini = s.indexOf("Top Alarms:")
            if (ini >= 0) {
                val bloque = s.substring(ini, minOf(s.length, ini + 20_000))
                for (m in Regex("(\\d+) wakeups?, \\d+ alarms?: ([^:\\s]+):([\\w.]+)").findAll(bloque)) {
                    val n = m.groupValues[1].toIntOrNull() ?: continue
                    // «1000:android» y demás UID del sistema fuera: no se pueden frenar.
                    if ((uid(m.groupValues[2]) ?: continue) < 10_000) continue
                    val p = m.groupValues[3]
                    porPaquete.getOrPut(p) { App(p, 0.0) }.despertares += n
                }
            }
        }
        val apps = porPaquete.values
            .filter { it.paquete != c.packageName && (it.mah >= 0.5 || it.despertares > 0) }
            // Solo apps con icono en la lista de apps: fuera «UI del sistema», los servicios de Google y demás
            // procesos que no conviene detener ni congelar.
            .filter { pm.getLaunchIntentForPackage(it.paquete) != null }
            .sortedWith(compareByDescending<App> { it.mah }.thenByDescending { it.despertares })
        return Informe(nivel, cargando, capacidad, gastado, ciclos, salud, apps, true)
    }

    /** «u0a123» → 10123; «1000» → 1000. */
    private fun uid(s: String): Int? {
        val m = Regex("u(\\d+)a(\\d+)").matchEntire(s) ?: return s.toIntOrNull()
        return m.groupValues[1].toInt() * 100_000 + 10_000 + m.groupValues[2].toInt()
    }
}
