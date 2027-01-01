package com.englishbuddy.app.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.englishbuddy.app.data.local.BuddyDatabase
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.data.local.LearnerProfileMode
import com.englishbuddy.app.data.local.UserPreferencesManager
import com.englishbuddy.app.data.remote.GeminiApiService
import com.englishbuddy.app.data.repository.BuddyRepository
import com.englishbuddy.app.domain.context.LocationContextProvider
import com.englishbuddy.app.domain.voice.DualVoiceTtsManager
import com.englishbuddy.app.domain.voice.SpeechToTextManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class VoiceLoopState {
    IDLE,
    GREETING,
    LISTENING,
    THINKING,
    SPEAKING
}

data class CoachingFeedback(
    val originalText: String,
    val correctedText: String?,
    val reasoning: String?
)

data class BuddyUiState(
    val loopState: VoiceLoopState = VoiceLoopState.IDLE,
    val handsFreeSessionActive: Boolean = false,
    val latestCoaching: CoachingFeedback? = null,
    val suggestedReplies: List<String> = listOf(
        "Tell me today's top trending news.",
        "Let's practice talking about my day.",
        "Test my English grammar with a quick question."
    ),
    val practiceTopics: List<String> = listOf(
        "Today's Trending News",
        "AI & Tech Updates 2027",
        "Daily Routine & Habits",
        "Travel & Food Culture",
        "Job Interview Practice"
    ),
    val detectedCity: String = "Detecting city...",
    val statusBanner: String? = null
)

class BuddyViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsManager = UserPreferencesManager(application)
    val preferences = prefsManager.preferencesFlow

    private val database = BuddyDatabase.getInstance(application)
    private val locationProvider = LocationContextProvider(application)
    private val repository = BuddyRepository(
        dao = database.buddyDao(),
        apiService = GeminiApiService(),
        locationProvider = locationProvider
    )

    val chatHistory = repository.observeChatHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val savedFacts = repository.observeAllFacts()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val grammarMistakes = repository.observeGrammarMistakes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(BuddyUiState())
    val uiState: StateFlow<BuddyUiState> = _uiState.asStateFlow()

    private var autoReopenJob: Job? = null

    private val ttsManager = DualVoiceTtsManager(
        context = application,
        onSpeechStarted = {
            _uiState.update { state ->
                if (state.loopState == VoiceLoopState.GREETING) state
                else state.copy(loopState = VoiceLoopState.SPEAKING)
            }
        },
        onSpeechCompleted = {
            handleTtsFinished()
        },
        onSpeechError = { err ->
            _uiState.update {
                it.copy(
                    loopState = VoiceLoopState.IDLE,
                    handsFreeSessionActive = false,
                    statusBanner = err
                )
            }
        }
    )

    val voiceAvailability = ttsManager.voiceStatus

    private val sttManager = SpeechToTextManager(
        context = application,
        onFinalTranscript = { transcript ->
            submitUserSpeech(transcript)
        },
        onSilenceOrNoMatch = {
            _uiState.update {
                it.copy(
                    loopState = VoiceLoopState.IDLE,
                    handsFreeSessionActive = false,
                    statusBanner = "Didn't catch anything. Tap the mic when ready!"
                )
            }
        },
        onError = { errMsg ->
            _uiState.update {
                it.copy(
                    loopState = VoiceLoopState.IDLE,
                    handsFreeSessionActive = false,
                    statusBanner = errMsg
                )
            }
        }
    )

    val partialTranscript = sttManager.partialTranscript
    val audioLevelRms = sttManager.audioLevelRms
    val isOverlayListening = sttManager.isOverlayListening

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                ttsManager.applyVoiceProfile(prefs.buddyGender, prefs.speechSpeedMultiplier)
                if (!prefs.useAutoLocation && prefs.manualCity.isNotBlank()) {
                    _uiState.update { it.copy(detectedCity = prefs.manualCity) }
                }
            }
        }
        refreshLocationContext()
        // Automatic FIFO cleanup on every app launch using user's custom retention days
        runHistoryFifoCleanup()
    }

    fun runHistoryFifoCleanup() {
        viewModelScope.launch {
            repository.runFifoHistoryCleanup(preferences.value.historyRetentionDays)
        }
    }

    fun refreshLocationContext() {
        viewModelScope.launch {
            val city = repository.resolveActiveCity(preferences.value)
            _uiState.update { it.copy(detectedCity = city) }
        }
    }

    /**
     * When user taps the mic button from IDLE:
     * Immediately speaks the custom prefilled greeting aloud, then auto-transitions into listening.
     */
    fun toggleHandsFreeConversation(hasMicPermission: Boolean) {
        if (!hasMicPermission) {
            _uiState.update {
                it.copy(statusBanner = "Please grant microphone permission to talk with your Buddy.")
            }
            return
        }

        if (preferences.value.geminiApiKey.isBlank()) {
            _uiState.update {
                it.copy(statusBanner = "Tap the top-right Settings icon to paste your free Google AI Studio API Key first.")
            }
            return
        }

        val currentState = _uiState.value.loopState
        if (currentState != VoiceLoopState.IDLE || _uiState.value.handsFreeSessionActive) {
            stopAllVoiceActivity()
        } else {
            val greeting = preferences.value.resolvedGreeting()
            _uiState.update {
                it.copy(
                    handsFreeSessionActive = true,
                    loopState = VoiceLoopState.GREETING,
                    statusBanner = null
                )
            }
            sttManager.stopListening()
            ttsManager.speak(greeting)
        }
    }

    fun finishListeningNow() = sttManager.submitNowManually()

    fun stopAllVoiceActivity() {
        autoReopenJob?.cancel()
        sttManager.stopListening()
        ttsManager.stop()
        _uiState.update {
            it.copy(
                loopState = VoiceLoopState.IDLE,
                handsFreeSessionActive = false
            )
        }
    }

    fun sendSuggestedOrTypedReply(text: String) {
        if (text.isBlank()) return
        if (preferences.value.geminiApiKey.isBlank()) {
            _uiState.update {
                it.copy(statusBanner = "Tap Settings (top-right) to add your free Gemini API Key.")
            }
            return
        }
        autoReopenJob?.cancel()
        sttManager.stopListening()
        ttsManager.stop()
        submitUserSpeech(text.trim())
    }

    fun startPracticeTopic(topic: String) {
        val cityNote = _uiState.value.detectedCity
        sendSuggestedOrTypedReply(
            "Research the latest real-time updates on '$topic' (especially relevant for $cityNote), summarize it clearly in simple spoken English, and ask me an engaging question about it."
        )
    }

    fun analyzeStudyImage(imageBase64: String, userQuestion: String = "Explain this image or solve it step-by-step in simple language.") {
        if (preferences.value.geminiApiKey.isBlank()) {
            _uiState.update {
                it.copy(statusBanner = "Tap Settings (top-right) to add your free Gemini API Key first.")
            }
            return
        }
        autoReopenJob?.cancel()
        sttManager.stopListening()
        ttsManager.stop()
        submitUserSpeech(userQuestion, imageBase64 = imageBase64)
    }

    private fun submitUserSpeech(transcript: String, imageBase64: String? = null) {
        sttManager.stopListening()
        _uiState.update {
            it.copy(
                loopState = VoiceLoopState.THINKING,
                statusBanner = null
            )
        }

        viewModelScope.launch {
            val prefs = preferences.value
            val responseResult = repository.processUserUtterance(
                userText = transcript,
                prefs = prefs,
                imageBase64 = imageBase64
            )

            responseResult.onSuccess { aiTurn ->
                // Spoken-only grammar corrections: no visual grammar card popup needed
                _uiState.update { state ->
                    state.copy(
                        loopState = VoiceLoopState.SPEAKING,
                        latestCoaching = null,
                        suggestedReplies = aiTurn.suggestedReplies.ifEmpty { state.suggestedReplies }
                    )
                }
                ttsManager.speak(aiTurn.spokenReply)
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        loopState = VoiceLoopState.IDLE,
                        handsFreeSessionActive = false,
                        statusBanner = error.localizedMessage ?: "Connection error. Check internet or API key."
                    )
                }
            }
        }
    }

    private fun handleTtsFinished() {
        autoReopenJob?.cancel()
        val currentState = _uiState.value.loopState
        autoReopenJob = viewModelScope.launch {
            if (currentState == VoiceLoopState.GREETING && _uiState.value.handsFreeSessionActive) {
                // Immediately enter listening mode right after custom greeting finishes
                delay(180L)
                if (_uiState.value.handsFreeSessionActive) {
                    _uiState.update { it.copy(loopState = VoiceLoopState.LISTENING) }
                    sttManager.startListening()
                }
            } else if (preferences.value.handsFreeAutoListen && _uiState.value.handsFreeSessionActive) {
                delay(280L)
                if (_uiState.value.handsFreeSessionActive) {
                    _uiState.update { it.copy(loopState = VoiceLoopState.LISTENING) }
                    sttManager.startListening()
                }
            } else {
                _uiState.update { it.copy(loopState = VoiceLoopState.IDLE) }
            }
        }
    }

    fun setUserProfile(name: String, age: Int) = prefsManager.updateUserProfile(name, age)
    fun setManualCity(city: String) {
        prefsManager.updateManualCity(city, useAuto = false)
        _uiState.update { it.copy(detectedCity = city.ifBlank { "Global" }) }
    }
    fun setUseAutoLocation(enabled: Boolean) {
        prefsManager.updateUseAutoLocation(enabled)
        if (enabled) refreshLocationContext()
    }
    fun setEnglishCorrectionMode(enabled: Boolean) = prefsManager.updateEnglishCorrectionMode(enabled)
    fun setCustomMicGreeting(greeting: String) = prefsManager.updateCustomMicGreeting(greeting)
    fun setHistoryRetentionDays(days: Int) {
        prefsManager.updateHistoryRetentionDays(days)
        runHistoryFifoCleanup()
    }
    fun setBuddyGender(gender: BuddyGender) = prefsManager.updateBuddyGender(gender)
    fun setProfileMode(mode: LearnerProfileMode) = prefsManager.updateProfileMode(mode)
    fun setApiKey(key: String) {
        prefsManager.updateApiKey(key)
        if (key.isNotBlank()) _uiState.update { it.copy(statusBanner = null) }
    }
    fun setCustomBuddyName(name: String) = prefsManager.updateCustomBuddyName(name)
    fun setSpeechSpeed(speed: Float) = prefsManager.updateSpeechSpeed(speed)
    fun setHandsFreeAutoListen(enabled: Boolean) = prefsManager.updateHandsFreeAutoListen(enabled)

    fun previewCurrentVoice() {
        stopAllVoiceActivity()
        ttsManager.speak(preferences.value.resolvedGreeting())
    }

    fun getInstallTtsVoicesIntent(): Intent = ttsManager.createInstallVoicesIntent()
    fun rescanInstalledVoices() = ttsManager.rescanVoices()

    fun deleteMemoryFact(factId: Long) {
        viewModelScope.launch { repository.deleteFact(factId) }
    }

    fun clearChatHistory() {
        viewModelScope.launch {
            repository.clearConversationOnly()
            _uiState.update { it.copy(latestCoaching = null) }
        }
    }

    fun resetAllRoommateMemory() {
        viewModelScope.launch {
            repository.resetAllMemory()
            _uiState.update { it.copy(latestCoaching = null) }
        }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    override fun onCleared() {
        super.onCleared()
        autoReopenJob?.cancel()
        sttManager.destroy()
        ttsManager.shutdown()
    }
}
