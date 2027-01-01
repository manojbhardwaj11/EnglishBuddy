package com.englishbuddy.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.data.local.BuddyPreferences
import com.englishbuddy.app.data.local.GrammarMistakeEntity
import com.englishbuddy.app.data.local.LearnerProfileMode
import com.englishbuddy.app.data.local.UserFactEntity
import com.englishbuddy.app.domain.voice.VoiceAvailabilityStatus

private val popularCities = listOf(
    "Ghaziabad, India", "New Delhi, India", "Noida, India", "Gurugram, India",
    "Mumbai, India", "Bengaluru, India", "Hyderabad, India", "Pune, India",
    "Kolkata, India", "Chennai, India", "London, UK", "New York, USA", "Dubai, UAE"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: BuddyPreferences,
    voiceStatus: VoiceAvailabilityStatus,
    savedFacts: List<UserFactEntity>,
    grammarMistakes: List<GrammarMistakeEntity>,
    onSaveApiKey: (String) -> Unit,
    onSaveUserProfile: (String, Int) -> Unit,
    onSaveManualCity: (String) -> Unit,
    onToggleAutoLocation: (Boolean) -> Unit,
    onSaveCustomGreeting: (String) -> Unit,
    onSetRetentionDays: (Int) -> Unit,
    onSelectGender: (BuddyGender) -> Unit,
    onSaveBuddyName: (String) -> Unit,
    onSelectProfileMode: (LearnerProfileMode) -> Unit,
    onSpeechSpeedChange: (Float) -> Unit,
    onHandsFreeToggle: (Boolean) -> Unit,
    onPreviewVoice: () -> Unit,
    onInstallTtsPacks: () -> Unit,
    onRescanVoices: () -> Unit,
    onDeleteFact: (Long) -> Unit,
    onClearChat: () -> Unit,
    onResetAllMemory: () -> Unit,
    onDismiss: () -> Unit
) {
    var apiKeyDraft by remember(preferences.geminiApiKey) { mutableStateOf(preferences.geminiApiKey) }
    var showApiKey by remember { mutableStateOf(false) }
    var nameDraft by remember(preferences.userName) { mutableStateOf(preferences.userName) }
    var ageDraft by remember(preferences.userAge) { mutableStateOf(if (preferences.userAge > 0) preferences.userAge.toString() else "") }
    var citySearchDraft by remember(preferences.manualCity) { mutableStateOf(preferences.manualCity) }
    var buddyNameDraft by remember(preferences.customBuddyName) { mutableStateOf(preferences.customBuddyName) }
    var greetingDraft by remember(preferences.customMicGreeting) { mutableStateOf(preferences.customMicGreeting) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Profile, City & Voice Settings", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

            Text("1. Your Profile", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = {
                        nameDraft = it
                        onSaveUserProfile(it, ageDraft.toIntOrNull() ?: 0)
                    },
                    label = { Text("Your Name") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = ageDraft,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }.take(3)
                        ageDraft = digits
                        onSaveUserProfile(nameDraft, digits.toIntOrNull() ?: 0)
                    },
                    label = { Text("Age") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider()

            Text("2. City & Location", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Auto-detect city via GPS", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = preferences.useAutoLocation, onCheckedChange = onToggleAutoLocation)
            }
            if (!preferences.useAutoLocation) {
                OutlinedTextField(
                    value = citySearchDraft,
                    onValueChange = {
                        citySearchDraft = it
                        onSaveManualCity(it)
                    },
                    label = { Text("Search or type your city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val filteredCities = popularCities.filter {
                    citySearchDraft.isBlank() || it.contains(citySearchDraft, ignoreCase = true)
                }.take(5)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    filteredCities.forEach { city ->
                        Text(
                            text = "📍 $city",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    citySearchDraft = city
                                    onSaveManualCity(city)
                                }
                                .padding(vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider()

            Text("3. Free Gemini API Key", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = {
                    apiKeyDraft = it
                    onSaveApiKey(it)
                },
                label = { Text("AIza... (from aistudio.google.com)") },
                singleLine = true,
                visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    TextButton(onClick = { showApiKey = !showApiKey }) {
                        Text(if (showApiKey) "Hide" else "Show")
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            HorizontalDivider()

            Text("4. AI Buddy Voice", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BuddyGender.entries.forEach { gender ->
                    FilterChip(
                        selected = preferences.buddyGender == gender,
                        onClick = { onSelectGender(gender) },
                        label = { Text(gender.displayLabel) }
                    )
                }
            }
            OutlinedTextField(
                value = buddyNameDraft,
                onValueChange = {
                    buddyNameDraft = it
                    onSaveBuddyName(it)
                },
                label = { Text("Buddy Name (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(voiceStatus.activeVoiceSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPreviewVoice) { Text("Test Voice") }
                OutlinedButton(onClick = onInstallTtsPacks) { Text("HD Voices") }
                TextButton(onClick = onRescanVoices) { Text("Rescan") }
            }
            Text("Speech Speed: ${"%.2f".format(preferences.speechSpeedMultiplier)}x", style = MaterialTheme.typography.bodySmall)
            Slider(value = preferences.speechSpeedMultiplier, onValueChange = onSpeechSpeedChange, valueRange = 0.75f..1.25f)

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Hands-Free Auto Re-open Mic", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = preferences.handsFreeAutoListen, onCheckedChange = onHandsFreeToggle)
            }

            HorizontalDivider()

            Text("5. Learner Mode", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LearnerProfileMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.profileMode == mode,
                        onClick = { onSelectProfileMode(mode) },
                        label = { Text(mode.displayLabel) }
                    )
                }
            }

            HorizontalDivider()

            Text("6. Saved Roommate Memory", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (savedFacts.isEmpty()) {
                Text("No saved facts yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                savedFacts.forEach { fact ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${fact.factText}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onDeleteFact(fact.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete fact")
                        }
                    }
                }
            }

            Text("Custom Mic-Tap Greeting ([Name] auto-fills):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = greetingDraft,
                onValueChange = {
                    greetingDraft = it
                    onSaveCustomGreeting(it)
                },
                label = { Text("Spoken when mic is tapped") },
                modifier = Modifier.fillMaxWidth()
            )

            Text("Chat History FIFO Retention (Auto-Deletes Older):", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 15, 30).forEach { days ->
                    FilterChip(
                        selected = preferences.historyRetentionDays == days,
                        onClick = { onSetRetentionDays(days) },
                        label = { Text("${days}d") }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClearChat) { Text("Clear Chat") }
                OutlinedButton(onClick = onResetAllMemory) { Text("Reset Memory") }
            }
            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
