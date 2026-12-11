package com.catapult.espoti.seguridad

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import com.catapult.espoti.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Guarda en un archivo cada fallo de la app y luego deja que Android la cierre como siempre.
 *
 * Importante (la lección de PixelMusic): **nunca** se traga el error. Si se ignora un fallo en el hilo
 * principal, la app no se cierra pero se queda congelada y acaba en «no responde». Aquí solo se apunta
 * y se pasa al gestor original.
 */
object RegistroErrores {

    private const val MAX_INFORMES = 10
    private val formatoFecha = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("es", "ES"))

    private fun carpeta(contexto: Context) = File(contexto.filesDir, "errores").apply { mkdirs() }

    fun instalar(contexto: Context) {
        val app = contexto.applicationContext
        val anterior = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { hilo, error ->
            try {
                guardar(app, hilo, error)
            } catch (_: Throwable) {
                // Si ni siquiera se puede escribir, seguimos: lo importante es no bloquear el cierre.
            }
            if (anterior != null) anterior.uncaughtException(hilo, error)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun guardar(contexto: Context, hilo: Thread, error: Throwable) {
        val traza = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val ahora = System.currentTimeMillis()
        val texto = buildString {
            appendLine("Fecha: ${formatoFecha.format(Date(ahora))}")
            appendLine("Espoti ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Móvil: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Hilo: ${hilo.name}")
            appendLine()
            append(traza)
        }
        val dir = carpeta(contexto)
        File(dir, "fallo-$ahora.txt").writeText(texto)
        dir.listFiles()?.sortedByDescending { it.name }?.drop(MAX_INFORMES)?.forEach { it.delete() }
    }

    /** Un fallo guardado por la propia app. */
    data class Fallo(val archivo: File, val fecha: Long, val texto: String) {
        val resumen: String
            get() = texto.lineSequence().dropWhile { it.isNotBlank() }.firstOrNull { it.isNotBlank() } ?: "Error desconocido"
    }

    fun fallos(contexto: Context): List<Fallo> =
        carpeta(contexto).listFiles().orEmpty()
            .filter { it.name.startsWith("fallo-") }
            .sortedByDescending { it.name }
            .mapNotNull { f ->
                val fecha = f.name.removePrefix("fallo-").removeSuffix(".txt").toLongOrNull() ?: return@mapNotNull null
                runCatching { Fallo(f, fecha, f.readText()) }.getOrNull()
            }

    fun borrarFallos(contexto: Context) {
        carpeta(contexto).listFiles()?.forEach { it.delete() }
    }

    /** Por qué terminó la app las últimas veces, según el propio Android (incluye cierres del sistema y «no responde»). */
    data class Salida(val fecha: Long, val motivo: String, val detalle: String, val enPrimerPlano: Boolean, val traza: String?)

    fun salidas(contexto: Context): List<Salida> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return emptyList()
        val am = contexto.getSystemService(ActivityManager::class.java) ?: return emptyList()
        val lista = runCatching { am.getHistoricalProcessExitReasons(contexto.packageName, 0, 15) }.getOrNull()
            ?: return emptyList()
        return lista.map { info ->
            val traza = if (info.reason == ApplicationExitInfo.REASON_ANR) {
                // Para un «no responde» Android guarda qué estaba haciendo cada hilo: nos quedamos con el principio.
                runCatching {
                    info.traceInputStream?.bufferedReader()?.useLines { it.take(80).joinToString("\n") }
                }.getOrNull()
            } else null
            Salida(
                fecha = info.timestamp,
                motivo = textoMotivo(info.reason),
                detalle = info.description.orEmpty(),
                enPrimerPlano = info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE,
                traza = traza,
            )
        }
    }

    private fun textoMotivo(motivo: Int): String = when (motivo) {
        1 -> "Se cerró sola (normal)"
        2 -> "La cerró el sistema (señal)"
        3 -> "El sistema se quedó sin memoria"
        4 -> "Fallo de la app"
        5 -> "Fallo en código nativo"
        6 -> "No respondía (ANR)"
        7 -> "Fallo al arrancar"
        8 -> "Cambió un permiso"
        9 -> "Gastaba demasiados recursos"
        10 -> "Cerrada a mano (forzar detención o deslizar)"
        11 -> "Detenida por el usuario"
        12 -> "Murió un proceso del que dependía"
        13 -> "Otro motivo del sistema"
        14 -> "Congelada por el sistema"
        15, 16 -> "Se actualizó o cambió la app"
        else -> "Desconocido"
    }

    fun fecha(ms: Long): String = formatoFecha.format(Date(ms))

    /** Todo junto en texto, para copiarlo o mandárselo a quien lo vaya a mirar. */
    fun informeCompleto(contexto: Context): String = buildString {
        appendLine("Informe de Espoti ${BuildConfig.VERSION_NAME}")
        appendLine("Móvil: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        appendLine()
        appendLine("== Últimos cierres según Android ==")
        salidas(contexto).forEach { s ->
            appendLine("${fecha(s.fecha)} · ${s.motivo}${if (s.enPrimerPlano) " (en uso)" else ""} ${s.detalle}")
            s.traza?.let { appendLine(it); appendLine() }
        }
        appendLine()
        appendLine("== Fallos guardados por la app ==")
        fallos(contexto).forEach { appendLine(it.texto); appendLine("----") }
    }
}
