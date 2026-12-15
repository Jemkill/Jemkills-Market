package com.atajosbotones.app.buscador

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

/**
 * Menú de ajustes (engranaje de arriba a la derecha): configuración inicial con accesos directos a
 * cada permiso, el gesto para abrir el buscador, qué se busca y la apariencia.
 */
class AjustesActivity : Activity() {

    companion object {
        private const val REQ_CONTACTOS = 1
        private const val REQ_ARCHIVOS = 2

        /** Mientras está delante, el servicio puede enseñar la zona de gesto para colocarla. */
        @Volatile
        var visible = false
    }

    private lateinit var paleta: Paleta
    private lateinit var contenido: LinearLayout
    private lateinit var scroll: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        paleta = Paleta.de(this)
        configurarVentana()
        val raiz = FrameLayout(this).apply { setBackgroundColor(paleta.fondoAjustes) }
        scroll = ScrollView(this).apply { clipToPadding = false; isVerticalScrollBarEnabled = false }
        contenido = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(contenido)
        raiz.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        raiz.setOnApplyWindowInsetsListener { _, ins ->
            if (Build.VERSION.SDK_INT >= 30) {
                val s = ins.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                scroll.setPadding(dp(16), s.top + dp(8), dp(16), s.bottom + dp(24))
            } else {
                @Suppress("DEPRECATION")
                scroll.setPadding(dp(16), ins.systemWindowInsetTop + dp(8), dp(16), ins.systemWindowInsetBottom + dp(24))
            }
            ins
        }
        setContentView(raiz)
    }

    override fun onResume() {
        super.onResume()
        visible = true
        ModuloGesto.instancia?.evaluarPronto()
        construir()
    }

    override fun onPause() {
        visible = false
        ModuloGesto.instancia?.evaluarPronto()
        super.onPause()
    }

    @Suppress("DEPRECATION")
    private fun configurarVentana() {
        // Crea ya la DecorView: sin ella, window.insetsController falla en Android 16 (HyperOS).
        window.decorView
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            val m = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (paleta.oscuro) 0 else m, m)
        } else {
            var f = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
            if (!paleta.oscuro) f = f or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
            window.decorView.systemUiVisibility = f
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    // ------------------------------------------------------------------ contenido

    private fun construir() {
        val y = scroll.scrollY
        contenido.removeAllViews()
        val xiaomi = Permisos.esXiaomi
        val launcher = EnlacesBuscador.enLauncher
        // En Lanzadera el buscador se abre desde la pantalla de inicio: no hay servicio que activar.
        val servicio = launcher || Permisos.servicioActivo(this)

        // Barra: «Listo» arriba a la derecha + título grande.
        val barra = LinearLayout(this).apply { gravity = Gravity.END }
        barra.addView(TextView(this).apply {
            text = "Listo"
            setTextColor(paleta.acento)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setPadding(dp(8), dp(8), dp(4), dp(8))
            setOnClickListener { finish() }
        })
        contenido.addView(barra)
        contenido.addView(TextView(this).apply {
            text = "Ajustes"
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 34f)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setPadding(dp(4), 0, 0, dp(4))
        })

        // ---------- Configuración inicial ----------
        val pendientes = listOf(
            servicio,
            Motor.permisoContactos(this),
            Motor.permisoArchivos(this),
        ).count { !it }
        seccion(
            "Configuración inicial",
            if (pendientes == 0 && launcher) "Todo listo. Toca la barra de búsqueda de la pantalla de inicio o del cajón de apps."
            else if (pendientes == 0) "Todo listo. Desliza hacia abajo en la pantalla de inicio o en el cajón de apps para buscar."
            else "Toca cada paso: te lleva directamente a la pantalla del sistema donde se activa.",
        ) {
            if (!launcher) filaPermiso(
                "Gesto para abrir el buscador",
                "Servicio de accesibilidad «Buscador»" + if (xiaomi) ". En HyperOS: Apps descargadas › Buscador" else "",
                servicio,
            ) { Permisos.abrir(this, Permisos.intentsAccesibilidad(this)) }
            if (!servicio && Build.VERSION.SDK_INT >= 33) {
                filaAccion("¿Sale «Ajuste restringido»?", "Cómo desbloquearlo", IconoCuadrado(paleta.naranja, Glifo.Forma.ALERTA)) {
                    explicarRestringido(xiaomi)
                }
            }
            filaPermiso("Contactos", "Para buscar personas, llamar o escribir", Motor.permisoContactos(this)) { pedirContactos() }
            filaPermiso(
                "Documentos y archivos",
                if (Build.VERSION.SDK_INT >= 30) "Activa «Permitir acceso para gestionar todos los archivos»" else "Acceso al almacenamiento",
                Motor.permisoArchivos(this),
            ) { pedirArchivos() }
            if (launcher) {
                // Nada más: el launcher no necesita servicio en segundo plano.
            } else if (xiaomi) {
                filaPermiso(
                    "Ventanas emergentes en segundo plano",
                    "En «Otros permisos». Sin esto HyperOS no deja abrir el buscador con el gesto",
                    null,
                ) { Permisos.abrir(this, Permisos.intentsOtrosPermisosXiaomi(this)) }
                filaPermiso("Inicio automático", "Para que el gesto siga funcionando tras reiniciar", null) {
                    Permisos.abrir(this, Permisos.intentsInicioAutomatico(this))
                }
                filaPermiso("Ahorro de batería: «Sin restricciones»", "Evita que HyperOS cierre el servicio", Permisos.sinOptimizacionBateria(this)) {
                    Permisos.abrir(this, Permisos.intentsAhorroBateriaXiaomi(this))
                }
            } else {
                filaPermiso("Sin optimización de batería", "Evita que el sistema cierre el servicio", Permisos.sinOptimizacionBateria(this)) {
                    Permisos.abrir(this, Permisos.intentsOptimizacionBateria(this))
                }
            }
        }

        // ---------- Gesto ----------
        val zona = Prefs.b(this, Prefs.ZONA_GESTO)
        if (!launcher) seccion(
            "Gesto de deslizar hacia abajo",
            "Android no deja a otras apps leer los gestos del launcher, así que el buscador pone una franja " +
                "invisible solo cuando estás en la pantalla de inicio o en el cajón de apps. Desliza hacia abajo " +
                "sobre ella para abrirlo; los toques y deslizamientos normales pasan al launcher. Activa «Mostrar " +
                "la zona» para colocarla donde no moleste.",
        ) {
            filaInterruptor("Zona de gesto en inicio y cajón", Prefs.ZONA_GESTO)
            if (zona) {
                filaDeslizador("Posición vertical", Prefs.ZONA_POSICION, 0, 90) { "$it %" }
                filaDeslizador("Alto", Prefs.ZONA_ALTO, 32, 200) { "$it dp" }
                filaDeslizador("Ancho", Prefs.ZONA_ANCHO, 30, 100) { "$it %" }
                filaInterruptor("Mostrar la zona (para colocarla)", Prefs.ZONA_VISIBLE)
            }
        }
        if (!launcher) seccion(
            "Cajón de aplicaciones",
            "Si el cajón de HyperOS abre su barra de búsqueda (o tocas el buscador del sistema), se abre este " +
                "buscador en su lugar. En los ajustes de la pantalla de inicio puedes activar que el cajón muestre " +
                "el teclado al abrirse.",
        ) {
            filaInterruptor("Sustituir la búsqueda del launcher", Prefs.SUSTITUIR_BUSQUEDA)
            if (xiaomi) {
                filaAccion("Ajustes de la pantalla de inicio", "Cajón de apps y gestos de HyperOS", IconoCuadrado(0xFF8E8E93.toInt(), Glifo.Forma.AJUSTE)) {
                    Permisos.abrir(this, Permisos.intentsLauncherXiaomi())
                }
            }
        }

        // ---------- Otras formas de abrirlo ----------
        if (!launcher) seccion("Otras formas de abrirlo", null) {
            filaPermiso(
                "Asistente digital",
                "Elige «Buscador» como asistente para abrirlo manteniendo pulsado inicio o encendido",
                Permisos.esAsistente(this),
            ) { Permisos.abrir(this, Permisos.intentsAsistente()) }
            filaAccion("Mosaico de ajustes rápidos", "Añade «Buscador» al panel de ajustes rápidos", IconoCuadrado(paleta.acento, Glifo.Forma.LUPA)) {
                val pedido = Permisos.pedirMosaico(this) { ok ->
                    if (ok) Toast.makeText(this, "Mosaico añadido", Toast.LENGTH_SHORT).show()
                }
                if (!pedido) Toast.makeText(this, "Edita los ajustes rápidos y arrastra «Buscador» al panel", Toast.LENGTH_LONG).show()
            }
        }

        // ---------- Qué buscar ----------
        seccion("Resultados", "Las apps siempre se buscan. Todo se busca dentro del móvil; solo sale a Internet lo que busques en la web.") {
            filaInterruptor("Contactos", Prefs.BUSCAR_CONTACTOS)
            filaInterruptor("Documentos y archivos", Prefs.BUSCAR_DOCUMENTOS)
            filaInterruptor("Ajustes del teléfono", Prefs.BUSCAR_AJUSTES)
            filaInterruptor("Calculadora", Prefs.CALCULADORA)
            filaInterruptor("Buscar en la web (Google, YouTube, Play Store)", Prefs.BUSCAR_WEB)
        }

        // ---------- Apariencia ----------
        seccion("Apariencia", null) {
            val tema = Prefs.i(this@AjustesActivity, Prefs.TEMA)
            listOf("Automático", "Claro", "Oscuro").forEachIndexed { i, nombre ->
                filaOpcion(nombre, tema == i) {
                    Prefs.set(this@AjustesActivity, Prefs.TEMA, i)
                    recreate()
                }
            }
            if (Build.VERSION.SDK_INT >= 31) filaInterruptor("Desenfocar el fondo", Prefs.DESENFOQUE)
        }

        // ---------- Datos ----------
        seccion(null, null) {
            filaAccion("Borrar apps frecuentes", null, null, colorTexto = paleta.rojo) {
                Motor.usos(this@AjustesActivity).edit().clear().apply()
                Toast.makeText(this@AjustesActivity, "Historial borrado", Toast.LENGTH_SHORT).show()
            }
        }

        // ---------- Diagnóstico ----------
        seccion("Diagnóstico", "Si el buscador se cierra solo, copia el registro y pégaselo a Claude.") {
            filaAccion("Copiar registro de arranque", null, null, colorTexto = paleta.acento) {
                val texto = "Buscador · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" +
                    Diagnostico.leer(this@AjustesActivity)
                getSystemService(android.content.ClipboardManager::class.java)
                    ?.setPrimaryClip(android.content.ClipData.newPlainText("Registro Buscador", texto))
                Toast.makeText(this@AjustesActivity, "Registro copiado", Toast.LENGTH_SHORT).show()
            }
        }

        val version = try {
            packageManager.getPackageInfo(packageName, 0).versionName
        } catch (_: Exception) {
            ""
        }
        contenido.addView(TextView(this).apply {
            text = "Buscador $version"
            setTextColor(paleta.secundario)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, 0)
        })
        scroll.post { scroll.scrollTo(0, y) }
    }

    // ------------------------------------------------------------------ permisos

    private fun pedirContactos() {
        if (Motor.permisoContactos(this)) return
        val yaPedido = Prefs.sp(this).getBoolean("contactos_pedido", false)
        if (yaPedido && !shouldShowRequestPermissionRationale(Manifest.permission.READ_CONTACTS)) {
            // Denegado para siempre: solo se puede activar desde la información de la app.
            Toast.makeText(this, "Activa «Contactos» en Permisos", Toast.LENGTH_LONG).show()
            Permisos.abrir(this, listOf(Permisos.intentInfoApp(this)))
            return
        }
        Prefs.sp(this).edit().putBoolean("contactos_pedido", true).apply()
        requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), REQ_CONTACTOS)
    }

    private fun pedirArchivos() {
        if (Motor.permisoArchivos(this)) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Permisos.abrir(this, Permisos.intentsArchivos(this))
        } else {
            requestPermissions(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE), REQ_ARCHIVOS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CONTACTOS && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Ya puedes buscar contactos", Toast.LENGTH_SHORT).show()
        }
        construir()
    }

    private fun explicarRestringido(xiaomi: Boolean) {
        val pasos = "Android bloquea la accesibilidad de las apps instaladas desde un APK.\n\n" +
            "1. Intenta activar el servicio una vez (verás el aviso).\n" +
            "2. Abre la información de la app.\n" +
            "3. Toca ⋮ arriba a la derecha › «Permitir ajustes restringidos» y confirma.\n" +
            "4. Vuelve a Accesibilidad y actívalo." +
            if (xiaomi) "\n\nEn HyperOS a veces hay que esperar unos segundos en el aviso antes de poder aceptar." else ""
        AlertDialog.Builder(this)
            .setTitle("Ajuste restringido")
            .setMessage(pasos)
            .setPositiveButton("Abrir información de la app") { _, _ -> Permisos.abrir(this, listOf(Permisos.intentInfoApp(this))) }
            .setNegativeButton("Cerrar", null)
            .show()
    }

    // ------------------------------------------------------------------ piezas (estilo Ajustes de iOS)

    private var tarjetaActual: LinearLayout? = null

    private fun seccion(titulo: String?, pie: String?, filas: () -> Unit) {
        if (titulo != null) {
            contenido.addView(TextView(this).apply {
                text = titulo.uppercase()
                setTextColor(paleta.secundario)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(16), dp(24), dp(16), dp(6))
            })
        } else {
            contenido.addView(View(this), LinearLayout.LayoutParams(1, dp(24)))
        }
        val t = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = redondeado(paleta.tarjetaAjustes, dp(12).toFloat())
            clipToOutline = true
        }
        tarjetaActual = t
        filas()
        tarjetaActual = null
        contenido.addView(t)
        if (pie != null) {
            contenido.addView(TextView(this).apply {
                text = pie
                setTextColor(paleta.secundario)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(16), dp(6), dp(16), 0)
            })
        }
    }

    private fun agregar(v: View) {
        val t = tarjetaActual ?: return
        if (t.childCount > 0) {
            t.addView(View(this).apply { setBackgroundColor(paleta.separador) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxOf(1, dp(1) / 2)).apply { marginStart = dp(16) })
        }
        t.addView(v)
    }

    private fun filaBase(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = dp(52)
        setPadding(dp(16), dp(10), dp(14), dp(10))
    }

    private fun pulsable(v: View) {
        v.foreground = RippleDrawable(ColorStateList.valueOf(paleta.pulsado), null, ColorDrawable(Color.WHITE))
        v.isClickable = true
    }

    private fun textos(fila: LinearLayout, titulo: String, sub: String?, colorTitulo: Int = paleta.texto) {
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(TextView(this).apply {
            text = titulo
            setTextColor(colorTitulo)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        })
        if (sub != null) {
            col.addView(TextView(this).apply {
                text = sub
                setTextColor(paleta.secundario)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            })
        }
        fila.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    }

    private fun icono(d: Drawable, tam: Int = 28): ImageView = ImageView(this).apply {
        setImageDrawable(d)
        layoutParams = LinearLayout.LayoutParams(dp(tam), dp(tam)).apply { marginEnd = dp(12) }
    }

    /** Paso de configuración: verde si está concedido, naranja si falta, gris si no se puede saber. */
    private fun filaPermiso(titulo: String, sub: String, concedido: Boolean?, accion: () -> Unit) {
        val f = filaBase()
        val estado: Drawable = when (concedido) {
            true -> Glifo(Glifo.Forma.CHECK, paleta.verde)
            false -> Glifo(Glifo.Forma.ALERTA, paleta.naranja)
            null -> IconoCuadrado(0xFF8E8E93.toInt(), Glifo.Forma.AJUSTE)
        }
        f.addView(icono(estado, 24))
        textos(f, titulo, sub)
        f.addView(TextView(this).apply {
            text = when (concedido) {
                true -> "Activado"
                false -> "Activar"
                null -> "Abrir"
            }
            setTextColor(if (concedido == true) paleta.secundario else paleta.acento)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(dp(8), 0, dp(6), 0)
        })
        f.addView(ImageView(this).apply { setImageDrawable(Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) }, LinearLayout.LayoutParams(dp(12), dp(12)))
        pulsable(f)
        f.setOnClickListener { accion() }
        agregar(f)
    }

    private fun filaAccion(titulo: String, sub: String?, ic: Drawable?, colorTexto: Int = paleta.texto, accion: () -> Unit) {
        val f = filaBase()
        if (ic != null) f.addView(icono(ic))
        textos(f, titulo, sub, colorTexto)
        if (colorTexto == paleta.texto) {
            f.addView(ImageView(this).apply { setImageDrawable(Glifo(Glifo.Forma.CHEVRON, paleta.secundario)) }, LinearLayout.LayoutParams(dp(12), dp(12)))
        }
        pulsable(f)
        f.setOnClickListener { accion() }
        agregar(f)
    }

    private fun filaOpcion(titulo: String, marcada: Boolean, accion: () -> Unit) {
        val f = filaBase()
        textos(f, titulo, null)
        if (marcada) {
            f.addView(TextView(this).apply {
                text = "✓"
                setTextColor(paleta.acento)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                typeface = Typeface.DEFAULT_BOLD
            })
        }
        pulsable(f)
        f.setOnClickListener { accion() }
        agregar(f)
    }

    @Suppress("UseSwitchCompatOrMaterialCode")
    private fun filaInterruptor(titulo: String, clave: String) {
        val f = filaBase()
        textos(f, titulo, null)
        val sw = Switch(this).apply {
            isChecked = Prefs.b(this@AjustesActivity, clave)
            val estados = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
            thumbTintList = ColorStateList(estados, intArrayOf(Color.WHITE, Color.WHITE))
            trackTintList = ColorStateList(estados, intArrayOf(paleta.verde, if (paleta.oscuro) 0xFF39393D.toInt() else 0xFFE9E9EA.toInt()))
            setOnCheckedChangeListener { _, v ->
                Prefs.set(this@AjustesActivity, clave, v)
                // Algunas opciones muestran u ocultan filas.
                if (clave == Prefs.ZONA_GESTO) construir()
            }
        }
        f.addView(sw)
        f.setOnClickListener { sw.toggle() }
        agregar(f)
    }

    private fun filaDeslizador(titulo: String, clave: String, min: Int, max: Int, formato: (Int) -> String) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(6))
        }
        val cab = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        cab.addView(TextView(this).apply {
            text = titulo
            setTextColor(paleta.texto)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val valor = TextView(this).apply {
            setTextColor(paleta.secundario)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        }
        cab.addView(valor)
        col.addView(cab)
        val actual = Prefs.i(this, clave).coerceIn(min, max)
        valor.text = formato(actual)
        col.addView(SeekBar(this).apply {
            this.max = max - min
            progress = actual - min
            progressTintList = ColorStateList.valueOf(paleta.acento)
            thumbTintList = ColorStateList.valueOf(paleta.acento)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, p: Int, deUsuario: Boolean) {
                    valor.text = formato(p + min)
                    // El servicio escucha estos cambios y mueve la zona al momento.
                    if (deUsuario) Prefs.set(this@AjustesActivity, clave, p + min)
                }
                override fun onStartTrackingTouch(s: SeekBar?) {}
                override fun onStopTrackingTouch(s: SeekBar?) {}
            })
        })
        agregar(col)
    }
}
