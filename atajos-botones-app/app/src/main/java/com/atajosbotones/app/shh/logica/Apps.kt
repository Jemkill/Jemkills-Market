package com.atajosbotones.app.shh.logica

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CallLog
import android.provider.Telephony
import android.telephony.PhoneNumberUtils
import android.telephony.TelephonyManager
import com.atajosbotones.app.shh.datos.EventoSilenciado
import java.util.Locale

/** Origen de lo que se silencia. */
enum class Origen(val etiqueta: String) {
    WHATSAPP("WhatsApp"),
    WHATSAPP_BUSINESS("WhatsApp Business"),
    TELEGRAM("Telegram"),
    SMS("SMS"),
    LLAMADA("Llamada"),
    ;

    companion object {
        fun de(nombre: String): Origen? = entries.firstOrNull { it.name == nombre }
    }
}

object Apps {
    const val WHATSAPP = "com.whatsapp"
    const val WHATSAPP_BUSINESS = "com.whatsapp.w4b"
    val TELEGRAM = setOf(
        "org.telegram.messenger",
        "org.telegram.messenger.web",
        "org.telegram.messenger.beta",
    )

    /** Devuelve el origen si el paquete es una de las apps vigiladas; null en otro caso. */
    fun origenDe(contexto: Context, paquete: String): Origen? = when (paquete) {
        WHATSAPP -> Origen.WHATSAPP
        WHATSAPP_BUSINESS -> Origen.WHATSAPP_BUSINESS
        in TELEGRAM -> Origen.TELEGRAM
        else -> if (paquete == smsPorDefecto(contexto)) Origen.SMS else null
    }

    private fun smsPorDefecto(contexto: Context): String? = try {
        Telephony.Sms.getDefaultSmsPackage(contexto)
    } catch (_: Exception) {
        null
    }

    /** Número en formato internacional sin «+» (p. ej. 34600112233). */
    private fun internacional(contexto: Context, numero: String?): String? {
        if (numero == null) return null
        val digitos = Coincidencia.normalizarNumero(numero)
        if (digitos.length < 7) return null
        if (numero.trim().startsWith("+") || digitos.length > 9) return digitos.removePrefix("00")
        val pais = paisPorDefecto(contexto)
        val e164 = PhoneNumberUtils.formatNumberToE164(digitos, pais)
        return e164?.let { Coincidencia.normalizarNumero(it) } ?: digitos
    }

    private fun paisPorDefecto(contexto: Context): String {
        val tm = contexto.getSystemService(TelephonyManager::class.java)
        val iso = listOfNotNull(tm?.networkCountryIso, tm?.simCountryIso, Locale.getDefault().country)
            .firstOrNull { it.isNotBlank() }
        return (iso ?: "ES").uppercase(Locale.ROOT)
    }

    /** Abre la conversación (o el registro de llamadas) del evento. Devuelve false si no se pudo. */
    fun abrirConversacion(contexto: Context, evento: EventoSilenciado): Boolean {
        val origen = Origen.de(evento.origen)
        val intl = internacional(contexto, evento.numero)
        val candidatos = buildList {
            when (origen) {
                Origen.WHATSAPP, Origen.WHATSAPP_BUSINESS -> if (intl != null) {
                    add(Intent(Intent.ACTION_VIEW, Uri.parse("whatsapp://send?phone=$intl")).setPackage(evento.paquete))
                    add(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$intl")).setPackage(evento.paquete))
                }
                Origen.TELEGRAM -> if (intl != null) {
                    add(Intent(Intent.ACTION_VIEW, Uri.parse("tg://resolve?phone=$intl")).setPackage(evento.paquete))
                }
                Origen.SMS -> evento.numero?.let {
                    add(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(it)}")))
                }
                Origen.LLAMADA -> {
                    add(Intent(Intent.ACTION_VIEW, CallLog.Calls.CONTENT_URI))
                    evento.numero?.let { add(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(it)}"))) }
                }
                null -> Unit
            }
            if (evento.paquete.isNotEmpty()) {
                contexto.packageManager.getLaunchIntentForPackage(evento.paquete)?.let { add(it) }
            }
        }
        for (intent in candidatos) {
            try {
                contexto.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return true
            } catch (_: ActivityNotFoundException) {
            } catch (_: SecurityException) {
            }
        }
        return false
    }
}
