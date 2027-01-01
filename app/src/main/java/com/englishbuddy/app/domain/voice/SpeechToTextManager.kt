package com.englishbuddy.app.domain.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Natural Endpointing Speech-to-Text Manager.
 * Removes artificial hardcoded 2-second silence timers and lets Android's native
 * adaptive Voice Activity Detection (VAD) endpoint immediately when the user finishes speaking.
 */
class SpeechToTextManager(
    context: Context,
    private val onFinalTranscript: (String) -> Unit,
    private val onSilenceOrNoMatch: () -> Unit,
    private val onError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private var speechRecognizer: SpeechRecognizer? = null
    private var isListeningInternal = false

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevelRms = MutableStateFlow(0f)
    val audioLevelRms: StateFlow<Float> = _audioLevelRms.asStateFlow()

    private val _isOverlayListening = MutableStateFlow(false)
    val isOverlayListening: StateFlow<Boolean> = _isOverlayListening.asStateFlow()

    private fun ensureRecognizerOnMainThread() {
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(recognitionListener)
            }
        }
    }

    fun startListening() {
        mainHandler.post {
            if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
                _isOverlayListening.value = false
                onError("Speech recognition service unavailable. Enable 'Speech Recognition & Synthesis from Google'.")
                return@post
            }

            ensureRecognizerOnMainThread()
            if (isListeningInternal) {
                runCatching { speechRecognizer?.cancel() }
            }

            _partialTranscript.value = ""
            isListeningInternal = true
            _isOverlayListening.value = true

            // Adaptive native VAD endpointing: no artificial extra delay after speech ends
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ENGLISH.toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

            runCatching {
                speechRecognizer?.startListening(intent)
            }.onFailure { e ->
                isListeningInternal = false
                _isOverlayListening.value = false
                onError("Could not start microphone: ${e.localizedMessage}")
            }
        }
    }

    fun submitNowManually() {
        mainHandler.post {
            val captured = _partialTranscript.value.trim()
            stopInternal()
            if (captured.isNotEmpty()) {
                onFinalTranscript(captured)
            } else {
                onSilenceOrNoMatch()
            }
        }
    }

    private fun stopInternal() {
        isListeningInternal = false
        _isOverlayListening.value = false
        _audioLevelRms.value = 0f
        _partialTranscript.value = ""
        runCatching { speechRecognizer?.cancel() }
    }

    fun stopListening() {
        mainHandler.post { stopInternal() }
    }

    fun destroy() {
        mainHandler.post {
            stopInternal()
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _partialTranscript.value = ""
        }

        override fun onBeginningOfSpeech() {}

        override fun onRmsChanged(rmsdB: Float) {
            _audioLevelRms.value = rmsdB.coerceIn(0f, 12f)
        }

        override fun onBufferReceived(buffer: ByteArray?) {}

        override fun onEndOfSpeech() {
            isListeningInternal = false
            _audioLevelRms.value = 0f
        }

        override fun onError(error: Int) {
            isListeningInternal = false
            _isOverlayListening.value = false
            _audioLevelRms.value = 0f

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    val partial = _partialTranscript.value.trim()
                    _partialTranscript.value = ""
                    if (partial.length >= 2) {
                        onFinalTranscript(partial)
                    } else {
                        onSilenceOrNoMatch()
                    }
                }
                SpeechRecognizer.ERROR_CLIENT -> Unit
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    mainHandler.post {
                        runCatching {
                            speechRecognizer?.destroy()
                            speechRecognizer = null
                        }
                        onError("Microphone was busy. Tap mic again to speak.")
                    }
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    onError("Microphone permission is required to speak with your Buddy.")
                }
                else -> {
                    onError("Speech recognition hiccup (code $error). Tap mic to try again.")
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningInternal = false
            _isOverlayListening.value = false
            _audioLevelRms.value = 0f

            val bestText = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
                .ifBlank { _partialTranscript.value.trim() }

            _partialTranscript.value = ""
            if (bestText.isNotEmpty()) {
                // Immediately dispatch to AI without artificial delay
                onFinalTranscript(bestText)
            } else {
                onSilenceOrNoMatch()
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                _partialTranscript.value = partial
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
