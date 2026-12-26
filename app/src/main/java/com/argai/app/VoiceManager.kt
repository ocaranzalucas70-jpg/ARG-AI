
package com.argai.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import java.util.Locale

class VoiceManager(
    context: Context,
    private val listener: Listener
) {

    interface Listener {
        fun onSpeechResult(text: String)
        fun onSpeechError(error: String)
        fun onSpeechStarted()
        fun onSpeechFinished()
    }

    private val appContext = context.applicationContext

    private var speechRecognizer: SpeechRecognizer? = null
    private var textToSpeech: TextToSpeech? = null

    private var ttsReady = false
    private var pendingSpeech: String? = null

    private val spanishLocale = Locale("es", "AR")

    init {
        initializeSpeechRecognizer()
        initializeTextToSpeech()
    }

    // --------------------------------
    // RECONOCIMIENTO DE VOZ
    // --------------------------------

    private fun initializeSpeechRecognizer() {

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            listener.onSpeechError(
                "El reconocimiento de voz no está disponible."
            )
            return
        }

        speechRecognizer =
            SpeechRecognizer.createSpeechRecognizer(appContext)

        speechRecognizer?.setRecognitionListener(
            object : RecognitionListener {

                override fun onReadyForSpeech(params: Bundle?) {
                    listener.onSpeechStarted()
                }

                override fun onBeginningOfSpeech() {}

                override fun onRmsChanged(rmsdB: Float) {}

                override fun onBufferReceived(buffer: ByteArray?) {}

                override fun onEndOfSpeech() {
                    listener.onSpeechFinished()
                }

                override fun onError(error: Int) {
                    listener.onSpeechFinished()
                    listener.onSpeechError(
                        getErrorMessage(error)
                    )
                }

                override fun onResults(results: Bundle?) {

                    val matches = results?.getStringArrayList(
                        SpeechRecognizer.RESULTS_RECOGNITION
                    )

                    val recognizedText = matches
                        ?.firstOrNull()
                        ?.trim()

                    if (!recognizedText.isNullOrBlank()) {
                        listener.onSpeechResult(recognizedText)
                    } else {
                        listener.onSpeechError(
                            "No se reconoció ninguna palabra."
                        )
                    }
                }

                override fun onPartialResults(
                    partialResults: Bundle?
                ) {}

                override fun onEvent(
                    eventType: Int,
                    params: Bundle?
                ) {}
            }
        )
    }

    fun startListening() {

        val recognizer = speechRecognizer ?: run {
            listener.onSpeechError(
                "El reconocimiento de voz no está disponible."
            )
            return
        }

        val intent = Intent(
            RecognizerIntent.ACTION_RECOGNIZE_SPEECH
        ).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE,
                "es-AR"
            )

            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE,
                "es-AR"
            )

            putExtra(
                RecognizerIntent.EXTRA_PARTIAL_RESULTS,
                false
            )

            putExtra(
                RecognizerIntent.EXTRA_MAX_RESULTS,
                1
            )
        }

        try {
            recognizer.startListening(intent)
        } catch (e: Exception) {
            listener.onSpeechError(
                e.message ?: "No se pudo iniciar el micrófono."
            )
        }
    }

    fun stopListening() {
        speechRecognizer?.stopListening()
    }

    // --------------------------------
    // TEXTO A VOZ
    // --------------------------------

    private fun initializeTextToSpeech() {

        textToSpeech = TextToSpeech(appContext) { status ->

            if (status == TextToSpeech.SUCCESS) {

                val result = textToSpeech?.setLanguage(
                    spanishLocale
                )

                ttsReady =
                    result != TextToSpeech.LANG_MISSING_DATA &&
                    result != TextToSpeech.LANG_NOT_SUPPORTED

                if (ttsReady) {
                    pendingSpeech?.let {
                        speak(it)
                    }
                    pendingSpeech = null
                } else {
                    listener.onSpeechError(
                        "El motor de voz no admite español."
                    )
                }

            } else {
                listener.onSpeechError(
                    "No se pudo inicializar la voz."
                )
            }
        }
    }

    fun speak(text: String) {

        if (text.isBlank()) return

        if (!ttsReady) {
            pendingSpeech = text
            return
        }

        textToSpeech?.speak(
            text,
            TextToSpeech.QUEUE_FLUSH,
            null,
            "ARG_AI_RESPONSE"
        )
    }

    fun stopSpeaking() {
        textToSpeech?.stop()
    }

    // --------------------------------
    // CONFIGURACIÓN
    // --------------------------------

    fun setSpeechRate(rate: Float) {
        textToSpeech?.setSpeechRate(
            rate.coerceIn(0.5f, 2.0f)
        )
    }

    fun setPitch(pitch: Float) {
        textToSpeech?.setPitch(
            pitch.coerceIn(0.5f, 2.0f)
        )
    }

    fun destroy() {

        speechRecognizer?.cancel()
        speechRecognizer?.destroy()
        speechRecognizer = null

        textToSpeech?.stop()
        textToSpeech?.shutdown()
        textToSpeech = null

        ttsReady = false
        pendingSpeech = null
    }

    private fun getErrorMessage(error: Int): String {

        return when (error) {
            SpeechRecognizer.ERROR_AUDIO ->
                "Error del micrófono."

            SpeechRecognizer.ERROR_CLIENT ->
                "Error del reconocimiento de voz."

            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Falta el permiso del micrófono."

            SpeechRecognizer.ERROR_NETWORK ->
                "Error de conexión."

            SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                "Se agotó el tiempo de conexión."

            SpeechRecognizer.ERROR_NO_MATCH ->
                "No se entendió lo que dijiste."

            SpeechRecognizer.ERROR_RECOGNIZER_BUSY ->
                "El reconocimiento ya está ocupado."

            SpeechRecognizer.ERROR_SERVER ->
                "Error del servidor de voz."

            SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                "No se detectó voz."

            else ->
                "Error de voz desconocido."
        }
    }
}
