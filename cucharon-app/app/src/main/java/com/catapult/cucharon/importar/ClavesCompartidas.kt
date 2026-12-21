package com.catapult.cucharon.importar

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Comparte las claves de IA con las demás apps del usuario (Seeker: «Importar claves de Chup Chup»).
 * Solo lectura y protegido por el permiso `com.catapult.permiso.CLAVES_IA`, de tipo «signature»: solo lo
 * tienen las apps firmadas con la misma clave que Chup Chup. Ninguna otra app del móvil puede leerlas.
 * Columnas: servicio (GEMINI, GROQ…) y clave.
 */
class ClavesCompartidas : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val prefs = context!!.getSharedPreferences("claves_ia", Context.MODE_PRIVATE)
        val cursor = MatrixCursor(arrayOf("servicio", "clave"))
        ServicioIA.entries.forEach { s ->
            prefs.getString(s.name, null)?.takeIf { it.isNotBlank() }?.let { cursor.addRow(arrayOf(s.name, it)) }
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
