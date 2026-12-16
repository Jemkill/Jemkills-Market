package com.atajosbotones.app.buscador

import android.Manifest
import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

enum class Tipo { APP, CONTACTO, AJUSTE, DOCUMENTO, WEB, CALCULO, AVISO }

/** Un resultado que se puede pintar y abrir. */
class Resultado(
    val tipo: Tipo,
    val titulo: String,
    val subtitulo: String? = null,
    val intent: Intent? = null,
    val app: ComponentName? = null,
    val foto: Uri? = null,
    val icono: Drawable? = null,
    val clave: String? = null,
    val telefono: String? = null,
    val extension: String? = null,
    /** Archivo del índice de todo el almacenamiento ([Indice]). */
    val ruta: String? = null,
)

class AppEntry(val etiqueta: String, val cn: ComponentName) {
    val norm = normalizar(etiqueta)
    val clave = "app:" + cn.flattenToString()
}

class AjusteEntry(val titulo: String, claves: String, val accion: String) {
    val norm = normalizar(titulo)
    val normClaves = normalizar(claves)
}

fun normalizar(s: String?): String {
    if (s == null) return ""
    return Normalizer.normalize(s, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase(Locale.ROOT)
        .trim()
}

/** 3: empieza igual · 2: empieza una palabra · 1: lo contiene · 0: no coincide. */
fun puntuar(texto: String, q: String): Int {
    if (q.isEmpty()) return 0
    if (texto.startsWith(q)) return 3
    if (texto.contains(" $q") || texto.contains("-$q") || texto.contains(".$q")) return 2
    if (texto.contains(q)) return 1
    // Varias palabras: todas tienen que aparecer.
    val partes = q.split(' ').filter { it.isNotBlank() }
    if (partes.size > 1 && partes.all { texto.contains(it) }) return 1
    return 0
}

/** Lista de apps e iconos en memoria: el servicio mantiene vivo el proceso y la búsqueda abre al instante. */
object Catalogo {
    @Volatile
    var apps: List<AppEntry> = emptyList()
        private set

    @Volatile
    var cargadas = false
        private set

    val iconos = ConcurrentHashMap<String, Drawable>()

    @Volatile
    private var cargando = false

    fun cargar(contexto: Context, alTerminar: (() -> Unit)? = null) {
        if (cargando) return
        cargando = true
        val app = contexto.applicationContext
        Thread {
            try {
                val pm = app.packageManager
                val lanzables = pm.queryIntentActivities(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0,
                )
                val lista = lanzables
                    .filter { it.activityInfo.packageName != app.packageName }
                    .map { AppEntry(it.loadLabel(pm).toString(), ComponentName(it.activityInfo.packageName, it.activityInfo.name)) }
                    .sortedBy { it.norm }
                apps = lista
                cargadas = true
                alTerminar?.invoke()
                // Iconos en segundo plano para que la cuadrícula salga ya pintada.
                for (e in lista) {
                    if (!iconos.containsKey(e.clave)) {
                        try {
                            iconos[e.clave] = pm.getActivityIcon(e.cn)
                        } catch (_: Exception) {
                        }
                    }
                }
            } finally {
                cargando = false
            }
        }.start()
    }

    fun icono(contexto: Context, e: ComponentName): Drawable? {
        val clave = "app:" + e.flattenToString()
        iconos[clave]?.let { return it }
        return try {
            contexto.packageManager.getActivityIcon(e).also { iconos[clave] = it }
        } catch (_: Exception) {
            null
        }
    }

    fun olvidarIconos() = iconos.clear()
}

object Motor {

    val ajustes: List<AjusteEntry> by lazy { construirAjustes() }

    fun usos(contexto: Context) = contexto.getSharedPreferences("uso", Context.MODE_PRIVATE)

    fun intentApp(cn: ComponentName): Intent = Intent(Intent.ACTION_MAIN)
        .addCategory(Intent.CATEGORY_LAUNCHER)
        .setComponent(cn)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)

    fun resultadoApp(e: AppEntry) = Resultado(
        Tipo.APP, e.etiqueta, "Aplicación", intentApp(e.cn), app = e.cn, clave = e.clave,
    )

    /** Apps más usadas (hasta [n]); si no hay historial, completa por orden alfabético. */
    fun sugerencias(contexto: Context, n: Int): List<AppEntry> {
        val usos = usos(contexto)
        val apps = Catalogo.apps
        val usadas = apps.filter { usos.getInt(it.clave, 0) > 0 }
            .sortedByDescending { usos.getInt(it.clave, 0) }
            .take(n)
        if (usadas.size >= n) return usadas
        return usadas + apps.filter { it !in usadas }.take(n - usadas.size)
    }

    fun buscarApps(contexto: Context, q: String): List<AppEntry> {
        val usos = usos(contexto)
        return Catalogo.apps
            .map { it to puntuar(it.norm, q) }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<AppEntry, Int>> { it.second }.thenByDescending { usos.getInt(it.first.clave, 0) })
            .map { it.first }
    }

    fun buscarAjustes(q: String, max: Int): List<Pair<AjusteEntry, Int>> = ajustes
        .map { a -> a to maxOf(puntuar(a.norm, q) * 2, if (puntuar(a.normClaves, q) > 0) 1 else 0) }
        .filter { it.second > 0 }
        .sortedByDescending { it.second }
        .take(max)

    fun resultadoAjuste(a: AjusteEntry) = Resultado(
        Tipo.AJUSTE, a.titulo, "Ajustes", Intent(a.accion), clave = "set:" + a.accion,
    )

    // ----- Contactos -----

    fun permisoContactos(contexto: Context) =
        contexto.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun buscarContactos(contexto: Context, texto: String, max: Int): List<Resultado> {
        val r = ArrayList<Resultado>()
        if (texto.isEmpty() || !permisoContactos(contexto)) return r
        val cr = contexto.contentResolver
        val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_FILTER_URI, Uri.encode(texto))
        val proy = arrayOf(
            ContactsContract.Contacts._ID,
            ContactsContract.Contacts.LOOKUP_KEY,
            ContactsContract.Contacts.DISPLAY_NAME_PRIMARY,
            ContactsContract.Contacts.PHOTO_THUMBNAIL_URI,
            ContactsContract.Contacts.HAS_PHONE_NUMBER,
        )
        try {
            cr.query(uri, proy, null, null, ContactsContract.Contacts.DISPLAY_NAME_PRIMARY)?.use { c ->
                while (c.moveToNext() && r.size < max) {
                    val id = c.getLong(0)
                    val nombre = c.getString(2) ?: continue
                    val foto = c.getString(3)?.let(Uri::parse)
                    val tel = if (c.getInt(4) > 0) primerTelefono(contexto, id) else null
                    r += Resultado(
                        Tipo.CONTACTO,
                        nombre,
                        tel ?: "Contacto",
                        Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.getLookupUri(id, c.getString(1)))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        foto = foto,
                        clave = "contact",
                        telefono = tel,
                    )
                }
            }
        } catch (_: Exception) {
        }
        return r
    }

    private fun primerTelefono(contexto: Context, id: Long): String? = try {
        contexto.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
            arrayOf(id.toString()),
            "${ContactsContract.CommonDataKinds.Phone.IS_SUPER_PRIMARY} DESC",
        )?.use { if (it.moveToFirst()) it.getString(0) else null }
    } catch (_: Exception) {
        null
    }

    // ----- Documentos -----

    fun permisoArchivos(contexto: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            contexto.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }

    fun buscarDocumentos(contexto: Context, texto: String, max: Int): List<Resultado> {
        val r = ArrayList<Resultado>()
        if (texto.length < 2 || !permisoArchivos(contexto)) return r
        val coleccion = MediaStore.Files.getContentUri("external")
        val proy = arrayOf(
            MediaStore.Files.FileColumns._ID,
            MediaStore.Files.FileColumns.DISPLAY_NAME,
            MediaStore.Files.FileColumns.MIME_TYPE,
            MediaStore.Files.FileColumns.SIZE,
            MediaStore.Files.FileColumns.DATE_MODIFIED,
            MediaStore.Files.FileColumns.RELATIVE_PATH,
        )
        val escapado = texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
        val sel = "${MediaStore.Files.FileColumns.DISPLAY_NAME} LIKE ? ESCAPE '\\' AND " +
            "${MediaStore.Files.FileColumns.MIME_TYPE} IS NOT NULL AND " +
            "${MediaStore.Files.FileColumns.SIZE} > 0 AND " +
            "${MediaStore.Files.FileColumns.DISPLAY_NAME} NOT LIKE '.%'"
        val args = arrayOf("%$escapado%")
        val orden = "${MediaStore.Files.FileColumns.DATE_MODIFIED} DESC"
        try {
            val cursor = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val b = Bundle().apply {
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION, sel)
                    putStringArray(android.content.ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, args)
                    putString(android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER, orden)
                    putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, max)
                }
                contexto.contentResolver.query(coleccion, proy, b, null)
            } else {
                contexto.contentResolver.query(coleccion, proy, sel, args, "$orden LIMIT $max")
            }
            cursor?.use { c ->
                while (c.moveToNext() && r.size < max) {
                    val id = c.getLong(0)
                    val nombre = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: "*/*"
                    val tam = c.getLong(3)
                    val fecha = c.getLong(4) * 1000
                    val carpeta = (c.getString(5) ?: "").trimEnd('/').substringAfterLast('/')
                    val uri = ContentUris.withAppendedId(coleccion, id)
                    val ext = nombre.substringAfterLast('.', "").uppercase(Locale.ROOT).take(4)
                    val sub = listOf(
                        carpeta.ifEmpty { "Almacenamiento" },
                        fechaCorta(fecha),
                        tamano(tam),
                    ).joinToString(" · ")
                    r += Resultado(
                        Tipo.DOCUMENTO,
                        nombre,
                        sub,
                        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
                        clave = "doc",
                        extension = ext,
                    )
                }
            }
        } catch (_: Exception) {
        }
        return r
    }

    private fun fechaCorta(ms: Long): String {
        if (ms <= 0) return ""
        return java.text.SimpleDateFormat("d MMM yyyy", Locale("es", "ES")).format(java.util.Date(ms))
    }

    private fun tamano(b: Long): String = when {
        b >= 1L shl 30 -> String.format(Locale("es", "ES"), "%.1f GB", b / (1L shl 30).toDouble())
        b >= 1L shl 20 -> String.format(Locale("es", "ES"), "%.1f MB", b / (1L shl 20).toDouble())
        b >= 1L shl 10 -> "${b / 1024} KB"
        else -> "$b B"
    }

    // ----- Web -----

    fun resultadosWeb(texto: String): List<Resultado> {
        val q = Uri.encode(texto)
        return listOf(
            Resultado(
                Tipo.WEB, "Buscar «$texto» en Google", "Navegador",
                Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clave = "web",
            ),
            Resultado(
                Tipo.WEB, "«$texto» en YouTube", "YouTube",
                Intent(Intent.ACTION_SEARCH).setPackage(YOUTUBE).putExtra("query", texto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clave = "youtube",
            ),
            Resultado(
                Tipo.WEB, "«$texto» en Play Store", "Play Store",
                Intent(Intent.ACTION_VIEW, Uri.parse("market://search?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                clave = "play",
            ),
        )
    }

    /** Alternativa web si la app (YouTube / Play Store) no está instalada. */
    fun alternativaWeb(r: Resultado, texto: String): Intent? {
        val q = Uri.encode(texto)
        return when (r.clave) {
            "youtube" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=$q"))
            "play" -> Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/search?q=$q"))
            else -> if (r.clave?.startsWith("set:") == true) Intent(Settings.ACTION_SETTINGS) else null
        }?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    const val YOUTUBE = "com.google.android.youtube"

    // ----- Calculadora -----

    private val soloCuenta = Regex("^[0-9.,+\\-*/x×÷^%()\\s]+$")

    /** Si el texto es una cuenta («12*3+4», «20% de 50» no), devuelve el resultado formateado. */
    fun calcular(texto: String): String? {
        val t = texto.trim()
        if (t.length < 2 || !soloCuenta.matches(t)) return null
        if (!t.any { it.isDigit() } || !t.any { it in "+-*/x×÷^%" }) return null
        val v = Calculadora(t).evaluar() ?: return null
        if (v.isNaN() || v.isInfinite()) return null
        val simbolos = DecimalFormatSymbols(Locale("es", "ES"))
        return DecimalFormat("#,##0.##########", simbolos).format(v)
    }

    private class Calculadora(texto: String) {
        // Coma decimal (12,5) y «x» o «×» como multiplicación.
        private val s = texto.replace(" ", "").replace(',', '.')
            .replace('x', '*').replace('×', '*').replace('÷', '/')
        private var i = 0

        fun evaluar(): Double? = try {
            val v = suma()
            if (i != s.length) null else v
        } catch (_: Exception) {
            null
        }

        private fun suma(): Double {
            var v = producto()
            while (i < s.length && (s[i] == '+' || s[i] == '-')) {
                val op = s[i++]
                val d = producto()
                v = if (op == '+') v + d else v - d
            }
            return v
        }

        private fun producto(): Double {
            var v = potencia()
            while (i < s.length && (s[i] == '*' || s[i] == '/')) {
                val op = s[i++]
                val d = potencia()
                v = if (op == '*') v * d else v / d
            }
            return v
        }

        private fun potencia(): Double {
            val b = unario()
            if (i < s.length && s[i] == '^') {
                i++
                return Math.pow(b, potencia())
            }
            return b
        }

        private fun unario(): Double {
            if (i < s.length && s[i] == '-') { i++; return -unario() }
            if (i < s.length && s[i] == '+') { i++; return unario() }
            var v = atomo()
            while (i < s.length && s[i] == '%') { i++; v /= 100.0 }
            return v
        }

        private fun atomo(): Double {
            if (i < s.length && s[i] == '(') {
                i++
                val v = suma()
                if (i < s.length && s[i] == ')') i++ else throw IllegalStateException()
                return v
            }
            val ini = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            if (ini == i) throw IllegalStateException()
            return s.substring(ini, i).toDouble()
        }
    }

    // ----- Catálogo de ajustes del sistema -----

    private fun construirAjustes(): List<AjusteEntry> = listOf(
        AjusteEntry("Wi-Fi", "wifi internet red inalambrica", Settings.ACTION_WIFI_SETTINGS),
        AjusteEntry("Bluetooth", "auriculares altavoz emparejar reloj", Settings.ACTION_BLUETOOTH_SETTINGS),
        AjusteEntry("Tarjetas SIM y redes móviles", "datos moviles sim red 4g 5g roaming operador", Settings.ACTION_DATA_ROAMING_SETTINGS),
        AjusteEntry("Uso de datos", "consumo megas gigas", Settings.ACTION_DATA_USAGE_SETTINGS),
        AjusteEntry("Modo avión", "avion conexiones vuelo", Settings.ACTION_AIRPLANE_MODE_SETTINGS),
        AjusteEntry("Conexión compartida", "zona wifi hotspot anclaje punto de acceso compartir internet", "android.settings.TETHER_SETTINGS"),
        AjusteEntry("Más opciones de conexión", "conexiones vpn", Settings.ACTION_WIRELESS_SETTINGS),
        AjusteEntry("VPN", "red privada", Settings.ACTION_VPN_SETTINGS),
        AjusteEntry("NFC", "pago contactless sin contacto", Settings.ACTION_NFC_SETTINGS),
        AjusteEntry("Enviar pantalla", "cast proyectar chromecast tv", Settings.ACTION_CAST_SETTINGS),
        AjusteEntry("Pantalla", "brillo tamaño letra fuente resolucion tasa de refresco hz", Settings.ACTION_DISPLAY_SETTINGS),
        AjusteEntry("Modo oscuro", "tema oscuro noche negro", "android.settings.DARK_THEME_SETTINGS"),
        AjusteEntry("Luz nocturna", "lectura filtro luz azul", "android.settings.NIGHT_DISPLAY_SETTINGS"),
        AjusteEntry("Fondo de pantalla", "wallpaper tema fondo", Intent.ACTION_SET_WALLPAPER),
        AjusteEntry("Sonido y vibración", "volumen tono timbre silencio vibrar", Settings.ACTION_SOUND_SETTINGS),
        AjusteEntry("No molestar", "silencio dnd concentracion", "android.settings.ZEN_MODE_SETTINGS"),
        AjusteEntry("Notificaciones", "avisos alertas barra de estado", "android.settings.NOTIFICATION_SETTINGS"),
        AjusteEntry("Batería", "energia carga duracion", Intent.ACTION_POWER_USAGE_SUMMARY),
        AjusteEntry("Ahorro de batería", "ahorro energia bateria baja", Settings.ACTION_BATTERY_SAVER_SETTINGS),
        AjusteEntry("Aplicaciones", "apps administrar desinstalar permisos", Settings.ACTION_APPLICATION_SETTINGS),
        AjusteEntry("Todas las aplicaciones", "apps instaladas lista administrar", Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS),
        AjusteEntry("Apps predeterminadas", "navegador asistente digital por defecto launcher", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS),
        AjusteEntry("Asistente y entrada de voz", "asistente digital voz", Settings.ACTION_VOICE_INPUT_SETTINGS),
        AjusteEntry("Almacenamiento", "espacio memoria limpiar", Settings.ACTION_INTERNAL_STORAGE_SETTINGS),
        AjusteEntry("Ubicación", "gps localizacion", Settings.ACTION_LOCATION_SOURCE_SETTINGS),
        AjusteEntry("Seguridad", "huella bloqueo pin contraseña patron desbloqueo", Settings.ACTION_SECURITY_SETTINGS),
        AjusteEntry("Huella y desbloqueo facial", "huella dactilar biometria cara", Settings.ACTION_BIOMETRIC_ENROLL),
        AjusteEntry("Privacidad", "permisos", Settings.ACTION_PRIVACY_SETTINGS),
        AjusteEntry("Cuentas y sincronización", "google xiaomi outlook cuenta", Settings.ACTION_SYNC_SETTINGS),
        AjusteEntry("Usuarios", "invitado perfiles", "android.settings.USER_SETTINGS"),
        AjusteEntry("Idioma", "idioma region", Settings.ACTION_LOCALE_SETTINGS),
        AjusteEntry("Teclado", "gboard metodo de entrada idioma teclado", Settings.ACTION_INPUT_METHOD_SETTINGS),
        AjusteEntry("Fecha y hora", "reloj zona horaria", Settings.ACTION_DATE_SETTINGS),
        AjusteEntry("Accesibilidad", "lector de pantalla talkback ampliacion", Settings.ACTION_ACCESSIBILITY_SETTINGS),
        AjusteEntry("Impresión", "imprimir impresora", Settings.ACTION_PRINT_SETTINGS),
        AjusteEntry("Salvapantallas", "protector pantalla daydream", Settings.ACTION_DREAM_SETTINGS),
        AjusteEntry("Opciones de desarrollador", "depuracion usb adb animaciones", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
        AjusteEntry("Sobre el teléfono", "version hyperos miui android informacion modelo", Settings.ACTION_DEVICE_INFO_SETTINGS),
        AjusteEntry("Ajustes", "configuracion", Settings.ACTION_SETTINGS),
    )
}
