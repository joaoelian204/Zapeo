package com.remote.lg.ui.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** Estado que devuelve el control por voz a la interfaz. */
data class VoiceHandle(
    val isListening: Boolean,
    val startListening: () -> Unit
)

/**
 * Micrófono funcional usando el reconocedor de voz de Android.
 * Al terminar, entrega el texto reconocido para que el ViewModel lo
 * traduzca a comandos de la TV (volumen, apps, reproducción, búsqueda…).
 */
@Composable
fun rememberVoiceInput(
    onResult: (String) -> Unit,
    onError: (String) -> Unit
): VoiceHandle {
    val context = LocalContext.current
    var listening by remember { mutableStateOf(false) }
    var pendingStart by remember { mutableStateOf(false) }

    val resultCb by rememberUpdatedState(onResult)
    val errorCb by rememberUpdatedState(onError)

    val recognizer = remember {
        runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}

            override fun onEndOfSpeech() {
                listening = false
            }

            override fun onError(error: Int) {
                listening = false
                errorCb(voiceErrorMessage(error))
            }

            override fun onResults(results: Bundle?) {
                listening = false
                val text = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    ?.trim()
                    .orEmpty()
                if (text.isNotEmpty()) resultCb(text)
                else errorCb("No te escuché. Prueba otra vez.")
            }

            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer?.destroy() }
    }

    fun launchRecognition() {
        if (recognizer == null || !SpeechRecognizer.isRecognitionAvailable(context)) {
            errorCb("Este teléfono no tiene reconocimiento de voz instalado.")
            return
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            val lang = java.util.Locale.getDefault()
                .let { if (it.language == "es") it.toLanguageTag() else "es-ES" }
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang)
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Habla ahora para controlar la TV")
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        listening = true
        runCatching { recognizer.startListening(intent) }
            .onFailure {
                listening = false
                errorCb("No pude abrir el micrófono: ${it.message}")
            }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && pendingStart) {
            pendingStart = false
            launchRecognition()
        } else if (!granted) {
            pendingStart = false
            errorCb("Sin permiso de micrófono no puedo escucharte.")
        }
    }

    val start: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchRecognition()
        } else {
            pendingStart = true
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    return VoiceHandle(isListening = listening, startListening = start)
}

private fun voiceErrorMessage(error: Int): String = when (error) {
    SpeechRecognizer.ERROR_NO_MATCH,
    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No te escuché. Prueba de nuevo."
    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Falta el permiso de micrófono."
    SpeechRecognizer.ERROR_NETWORK,
    SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Sin conexión para el reconocimiento de voz."
    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "El micrófono está ocupado. Espera un segundo."
    SpeechRecognizer.ERROR_AUDIO -> "No pude leer el micrófono."
    else -> "No pude escuchar (código $error)."
}

/** Pequeño helper sin uso directo: evita warnings de import no usado en algunas versiones. */
@Suppress("unused")
private fun Context.hasRecordPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
