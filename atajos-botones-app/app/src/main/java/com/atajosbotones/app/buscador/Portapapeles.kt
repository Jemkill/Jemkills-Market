package com.atajosbotones.app.buscador

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.util.Patterns

/**
 * El portapapeles inteligente del Buscador: al abrirlo con el cuadro vacío, mira lo último que copiaste y, si es un
 * enlace, un teléfono, un correo, un número de seguimiento o una dirección, ofrece lo que tiene sentido hacer con ello.
 * Solo se lee al abrir el Buscador (Android no deja leerlo a quien no está delante), así que no gasta nada.
 */
object Portapapeles {
    enum class Clase { ENLACE, TELEFONO, CORREO, SEGUIMIENTO, DIRECCION, TEXTO }

    data class Accion(val texto: String, val intent: Intent)

    data class Contenido(val texto: String, val clase: Clase, val acciones: List<Accion>)

    /** Lo copiado hace más de esto no se ofrece (como en iOS, solo lo reciente). */
    private const val VIGENCIA = 10 * 60_000L

    fun leer(c: Context): Contenido? {
        val cm = c.getSystemService(ClipboardManager::class.java) ?: return null
        val clip = try {
            cm.primaryClip
        } catch (_: Exception) {
            null
        } ?: return null
        val cuando = clip.description?.timestamp ?: 0L
        if (cuando > 0 && System.currentTimeMillis() - cuando > VIGENCIA) return null
        // Contraseñas y otros textos marcados como sensibles no se enseñan.
        if (clip.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE") == true) return null
        val texto = clip.getItemAt(0)?.coerceToText(c)?.toString()?.trim().orEmpty()
        if (texto.isEmpty() || texto.length > 2_000) return null
        return clasificar(texto)
    }

    fun clasificar(texto: String): Contenido {
        val una = texto.lineSequence().first().trim()
        val solo = texto.lines().size == 1

        // Enlace
        val url = Patterns.WEB_URL.matcher(texto).let { m -> if (m.find()) m.group() else null }
        if (url != null && (solo || url.length > texto.length / 2)) {
            val u = if (url.startsWith("http", ignoreCase = true)) url else "https://$url"
            return Contenido(
                url, Clase.ENLACE,
                listOf(
                    Accion("Abrir", Intent(Intent.ACTION_VIEW, Uri.parse(u))),
                    Accion("Compartir", compartir(u)),
                ),
            )
        }
        // Correo
        if (solo && Patterns.EMAIL_ADDRESS.matcher(una).matches()) {
            return Contenido(
                una, Clase.CORREO,
                listOf(
                    Accion("Escribir", Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$una"))),
                    Accion("Añadir a contactos", nuevoContacto().putExtra(ContactsContract.Intents.Insert.EMAIL, una)),
                ),
            )
        }
        // Teléfono (de 9 a 15 cifras, con prefijo, espacios o guiones)
        val cifras = una.filter { it.isDigit() }
        if (solo && cifras.length in 9..15 && una.matches(Regex("""[+()\d\s.\-]{9,22}"""))) {
            val tel = una.filter { it.isDigit() || it == '+' }
            return Contenido(
                una, Clase.TELEFONO,
                listOf(
                    Accion("Llamar", Intent(Intent.ACTION_DIAL, Uri.parse("tel:$tel"))),
                    Accion("WhatsApp", Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + tel.removePrefix("+").let { if (it.length == 9) "34$it" else it }))),
                    Accion("Mensaje", Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$tel"))),
                    Accion("Añadir a contactos", nuevoContacto().putExtra(ContactsContract.Intents.Insert.PHONE, tel)),
                ),
            )
        }
        // Número de seguimiento de un paquete
        seguimiento(una.replace(" ", ""))?.let { (codigo, empresa, web) ->
            return Contenido(
                codigo, Clase.SEGUIMIENTO,
                listOfNotNull(
                    web?.let { Accion("Seguir en $empresa", Intent(Intent.ACTION_VIEW, Uri.parse(it))) },
                    Accion("Buscar el envío", Intent(Intent.ACTION_VIEW, Uri.parse("https://parcelsapp.com/es/tracking/" + Uri.encode(codigo)))),
                ),
            )
        }
        // Dirección (calle, avenida… con un número)
        if (texto.length < 160 && Regex("""(?i)\b(c/|calle|avda\.?|avenida|plaza|pza\.?|paseo|camino|carretera|ctra\.?|ronda|travesía)\b.*\d""").containsMatchIn(texto)) {
            val d = texto.replace('\n', ' ')
            return Contenido(
                d, Clase.DIRECCION,
                listOf(
                    Accion("Ver en el mapa", Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(d)))),
                    Accion("Cómo llegar", Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + Uri.encode(d)))),
                ),
            )
        }
        return Contenido(
            texto, Clase.TEXTO,
            listOf(
                Accion("Buscar en Google", Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(texto.take(200))))),
                Accion("Traducir", Intent(Intent.ACTION_VIEW, Uri.parse("https://translate.google.com/?sl=auto&tl=es&text=" + Uri.encode(texto.take(500))))),
                Accion("Compartir", compartir(texto)),
            ),
        )
    }

    /** (código, empresa, web de seguimiento) si lo parece. */
    private fun seguimiento(t: String): Triple<String, String, String?>? {
        val s = t.uppercase()
        if (s.length !in 8..34 || !s.all { it.isLetterOrDigit() }) return null
        return when {
            // Correos, y los envíos postales internacionales (UPU): 2 letras, 9 cifras, 2 letras.
            Regex("""P[A-Z]{1}[A-Z0-9]{11,21}""").matches(s) && s.endsWith("ES") ->
                Triple(s, "Correos", "https://www.correos.es/es/es/herramientas/localizador/envios/detalle?tracking-number=$s")
            Regex("""[A-Z]{2}\d{9}[A-Z]{2}""").matches(s) ->
                Triple(s, "Correos", "https://www.correos.es/es/es/herramientas/localizador/envios/detalle?tracking-number=$s")
            Regex("""1Z[A-Z0-9]{16}""").matches(s) -> Triple(s, "UPS", "https://www.ups.com/track?loc=es_ES&tracknum=$s")
            Regex("""JJD\d{15,20}|JVGL\d{14,20}""").matches(s) ->
                Triple(s, "DHL", "https://www.dhl.com/es-es/home/seguimiento.html?tracking-id=$s")
            Regex("""\d{12}|\d{15}""").matches(s) -> Triple(s, "FedEx", "https://www.fedex.com/fedextrack/?trknbr=$s")
            // Genérico: mezcla de letras y al menos 8 cifras, sin espacios.
            s.count { it.isDigit() } >= 8 && s.any { it.isLetter() } -> Triple(s, "", null)
            else -> null
        }
    }

    private fun compartir(t: String) = Intent.createChooser(
        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), null,
    )

    private fun nuevoContacto() = Intent(ContactsContract.Intents.Insert.ACTION).setType(ContactsContract.RawContacts.CONTENT_TYPE)

    fun titulo(c: Clase) = when (c) {
        Clase.ENLACE -> "Enlace copiado"
        Clase.TELEFONO -> "Teléfono copiado"
        Clase.CORREO -> "Correo copiado"
        Clase.SEGUIMIENTO -> "Número de seguimiento"
        Clase.DIRECCION -> "Dirección copiada"
        Clase.TEXTO -> "Texto copiado"
    }
}
