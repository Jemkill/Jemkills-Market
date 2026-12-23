package com.atajosbotones.app.lanzadera

import android.app.AlertDialog
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.Intent
import com.atajosbotones.app.logica.Funciones
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import com.atajosbotones.app.R
import com.atajosbotones.app.buscador.AjustesActivity

/** Ajustes de Lanzadera. También es el icono que sale en el launcher anterior para empezar. */
class PreferenciasActivity : Pantalla() {

    private companion object {
        val TAMANOS = listOf(70, 80, 90, 100, 110, 120, 130)
        const val GUARDAR = 31
        const val RESTAURAR = 32
        const val PAQUETE = 33
    }

    override val titulo = "Pantalla de inicio"

    private fun esPredeterminado(): Boolean = try {
        getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_HOME) == true
    } catch (_: Exception) {
        false
    }

    override fun construir() {
        val predeterminado = esPredeterminado()
        seccion(null)
        fila(
            "Catapult",
            "Atajos, rutinas, iconos, Shh, Escudo y el resto de sus ajustes (también está en el cajón de apps)",
            R.drawable.ic_catapulta,
        ) { startActivity(Intent(this, com.atajosbotones.app.ui.MainActivity::class.java)) }
        fila(
            "Primeros pasos",
            "La guía para dejar Catapult lista en un móvil nuevo: Shizuku, permisos y copia",
            R.drawable.ic_info,
        ) { startActivity(Intent(this, PrimerosPasosActivity::class.java)) }
        fila(
            "Pantalla de inicio",
            if (predeterminado) "Catapult es tu pantalla de inicio" else "Toca para usar Catapult como pantalla de inicio",
            R.drawable.ic_inicio,
        ) { elegirInicio(predeterminado) }
        fila("Fondo de pantalla", "Los colores de Catapult salen del fondo (Android 12+)", R.drawable.ic_pincel) {
            try {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Fondo de pantalla"))
            } catch (_: Exception) {
            }
        }

        seccionShizuku()

        seccion("Pantalla de inicio")
        interruptor("De un vistazo", "La fecha (y la alarma o la carga) encima de las apps", Ajustes.VISTAZO)
        interruptor(
            "Bloquear la pantalla de inicio",
            "No se puede mover, añadir ni quitar nada sin querer. Las apps se abren igual",
            Ajustes.INICIO_BLOQUEADO,
        )
        elegir("Columnas", numeros(3..7), (3..7).toList(), Ajustes.COLUMNAS)
        elegir("Filas", numeros(3..8), (3..8).toList(), Ajustes.FILAS)
        elegir("Tamaño de los iconos", TAMANOS.map { "$it %" }, TAMANOS, Ajustes.ICONO_INICIO) { Iconos.revisarTamano(this) }
        interruptor("Nombres de las apps", "Debajo de los iconos de la pantalla de inicio", Ajustes.NOMBRES_INICIO)
        interruptor("Globos de notificaciones", "El número de notificaciones pendientes encima de cada icono", Ajustes.INSIGNIAS)
        val escondidas = Ajustes.notifOcultas(this)
        fila(
            "Notificaciones ocultas",
            if (escondidas.isEmpty()) "Ninguna. Para ocultar una, mantenla pulsada en el panel de notificaciones" else
                "${escondidas.size} oculta(s) en el panel: toca para volver a mostrarlas",
        ) { if (escondidas.isNotEmpty()) mostrarOcultas() }
        elegir("Iconos en el dock", numeros(3..7), (3..7).toList(), Ajustes.COLUMNAS_DOCK)
        elegir(
            "Al deslizar hacia abajo",
            listOf("Notificaciones (izquierda) y centro de control (derecha)", "Buscador", "Notificaciones del sistema"),
            listOf(0, 1, 2),
            Ajustes.DESLIZAR_ABAJO,
        )
        gesto("Doble toque", "En un hueco de la pantalla de inicio", Ajustes.GESTO_DOBLE)
        gesto("Dos dedos hacia abajo", null, Ajustes.GESTO_DOS_ABAJO)
        gesto("Dos dedos hacia arriba", null, Ajustes.GESTO_DOS_ARRIBA)
        interruptor(
            "Pantalla −1",
            "Deslizar a la derecha en la primera página: noticias, tarjetas, nota, tareas y widgets, como en HyperOS",
            Ajustes.MENOS_UNO,
        ) { Ajustes.cambios++ }
        interruptor(
            "Deslizar hacia arriba en el dock",
            "Sobre un icono del dock: sus atajos (o lo que elijas al mantenerlo pulsado). Fuera de los iconos, el cajón",
            Ajustes.DOCK_DESLIZAR,
        )
        interruptor(
            "Gesto del Buscador",
            "Deslizar hacia abajo por el centro de la pantalla abre el Buscador",
            Ajustes.GESTO_BUSCADOR,
        )
        elegir(
            "Barra de búsqueda de abajo",
            listOf("Google (como en HyperOS)", "Buscador", "Ninguna"),
            listOf(0, 1, 2),
            Ajustes.BARRA,
        )
        interruptor("Próxima alarma", "En «De un vistazo», si suena en menos de 12 horas", Ajustes.VISTAZO_ALARMA)
        interruptor("Carga de la batería", "En «De un vistazo», mientras se carga", Ajustes.VISTAZO_CARGA)
        interruptor(
            "El tiempo",
            if (Tiempo.puede(this)) "En «De un vistazo» (Open-Meteo, con la ubicación aproximada)"
            else "Necesita el permiso de ubicación: actívalo para pedirlo",
            Ajustes.VISTAZO_TIEMPO,
        ) { si ->
            if (si && !Tiempo.puede(this)) requestPermissions(arrayOf(android.Manifest.permission.ACCESS_COARSE_LOCATION), 7)
        }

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
        if (Build.VERSION.SDK_INT >= 31) {
            interruptor(
                "Icono de Catapult con Material You",
                "La catapulta con los colores de tu fondo de pantalla",
                Ajustes.CATAPULT_YOU,
            ) { Iconos.olvidarPaquete(packageName); Ajustes.cambios++ }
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

        if (Funciones.extras) {
            seccion("Widgets")
            fila(
                "Widgets de calendario y reloj",
                "Colores, tiempo, agenda y ubicación (también en el menú lateral › Widgets). Se añaden como " +
                    "cualquier widget (mantén pulsado un hueco › Widgets › Catapult).",
                R.drawable.ic_widgets,
            ) { startActivity(Intent(this, com.atajosbotones.app.tesela.ui.MainActivity::class.java)) }
        }

        seccion("Cajón de apps")
        elegir("Columnas", numeros(3..7), (3..7).toList(), Ajustes.COLUMNAS_CAJON)
        elegir("Tamaño de los iconos", TAMANOS.map { "$it %" }, TAMANOS, Ajustes.ICONO_CAJON) { Iconos.revisarTamano(this) }
        interruptor("Nombres de las apps", "Debajo de los iconos del cajón", Ajustes.NOMBRES_CAJON)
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
            if (Consola.listo(this)) {
                "Con Shizuku, wifi, datos, Bluetooth, modo avión, ubicación, ahorro y tema oscuro se encienden y apagan " +
                    "de verdad. Mantén pulsado un mosaico para ir a sus ajustes."
            } else {
                "Sin Shizuku, Android no deja a las apps encender el wifi, el Bluetooth ni los datos: esos mosaicos abren " +
                    "su panel del sistema. Mantén pulsado un mosaico para ir a sus ajustes."
            },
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
        nota("Catapult $version · hecha para ir fluida en móviles con poca RAM")
    }

    private fun numeros(r: IntRange) = r.map { it.toString() }

    // ------------------------------------------------------------------ Shizuku, permisos y HyperOS

    private fun seccionShizuku() {
        seccion("Shizuku y permisos")
        val estado = Consola.estado(this)
        val sub = when (estado) {
            Consola.Estado.LISTO -> "✔ Conectado: mosaicos de verdad, panel de HyperOS bloqueado y permisos automáticos"
            Consola.Estado.SIN_PERMISO -> "Toca para dejar que Catapult use Shizuku"
            Consola.Estado.PARADO -> "Shizuku está parado: toca para abrirlo y ponerlo en marcha"
            Consola.Estado.NO_INSTALADO -> "No está instalado: toca para instalarlo (gratis, Play Store)"
        }
        fila("Shizuku", sub, R.drawable.ic_escudo) {
            when (estado) {
                Consola.Estado.SIN_PERMISO -> Consola.pedirPermiso { si ->
                    if (si) Guardian.revisar(this) { pintar() }
                    pintar()
                }
                Consola.Estado.LISTO -> Toast.makeText(this, "Shizuku ya está conectado", Toast.LENGTH_SHORT).show()
                else -> Consola.abrirShizuku(this)
            }
        }
        val permisos = Guardian.resumen(this)
        val faltan = permisos.count { !it.second }
        fila(
            "Permisos",
            if (faltan == 0) "✔ Todos concedidos" else "Faltan $faltan de ${permisos.size}: toca para verlos",
            R.drawable.ic_info,
        ) { verPermisos() }
        interruptor(
            "Bloquear el panel de HyperOS",
            "En la pantalla de inicio, deslizar hacia abajo abre solo el de Catapult (con Shizuku)",
            Ajustes.BLOQUEAR_PANEL,
        ) { si -> if (!si) Bloqueo.quitar(this, forzar = true) }
        interruptor(
            "Apagar la isla de HyperOS",
            "Las apps no pueden mandar nada a la isla (con Shizuku). Lo que pone el propio sistema (música, " +
                "carga, llamadas) sigue saliendo: eso no se puede quitar sin root.",
            Ajustes.SIN_ISLA,
        ) { si ->
            if (!Consola.listo(this)) Toast.makeText(this, "Hace falta Shizuku", Toast.LENGTH_SHORT).show()
            Isla.aplicar(this, si)
        }
        interruptor(
            "Paneles de Catapult en todas las apps",
            "Deslizar hacia abajo desde el borde de arriba abre las notificaciones (izquierda) y el centro de " +
                "control (derecha) de Catapult en cualquier app, en vertical. Necesita la accesibilidad de Catapult.",
            Ajustes.PANELES_EN_APPS,
        ) { FranjaSuperior.actualizar() }
        interruptor(
            "Navegación por gestos de Catapult",
            "HyperOS no deja usar sus gestos con otra pantalla de inicio. Con esto: deslizar hacia arriba desde " +
                "abajo va al inicio, deslizar y mantener abre las recientes, y deslizar desde un borde hacia dentro " +
                "es atrás. Los botones de abajo siguen ahí. Necesita la accesibilidad de Catapult.",
            Ajustes.GESTOS_NAVEGACION,
        ) { GestosNavegacion.actualizar() }
        interruptor(
            "Recientes de Catapult",
            "Deslizar hacia arriba y mantener abre las apps recientes con el estilo de Catapult (Material You). " +
                "Necesita Shizuku; sin él, o apagado, salen las de HyperOS.",
            Ajustes.RECIENTES_CATAPULT,
        )
        interruptor(
            "Deslizar entre apps",
            "Como en el iPhone: deslizar de lado por el borde de abajo cambia de app. Hacia la derecha, la anterior; " +
                "hacia la izquierda, la siguiente. Necesita Shizuku y la navegación por gestos de Catapult.",
            Ajustes.SALTO_APPS,
        )
        if (RodearActivity.disponible(this)) {
            interruptor(
                "Rodear para buscar",
                "Como en los Pixel: deja el dedo quieto en la barra de abajo y rodea lo que quieras buscar con Google. " +
                    "Necesita la navegación por gestos de Catapult.",
                Ajustes.RODEAR,
            )
            interruptor(
                "Rodear con el nudillo",
                "Dos golpes secos con el nudillo en la pantalla abren «Rodear para buscar». La app que tengas abierta también " +
                    "nota los golpes: dalos donde no haya botones. Necesita la navegación por gestos de Catapult.",
                Ajustes.NUDILLO,
            ) { GestosNavegacion.actualizar() }
        }
        interruptor(
            "Ocultar los botones de navegación",
            "Quita la barra de botones de abajo y deja solo los gestos de Catapult (también en horizontal). Si la " +
                "accesibilidad de Catapult se para, los botones vuelven solos. Si te quedas atascado, pulsa volumen " +
                "▼▼▼▲▲▲ seguido: vuelven los botones (y repetido, se ocultan). Necesita el permiso de ajustes " +
                "seguros (ADB o Shizuku) y tener encendida la navegación por gestos de Catapult.",
            Ajustes.OCULTAR_BOTONES,
        ) {
            // Sin la accesibilidad no hay gestos de Catapult: los botones no se quitan.
            val servicio = com.atajosbotones.app.servicio.ServicioAtajos.instancia != null
            val ocultar = it && servicio && Ajustes.b(this, Ajustes.GESTOS_NAVEGACION)
            val aviso = when {
                !it -> null
                !servicio -> "Hace falta la accesibilidad de Catapult"
                !Ajustes.b(this, Ajustes.GESTOS_NAVEGACION) -> "Enciende antes la navegación por gestos de Catapult"
                else -> null
            } ?: if (!GestosNavegacion.ponerBotones(this, ocultar)) "Falta el permiso de ajustes seguros" else null
            if (aviso != null) android.widget.Toast.makeText(this, aviso, android.widget.Toast.LENGTH_LONG).show()
            GestosNavegacion.actualizar()
        }
        interruptor(
            "Recuperar la pantalla de inicio",
            "Si HyperOS deja de usar Catapult por su cuenta, vuelve a ponerla (con Shizuku). Apágalo antes de " +
                "cambiar de launcher a propósito.",
            Ajustes.MANTENER_INICIO,
        )
        nota(
            "Cada 15 minutos, al encender el móvil y al volver a la pantalla de inicio, Catapult mira si el sistema le " +
                "ha quitado algún permiso y se lo vuelve a dar. Shizuku hay que arrancarlo tras cada reinicio.",
        )

        seccion("HyperOS")
        fila(
            "Copiar mi pantalla de inicio de HyperOS",
            "Las mismas apps en el mismo sitio, carpetas, dock y widgets",
            R.drawable.ic_copiar,
        ) { copiarHyperOS() }
        Ajustes.s(this, Ajustes.ULTIMA_COPIA).takeIf { it.isNotEmpty() }?.let { nota("Última copia: $it") }

        seccion("Copia de seguridad")
        fila("Guardar copia", "Páginas, dock, carpetas, centro de control y ajustes en un archivo", R.drawable.ic_guardar) {
            val fecha = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
            abrirArchivo(
                Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/json").putExtra(Intent.EXTRA_TITLE, "catapult-inicio-$fecha.json"),
                GUARDAR,
            )
        }
        fila("Restaurar copia", "Sustituye la pantalla de inicio actual por la del archivo", R.drawable.ic_restaurar) {
            abrirArchivo(
                Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream")),
                RESTAURAR,
            )
        }
        nota("Los widgets son de este móvil: al restaurar en otro, hay que volver a ponerlos.")
    }

    /** Lista de lo escondido en el panel de notificaciones; tocar una lo vuelve a mostrar. */
    private fun mostrarOcultas() {
        val claves = Ajustes.notifOcultas(this).sorted()
        val nombres = claves.map { clave ->
            val paquete = clave.substringBefore('|')
            val app = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(paquete, 0)).toString()
            } catch (_: Exception) {
                paquete
            }
            if ('|' in clave) "$app: las de tipo «${clave.substringAfter('|')}»" else "$app: todas"
        }
        AlertDialog.Builder(this)
            .setTitle("Tocar para volver a mostrar")
            .setItems(nombres.toTypedArray()) { _, i ->
                Ajustes.ocultarNotif(this, claves[i], false)
                pintar()
            }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    private fun abrirArchivo(i: Intent, codigo: Int) {
        try {
            @Suppress("DEPRECATION")
            startActivityForResult(i, codigo)
        } catch (_: Exception) {
            Toast.makeText(this, "No hay ninguna app para elegir archivos", Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        when (requestCode) {
            GUARDAR -> try {
                contentResolver.openOutputStream(uri, "wt")?.use { it.write(Copia.exportar(this).toByteArray()) }
                Toast.makeText(this, "Copia guardada", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "No se ha podido guardar: ${e.message}", Toast.LENGTH_LONG).show()
            }
            PAQUETE -> {
                Toast.makeText(this, "Importando los iconos…", Toast.LENGTH_SHORT).show()
                val app = applicationContext
                Thread {
                    val r = runCatching {
                        PaqueteIconos.importar(app, app.contentResolver.openInputStream(uri) ?: error("no se puede abrir"))
                    }
                    Consola.enPrincipal {
                        r.onSuccess {
                            Ajustes.poner(app, Ajustes.PAQUETE_ICONOS, it)
                            Iconos.olvidarTodo()
                            Toast.makeText(app, "Iconos puestos", Toast.LENGTH_SHORT).show()
                            if (!isDestroyed) pintar()
                        }.onFailure {
                            Toast.makeText(app, "No se ha podido importar: ${it.message}", Toast.LENGTH_LONG).show()
                        }
                    }
                }.start()
            }
            RESTAURAR -> AlertDialog.Builder(this)
                .setTitle("Restaurar copia")
                .setMessage("La pantalla de inicio actual (páginas, carpetas, centro de control y ajustes) se sustituirá por la de la copia.")
                .setPositiveButton("Restaurar") { _, _ ->
                    try {
                        val texto = contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: return@setPositiveButton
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
    }

    private fun verPermisos() {
        val lista = Guardian.resumen(this).joinToString("\n") { (nombre, si) -> (if (si) "✔  " else "✘  ") + nombre }
        val b = AlertDialog.Builder(this)
            .setTitle("Permisos de Catapult")
            .setMessage(lista)
            .setNegativeButton("Cerrar", null)
        if (Consola.listo(this)) {
            b.setPositiveButton("Concederlos ahora") { _, _ ->
                Guardian.revisar(this) { n ->
                    Toast.makeText(this, if (n == 0) "No faltaba nada que se pueda conceder" else "Hecho", Toast.LENGTH_SHORT).show()
                    pintar()
                }
            }
        } else {
            b.setPositiveButton("Configurar Shizuku") { _, _ -> Consola.abrirShizuku(this) }
        }
        b.show()
    }

    private fun copiarHyperOS() {
        if (!Consola.listo(this)) {
            AlertDialog.Builder(this)
                .setTitle("Hace falta Shizuku")
                .setMessage(
                    "Para leer la pantalla de inicio de HyperOS, Catapult necesita Shizuku en marcha y con permiso " +
                        "(arriba, en «Shizuku»).",
                )
                .setPositiveButton("Entendido", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Copiar la pantalla de HyperOS")
            .setMessage(
                "Se abrirá la pantalla de inicio de HyperOS unos segundos y sus carpetas se abrirán y cerrarán solas " +
                    "para leerlas. No toques el móvil hasta que vuelva Catapult.\n\nLo que tengas ahora en la pantalla " +
                    "de inicio de Catapult se sustituye (las apps siguen en el cajón).",
            )
            .setPositiveButton("Copiar") { _, _ ->
                Toast.makeText(this, "Copiando… no toques el móvil hasta que vuelva Catapult", Toast.LENGTH_LONG).show()
                val app = applicationContext
                // Lo lee un guion aparte; Lanzadera se cerrará y volverá sola con la copia hecha.
                Thread {
                    val error = ImportarHyperOS.empezar(app) ?: return@Thread
                    Ajustes.sp(app).edit().putString(Ajustes.ULTIMA_COPIA, error).apply()
                    Consola.enPrincipal { Toast.makeText(app, error, Toast.LENGTH_LONG).show() }
                }.start()
            }
            .setNegativeButton("Cancelar", null)
            .show()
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
                .setNeutralButton("Importar archivo") { _, _ -> importarPaquete() }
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
            .setNeutralButton("Importar archivo") { _, _ -> importarPaquete() }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    /** Un paquete de iconos en .zip (appfilter.xml y PNG), sin instalar ninguna app. */
    @Suppress("DEPRECATION")
    private fun importarPaquete() {
        try {
            startActivityForResult(
                Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/zip"),
                PAQUETE,
            )
        } catch (_: Exception) {
            Toast.makeText(this, "No hay app para elegir el archivo", Toast.LENGTH_SHORT).show()
        }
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
        // Si ya lo es y va a cambiar de launcher, el vigilante no debe devolverle a Lanzadera.
        if (yaLoEs) Guardian.olvidarInicio(this)
        abrir(Intent(Settings.ACTION_HOME_SETTINGS))
    }

    private fun abrir(i: Intent) {
        try {
            startActivity(i)
        } catch (_: Exception) {
            Toast.makeText(this, "No se puede abrir en este móvil", Toast.LENGTH_SHORT).show()
        }
    }

    /** Un gesto de la pantalla de inicio y lo que hace (ver [AccionesInicio]). */
    private fun gesto(titulo: String, donde: String?, clave: String) {
        val que = AccionesInicio.nombre(this, AccionesInicio.valor(this, clave))
        fila(titulo, if (donde != null) "$que · $donde" else que) {
            AccionesInicio.elegir(this, titulo, clave) { pintar() }
        }
    }

}
