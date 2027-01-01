package com.englishbuddy.app.domain.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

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
    private var lastStopTimestampMs = 0L

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevelRms = MutableStateFlow(0f)
    val audioLevelRms: StateFlow<Float> = _audioLevelRms.asStateFlow()

    private val startListeningRunnable = Runnable {
        executeStartListeningOnMain()
    }

    private fun ensureRecognizerOnMainThread() {
        if (speechRecognizer == null) {
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(recognitionListener)
            }
        }
    }

    fun startListening() {
        mainHandler.post {
            mainHandler.removeCallbacks(startListeningRunnable)
            if (isListeningInternal) {
                runCatching { speechRecognizer?.cancel() }
                isListeningInternal = false
                lastStopTimestampMs = SystemClock.elapsedRealtime()
            }

            val elapsedSinceStop = SystemClock.elapsedRealtime() - lastStopTimestampMs
            val neededDelay = (220L - elapsedSinceStop).coerceAtLeast(0L)
            if (neededDelay > 0L) {
                mainHandler.postDelayed(startListeningRunnable, neededDelay)
            } else {
                executeStartListeningOnMain()
            }
        }
    }

    private fun executeStartListeningOnMain() {
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            onError("Speech recognition service unavailable. Enable 'Speech Recognition & Synthesis from Google' in system settings.")
            return
        }

        ensureRecognizerOnMainThread()
        _partialTranscript.value = ""
        isListeningInternal = true

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ENGLISH.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1600L)
        }

        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure { e ->
            isListeningInternal = false
            onError("Could not start microphone: ${e.localizedMessage}")
        }
    }

    fun stopListening() {
        mainHandler.post {
            mainHandler.removeCallbacks(startListeningRunnable)
            if (isListeningInternal) {
                lastStopTimestampMs = SystemClock.elapsedRealtime()
            }
            isListeningInternal = false
            _audioLevelRms.value = 0f
            runCatching { speechRecognizer?.cancel() }
        }
    }

    fun destroy() {
        mainHandler.post {
            mainHandler.removeCallbacks(startListeningRunnable)
            isListeningInternal = false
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
            lastStopTimestampMs = SystemClock.elapsedRealtime()
            _audioLevelRms.value = 0f
        }

        override fun onError(error: Int) {
            isListeningInternal = false
            lastStopTimestampMs = SystemClock.elapsedRealtime()
            _audioLevelRms.value = 0f

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    val rescuedPartial = _partialTranscript.value.trim()
                    _partialTranscript.value = ""
                    if (rescuedPartial.length >= 2) {
                        onFinalTranscript(rescuedPartial)
                    } else {
                        onSilenceOrNoMatch()
                    }
                }
                SpeechRecognizer.ERROR_CLIENT -> {
                    // Expected during intentional stopListening()
                }
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    recreateRecognizerAndRetryOnce()
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    onError("Microphone permission is required to speak with your Buddy.")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    onError("Speech recognition network error. Download offline English speech data in Android settings for offline recognition.")
                }
                else -> {
                    onError("Microphone paused (code $error). Tap the mic button to resume.")
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningInternal = false
            lastStopTimestampMs = SystemClock.elapsedRealtime()
            _audioLevelRms.value = 0f

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val bestText = matches?.firstOrNull()?.trim().orEmpty()
                .ifBlank { _partialTranscript.value.trim() }

            _partialTranscript.value = ""
            if (bestText.isNotEmpty()) {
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

    private fun recreateRecognizerAndRetryOnce() {
        mainHandler.post {
            runCatching {
                speechRecognizer?.destroy()
                speechRecognizer = null
            }
            mainHandler.postDelayed(startListeningRunnable, 350L)
        }
    }
}
