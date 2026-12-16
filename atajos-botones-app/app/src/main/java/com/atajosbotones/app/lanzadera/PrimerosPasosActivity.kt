package com.atajosbotones.app.lanzadera

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.atajosbotones.app.R

/**
 * «Primeros pasos»: la guía para quien estrena Catapult en otro móvil (`INSTALAR-EN-OTRO-MOVIL.md`, pero
 * dentro de la app). Cada paso dice si ya está hecho (✔) y lleva al sitio donde se hace: Catapult como
 * pantalla de inicio, Shizuku, los permisos (con Shizuku, todos de una vez) y restaurar una copia de la
 * pantalla de inicio. Se abre sola la primera vez si falta algo importante ([abrirSiHaceFalta]) y siempre
 * desde Ajustes de la pantalla de inicio.
 */
class PrimerosPasosActivity : Pantalla() {

    override val titulo = "Primeros pasos"

    override fun construir() {
        nota(
            "Catapult necesita unos permisos que Android obliga a dar en cada móvil. Con Shizuku se los da ella " +
                "sola: sigue los pasos en orden. Lo que ya está hecho sale con ✔.",
        )

        // 1. Pantalla de inicio
        val inicio = Guardian.esInicio(this)
        seccion("1 · Pantalla de inicio")
        fila(
            "Catapult como pantalla de inicio",
            if (inicio) "✔ Hecho" else "Toca y elige Catapult",
            R.drawable.ic_inicio,
        ) { if (!inicio) elegirInicio() }

        // 2. Shizuku
        val estado = Consola.estado(this)
        seccion("2 · Shizuku")
        fila(
            "Shizuku",
            when (estado) {
                Consola.Estado.LISTO -> "✔ Conectado"
                Consola.Estado.SIN_PERMISO -> "Toca y pulsa «Permitir» para que Catapult lo use"
                Consola.Estado.PARADO -> "Instalado pero parado: toca para abrirlo y ponerlo en marcha (ver abajo)"
                Consola.Estado.NO_INSTALADO -> "Toca para instalarlo (gratis, Play Store)"
            },
            R.drawable.ic_escudo,
        ) {
            when (estado) {
                Consola.Estado.SIN_PERMISO -> Consola.pedirPermiso { si ->
                    runOnUiThread {
                        if (si) Guardian.revisar(this) { runOnUiThread { pintar() } }
                        pintar()
                    }
                }
                Consola.Estado.LISTO -> Unit
                else -> Consola.abrirShizuku(this)
            }
        }
        if (estado != Consola.Estado.LISTO) {
            fila(
                "Opciones de desarrollador",
                "Para arrancar Shizuku sin ordenador hace falta «Depuración inalámbrica». Si no salen, actívalas " +
                    "tocando 7 veces «Versión de HyperOS» (o «Número de compilación») en Ajustes › Mi dispositivo.",
                R.drawable.ic_info,
            ) { abrir(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS), Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)) }
            nota(
                "En Shizuku: «Iniciar mediante depuración inalámbrica» › «Emparejamiento» y escribe el código que da " +
                    "Ajustes › Opciones de desarrollador › Depuración inalámbrica › «Vincular con código». Luego " +
                    "«Iniciar». Tras cada reinicio del móvil hay que volver a «Iniciar» (con wifi).",
            )
        }

        // 3. Permisos
        val permisos = Guardian.resumen(this)
        val faltan = permisos.count { !it.second }
        seccion("3 · Permisos")
        if (estado == Consola.Estado.LISTO) {
            fila(
                if (faltan == 0) "Todo concedido" else "Darlos todos ahora",
                if (faltan == 0) "✔ Catapult los revisa cada 15 minutos y repone los que el sistema quite" else
                    "Faltan $faltan: Catapult se los da con Shizuku",
                R.drawable.ic_hecho,
            ) {
                Guardian.revisar(this) { n ->
                    runOnUiThread {
                        if (n > 0) Toast.makeText(this, "Hecho", Toast.LENGTH_SHORT).show()
                        pintar()
                    }
                }
            }
        }
        permisos.forEach { (nombre, ok) ->
            fila(nombre, if (ok) "✔" else if (estado == Consola.Estado.LISTO) "Falta" else "Falta: toca para darlo a mano") {
                if (!ok) darAMano(nombre)
            }
        }

        // 4. Copia
        seccion("4 · Tu pantalla de inicio (opcional)")
        fila(
            "Restaurar una copia",
            "Si te han pasado una copia (.json) de otra pantalla de inicio de Catapult: páginas, carpetas, dock, " +
                "centro de control y ajustes. Las apps que no tengas y los widgets no pasan.",
            R.drawable.ic_restaurar,
        ) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(
                    Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"),
                    RESTAURAR,
                )
            } catch (_: Exception) {
                Toast.makeText(this, "No hay ninguna app para elegir archivos", Toast.LENGTH_LONG).show()
            }
        }

        // 5. Listo
        seccion("5 · Y ya")
        fila(
            "Más ajustes",
            "Paneles de Catapult en todas las apps, apagar la isla de HyperOS, gestos, iconos, widgets de Tesela…",
            R.drawable.ic_info,
        ) { startActivity(Intent(this, PreferenciasActivity::class.java)) }
        fila("Listo", "Esta guía sigue en Ajustes de la pantalla de inicio › «Primeros pasos»", R.drawable.ic_hecho) {
            marcarVista(this)
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        marcarVista(this)
    }

    private fun elegirInicio() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), INICIO)
                return
            } catch (_: Exception) {
            }
        }
        abrir(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    /** Sin Shizuku: lleva a la pantalla del sistema donde se da cada permiso. */
    private fun darAMano(nombre: String) {
        val paquete = Uri.parse("package:$packageName")
        val detalles = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paquete)
        when {
            nombre.startsWith("Accesibilidad") -> abrir(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            nombre.startsWith("Acceso a las notificaciones") -> abrir(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            nombre.startsWith("Acceso a «No molestar»") -> abrir(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
            nombre.startsWith("Modificar ajustes") -> abrir(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, paquete), detalles)
            nombre.startsWith("Archivos") -> abrir(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, paquete), detalles)
            nombre.startsWith("Sin restricciones") -> abrir(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), detalles)
            nombre.startsWith("Pantalla de inicio") -> elegirInicio()
            nombre.startsWith("Ajustes protegidos") -> AlertDialog.Builder(this)
                .setTitle("Ajustes protegidos")
                .setMessage("Este solo se puede dar con Shizuku (paso 2) o desde un ordenador por ADB.")
                .setPositiveButton("Vale", null)
                .show()
            else -> abrir(detalles)
        }
    }

    private fun abrir(vararg intents: Intent) {
        for (i in intents) {
            try {
                startActivity(i)
                return
            } catch (_: Exception) {
            }
        }
        Toast.makeText(this, "No se ha podido abrir", Toast.LENGTH_SHORT).show()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != RESTAURAR || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        AlertDialog.Builder(this)
            .setTitle("Restaurar copia")
            .setMessage("La pantalla de inicio actual (páginas, carpetas, centro de control y ajustes) se sustituirá por la de la copia.")
            .setPositiveButton("Restaurar") { _, _ ->
                try {
                    val texto = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                        ?: return@setPositiveButton
                    val perdidos = Copia.importar(this, texto)
                    Toast.makeText(
                        this,
                        if (perdidos == 0) "Copia restaurada" else "Copia restaurada ($perdidos widgets no existen en este móvil)",
                        Toast.LENGTH_LONG,
                    ).show()
                    pintar()
                } catch (e: Exception) {
                    Toast.makeText(this, "No se ha podido restaurar: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    companion object {
        private const val RESTAURAR = 51
        private const val INICIO = 52
        private const val VISTA = "primeros_pasos_vista"

        private fun marcarVista(c: Context) = Ajustes.sp(c).edit().putBoolean(VISTA, true).apply()

        /** La primera vez que se ve la pantalla de inicio, si falta lo importante (Shizuku o la accesibilidad). */
        fun abrirSiHaceFalta(c: Context) {
            if (Ajustes.sp(c).getBoolean(VISTA, false)) return
            val falta = Consola.estado(c) != Consola.Estado.LISTO || !Guardian.accesibilidadActiva(c)
            if (!falta) {
                marcarVista(c)
                return
            }
            marcarVista(c)
            c.startActivity(Intent(c, PrimerosPasosActivity::class.java))
        }
    }
}
