package com.atajosbotones.app.escudo

/**
 * Lectura y construcción de los paquetes que pasan por la VPN: IPv4 + UDP + DNS.
 * Solo lo necesario para contestar consultas DNS; el resto de tráfico no entra en la VPN.
 */
object Paquetes {

    const val TIPO_A = 1
    const val TIPO_AAAA = 28

    /** Consulta DNS sacada de un paquete IPv4/UDP. */
    class Consulta(
        val ipOrigen: ByteArray,
        val ipDestino: ByteArray,
        val puertoOrigen: Int,
        val puertoDestino: Int,
        /** Mensaje DNS completo (cabecera + pregunta + extras). */
        val dns: ByteArray,
        val dominio: String,
        val tipo: Int,
        /** Dónde acaba la sección de pregunta dentro de [dns]. */
        val finPregunta: Int,
    )

    /** Devuelve la consulta si el paquete es IPv4/UDP al puerto 53 con una pregunta DNS válida. */
    fun leer(p: ByteArray, largo: Int): Consulta? {
        if (largo < 20 || (p[0].toInt() shr 4) != 4) return null
        val ihl = (p[0].toInt() and 0x0F) * 4
        if (p[9].toInt() != 17 || largo < ihl + 8) return null // 17 = UDP
        // Paquetes fragmentados: no se esperan para DNS, se descartan.
        val frag = u16(p, 6)
        if (frag and 0x3FFF != 0) return null
        val total = minOf(u16(p, 2), largo)
        val puertoOrigen = u16(p, ihl)
        val puertoDestino = u16(p, ihl + 2)
        if (puertoDestino != 53) return null
        val ini = ihl + 8
        val dnsLargo = minOf(u16(p, ihl + 4) - 8, total - ini)
        if (dnsLargo < 12) return null
        val dns = p.copyOfRange(ini, ini + dnsLargo)
        if (dns[2].toInt() and 0x80 != 0) return null // es una respuesta, no una pregunta
        if (u16(dns, 4) < 1) return null
        // Nombre de la pregunta: etiquetas <largo><texto>... terminadas en 0 (en preguntas no hay punteros).
        val sb = StringBuilder()
        var i = 12
        while (true) {
            if (i >= dns.size) return null
            val n = dns[i].toInt() and 0xFF
            if (n == 0) { i++; break }
            if (n and 0xC0 != 0 || i + 1 + n > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (k in 1..n) sb.append((dns[i + k].toInt() and 0xFF).toChar())
            i += 1 + n
        }
        if (i + 4 > dns.size) return null
        val tipo = u16(dns, i)
        return Consulta(
            p.copyOfRange(12, 16), p.copyOfRange(16, 20), puertoOrigen, puertoDestino,
            dns, sb.toString().lowercase(), tipo, i + 4,
        )
    }

    /**
     * Respuesta para un dominio bloqueado: A → 0.0.0.0, AAAA → ::, otros tipos sin respuesta.
     * Contestar con una dirección nula hace que las apps fallen al momento en lugar de reintentar.
     */
    fun respuestaBloqueo(c: Consulta): ByteArray {
        val q = c.dns
        val respuestaIp = when (c.tipo) {
            TIPO_A -> ByteArray(4)
            TIPO_AAAA -> ByteArray(16)
            else -> null
        }
        val out = java.io.ByteArrayOutputStream(c.finPregunta + 32)
        out.write(q, 0, 2) // mismo id
        val rd = q[2].toInt() and 0x01
        val opcode = q[2].toInt() and 0x78
        out.write(0x80 or opcode or 0x04 or rd) // QR=1, AA=1, RD copiado
        out.write(0x80) // RA=1, RCODE=0
        out.write(0); out.write(1) // 1 pregunta
        out.write(0); out.write(if (respuestaIp != null) 1 else 0)
        out.write(0); out.write(0)
        out.write(0); out.write(0) // sin EDNS en la respuesta
        out.write(q, 12, c.finPregunta - 12)
        if (respuestaIp != null) {
            out.write(0xC0); out.write(12) // puntero al nombre de la pregunta
            out.write(c.tipo shr 8); out.write(c.tipo and 0xFF)
            out.write(0); out.write(1) // clase IN
            out.write(0); out.write(0); out.write(0); out.write(60) // TTL 60 s: si se permite, vuelve a funcionar enseguida
            out.write(0); out.write(respuestaIp.size)
            out.write(respuestaIp)
        }
        return out.toByteArray()
    }

    /** Respuesta de error SERVFAIL (cuando el DNS de salida no contesta). */
    fun respuestaFallo(c: Consulta): ByteArray {
        val q = c.dns
        val r = q.copyOf(c.finPregunta)
        r[2] = (0x80 or (q[2].toInt() and 0x79)).toByte()
        r[3] = 0x82.toByte() // RA=1, RCODE=2
        r[6] = 0; r[7] = 0; r[8] = 0; r[9] = 0; r[10] = 0; r[11] = 0
        return r
    }

    /** Envuelve un mensaje DNS en un paquete IPv4/UDP de vuelta hacia quien preguntó. */
    fun envolver(c: Consulta, dns: ByteArray, largoDns: Int = dns.size): ByteArray {
        val total = 20 + 8 + largoDns
        val p = ByteArray(total)
        p[0] = 0x45
        put16(p, 2, total)
        p[8] = 64 // TTL
        p[9] = 17 // UDP
        System.arraycopy(c.ipDestino, 0, p, 12, 4) // origen = el «servidor DNS» de la VPN
        System.arraycopy(c.ipOrigen, 0, p, 16, 4)
        put16(p, 10, sumaControl(p, 0, 20))
        put16(p, 20, c.puertoDestino)
        put16(p, 22, c.puertoOrigen)
        put16(p, 24, 8 + largoDns)
        // Suma de control UDP = 0: opcional en IPv4.
        System.arraycopy(dns, 0, p, 28, largoDns)
        return p
    }

    private fun sumaControl(b: ByteArray, ini: Int, n: Int): Int {
        var s = 0
        var i = ini
        while (i < ini + n) {
            s += u16(b, i)
            i += 2
        }
        while (s shr 16 != 0) s = (s and 0xFFFF) + (s shr 16)
        return s.inv() and 0xFFFF
    }

    private fun u16(b: ByteArray, i: Int) = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)

    private fun put16(b: ByteArray, i: Int, v: Int) {
        b[i] = (v shr 8).toByte()
        b[i + 1] = v.toByte()
    }
}
