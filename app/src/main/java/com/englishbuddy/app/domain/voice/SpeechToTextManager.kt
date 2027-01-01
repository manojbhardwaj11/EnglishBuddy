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

    private var sessionActive = false
    private var isListeningInternal = false
    private var lastStopTimestampMs = 0L

    private val accumulatedBuffer = StringBuilder()
    private var latestPartialChunk = ""
    private val silenceTimeoutMs = 2_000L

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _audioLevelRms = MutableStateFlow(0f)
    val audioLevelRms: StateFlow<Float> = _audioLevelRms.asStateFlow()

    private val _isOverlayListening = MutableStateFlow(false)
    val isOverlayListening: StateFlow<Boolean> = _isOverlayListening.asStateFlow()

    private val silenceSubmitRunnable = Runnable {
        if (!sessionActive) return@Runnable
        val finalCombined = combinedTranscript()
        stopInternal(emitClear = true)
        if (finalCombined.length >= 2) {
            onFinalTranscript(finalCombined)
        } else {
            onSilenceOrNoMatch()
        }
    }

    private val restartChunkRunnable = Runnable {
        if (sessionActive) {
            executeStartListeningOnMain()
        }
    }

    private fun combinedTranscript(): String {
        val base = accumulatedBuffer.toString().trim()
        val tail = latestPartialChunk.trim()
        return when {
            base.isEmpty() -> tail
            tail.isEmpty() -> base
            else -> "$base $tail"
        }.trim()
    }

    private fun resetSilenceTimer() {
        mainHandler.removeCallbacks(silenceSubmitRunnable)
        mainHandler.postDelayed(silenceSubmitRunnable, silenceTimeoutMs)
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
            mainHandler.removeCallbacks(restartChunkRunnable)
            mainHandler.removeCallbacks(silenceSubmitRunnable)
            accumulatedBuffer.clear()
            latestPartialChunk = ""
            _partialTranscript.value = ""
            sessionActive = true
            _isOverlayListening.value = true

            // Give the user 4.5s initially to start speaking before silence triggers
            mainHandler.postDelayed(silenceSubmitRunnable, 4_500L)

            val elapsedSinceStop = SystemClock.elapsedRealtime() - lastStopTimestampMs
            val neededDelay = (200L - elapsedSinceStop).coerceAtLeast(0L)
            if (neededDelay > 0L) {
                mainHandler.postDelayed(restartChunkRunnable, neededDelay)
            } else {
                executeStartListeningOnMain()
            }
        }
    }

    fun submitNowManually() {
        mainHandler.post {
            val finalCombined = combinedTranscript()
            stopInternal(emitClear = true)
            if (finalCombined.isNotEmpty()) {
                onFinalTranscript(finalCombined)
            } else {
                onSilenceOrNoMatch()
            }
        }
    }

    private fun executeStartListeningOnMain() {
        if (!sessionActive) return
        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            stopInternal(emitClear = true)
            onError("Speech recognition service unavailable. Enable 'Speech Recognition & Synthesis from Google' in system settings.")
            return
        }

        ensureRecognizerOnMainThread()
        isListeningInternal = true

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.ENGLISH.toLanguageTag())
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 3000L)
        }

        runCatching {
            speechRecognizer?.startListening(intent)
        }.onFailure { e ->
            stopInternal(emitClear = true)
            onError("Could not start microphone: ${e.localizedMessage}")
        }
    }

    private fun stopInternal(emitClear: Boolean) {
        mainHandler.removeCallbacks(restartChunkRunnable)
        mainHandler.removeCallbacks(silenceSubmitRunnable)
        sessionActive = false
        _isOverlayListening.value = false
        if (isListeningInternal) {
            lastStopTimestampMs = SystemClock.elapsedRealtime()
        }
        isListeningInternal = false
        _audioLevelRms.value = 0f
        if (emitClear) {
            accumulatedBuffer.clear()
            latestPartialChunk = ""
            _partialTranscript.value = ""
        }
        runCatching { speechRecognizer?.cancel() }
    }

    fun stopListening() {
        mainHandler.post { stopInternal(emitClear = true) }
    }

    fun destroy() {
        mainHandler.post {
            stopInternal(emitClear = true)
            runCatching {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            }
            speechRecognizer = null
        }
    }

    private val recognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}

        override fun onBeginningOfSpeech() {
            resetSilenceTimer()
        }

        override fun onRmsChanged(rmsdB: Float) {
            val level = rmsdB.coerceIn(0f, 12f)
            _audioLevelRms.value = level
            if (sessionActive && level > 3.2f) {
                resetSilenceTimer()
            }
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

            if (!sessionActive) return

            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH,
                SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                    if (latestPartialChunk.isNotBlank()) {
                        if (accumulatedBuffer.isNotEmpty()) accumulatedBuffer.append(" ")
                        accumulatedBuffer.append(latestPartialChunk.trim())
                        latestPartialChunk = ""
                        _partialTranscript.value = combinedTranscript()
                        resetSilenceTimer()
                    }
                    mainHandler.postDelayed(restartChunkRunnable, 150L)
                }
                SpeechRecognizer.ERROR_CLIENT -> Unit
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> {
                    mainHandler.post {
                        runCatching {
                            speechRecognizer?.destroy()
                            speechRecognizer = null
                        }
                        if (sessionActive) mainHandler.postDelayed(restartChunkRunnable, 280L)
                    }
                }
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                    stopInternal(emitClear = true)
                    onError("Microphone permission is required to speak with your Buddy.")
                }
                SpeechRecognizer.ERROR_NETWORK,
                SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> {
                    stopInternal(emitClear = true)
                    onError("Speech recognition network error. Check internet or offline English speech pack.")
                }
                else -> {
                    mainHandler.postDelayed(restartChunkRunnable, 220L)
                }
            }
        }

        override fun onResults(results: Bundle?) {
            isListeningInternal = false
            lastStopTimestampMs = SystemClock.elapsedRealtime()
            _audioLevelRms.value = 0f

            if (!sessionActive) return

            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val bestText = matches?.firstOrNull()?.trim().orEmpty()
                .ifBlank { latestPartialChunk.trim() }

            latestPartialChunk = ""
            if (bestText.isNotEmpty()) {
                if (accumulatedBuffer.isNotEmpty()) accumulatedBuffer.append(" ")
                accumulatedBuffer.append(bestText)
                _partialTranscript.value = combinedTranscript()
                resetSilenceTimer()
            }

            mainHandler.postDelayed(restartChunkRunnable, 140L)
        }

        override fun onPartialResults(partialResults: Bundle?) {
            if (!sessionActive) return
            val partial = partialResults
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (partial.isNotEmpty()) {
                latestPartialChunk = partial
                _partialTranscript.value = combinedTranscript()
                resetSilenceTimer()
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }
}
