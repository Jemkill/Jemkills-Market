package com.atajosbotones.app.escudo

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean

/** Listas de bloqueo públicas: descarga, interpretación y compilación al formato de [Filtro]. */
object Listas {

    class Fuente(val id: String, val nombre: String, val descripcion: String, val url: String, val porDefecto: Boolean)

    val FUENTES = listOf(
        Fuente(
            "stevenblack", "StevenBlack", "Publicidad y rastreadores. Equilibrada, rompe muy poco.",
            "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts", true,
        ),
        Fuente(
            "adguard", "AdGuard DNS", "La que usa el DNS de AdGuard. Muy completa para apps móviles.",
            "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt", true,
        ),
        Fuente(
            "hagezi_pro", "HaGeZi Pro", "Más agresiva: también telemetría y métricas. Puede romper alguna web.",
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/pro.txt", false,
        ),
        Fuente(
            "hagezi_tif", "HaGeZi Amenazas", "Malware, phishing y estafas.",
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/tif.mini.txt", false,
        ),
        Fuente(
            "xiaomi", "Telemetría Xiaomi", "Rastreo propio de Xiaomi/HyperOS (anuncios del sistema).",
            "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/native.xiaomi.txt", false,
        ),
        // Telemetría propia de otros fabricantes y servicios (listas «native» de HaGeZi).
        nativa("samsung", "Telemetría Samsung", "Rastreo de One UI y de las apps de Samsung."),
        nativa("huawei", "Telemetría Huawei / Honor", "Rastreo de EMUI, HarmonyOS y los servicios de Huawei."),
        nativa("oppo-realme", "Telemetría OPPO / Realme / OnePlus", "Rastreo de ColorOS, realme UI y OxygenOS."),
        nativa("vivo", "Telemetría Vivo", "Rastreo de Funtouch OS / OriginOS."),
        nativa("apple", "Telemetría Apple", "Métricas y rastreo de Apple (útil si usas apps o servicios de Apple)."),
        nativa("amazon", "Telemetría Amazon", "Métricas de las apps de Amazon, Alexa y Fire TV."),
        nativa("winoffice", "Telemetría Microsoft", "Métricas de Windows, Office y las apps de Microsoft."),
        nativa("tiktok", "Telemetría TikTok", "Rastreo y métricas de TikTok. No quita sus anuncios."),
    )

    private fun nativa(id: String, nombre: String, descripcion: String) = Fuente(
        "native_$id", nombre, descripcion,
        "https://raw.githubusercontent.com/hagezi/dns-blocklists/main/wildcard/native.$id.txt", false,
    )

    /** Listas activas: las elegidas por el usuario o, si nunca ha tocado nada, las de por defecto. */
    fun activas(c: Context): Set<String> =
        if (Prefs.p(c).contains(Prefs.LISTAS_ACTIVAS)) Prefs.set(c, Prefs.LISTAS_ACTIVAS)
        else FUENTES.filter { it.porDefecto }.map { it.id }.toSet()

    /** URLs que hay que descargar: las fuentes activas más las que ha añadido el usuario. */
    fun urls(c: Context): List<String> {
        val act = activas(c)
        return FUENTES.filter { it.id in act }.map { it.url } + Prefs.set(c, Prefs.LISTAS_PROPIAS).sorted()
    }

    private val enCurso = AtomicBoolean(false)
    val actualizando get() = enCurso.get()

    /**
     * Descarga todas las listas y las pone en uso. Bloquea el hilo: llamar en segundo plano.
     * Devuelve un texto de error si alguna lista falló (las que sí se bajaron se usan igualmente).
     */
    fun actualizar(c: Context): String? {
        if (!enCurso.compareAndSet(false, true)) return null
        try {
            val bloqueo = Hashes()
            val excep = Hashes()
            val errores = mutableListOf<String>()
            val urls = urls(c)
            for (u in urls) {
                try {
                    descargar(u, bloqueo, excep)
                } catch (e: Exception) {
                    errores += "${runCatching { URL(u).host }.getOrDefault(u)}: ${e.message ?: e.javaClass.simpleName}"
                }
            }
            // Si todo falló (sin conexión), se conservan las listas anteriores.
            if (urls.isNotEmpty() && errores.size == urls.size) {
                val msg = errores.joinToString("\n")
                Prefs.setS(c, Prefs.ERROR_LISTAS, msg)
                return msg
            }
            val b = bloqueo.ordenados()
            Filtro.guardar(c, b, excep.ordenados())
            Prefs.setL(c, Prefs.ULTIMA_ACTUALIZACION, System.currentTimeMillis())
            Prefs.setL(c, Prefs.DOMINIOS_EN_LISTAS, b.size.toLong())
            val msg = errores.joinToString("\n")
            Prefs.setS(c, Prefs.ERROR_LISTAS, msg)
            return msg.ifEmpty { null }
        } finally {
            enCurso.set(false)
        }
    }

    private fun descargar(url: String, bloqueo: Hashes, excep: Hashes) {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 15_000
        con.readTimeout = 30_000
        con.setRequestProperty("User-Agent", "Escudo-Android")
        try {
            if (con.responseCode !in 200..299) throw Exception("HTTP ${con.responseCode}")
            BufferedReader(InputStreamReader(con.inputStream, Charsets.UTF_8), 64 * 1024).useLines { lineas ->
                for (l in lineas) {
                    val r = interpretar(l) ?: continue
                    if (r.second) excep.add(Filtro.hash(r.first)) else bloqueo.add(Filtro.hash(r.first))
                }
            }
        } finally {
            con.disconnect()
        }
    }

    private val IPS_HOSTS = setOf("0.0.0.0", "127.0.0.1", "::", "::0", "::1", "0", "255.255.255.255")
    private val IGNORAR = setOf(
        "localhost", "localhost.localdomain", "local", "broadcasthost", "ip6-localhost",
        "ip6-loopback", "ip6-localnet", "ip6-mcastprefix", "ip6-allnodes", "ip6-allrouters",
        "ip6-allhosts", "0.0.0.0",
    )

    /**
     * Interpreta una línea de lista en cualquiera de los formatos habituales y devuelve
     * (dominio, esExcepción), o null si la línea no es una regla de dominio.
     * - hosts: `0.0.0.0 ads.ejemplo.com`
     * - dominio suelto: `ads.ejemplo.com` o `*.ads.ejemplo.com`
     * - Adblock: `||ads.ejemplo.com^`, `||ads.ejemplo.com^$important` y excepciones `@@||...^`
     */
    fun interpretar(linea: String): Pair<String, Boolean>? {
        var l = linea.trim()
        if (l.isEmpty() || l[0] == '#' || l[0] == '!' || l[0] == '[') return null
        var excepcion = false
        if (l.startsWith("@@")) {
            excepcion = true
            l = l.substring(2)
        }
        val dominio: String
        if (l.startsWith("||")) {
            val fin = l.indexOf('^')
            if (fin < 0) return null
            val modificadores = l.substring(fin + 1)
            // Solo reglas que afectan a todo el dominio; las de rutas, clientes concretos, etc. no aplican a DNS.
            if (modificadores.isNotEmpty() && modificadores != "\$important" && modificadores != "|") return null
            dominio = l.substring(2, fin)
        } else {
            if (excepcion) return null
            val sinComentario = l.substringBefore('#').trim()
            val partes = sinComentario.split(' ', '\t').filter { it.isNotEmpty() }
            dominio = when {
                partes.size >= 2 && partes[0] in IPS_HOSTS -> partes[1]
                partes.size == 1 -> partes[0].removePrefix("*.")
                else -> return null
            }
        }
        val d = dominio.lowercase().trimEnd('.')
        if (d in IGNORAR || '.' !in d) return null
        for (ch in d) {
            if (!(ch in 'a'..'z' || ch in '0'..'9' || ch == '.' || ch == '-' || ch == '_')) return null
        }
        return d to excepcion
    }

    /** Lista de hashes que crece sin crear un objeto por dominio. */
    private class Hashes {
        private var datos = LongArray(1 shl 16)
        private var n = 0
        fun add(h: Long) {
            if (n == datos.size) datos = datos.copyOf(n * 2)
            datos[n++] = h
        }
        /** Ordenados y sin repetidos, listos para búsqueda binaria. */
        fun ordenados(): LongArray {
            val a = datos.copyOf(n)
            a.sort()
            var u = 0
            for (i in a.indices) if (i == 0 || a[i] != a[u - 1]) a[u++] = a[i]
            return a.copyOf(u)
        }
    }
}
