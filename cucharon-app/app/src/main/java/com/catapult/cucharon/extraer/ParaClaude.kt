package com.catapult.cucharon.extraer

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.catapult.cucharon.datos.Receta

/**
 * La vía gratis «de calidad»: copia todo el texto del vídeo con unas instrucciones para pegarlo en
 * la app de Claude (con la suscripción, sin API). Claude responde en un formato que
 * [Extractor.deTextoEscrito] entiende, y se pega con «Pegar respuesta de Claude».
 */
object ParaClaude {

    fun texto(r: Receta): String = buildString {
        appendLine("Saca la receta de este vídeo de cocina. Responde SOLO con este formato, en español, sin nada más:")
        appendLine()
        appendLine("TÍTULO: ...")
        appendLine("RACIONES: ...")
        appendLine("TIEMPO: ...")
        appendLine("INGREDIENTES:")
        appendLine("- cantidad y ingrediente (uno por línea)")
        appendLine("PASOS:")
        appendLine("1. ...")
        appendLine("NOTAS:")
        appendLine("trucos o consejos del vídeo, si los hay")
        appendLine()
        appendLine("Si una cantidad no se dice, pon «al gusto». No inventes ingredientes que no aparezcan.")
        appendLine("El texto viene de varias fuentes (descripción, subtítulos, audio transcrito automáticamente y")
        appendLine("texto leído de la pantalla), así que puede tener errores de reconocimiento: corrígelos con sentido común.")
        appendLine()
        appendLine("=== TÍTULO DEL VÍDEO ===")
        appendLine(r.titulo)
        bloque("DESCRIPCIÓN", r.textoDescripcion)
        bloque("COMENTARIOS DEL AUTOR", r.textoComentarios)
        bloque("TEXTO EN PANTALLA", r.textoPantalla)
        bloque("SUBTÍTULOS", r.textoSubtitulos)
        bloque("AUDIO TRANSCRITO", r.textoAudio)
        if (!r.tieneTextoOriginal) {
            bloque("RECETA SACADA HASTA AHORA", r.comoTexto())
        }
    }.trim()

    private fun StringBuilder.bloque(nombre: String, texto: String) {
        if (texto.isBlank()) return
        appendLine()
        appendLine("=== $nombre ===")
        appendLine(texto.take(15_000))
    }

    fun copiar(contexto: Context, texto: String) {
        val cm = contexto.getSystemService(ClipboardManager::class.java)
        cm.setPrimaryClip(ClipData.newPlainText("Receta para Claude", texto))
    }

    fun pegado(contexto: Context): String? {
        val cm = contexto.getSystemService(ClipboardManager::class.java)
        return cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(contexto)?.toString()
    }

    /** Abre la app de Claude si está instalada; si no, claude.ai en el navegador. */
    fun abrirClaude(contexto: Context) {
        val app = contexto.packageManager.getLaunchIntentForPackage("com.anthropic.claude")
        val intent = app ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://claude.ai/new"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { contexto.startActivity(intent) }
    }
}
