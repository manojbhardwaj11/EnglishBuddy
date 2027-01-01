package com.englishbuddy.app.data.local

import android.content.Context
import com.englishbuddy.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class BuddyPreferences(
    val geminiApiKey: String,
    val userName: String,
    val userAge: Int,
    val manualCity: String,
    val useAutoLocation: Boolean,
    val englishCorrectionMode: Boolean,
    val customMicGreeting: String,
    val historyRetentionDays: Int,
    val buddyGender: BuddyGender,
    val customBuddyName: String,
    val profileMode: LearnerProfileMode,
    val speechSpeedMultiplier: Float,
    val handsFreeAutoListen: Boolean
) {
    val activeBuddyName: String
        get() = customBuddyName.ifBlank { buddyGender.defaultBuddyName }

    fun resolvedGreeting(): String {
        val displayName = userName.ifBlank { "there" }
        val template = customMicGreeting.ifBlank { "Hi [Name], I'm listening! How can I help you today?" }
        return template.replace("[Name]", displayName, ignoreCase = true)
    }
}

class UserPreferencesManager(context: Context) {

    private val prefs = context.getSharedPreferences("english_buddy_prefs", Context.MODE_PRIVATE)

    private val _preferencesFlow = MutableStateFlow(loadPreferences())
    val preferencesFlow: StateFlow<BuddyPreferences> = _preferencesFlow.asStateFlow()

    private fun loadPreferences(): BuddyPreferences {
        val genderStr = prefs.getString("buddy_gender", BuddyGender.FEMALE.name) ?: BuddyGender.FEMALE.name
        val gender = runCatching { BuddyGender.valueOf(genderStr) }.getOrDefault(BuddyGender.FEMALE)

        val modeStr = prefs.getString("profile_mode", LearnerProfileMode.ADULT.name) ?: LearnerProfileMode.ADULT.name
        val mode = runCatching { LearnerProfileMode.valueOf(modeStr) }.getOrDefault(LearnerProfileMode.ADULT)

        val savedKey = prefs.getString("gemini_api_key", "")?.trim().orEmpty()
        val effectiveKey = savedKey.ifBlank { BuildConfig.DEFAULT_GEMINI_API_KEY.trim() }

        return BuddyPreferences(
            geminiApiKey = effectiveKey,
            userName = prefs.getString("user_name", "")?.trim().orEmpty(),
            userAge = prefs.getInt("user_age", 0),
            manualCity = prefs.getString("manual_city", "")?.trim().orEmpty(),
            useAutoLocation = prefs.getBoolean("use_auto_location", true),
            englishCorrectionMode = prefs.getBoolean("english_correction_mode", true),
            customMicGreeting = prefs.getString(
                "custom_mic_greeting",
                "Hi [Name], I'm listening! How can I help you today?"
            )?.trim().orEmpty(),
            historyRetentionDays = prefs.getInt("history_retention_days", 15).coerceIn(1, 365),
            buddyGender = gender,
            customBuddyName = prefs.getString("custom_buddy_name", "")?.trim().orEmpty(),
            profileMode = mode,
            speechSpeedMultiplier = prefs.getFloat("speech_speed", 1.0f).coerceIn(0.75f, 1.25f),
            handsFreeAutoListen = prefs.getBoolean("hands_free_auto_listen", true)
        )
    }

    fun updateApiKey(apiKey: String) {
        prefs.edit().putString("gemini_api_key", apiKey.trim()).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateUserProfile(name: String, age: Int) {
        prefs.edit()
            .putString("user_name", name.trim())
            .putInt("user_age", age.coerceIn(0, 120))
            .apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateManualCity(city: String, useAuto: Boolean = false) {
        prefs.edit()
            .putString("manual_city", city.trim())
            .putBoolean("use_auto_location", useAuto)
            .apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateUseAutoLocation(useAuto: Boolean) {
        prefs.edit().putBoolean("use_auto_location", useAuto).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateEnglishCorrectionMode(enabled: Boolean) {
        prefs.edit().putBoolean("english_correction_mode", enabled).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateCustomMicGreeting(greeting: String) {
        prefs.edit().putString("custom_mic_greeting", greeting.trim()).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateHistoryRetentionDays(days: Int) {
        prefs.edit().putInt("history_retention_days", days.coerceIn(1, 365)).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateBuddyGender(gender: BuddyGender) {
        prefs.edit().putString("buddy_gender", gender.name).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateCustomBuddyName(name: String) {
        prefs.edit().putString("custom_buddy_name", name.trim()).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateProfileMode(mode: LearnerProfileMode) {
        prefs.edit().putString("profile_mode", mode.name).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateSpeechSpeed(speed: Float) {
        prefs.edit().putFloat("speech_speed", speed.coerceIn(0.75f, 1.25f)).apply()
        _preferencesFlow.value = loadPreferences()
    }

    fun updateHandsFreeAutoListen(enabled: Boolean) {
        prefs.edit().putBoolean("hands_free_auto_listen", enabled).apply()
        _preferencesFlow.value = loadPreferences()
    }
}
