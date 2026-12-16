package com.atajosbotones.app.buscador

import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.os.StatFs
import java.io.File

/**
 * Lo que el Buscador hace con Shizuku fuera de los archivos: el espacio del móvil (por app, con
 * `dumpsys diskstats`), borrar las cachés, y las acciones de más de una app (extraer el APK, forzar la
 * detención, congelar). Todo bloquea: llamar fuera del hilo principal.
 */
object Espacio {

    class App(val paquete: String, val app: Long, val datos: Long, val cache: Long) {
        val total get() = app + datos + cache
    }

    class Resumen(val libre: Long, val total: Long, val cacheTotal: Long, val apps: List<App>)

    fun libre(): Pair<Long, Long> = try {
        val s = StatFs(Environment.getDataDirectory().path)
        s.availableBytes to s.totalBytes
    } catch (_: Exception) {
        0L to 0L
    }

    /** Espacio libre y lo que ocupa cada app. Sin Shizuku, solo el libre y el total. */
    fun resumen(): Resumen {
        val (libre, total) = libre()
        val salida = EnlacesBuscador.ejecutar("dumpsys diskstats") ?: return Resumen(libre, total, -1, emptyList())
        fun lista(nombre: String): List<String> {
            val l = salida.lineSequence().firstOrNull { it.startsWith("$nombre: [") } ?: return emptyList()
            return l.substringAfter('[').substringBeforeLast(']').split(',').map { it.trim().trim('"') }
        }
        val paquetes = lista("Package Names")
        val tams = lista("App Sizes").map { it.toLongOrNull() ?: 0L }
        val datos = lista("App Data Sizes").map { it.toLongOrNull() ?: 0L }
        val caches = lista("Cache Sizes").map { it.toLongOrNull() ?: 0L }
        val apps = paquetes.indices.map { i ->
            App(paquetes[i], tams.getOrElse(i) { 0L }, datos.getOrElse(i) { 0L }, caches.getOrElse(i) { 0L })
        }.sortedByDescending { it.total }
        val cache = salida.lineSequence().firstOrNull { it.startsWith("App Cache Size:") }
            ?.substringAfter(':')?.trim()?.toLongOrNull() ?: apps.sumOf { it.cache }
        return Resumen(libre, total, cache, apps)
    }

    /**
     * Borra la caché de todas las apps (`pm trim-caches` pidiendo más espacio libre del que hay: el sistema
     * vacía todas). Solo caché: nunca datos ni archivos. Devuelve los bytes liberados, o null si no se pudo.
     */
    fun borrarCaches(): Long? {
        val antes = libre().first
        EnlacesBuscador.ejecutar("pm trim-caches 999999999999999") ?: return null
        return (libre().first - antes).coerceAtLeast(0L)
    }

    fun forzarDetencion(paquete: String): Boolean =
        EnlacesBuscador.ejecutar("am force-stop ${EnlacesBuscador.comillas(paquete)}") != null

    /** Congelar: la app deja de poder abrirse y desaparece de la lista de apps hasta descongelarla. */
    fun congelar(paquete: String, si: Boolean): Boolean {
        val q = EnlacesBuscador.comillas(paquete)
        val r = EnlacesBuscador.ejecutar(if (si) "pm disable-user --user 0 $q" else "pm enable --user 0 $q") ?: return false
        return !r.contains("Exception") && !r.contains("Error")
    }

    /** Paquetes congelados (desactivados) que tienen icono en la lista de apps cuando no lo están. */
    fun congeladas(c: Context): List<Pair<String, String>> {
        val salida = EnlacesBuscador.ejecutar("pm list packages -d --user 0") ?: return emptyList()
        val pm = c.packageManager
        return salida.lineSequence()
            .filter { it.startsWith("package:") }
            .map { it.removePrefix("package:").trim() }
            .mapNotNull { p ->
                try {
                    // Solo las que tienen icono en la lista de apps (no los paquetes del sistema que vienen apagados).
                    val lanzable = android.content.Intent(android.content.Intent.ACTION_MAIN)
                        .addCategory(android.content.Intent.CATEGORY_LAUNCHER).setPackage(p)
                    if (pm.queryIntentActivities(lanzable, PackageManager.MATCH_DISABLED_COMPONENTS).isEmpty()) return@mapNotNull null
                    val info = pm.getApplicationInfo(p, PackageManager.MATCH_DISABLED_COMPONENTS)
                    p to info.loadLabel(pm).toString()
                } catch (_: Exception) {
                    null
                }
            }
            .sortedBy { normalizar(it.second) }
            .toList()
    }

    /**
     * Copia el APK de la app a `Download/Catapult/`. Si viene partida en varios APK (splits), en una carpeta
     * con todos (se instalan juntos, por ejemplo con SAI). Devuelve dónde ha quedado, o null.
     */
    fun extraerApk(c: Context, paquete: String): String? {
        val pm = c.packageManager
        val info = try {
            pm.getPackageInfo(paquete, 0)
        } catch (_: Exception) {
            return null
        }
        val ai = info.applicationInfo ?: return null
        val etiqueta = ai.loadLabel(pm).toString().replace(Regex("[\\\\/:*?\"<>|']"), "").trim().ifEmpty { paquete }
        val nombre = "$etiqueta ${info.versionName ?: ""}".trim()
        val partes = listOf(ai.sourceDir) + (ai.splitSourceDirs?.toList() ?: emptyList())
        val base = Indice.RAIZ + "Download/Catapult"
        val q = EnlacesBuscador::comillas
        val orden: String
        val destino: String
        if (partes.size == 1) {
            destino = "$base/$nombre.apk"
            orden = "mkdir -p ${q(base)} && cp ${q(partes[0])} ${q(destino)}"
        } else {
            destino = "$base/$nombre"
            orden = "mkdir -p ${q(destino)} && " + partes.joinToString(" && ") { "cp ${q(it)} ${q(destino + "/" + File(it).name)}" }
        }
        val r = EnlacesBuscador.ejecutar("$orden && echo HECHO") ?: return null
        return if (r.contains("HECHO")) destino.removePrefix(Indice.RAIZ) else null
    }

    /**
     * Copia un archivo de `Android/data` (que la app no puede leer) a su propia carpeta externa para abrirlo o
     * compartirlo. Devuelve la copia, o null.
     */
    fun copiaLegible(c: Context, ruta: String): File? {
        val dir = File(c.externalCacheDir ?: return null, "abrir")
        dir.mkdirs()
        dir.listFiles()?.forEach { if (System.currentTimeMillis() - it.lastModified() > 3_600_000L) it.delete() }
        val destino = File(dir, ruta.substringAfterLast('/'))
        val q = EnlacesBuscador::comillas
        val r = EnlacesBuscador.ejecutar("cp ${q(ruta)} ${q(destino.absolutePath)} && chmod 666 ${q(destino.absolutePath)}; echo FIN")
        return if (r != null && destino.canRead() && destino.length() > 0) destino else null
    }

    /** Borra un archivo: directamente si se puede, si no con Shizuku. */
    fun borrar(ruta: String): Boolean {
        if (File(ruta).delete()) return true
        val q = EnlacesBuscador.comillas(ruta)
        val r = EnlacesBuscador.ejecutar("rm -f $q; [ -e $q ] && echo SIGUE || echo FUERA") ?: return false
        return r.contains("FUERA")
    }
}
