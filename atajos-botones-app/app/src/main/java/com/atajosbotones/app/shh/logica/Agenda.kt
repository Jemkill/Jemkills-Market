package com.atajosbotones.app.shh.logica

import android.content.Context
import android.provider.ContactsContract.CommonDataKinds.Phone

/** Contacto leído de la agenda del teléfono. */
data class ContactoAgenda(
    val clave: String,
    val nombre: String,
    val numeros: List<String>,
)

object Agenda {
    /** Lee los contactos con teléfono. Requiere READ_CONTACTS. Llamar fuera del hilo principal. */
    fun leer(contexto: Context): List<ContactoAgenda> {
        val mapa = LinkedHashMap<String, Pair<String, MutableSet<String>>>()
        val columnas = arrayOf(
            Phone.LOOKUP_KEY,
            Phone.DISPLAY_NAME_PRIMARY,
            Phone.NUMBER,
            Phone.NORMALIZED_NUMBER,
        )
        contexto.contentResolver.query(
            Phone.CONTENT_URI,
            columnas,
            null,
            null,
            "${Phone.DISPLAY_NAME_PRIMARY} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val clave = c.getString(0) ?: continue
                val nombre = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                val numero = c.getString(3)?.takeIf { it.isNotBlank() } ?: c.getString(2) ?: continue
                val normal = Coincidencia.normalizarNumero(numero)
                val entrada = mapa.getOrPut(clave) { nombre to linkedSetOf() }
                if (normal.isNotEmpty()) entrada.second += normal
            }
        }
        return mapa.map { (clave, v) -> ContactoAgenda(clave, v.first, v.second.toList()) }
    }
}
