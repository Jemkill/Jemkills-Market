package com.catapult.lanzadera

import android.app.AlertDialog
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.AjustesActivity

/** Ajustes de Lanzadera. También es el icono que sale en el launcher anterior para empezar. */
class PreferenciasActivity : Pantalla() {

    override val titulo = "Lanzadera"

    private fun esPredeterminado(): Boolean = try {
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } catch (_: Exception) {
        false
    }

    override fun construir() {
        val predeterminado = esPredeterminado()
        seccion(null)
        fila(
            "Pantalla de inicio",
            if (predeterminado) "Lanzadera es tu pantalla de inicio" else "Toca para usar Lanzadera como pantalla de inicio",
            R.drawable.ic_inicio,
        ) { elegirInicio(predeterminado) }
        fila("Fondo de pantalla", "Los colores de Lanzadera salen del fondo (Android 12+)", R.drawable.ic_pincel) {
            try {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo de pantalla"))
            } catch (_: Exception) {
            }
        }

        seccion("Pantalla de inicio")
        elegir("Columnas", listOf("4", "5"), listOf(4, 5), Ajustes.COLUMNAS)
        elegir("Filas", listOf("4", "5", "6"), listOf(4, 5, 6), Ajustes.FILAS)
        interruptor("Nombres de las apps", "Debajo de los iconos de la pantalla de inicio", Ajustes.NOMBRES_INICIO)
        elegir(
            "Al deslizar hacia abajo",
            listOf("Centro de control", "Buscador", "Notificaciones del sistema"),
            listOf(0, 1, 2),
            Ajustes.DESLIZAR_ABAJO,
        )
        interruptor("Próxima alarma", "En «De un vistazo», si suena en menos de 12 horas", Ajustes.VISTAZO_ALARMA)
        interruptor("Carga de la batería", "En «De un vistazo», mientras se carga", Ajustes.VISTAZO_CARGA)

        seccion("Iconos")
        val paquetes = PaqueteIconos.instalados(this)
        val elegido = Ajustes.s(this, Ajustes.PAQUETE_ICONOS)
        val nombreElegido = paquetes.firstOrNull { it.first == elegido }?.second ?: "Ninguno (iconos de Pixel)"
        fila("Paquete de iconos", nombreElegido, R.drawable.ic_pincel) { elegirPaquete(paquetes) }
        if (Build.VERSION.SDK_INT >= 33) {
            interruptor(
                "Iconos temáticos",
                "Iconos del color del fondo, en las apps que lo permiten (sin paquete de iconos)",
                Ajustes.TEMATICOS,
            ) { Iconos.olvidarTodo() }
        }
        val propios = Ajustes.sp(this).all.keys.count { it.startsWith(Ajustes.ICONO) }
        if (propios > 0) {
            fila("Restablecer iconos cambiados", "$propios app(s) con icono elegido a mano") {
                val e = Ajustes.sp(this).edit()
                Ajustes.sp(this).all.keys.filter { it.startsWith(Ajustes.ICONO) }.forEach { e.remove(it) }
                e.apply()
                Ajustes.cambios++
                Iconos.olvidarTodo()
                pintar()
            }
        }
        nota("Para cambiar el icono de una sola app, mantenla pulsada › «Cambiar icono».")

        seccion("Cajón de apps")
        interruptor("Apps más usadas", "Una fila arriba del cajón", Ajustes.SUGERENCIAS)
        val ocultas = Ajustes.ocultas(this).size
        fila("Apps ocultas", if (ocultas == 0) "Ninguna" else "$ocultas", R.drawable.ic_ocultar) {
            startActivity(Intent(this, OcultasActivity::class.java))
        }

        seccion("Centro de control")
        fila("Mosaicos", "Elige cuáles salen y en qué orden", R.drawable.ic_editar) {
            startActivity(Intent(this, EditarCentroActivity::class.java))
        }
        val escribir = Settings.System.canWrite(this)
        fila(
            "Brillo y girar pantalla",
            if (escribir) "✔ Permitido" else "Toca para permitir «Modificar ajustes del sistema»",
            R.drawable.ic_brillo,
        ) { abrir(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, android.net.Uri.parse("package:$packageName"))) }
        val zen = getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true
        fila(
            "No molestar y silencio",
            if (zen) "✔ Permitido" else "Toca para permitir el acceso a «No molestar»",
            R.drawable.ic_no_molestar,
        ) { abrir(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
        nota(
            "Android no deja a las apps encender el wifi, el Bluetooth ni los datos: esos mosaicos abren su panel del " +
                "sistema. Mantén pulsado un mosaico para ir a sus ajustes.",
        )

        seccion("Buscador")
        fila("Ajustes del buscador", "El Buscador de Catapult: qué busca y su aspecto", R.drawable.ic_buscar) {
            startActivity(Intent(this, AjustesActivity::class.java))
        }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            ""
        }
        nota("Lanzadera $version · hecha para ir fluida en móviles con poca RAM")
    }

    private fun elegirPaquete(paquetes: List<Pair<String, String>>) {
        if (paquetes.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Paquete de iconos")
                .setMessage(
                    "No tienes ningún paquete de iconos instalado. Sirven los de Play Store compatibles con " +
                        "Nova, Lawnchair o ADW (casi todos).",
                )
                .setPositiveButton("Buscar en Play Store") { _, _ ->
                    abrir(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://search?q=icon pack")))
                }
                .setNegativeButton("Cerrar", null)
                .show()
            return
        }
        val nombres = listOf("Ninguno (iconos de Pixel)") + paquetes.map { it.second }
        val actual = paquetes.indexOfFirst { it.first == Ajustes.s(this, Ajustes.PAQUETE_ICONOS) } + 1
        AlertDialog.Builder(this)
            .setTitle("Paquete de iconos")
            .setSingleChoiceItems(nombres.toTypedArray(), actual) { d, i ->
                Ajustes.poner(this, Ajustes.PAQUETE_ICONOS, if (i == 0) "" else paquetes[i - 1].first)
                Iconos.olvidarTodo()
                d.dismiss()
                pintar()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Si aún no es la pantalla de inicio, pide al sistema que lo sea (su propio diálogo); si no, sus ajustes. */
    @Suppress("DEPRECATION")
    private fun elegirInicio(yaLoEs: Boolean) {
        if (!yaLoEs) {
            try {
                val rm = getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
                    return
                }
            } catch (_: Exception) {
            }
        }
        abrir(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun abrir(i: Intent) {
        try {
            startActivity(i)
        } catch (_: Exception) {
            Toast.makeText(this, "No se puede abrir en este móvil", Toast.LENGTH_SHORT).show()
        }
    }
}
