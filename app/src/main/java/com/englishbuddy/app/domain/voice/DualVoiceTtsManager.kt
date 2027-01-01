package com.englishbuddy.app.domain.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.englishbuddy.app.data.local.BuddyGender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID

data class VoiceAvailabilityStatus(
    val isReady: Boolean = false,
    val activeVoiceSummary: String = "Initializing TTS...",
    val hasDedicatedFemaleVoice: Boolean = false,
    val hasDedicatedMaleVoice: Boolean = false
)

class DualVoiceTtsManager(
    context: Context,
    private val onSpeechStarted: () -> Unit,
    private val onSpeechCompleted: () -> Unit,
    private val onSpeechError: (String) -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())

    private var tts: TextToSpeech? = null
    private var isEngineInitialized = false
    private var pendingUtterance: String? = null

    private var femaleVoice: Voice? = null
    private var maleVoice: Voice? = null
    private var fallbackEnglishVoice: Voice? = null

    private var currentGender: BuddyGender = BuddyGender.FEMALE
    private var speedMultiplier: Float = 1.0f

    private val _voiceStatus = MutableStateFlow(VoiceAvailabilityStatus())
    val voiceStatus: StateFlow<VoiceAvailabilityStatus> = _voiceStatus.asStateFlow()

    init {
        initializeEngine(preferGoogleEngine = isPackageInstalled("com.google.android.tts"))
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return runCatching {
            appContext.packageManager.getPackageInfo(packageName, 0)
            true
        }.getOrDefault(false)
    }

    private fun initializeEngine(preferGoogleEngine: Boolean) {
        val listener = TextToSpeech.OnInitListener { status ->
            mainHandler.post {
                if (status == TextToSpeech.SUCCESS) {
                    isEngineInitialized = true
                    setupListener()
                    scanAndClassifyVoices()
                    applyVoiceProfile(currentGender, speedMultiplier)
                    pendingUtterance?.let { queued ->
                        pendingUtterance = null
                        speak(queued)
                    }
                } else if (preferGoogleEngine) {
                    tts?.shutdown()
                    tts = null
                    initializeEngine(preferGoogleEngine = false)
                } else {
                    isEngineInitialized = false
                    _voiceStatus.value = VoiceAvailabilityStatus(
                        isReady = false,
                        activeVoiceSummary = "No active TTS engine found. Check Android Accessibility -> Text-to-speech settings."
                    )
                }
            }
        }

        tts = if (preferGoogleEngine) {
            TextToSpeech(appContext, listener, "com.google.android.tts")
        } else {
            TextToSpeech(appContext, listener)
        }
    }

    private fun setupListener() {
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post { onSpeechStarted() }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post { onSpeechCompleted() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { onSpeechError("TTS playback interrupted.") }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { onSpeechError("TTS playback error ($errorCode).") }
            }
        })
    }

    fun rescanVoices() {
        if (!isEngineInitialized) return
        scanAndClassifyVoices()
        applyVoiceProfile(currentGender, speedMultiplier)
    }

    private fun scanAndClassifyVoices() {
        val engine = tts ?: return
        val availableVoices = runCatching { engine.voices }.getOrNull().orEmpty()

        val preferredCountries = listOf(
            Locale.getDefault().country.uppercase(Locale.ENGLISH),
            "IN", "US", "GB", "AU"
        ).distinct()

        val englishVoices = availableVoices
            .filter { voice ->
                voice.locale.language.equals("en", ignoreCase = true) &&
                    !voice.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            .sortedWith(
                compareBy<Voice> { it.isNetworkConnectionRequired }
                    .thenByDescending { it.quality }
                    .thenBy { voice ->
                        val idx = preferredCountries.indexOf(voice.locale.country.uppercase(Locale.ENGLISH))
                        if (idx == -1) 99 else idx
                    }
            )

        fallbackEnglishVoice = englishVoices.firstOrNull()

        val maleMarkers = listOf(
            "#male", "_male", "-male", "male",
            "-iom", "-iob", "-iod", "-tpd", "-rjs", "-fis", "-enm", "-gbd", "-gbb", "-ind", "-inb"
        )
        val femaleMarkers = listOf(
            "#female", "_female", "-female", "female",
            "-iog", "-iol", "-sfg", "-tpf", "-tpc", "-efg", "-gba", "-gbc", "-ina", "-inc"
        )

        maleVoice = englishVoices.firstOrNull { voice ->
            val signature = (voice.name + " " + voice.features.joinToString(" ")).lowercase(Locale.ENGLISH)
            maleMarkers.any { marker ->
                if (marker == "male") signature.split('-', '_', '#', ' ').contains("male")
                else signature.contains(marker)
            }
        }

        femaleVoice = englishVoices.firstOrNull { voice ->
            val signature = (voice.name + " " + voice.features.joinToString(" ")).lowercase(Locale.ENGLISH)
            femaleMarkers.any { marker ->
                if (marker == "female") signature.split('-', '_', '#', ' ').contains("female")
                else signature.contains(marker)
            }
        }

        if (femaleVoice == null && englishVoices.isNotEmpty()) {
            femaleVoice = englishVoices.first()
        }
        if (maleVoice == null && englishVoices.size >= 2) {
            maleVoice = englishVoices.firstOrNull { it.name != femaleVoice?.name }
        }
    }

    fun applyVoiceProfile(gender: BuddyGender, userSpeedMultiplier: Float) {
        currentGender = gender
        speedMultiplier = userSpeedMultiplier
        if (!isEngineInitialized) return
        val engine = tts ?: return

        val chosenVoice: Voice? = when (gender) {
            BuddyGender.FEMALE -> femaleVoice ?: fallbackEnglishVoice
            BuddyGender.MALE -> maleVoice ?: fallbackEnglishVoice
        }

        val usingDedicatedGenderPack = when (gender) {
            BuddyGender.FEMALE -> femaleVoice != null
            BuddyGender.MALE -> maleVoice != null && maleVoice?.name != femaleVoice?.name
        }

        val voiceAssigned = if (chosenVoice != null) {
            runCatching { engine.voice = chosenVoice }.isSuccess
        } else {
            false
        }
        if (!voiceAssigned) {
            engine.language = Locale.US
        }

        val basePitch = when (gender) {
            BuddyGender.FEMALE -> if (usingDedicatedGenderPack) 1.03f else 1.14f
            BuddyGender.MALE -> if (usingDedicatedGenderPack) 0.94f else 0.82f
        }
        val baseRate = when (gender) {
            BuddyGender.FEMALE -> 0.96f
            BuddyGender.MALE -> 0.95f
        }

        engine.setPitch(basePitch)
        engine.setSpeechRate((baseRate * userSpeedMultiplier).coerceIn(0.65f, 1.35f))

        val localeTag = chosenVoice?.locale?.toLanguageTag() ?: "en-US"
        val packNote = if (usingDedicatedGenderPack) "Native ${gender.name.lowercase()} pack ($localeTag)"
        else "Pitch-tuned fallback ($localeTag) — tap 'Get Free HD Voices' for dual packs"

        _voiceStatus.value = VoiceAvailabilityStatus(
            isReady = true,
            activeVoiceSummary = packNote,
            hasDedicatedFemaleVoice = femaleVoice != null,
            hasDedicatedMaleVoice = maleVoice != null && maleVoice?.name != femaleVoice?.name
        )
    }

    fun speak(text: String) {
        val cleanText = text.replace("*", "").replace("_", "").trim()
        if (cleanText.isBlank()) {
            onSpeechCompleted()
            return
        }
        if (!isEngineInitialized) {
            pendingUtterance = cleanText
            return
        }
        val engine = tts ?: run {
            onSpeechError("Voice engine unavailable.")
            return
        }

        applyVoiceProfile(currentGender, speedMultiplier)
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val utteranceId = "buddy_${UUID.randomUUID()}"
        val result = engine.speak(cleanText, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (result == TextToSpeech.ERROR) {
            onSpeechError("TTS engine could not synthesize audio.")
        }
    }

    fun stop() {
        pendingUtterance = null
        tts?.stop()
    }

    fun createInstallVoicesIntent(): Intent {
        return Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun shutdown() {
        pendingUtterance = null
        isEngineInitialized = false
        tts?.stop()
        tts?.shutdown()
        tts = null
    }
}
