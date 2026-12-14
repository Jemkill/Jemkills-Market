package com.catapult.cucharon.importar

import android.util.Log
import com.catapult.cucharon.datos.Ajustes
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Pasa al español las recetas en otros idiomas (inglés, italiano, francés, portugués...) antes de
 * sacar la receta, con ML Kit sin conexión. Cada idioma baja su diccionario (~30 MB) la primera vez.
 */
object Traductor {

    private const val TAG = "Traductor"
    private const val MAX_LINEAS = 400

    /** Idioma del texto (código de dos letras) o null si no se sabe. */
    suspend fun idioma(texto: String): String? = withContext(Dispatchers.IO) {
        val muestra = texto.replace(Regex("[#@]\\S+|https?://\\S+"), " ").take(2000)
        if (muestra.count { it.isLetter() } < 25) return@withContext null
        val cliente = LanguageIdentification.getClient()
        try {
            Tasks.await(cliente.identifyLanguage(muestra)).takeIf { it != "und" }
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo identificar el idioma", e)
            null
        } finally {
            cliente.close()
        }
    }

    suspend fun alEspanol(texto: String, aviso: (String) -> Unit = {}): String =
        alEspanolLineas(texto.lines(), aviso).joinToString("\n")

    /** Traduce línea a línea para no perder los apartados ni las viñetas. */
    suspend fun alEspanolLineas(lineas: List<String>, aviso: (String) -> Unit = {}): List<String> = withContext(Dispatchers.IO) {
        if (!Ajustes.valor.value.traducir || lineas.isEmpty()) return@withContext lineas
        val codigo = idioma(lineas.joinToString("\n")) ?: return@withContext lineas
        if (codigo == "es") return@withContext lineas
        val origen = TranslateLanguage.fromLanguageTag(codigo) ?: return@withContext lineas
        val nombre = Locale(codigo).getDisplayLanguage(Locale("es"))
        val traductor = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(origen).setTargetLanguage(TranslateLanguage.SPANISH).build(),
        )
        try {
            aviso("· Texto en $nombre: traduciendo al español (la primera vez baja el diccionario, ~30 MB)")
            Tasks.await(traductor.downloadModelIfNeeded(DownloadConditions.Builder().build()))
            lineas.take(MAX_LINEAS).map { l ->
                if (l.count { it.isLetter() } < 2) l else runCatching { Tasks.await(traductor.translate(l)) }.getOrDefault(l)
            } + lineas.drop(MAX_LINEAS)
        } catch (e: Exception) {
            Log.w(TAG, "No se pudo traducir", e)
            aviso("⚠ No se pudo traducir del $nombre: ${e.message}")
            lineas
        } finally {
            traductor.close()
        }
    }
}
