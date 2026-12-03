package com.atajosbotones.app.escudo

import android.content.Context
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decide si un dominio se bloquea.
 *
 * Las listas descargadas pueden tener cientos de miles de dominios. Guardarlos como `String` en un
 * `HashSet` ocuparía decenas de MB en el servicio, así que se guarda un hash de 64 bits de cada uno en
 * un `LongArray` ordenado (8 bytes por dominio) y se busca con búsqueda binaria. Con 64 bits la
 * probabilidad de bloquear un dominio por error es despreciable.
 *
 * Un dominio se bloquea si él o cualquier dominio padre está en la lista (`ads.ejemplo.com` cae si
 * está `ejemplo.com`). Prioridad, de más a menos:
 * 1. Permitidos por el usuario.
 * 2. Bloqueados por el usuario (y servidores de DNS cifrado, si esa opción está activa).
 * 3. Excepciones de las listas (`@@||dominio^`).
 * 4. Dominios de las listas.
 */
object Filtro {

    /** Servidores de DNS cifrado (DoH/DoT) conocidos. Si las apps los usan, se saltan el filtro. */
    val SERVIDORES_DNS_CIFRADO = setOf(
        "dns.google", "dns.google.com", "8888.google",
        "cloudflare-dns.com", "mozilla.cloudflare-dns.com", "chrome.cloudflare-dns.com",
        "one.one.one.one", "1dot1dot1dot1.cloudflare-dns.com", "security.cloudflare-dns.com",
        "family.cloudflare-dns.com",
        "dns.quad9.net", "dns9.quad9.net", "dns10.quad9.net", "dns11.quad9.net",
        "doh.opendns.com", "doh.familyshield.opendns.com", "dns.umbrella.com",
        "dns.adguard.com", "dns.adguard-dns.com", "dns-unfiltered.adguard.com",
        "dns.nextdns.io", "doh.cleanbrowsing.org", "doh.dns.sb", "dns.sb",
        "doh.mullvad.net", "dns.mullvad.net", "dns.controld.com", "freedns.controld.com",
        "doh.xfinity.com", "dns.alidns.com", "doh.pub", "dns.twnic.tw",
        "use-application-dns.net", // Firefox desactiva su DoH automático si este dominio no resuelve.
    )

    @Volatile private var listas = LongArray(0)
    @Volatile private var excepciones = LongArray(0)
    @Volatile private var permitidos: Set<String> = emptySet()
    @Volatile private var bloqueados: Set<String> = emptySet()

    val dominiosEnListas get() = listas.size

    @Volatile var cargado = false
        private set

    private fun archivo(c: Context, nombre: String) = File(c.filesDir, nombre)

    /** Lee de disco las listas ya compiladas y los ajustes del usuario. */
    fun cargar(c: Context) {
        listas = leer(archivo(c, "bloqueo.bin"))
        excepciones = leer(archivo(c, "excepciones.bin"))
        cargarUsuario(c)
        cargado = true
    }

    /** Recarga solo los dominios que el usuario ha permitido o bloqueado a mano. Es instantáneo. */
    fun cargarUsuario(c: Context) {
        permitidos = Prefs.set(c, Prefs.PERMITIDOS)
        bloqueados = Prefs.set(c, Prefs.BLOQUEADOS).also {
            if (Prefs.bloquearDoh(c)) it.addAll(SERVIDORES_DNS_CIFRADO)
        }
    }

    /** Guarda en disco las listas recién descargadas y las pone en uso sin reiniciar la VPN. */
    fun guardar(c: Context, bloqueo: LongArray, excep: LongArray) {
        escribir(archivo(c, "bloqueo.bin"), bloqueo)
        escribir(archivo(c, "excepciones.bin"), excep)
        listas = bloqueo
        excepciones = excep
    }

    fun bloqueado(dominio: String): Boolean {
        val d = dominio.lowercase().trimEnd('.')
        if (d.isEmpty()) return false
        if (algunPadre(d) { it in permitidos }) return false
        if (algunPadre(d) { it in bloqueados }) return true
        val excep = excepciones
        val lista = listas
        if (excep.isNotEmpty() && algunPadre(d) { excep.binarySearch(hash(it)) >= 0 }) return false
        return lista.isNotEmpty() && algunPadre(d) { lista.binarySearch(hash(it)) >= 0 }
    }

    /** Prueba el dominio y cada uno de sus padres: `a.b.c.com`, `b.c.com`, `c.com` (no `com`). */
    private inline fun algunPadre(d: String, prueba: (String) -> Boolean): Boolean {
        var desde = 0
        while (true) {
            val resto = if (desde == 0) d else d.substring(desde)
            val punto = resto.indexOf('.')
            if (punto < 0) return desde == 0 && prueba(resto) // dominio sin punto: solo él mismo
            if (prueba(resto)) return true
            desde += punto + 1
        }
    }

    /** FNV-1a de 64 bits sobre los caracteres del dominio (ya en minúsculas). */
    fun hash(s: String): Long {
        var h = -0x340d631b7bdddcdbL // 0xcbf29ce484222325
        for (ch in s) {
            h = h xor ch.code.toLong()
            h *= 0x100000001b3L
        }
        return h
    }

    private fun leer(f: File): LongArray {
        if (!f.exists()) return LongArray(0)
        return try {
            val bytes = f.readBytes()
            val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asLongBuffer()
            LongArray(buf.remaining()).also { buf.get(it) }
        } catch (e: Exception) {
            LongArray(0)
        }
    }

    private fun escribir(f: File, datos: LongArray) {
        val buf = ByteBuffer.allocate(datos.size * 8).order(ByteOrder.LITTLE_ENDIAN)
        buf.asLongBuffer().put(datos)
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(buf.array())
        if (!tmp.renameTo(f)) {
            f.delete()
            tmp.renameTo(f)
        }
    }
}
