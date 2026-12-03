package com.atajosbotones.app.shh.logica

import android.app.Notification
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.os.BundleCompat
import com.atajosbotones.app.shh.datos.ContactoSilenciado
import com.atajosbotones.app.shh.datos.listaNumeros
import java.text.Normalizer
import java.util.Locale

/** Comparación de remitentes con los contactos silenciados, por nombre y por número normalizado. */
object Coincidencia {
    private val marcas = Regex("\\p{Mn}+")
    private val noAlfanumerico = Regex("[^\\p{L}\\p{N} ]")
    private val espacios = Regex("\\s+")

    /** Minúsculas, sin tildes, sin emojis ni signos y con espacios simples. */
    fun normalizarNombre(texto: String): String {
        val sinTildes = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(marcas, "")
        return sinTildes.lowercase(Locale.ROOT)
            .replace(noAlfanumerico, " ")
            .replace(espacios, " ")
            .trim()
    }

    /** Solo dígitos («+34 600 11 22 33» → «34600112233»). */
    fun normalizarNumero(texto: String): String = texto.filter { it.isDigit() }

    /**
     * Dos números coinciden si sus últimas cifras son iguales (hasta 9, mínimo 7),
     * así «600112233» y «+34 600 112 233» se consideran el mismo.
     */
    fun mismosNumeros(a: String, b: String): Boolean {
        val x = normalizarNumero(a)
        val y = normalizarNumero(b)
        val n = minOf(9, x.length, y.length)
        if (n < 7) return false
        return x.takeLast(n) == y.takeLast(n)
    }

    fun buscar(
        contactos: List<ContactoSilenciado>,
        nombres: Collection<String>,
        numeros: Collection<String>,
    ): ContactoSilenciado? {
        if (contactos.isEmpty()) return null
        val nombresNorm = nombres.map { normalizarNombre(it) }.filter { it.isNotEmpty() }.toSet()
        val numerosNorm = numeros.map { normalizarNumero(it) }.filter { it.length >= 7 }
        return contactos.firstOrNull { c ->
            normalizarNombre(c.nombre) in nombresNorm ||
                c.listaNumeros().any { propio -> numerosNorm.any { mismosNumeros(propio, it) } }
        }
    }
}

/** Lo que se puede saber del remitente de una notificación. */
data class DatosRemitente(
    val nombres: Set<String>,
    val numeros: Set<String>,
    /** Remitente más probable, para mostrarlo en la bandeja. */
    val remitente: String,
    val texto: String,
)

object ExtractorRemitente {
    private val sufijoContador = Regex("\\s*\\(\\d+[^)]*\\)\\s*$")
    private val pareceNumero = Regex("^[+\\d][\\d\\s().-]{6,}$")

    fun extraer(sbn: StatusBarNotification): DatosRemitente {
        val n = sbn.notification
        val extras = n.extras
        val nombres = linkedSetOf<String>()
        val numeros = linkedSetOf<String>()

        val titulo = (extras.getCharSequence(Notification.EXTRA_TITLE)
            ?: extras.getCharSequence(Notification.EXTRA_TITLE_BIG))?.toString().orEmpty()
        var texto = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        var remitente = titulo.replace(sufijoContador, "")

        agregarTitulo(titulo, nombres, numeros)

        // Estilo de mensajería: da el remitente real del último mensaje.
        val estilo = try {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        } catch (_: Exception) {
            null
        }
        if (estilo != null) {
            val ultimo = estilo.messages.lastOrNull()
            val persona = ultimo?.person
            persona?.name?.toString()?.takeIf { it.isNotBlank() }?.let {
                nombres += it
                remitente = it
            }
            persona?.uri?.let { numeroDeUri(it)?.let(numeros::add) }
            persona?.key?.let { numeroDeIdentificador(it)?.let(numeros::add) }
            ultimo?.text?.toString()?.takeIf { it.isNotBlank() }?.let { texto = it }
            estilo.conversationTitle?.toString()?.let { agregarTitulo(it, nombres, numeros) }
        }

        // Personas asociadas (a veces llevan «tel:+34…»).
        try {
            BundleCompat.getParcelableArrayList(extras, Notification.EXTRA_PEOPLE_LIST, android.app.Person::class.java)
                ?.forEach { p ->
                    p.name?.toString()?.let { nombres += it }
                    p.uri?.let { numeroDeUri(it)?.let(numeros::add) }
                }
        } catch (_: Exception) {
        }

        // WhatsApp usa identificadores del tipo «34600112233@s.whatsapp.net».
        n.shortcutId?.let { numeroDeIdentificador(it)?.let(numeros::add) }
        sbn.tag?.let { numeroDeIdentificador(it)?.let(numeros::add) }

        return DatosRemitente(nombres, numeros, remitente.ifBlank { titulo }, texto)
    }

    private fun agregarTitulo(titulo: String, nombres: MutableSet<String>, numeros: MutableSet<String>) {
        val limpio = titulo.replace(sufijoContador, "").trim()
        if (limpio.isEmpty()) return
        nombres += limpio
        // Formatos de grupo: «Grupo: Ana» o «Ana @ Grupo».
        limpio.split(": ", " @ ").map { it.trim() }.filter { it.isNotEmpty() }.forEach { nombres += it }
        if (pareceNumero.matches(limpio)) numeros += limpio
    }

    private fun numeroDeUri(uri: String): String? = try {
        val u = Uri.parse(uri)
        if (u.scheme == "tel") u.schemeSpecificPart else null
    } catch (_: Exception) {
        null
    }

    private fun numeroDeIdentificador(id: String): String? {
        val antesArroba = id.substringBefore('@')
        if (!id.contains("@s.whatsapp.net") && !id.contains("@c.us")) return null
        val digitos = Coincidencia.normalizarNumero(antesArroba)
        return digitos.takeIf { it.length >= 7 }
    }
}
