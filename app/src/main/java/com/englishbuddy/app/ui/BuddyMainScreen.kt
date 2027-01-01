package com.englishbuddy.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.englishbuddy.app.data.local.BuddyGender
import com.englishbuddy.app.data.local.BuddyPreferences
import com.englishbuddy.app.data.local.ChatMessageEntity
import com.englishbuddy.app.data.local.LearnerProfileMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BuddyMainScreen(
    uiState: BuddyUiState,
    preferences: BuddyPreferences,
    chatMessages: List<ChatMessageEntity>,
    partialTranscript: String,
    audioLevelRms: Float,
    onMicToggle: () -> Unit,
    onQuickSwitchGender: () -> Unit,
    onSuggestedReplySelected: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onDismissBanner: () -> Unit
) {
    val listState = rememberLazyListState()

    LaunchedEffect(chatMessages.size) {
        if (chatMessages.isNotEmpty()) {
            listState.animateScrollToItem(chatMessages.size - 1)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ),
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${preferences.activeBuddyName} (${preferences.buddyGender.name.lowercase().replaceFirstChar { it.uppercase() }})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                color = if (preferences.profileMode == LearnerProfileMode.KIDS)
                                    Color(0xFFE8F5E9) else Color(0xFFE3F2FD),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    text = if (preferences.profileMode == LearnerProfileMode.KIDS) "Kids" else "Adult",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (preferences.profileMode == LearnerProfileMode.KIDS)
                                        Color(0xFF2E7D32) else Color(0xFF1565C0),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = uiState.detectedCity,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    AssistChip(
                        onClick = onQuickSwitchGender,
                        label = {
                            Text(
                                text = if (preferences.buddyGender == BuddyGender.FEMALE) "Voice: F" else "Voice: M",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.RecordVoiceOver,
                                contentDescription = "Switch Male/Female Voice",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors()
                    )
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings & Roommate Memory"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            AnimatedVisibility(visible = uiState.statusBanner != null || preferences.geminiApiKey.isBlank()) {
                val bannerText = uiState.statusBanner
                    ?: "Welcome! Tap the Settings gear (top-right) to paste your free Google AI Studio API Key and start chatting."
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFF3E0)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                        .clickable {
                            if (preferences.geminiApiKey.isBlank()) onOpenSettings() else onDismissBanner()
                        }
                ) {
                    Text(
                        text = bannerText,
                        color = Color(0xFFE65100),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            uiState.latestCoaching?.let { coaching ->
                GrammarCoachingCard(coaching = coaching)
                Spacer(modifier = Modifier.height(8.dp))
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (chatMessages.isEmpty()) {
                    item {
                        EmptyConversationWelcome(
                            buddyName = preferences.activeBuddyName,
                            isKidsMode = preferences.profileMode == LearnerProfileMode.KIDS
                        )
                    }
                }

                items(chatMessages, key = { it.id }) { msg ->
                    ChatBubbleItem(
                        message = msg,
                        buddyName = preferences.activeBuddyName
                    )
                }
            }

            if (uiState.loopState == VoiceLoopState.LISTENING || partialTranscript.isNotBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = if (partialTranscript.isNotBlank()) "\"$partialTranscript...\""
                        else "Listening... speak naturally in English",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            SuggestedRepliesPanel(
                suggestions = uiState.suggestedReplies,
                onSelectSuggestion = onSuggestedReplySelected
            )

            Spacer(modifier = Modifier.height(8.dp))

            VoiceLoopControlBar(
                loopState = uiState.loopState,
                handsFreeActive = uiState.handsFreeSessionActive,
                audioLevelRms = audioLevelRms,
                buddyName = preferences.activeBuddyName,
                onMicToggle = onMicToggle
            )
        }
    }
}

@Composable
private fun GrammarCoachingCard(coaching: CoachingFeedback) {
    val isPerfect = coaching.correctedText == null
    val bgColor = if (isPerfect) Color(0xFFE8F5E9) else Color(0xFFFFF8E1)
    val accentColor = if (isPerfect) Color(0xFF2E7D32) else Color(0xFFF57F17)

    Card(
        colors = CardDefaults.cardColors(containerColor = bgColor),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = if (isPerfect) Icons.Default.CheckCircle else Icons.Default.Lightbulb,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isPerfect) "Great Natural English!" else "Gentle Grammar Tip",
                    style = MaterialTheme.typography.labelLarge,
                    color = accentColor,
                    fontWeight = FontWeight.Bold
                )
            }

            if (isPerfect) {
                Text(
                    text = "\"${coaching.originalText}\" sounded natural and clear.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF1B5E20),
                    modifier = Modifier.padding(top = 4.dp)
                )
            } else {
                Text(
                    text = "Better way to say it: \"${coaching.correctedText}\"",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF3E2723),
                    modifier = Modifier.padding(top = 4.dp)
                )
                coaching.reasoning?.let { why ->
                    Text(
                        text = "Why: $why",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF5D4037),
                        modifier = Modifier.padding(top = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestedRepliesPanel(
    suggestions: List<String>,
    onSelectSuggestion: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Need an idea? Say one aloud or tap to send:",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 4.dp)
        )
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            suggestions.take(3).forEach { reply ->
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelectSuggestion(reply) }
                ) {
                    Text(
                        text = "💬 \"$reply\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceLoopControlBar(
    loopState: VoiceLoopState,
    handsFreeActive: Boolean,
    audioLevelRms: Float,
    buddyName: String,
    onMicToggle: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "orb_pulse")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (loopState == VoiceLoopState.SPEAKING || loopState == VoiceLoopState.THINKING) 1.12f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scale"
    )

    val dynamicScale = when (loopState) {
        VoiceLoopState.LISTENING -> (1.0f + (audioLevelRms / 35f)).coerceIn(1.0f, 1.28f)
        VoiceLoopState.SPEAKING, VoiceLoopState.THINKING -> pulse
        VoiceLoopState.IDLE -> 1.0f
    }

    val stateLabel = when (loopState) {
        VoiceLoopState.IDLE -> "Tap Mic for Hands-Free Chat"
        VoiceLoopState.LISTENING -> "Listening to you..."
        VoiceLoopState.THINKING -> "$buddyName is thinking..."
        VoiceLoopState.SPEAKING -> "$buddyName is speaking (auto-listens next)"
    }

    val fabColor = when (loopState) {
        VoiceLoopState.IDLE -> MaterialTheme.colorScheme.primary
        VoiceLoopState.LISTENING -> Color(0xFFD32F2F)
        VoiceLoopState.THINKING -> Color(0xFF7B1FA2)
        VoiceLoopState.SPEAKING -> Color(0xFF00796B)
    }

    Surface(
        tonalElevation = 3.dp,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stateLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = if (handsFreeActive) "Hands-free loop ON • Tap button to pause"
                    else "Ready whenever you are",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .scale(dynamicScale)
                        .clip(CircleShape)
                        .background(fabColor.copy(alpha = 0.22f))
                )
                FloatingActionButton(
                    onClick = onMicToggle,
                    shape = CircleShape,
                    containerColor = fabColor,
                    contentColor = Color.White,
                    modifier = Modifier.size(54.dp)
                ) {
                    Icon(
                        imageVector = if (handsFreeActive || loopState != VoiceLoopState.IDLE)
                            Icons.Default.Stop else Icons.Default.Mic,
                        contentDescription = "Toggle Voice Conversation"
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubbleItem(
    message: ChatMessageEntity,
    buddyName: String
) {
    val alignment = if (message.isUser) Alignment.End else Alignment.Start
    val bubbleColor = if (message.isUser) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.surfaceVariant
    val textColor = if (message.isUser) MaterialTheme.colorScheme.onPrimary
    else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment
    ) {
        Text(
            text = if (message.isUser) "You" else buddyName,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
        Surface(
            color = bubbleColor,
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isUser) 16.dp else 4.dp,
                bottomEnd = if (message.isUser) 4.dp else 16.dp
            ),
            modifier = Modifier.fillMaxWidth(0.86f)
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = message.text,
                    color = textColor,
                    fontSize = 15.sp
                )
                if (message.isUser && !message.grammarCorrection.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "✓ ${message.grammarCorrection}",
                        style = MaterialTheme.typography.bodySmall,
                        color = textColor.copy(alpha = 0.9f),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationWelcome(
    buddyName: String,
    isKidsMode: Boolean
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 120.dp)
            .padding(vertical = 12.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (isKidsMode) "Hi friend! I'm $buddyName!" else "Hey there! I'm $buddyName, your English roommate.",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (isKidsMode)
                    "Tap the microphone button below and tell me your name, your favorite game, or what you ate today! If you get stuck, you can read any of the helper sentences below."
                else
                    "Tap the microphone below to start a hands-free conversation. We'll chat naturally about your day, and I'll quietly show helpful grammar tips and reply ideas right on screen so you never run out of things to say.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
