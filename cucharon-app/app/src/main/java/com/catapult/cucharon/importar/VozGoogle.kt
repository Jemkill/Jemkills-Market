package com.catapult.cucharon.importar

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.io.FileOutputStream
import kotlin.concurrent.thread
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Transcribe el WAV con el reconocimiento de voz «en el dispositivo» de Google que traen los móviles
 * Android 13+ (Speech Services de Google). Es gratis, sin conexión una vez bajado el idioma, y suele
 * acertar más que Vosk y poner puntuación. Si el móvil no lo tiene, lanza una excepción y el
 * importador usa Vosk.
 */
object VozGoogle {

    private const val TAG = "VozGoogle"
    private const val IDIOMA = "es-ES"

    fun disponible(contexto: Context): Boolean =
        Build.VERSION.SDK_INT >= 33 && SpeechRecognizer.isOnDeviceRecognitionAvailable(contexto)

    suspend fun transcribir(contexto: Context, wav: File, inicioDatos: Long, frecuencia: Int, duracionS: Int, progreso: (Float) -> Unit): List<String> {
        check(disponible(contexto)) { "El móvil no tiene reconocimiento de voz de Google en el dispositivo" }
        // Margen: el audio se manda a velocidad real como mucho; dos veces su duración y un minuto más.
        return withTimeout((duracionS * 2_000L) + 60_000L) {
            withContext(Dispatchers.Main) { reconocer(contexto, wav, inicioDatos, frecuencia, progreso) }
        }
    }

    private fun intent(pipe: ParcelFileDescriptor?, frecuencia: Int) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, IDIOMA)
        putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        if (pipe != null) {
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, frecuencia)
            // La sesión dura lo que dure el audio, sin cortarse en los silencios.
            putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE)
        }
    }

    /** Pide que se baje el idioma español si falta (Android 13+). */
    private suspend fun asegurarIdioma(reconocedor: SpeechRecognizer, contexto: Context) {
        if (Build.VERSION.SDK_INT < 33) return
        val soporte = suspendCancellableCoroutine<RecognitionSupport?> { cont ->
            reconocedor.checkRecognitionSupport(intent(null, 16000), contexto.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(s: RecognitionSupport) { if (cont.isActive) cont.resume(s) }
                override fun onError(error: Int) { if (cont.isActive) cont.resume(null) }
            })
        } ?: return
        val instalado = soporte.installedOnDeviceLanguages.any { it.startsWith("es") }
        if (!instalado && soporte.supportedOnDeviceLanguages.any { it.startsWith("es") }) {
            reconocedor.triggerModelDownload(intent(null, 16000))
            error("Se está bajando el español para la voz de Google; mientras tanto se usa Vosk")
        }
    }

    private suspend fun reconocer(contexto: Context, wav: File, inicioDatos: Long, frecuencia: Int, progreso: (Float) -> Unit): List<String> {
        val reconocedor = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexto)
        val frases = mutableListOf<String>()
        try {
            asegurarIdioma(reconocedor, contexto)
            val (lectura, escritura) = ParcelFileDescriptor.createPipe()
            val total = (wav.length() - inicioDatos).coerceAtLeast(1)
            // El audio se escribe en la tubería desde otro hilo, como si fuera el micrófono.
            val escritor = thread(name = "voz-google-audio") {
                try {
                    FileOutputStream(escritura.fileDescriptor).use { salida ->
                        wav.inputStream().buffered().use { entrada ->
                            entrada.skip(inicioDatos)
                            val buf = ByteArray(8192)
                            var enviados = 0L
                            while (true) {
                                val n = entrada.read(buf)
                                if (n <= 0) break
                                salida.write(buf, 0, n)
                                enviados += n
                                progreso((enviados.toFloat() / total).coerceAtMost(1f))
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Fin de la tubería", e)
                } finally {
                    runCatching { escritura.close() }
                }
            }
            try {
                suspendCancellableCoroutine<Unit> { cont ->
                    reconocedor.setRecognitionListener(object : RecognitionListener {
                        override fun onSegmentResults(segmentos: Bundle) {
                            segmentos.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                ?.trim()?.takeIf { it.isNotEmpty() }?.let { frases += it }
                        }
                        override fun onEndOfSegmentedSession() { if (cont.isActive) cont.resume(Unit) }
                        override fun onResults(resultados: Bundle) {
                            resultados.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                                ?.trim()?.takeIf { it.isNotEmpty() }?.let { frases += it }
                            if (cont.isActive) cont.resume(Unit)
                        }
                        override fun onError(error: Int) {
                            if (!cont.isActive) return
                            // Sin voz al final no es un fallo si ya hay frases.
                            if (frases.isNotEmpty() && (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) cont.resume(Unit)
                            else cont.resumeWithException(IllegalStateException("La voz de Google falló (código $error)"))
                        }
                        override fun onReadyForSpeech(params: Bundle?) {}
                        override fun onBeginningOfSpeech() {}
                        override fun onRmsChanged(rmsdB: Float) {}
                        override fun onBufferReceived(buffer: ByteArray?) {}
                        override fun onEndOfSpeech() {}
                        override fun onPartialResults(partialResults: Bundle?) {}
                        override fun onEvent(eventType: Int, params: Bundle?) {}
                    })
                    reconocedor.startListening(intent(lectura, frecuencia))
                    cont.invokeOnCancellation { runCatching { reconocedor.cancel() } }
                }
            } finally {
                runCatching { lectura.close() }
                escritor.interrupt()
            }
        } finally {
            reconocedor.destroy()
        }
        return frases
    }
}
