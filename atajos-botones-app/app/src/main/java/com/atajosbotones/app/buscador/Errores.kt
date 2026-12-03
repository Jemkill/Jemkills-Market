package com.atajosbotones.app.buscador

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Guarda el último cierre inesperado del Buscador para enseñarlo al abrirlo la siguiente vez.
 * Se instala desde AtajosApp; solo anota los errores cuya pila pasa por el código del Buscador.
 */
object ErroresBuscador {
    fun instalar(app: Application) {
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            try {
                val traza = error.stackTraceToString()
                if (traza.contains(".buscador.")) {
                    val info = "Buscador ${versionApp(app)} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · " +
                        "${Build.MANUFACTURER} ${Build.MODEL}\nHilo: ${hilo.name}\n\n"
                    Errores.archivo(app).writeText(info + traza)
                }
            } catch (_: Throwable) {
            }
            anterior?.uncaughtException(hilo, error)
        }
    }

    private fun versionApp(c: Context): String = try {
        c.packageManager.getPackageInfo(c.packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }
}

/** Registro corto del ciclo de vida del buscador, para saber por qué se cierra (se copia desde Ajustes). */
object Diagnostico {
    private const val MAX_LINEAS = 80
    private val formato = java.text.SimpleDateFormat("HH:mm:ss.SSS", java.util.Locale.ROOT)

    fun archivo(c: Context) = File(c.filesDir, "diagnostico.txt")

    @Synchronized
    fun anotar(c: Context, msg: String) {
        try {
            val f = archivo(c)
            val previas = if (f.exists()) f.readLines().takeLast(MAX_LINEAS - 1) else emptyList()
            f.writeText((previas + "${formato.format(java.util.Date())} $msg").joinToString("\n"))
        } catch (_: Throwable) {
        }
    }

    fun leer(c: Context): String = try {
        val f = archivo(c)
        if (f.exists()) f.readText() else ""
    } catch (_: Exception) {
        ""
    }

    /** Las primeras líneas de la pila que no son de este registro: quién ha llamado. */
    fun llamador(): String = Throwable().stackTrace
        .drop(2)
        .take(6)
        .joinToString(" < ") { "${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }
}

object Errores {
    fun archivo(c: Context) = File(c.filesDir, "ultimo_error.txt")

    /** Si hubo un cierre, abre la pantalla del error y devuelve true. */
    fun mostrarSiHay(a: Activity): Boolean {
        val f = archivo(a)
        if (!f.exists()) return false
        a.startActivity(android.content.Intent(a, ErrorActivity::class.java))
        return true
    }
}

/** Pantalla sencilla (sin nada de la interfaz normal) con el texto del error para copiarlo. */
class ErrorActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val texto = try {
            Errores.archivo(this).readText()
        } catch (_: Exception) {
            "No se pudo leer el error."
        }
        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((16 * d).toInt(), (48 * d).toInt(), (16 * d).toInt(), (24 * d).toInt())
            setBackgroundColor(Color.WHITE)
        }
        col.addView(TextView(this).apply {
            text = "El Buscador se cerró por un error"
            setTextColor(Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            typeface = Typeface.DEFAULT_BOLD
        })
        col.addView(TextView(this).apply {
            text = "Copia este texto y pégaselo a Claude para que lo arregle."
            setTextColor(Color.DKGRAY)
            setPadding(0, (8 * d).toInt(), 0, (8 * d).toInt())
        })
        val botones = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        botones.addView(Button(this).apply {
            text = "Copiar"
            setOnClickListener {
                getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Error Buscador", texto))
                Toast.makeText(this@ErrorActivity, "Copiado", Toast.LENGTH_SHORT).show()
            }
        })
        botones.addView(Button(this).apply {
            text = "Borrar y cerrar"
            setOnClickListener {
                Errores.archivo(this@ErrorActivity).delete()
                finish()
            }
        })
        col.addView(botones)
        val sv = ScrollView(this)
        sv.addView(TextView(this).apply {
            text = texto
            setTextColor(Color.BLACK)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
        })
        col.addView(sv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(col)
    }
}
