package com.englishbuddy.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.data.local.BuddyPreferences
import com.englishbuddy.app.data.local.GrammarMistakeEntity
import com.englishbuddy.app.data.local.LearnerProfileMode
import com.englishbuddy.app.data.local.UserFactEntity
import com.englishbuddy.app.domain.voice.VoiceAvailabilityStatus

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    preferences: BuddyPreferences,
    voiceStatus: VoiceAvailabilityStatus,
    savedFacts: List<UserFactEntity>,
    grammarMistakes: List<GrammarMistakeEntity>,
    onSaveApiKey: (String) -> Unit,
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
    var buddyNameDraft by remember(preferences.customBuddyName) { mutableStateOf(preferences.customBuddyName) }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Buddy Voice, Profile & Memory",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "1. Free Gemini API Key (Google AI Studio)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Get a $0 free-tier key at aistudio.google.com (no billing card required) and paste it here. Stored locally on your phone.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = apiKeyDraft,
                onValueChange = {
                    apiKeyDraft = it
                    onSaveApiKey(it)
                },
                label = { Text("AIza...") },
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

            Text(
                text = "2. Select Male or Female AI Buddy",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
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
                label = { Text("Custom Buddy Name (optional, defaults to ${preferences.buddyGender.defaultBuddyName})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(
                text = "Active TTS Engine: ${voiceStatus.activeVoiceSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onPreviewVoice) {
                    Text("Test Voice")
                }
                OutlinedButton(onClick = onInstallTtsPacks) {
                    Text("Get Free HD Voices")
                }
                TextButton(onClick = onRescanVoices) {
                    Text("Rescan")
                }
            }

            Text(
                text = "Speech Speed: ${"%.2f".format(preferences.speechSpeedMultiplier)}x",
                style = MaterialTheme.typography.bodyMedium
            )
            Slider(
                value = preferences.speechSpeedMultiplier,
                onValueChange = onSpeechSpeedChange,
                valueRange = 0.75f..1.25f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Hands-Free Auto Re-open Mic", fontWeight = FontWeight.Medium)
                    Text(
                        "Automatically listen right after your Buddy finishes speaking",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = preferences.handsFreeAutoListen,
                    onCheckedChange = onHandsFreeToggle
                )
            }

            HorizontalDivider()

            Text(
                text = "3. Learner Age & Safety Profile",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LearnerProfileMode.entries.forEach { mode ->
                    FilterChip(
                        selected = preferences.profileMode == mode,
                        onClick = { onSelectProfileMode(mode) },
                        label = { Text(mode.displayLabel) }
                    )
                }
            }

            HorizontalDivider()

            Text(
                text = "4. Local Roommate Memory (Stored On-Device)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )

            if (savedFacts.isEmpty()) {
                Text(
                    text = "No personal facts saved yet. As you talk about your hobbies or life, your Buddy remembers them here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                savedFacts.forEach { fact ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "• ${fact.factText}",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { onDeleteFact(fact.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Forget fact")
                        }
                    }
                }
            }

            if (grammarMistakes.isNotEmpty()) {
                Text(
                    text = "Top Grammar Coaching Areas:",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(top = 4.dp)
                )
                grammarMistakes.take(5).forEach { mistake ->
                    Text(
                        text = "• ${mistake.categoryTag} (${mistake.occurrenceCount}x) — e.g. \"${mistake.lastCorrection}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onClearChat) {
                    Text("Clear Chat")
                }
                OutlinedButton(onClick = onResetAllMemory) {
                    Text("Reset All Memory")
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }
}
