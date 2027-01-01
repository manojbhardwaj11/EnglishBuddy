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
        "Hi! Let's practice English together.",
        "Can we talk about how my day is going?",
        "Help me practice talking about my hobbies."
    ),
    val detectedCity: String = "Detecting local context...",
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

    private var consecutiveSilenceCount = 0
    private var autoReopenJob: Job? = null

    private val ttsManager = DualVoiceTtsManager(
        context = application,
        onSpeechStarted = {
            _uiState.update { it.copy(loopState = VoiceLoopState.SPEAKING) }
        },
        onSpeechCompleted = {
            handleBuddyFinishedSpeaking()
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
            consecutiveSilenceCount = 0
            submitUserSpeech(transcript)
        },
        onSilenceOrNoMatch = {
            handleSilenceTimeout()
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

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                ttsManager.applyVoiceProfile(prefs.buddyGender, prefs.speechSpeedMultiplier)
            }
        }
        refreshLocationContext()
    }

    fun refreshLocationContext() {
        viewModelScope.launch {
            val city = locationProvider.resolveCityAndCountryOnce()
            _uiState.update { it.copy(detectedCity = city) }
        }
    }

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
            consecutiveSilenceCount = 0
            _uiState.update {
                it.copy(
                    handsFreeSessionActive = true,
                    loopState = VoiceLoopState.LISTENING,
                    statusBanner = null
                )
            }
            ttsManager.stop()
            sttManager.startListening()
        }
    }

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
        consecutiveSilenceCount = 0
        submitUserSpeech(text.trim())
    }

    private fun submitUserSpeech(transcript: String) {
        sttManager.stopListening()
        _uiState.update {
            it.copy(
                loopState = VoiceLoopState.THINKING,
                statusBanner = null
            )
        }

        viewModelScope.launch {
            val prefs = preferences.value
            val responseResult = repository.processUserUtterance(transcript, prefs)

            responseResult.onSuccess { aiTurn ->
                val cleanCorrection = aiTurn.grammarCorrection
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

                val cleanReasoning = aiTurn.reasoning
                    ?.trim()
                    ?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

                _uiState.update { state ->
                    state.copy(
                        loopState = VoiceLoopState.SPEAKING,
                        latestCoaching = CoachingFeedback(
                            originalText = transcript,
                            correctedText = cleanCorrection,
                            reasoning = cleanReasoning
                        ),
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

    private fun handleBuddyFinishedSpeaking() {
        autoReopenJob?.cancel()
        autoReopenJob = viewModelScope.launch {
            val shouldAutoListen = preferences.value.handsFreeAutoListen && _uiState.value.handsFreeSessionActive
            if (shouldAutoListen) {
                delay(320L)
                if (_uiState.value.handsFreeSessionActive) {
                    _uiState.update { it.copy(loopState = VoiceLoopState.LISTENING) }
                    sttManager.startListening()
                }
            } else {
                _uiState.update { it.copy(loopState = VoiceLoopState.IDLE) }
            }
        }
    }

    private fun handleSilenceTimeout() {
        consecutiveSilenceCount++
        if (_uiState.value.handsFreeSessionActive && consecutiveSilenceCount < 2) {
            autoReopenJob?.cancel()
            autoReopenJob = viewModelScope.launch {
                delay(300L)
                if (_uiState.value.handsFreeSessionActive) {
                    _uiState.update {
                        it.copy(
                            loopState = VoiceLoopState.LISTENING,
                            statusBanner = "Take your time—try reading one of the suggested replies below!"
                        )
                    }
                    sttManager.startListening()
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    loopState = VoiceLoopState.IDLE,
                    handsFreeSessionActive = false,
                    statusBanner = "Paused listening due to silence. Tap the mic whenever you're ready!"
                )
            }
        }
    }

    fun setBuddyGender(gender: BuddyGender) {
        prefsManager.updateBuddyGender(gender)
    }

    fun setProfileMode(mode: LearnerProfileMode) {
        prefsManager.updateProfileMode(mode)
    }

    fun setApiKey(key: String) {
        prefsManager.updateApiKey(key)
        if (key.isNotBlank()) {
            _uiState.update { it.copy(statusBanner = null) }
        }
    }

    fun setCustomBuddyName(name: String) {
        prefsManager.updateCustomBuddyName(name)
    }

    fun setSpeechSpeed(speed: Float) {
        prefsManager.updateSpeechSpeed(speed)
    }

    fun setHandsFreeAutoListen(enabled: Boolean) {
        prefsManager.updateHandsFreeAutoListen(enabled)
    }

    fun previewCurrentVoice() {
        val prefs = preferences.value
        stopAllVoiceActivity()
        ttsManager.speak("Hi! I'm ${prefs.activeBuddyName}, your English speaking buddy. Let's have a great chat today!")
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
